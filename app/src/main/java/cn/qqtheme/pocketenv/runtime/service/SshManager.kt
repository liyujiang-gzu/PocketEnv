/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */
package cn.qqtheme.pocketenv.runtime.service

import android.content.Context
import android.os.Handler
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.util.Log
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.runtime.container.UbuntuProcess
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.lang.Process
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * sshd 进程管理：启动/停止/守候/兜底清理，与终端会话无关。
 *
 * <p>从 TerminalService 拆出，让 Service 只负责前台通知与会话生命周期。
 * 状态变更通过 [Listener] 通知宿主刷新前台通知。
 */
class SshManager internal constructor(
    context: Context,
    private val listener: Listener,
    private val platform: Platform,
) {
    constructor(
        context: Context,
        listener: Listener,
    ) : this(context, listener, DefaultPlatform(context))

    /** sshd 状态变化（启动/停止/自行退出）后回调，宿主用于刷新通知。 */
    fun interface Listener {
        fun onSshChanged()
    }

    /** 运行环境接缝：测试注入假进程、假 /proc、假端口与时钟，生产走系统实现。 */
    internal interface Platform {
        fun logFile(): File

        fun startDetached(
            args: Array<String>,
            logFile: File,
        ): Process

        fun findSshPids(): List<Int>

        fun signal(
            pid: Int,
            signal: Int,
        )

        fun isPortListening(): Boolean

        fun now(): Long

        fun sleep(ms: Long)

        fun postMain(block: () -> Unit)
    }

    private class DefaultPlatform(
        private val context: Context,
    ) : Platform {
        override fun logFile(): File = File(Rootfs(context).base, "sshd.log")

        override fun startDetached(
            args: Array<String>,
            logFile: File,
        ): Process = UbuntuProcess.startDetached(context, args, logFile)

        override fun findSshPids(): List<Int> = SshManager.findSshPids(File("/proc"), android.os.Process.myPid())

        override fun signal(
            pid: Int,
            signal: Int,
        ) {
            try {
                Os.kill(pid, signal)
            } catch (gone: ErrnoException) {
                // 进程已退出或不属于本应用
            }
        }

        override fun isPortListening(): Boolean =
            try {
                ServerSocket().use { socket ->
                    // 避免刚断开的连接处于 TIME_WAIT 时误判端口仍被占用
                    socket.reuseAddress = true
                    socket.bind(InetSocketAddress("0.0.0.0", SshApi.SSH_PORT))
                    false
                }
            } catch (inUse: IOException) {
                true
            }

        override fun now(): Long = System.currentTimeMillis()

        override fun sleep(ms: Long) {
            try {
                Thread.sleep(ms)
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }

        override fun postMain(block: () -> Unit) {
            Handler(context.mainLooper).post(block)
        }
    }

    /** 持久化与缓存加载用作用域（随服务生命周期）。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val context: Context = context

    // 设置页在后台线程启停 SSH，UI 线程读状态，需要 volatile 保证可见性
    @Volatile
    private var sshProcess: Process? = null

    /** SSH 启停标记内存缓存：启动时从 DataStore 加载，启停时同步更新。 */
    @Volatile
    private var sshEnabled: Boolean = false

    /** 用户/流程已显式变更启停标记，避免迟到的偏好加载覆盖新状态。 */
    private val enabledChanged = AtomicBoolean(false)

    init {
        // 异步加载上次启停标记到缓存（autostartIfNeeded 读缓存）
        scope.launch {
            val prefs = Prefs(context)
            val loaded = prefs.boolean(prefs.sshEnabled)
            if (!enabledChanged.get()) sshEnabled = loaded
        }
    }

    fun logFile(): File = platform.logFile()

    fun isRunning(): Boolean = sshProcess != null && sshProcess!!.isAlive

    /** 在后台（不占终端会话）运行 sshd，输出写到 sshd.log。 */
    @Synchronized
    @Throws(IOException::class)
    fun start() {
        if (isRunning()) return
        if (platform.isPortListening()) {
            // 服务重建或应用进程被杀后，上次的 proot/sshd 可能仍占着端口
            stopProcess()
            if (platform.isPortListening()) throw IOException("端口 ${SshApi.SSH_PORT} 被其他程序占用")
        }
        val started =
            platform.startDetached(
                arrayOf("/usr/local/bin/ubox-sshd", SshApi.SSH_PORT.toString()),
                logFile(),
            )
        sshProcess = started
        watch(started)
        setEnabled(true)
        persistEnabled(true)
        listener.onSshChanged()
    }

    /** 停止 sshd；返回 SSH 端口是否已释放，false 表示端口仍被其他程序占用。 */
    @Synchronized
    fun stop(): Boolean {
        val freed = stopProcess()
        setEnabled(false)
        persistEnabled(false)
        listener.onSshChanged()
        return freed
    }

    /** 仅停进程，不写偏好设置（退出应用时用）。 */
    @Synchronized
    fun stopQuietly() {
        stopProcess()
    }

    /** 恢复上次会话的 SSH 开关状态（前台服务重建时）。 */
    fun autostartIfNeeded() {
        if (!sshEnabled || !Rootfs(context).isInstalled()) {
            return
        }
        try {
            start()
        } catch (error: IOException) {
            Log.e("PocketEnv", "ssh autostart failed", error)
        }
    }

    private fun setEnabled(enabled: Boolean) {
        enabledChanged.set(true)
        sshEnabled = enabled
    }

    /** 异步持久化启停标记（缓存已同步更新）。 */
    private fun persistEnabled(enabled: Boolean) {
        scope.launch {
            val prefs = Prefs(context)
            prefs.putBoolean(prefs.sshEnabled, enabled)
        }
    }

    /**
     * 结束 sshd 并等待端口释放。
     * 只按 sshProcess 句柄结束不够：前台服务重建、应用进程被系统杀掉或 proot 被 SIGKILL 后，
     * 句柄会丢失或留下孤儿 sshd，端口一直占用，下次启动就会失败，所以再按命令行兜底清理一遍。
     */
    @Synchronized
    private fun stopProcess(): Boolean {
        val process = sshProcess
        sshProcess = null
        if (process != null) {
            // proot 带 --kill-on-exit，正常结束会连同 sshd 及其子进程一起结束
            process.destroy()
            try {
                if (!process.waitFor(1, TimeUnit.SECONDS)) process.destroyForcibly()
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        val pids = platform.findSshPids()
        if (pids.isEmpty()) return !platform.isPortListening()
        signal(pids, OsConstants.SIGTERM)
        if (awaitPortFree(1_000)) return true
        // proot 被强杀后 guest 里的 sshd 会变成孤儿继续监听，逐个补刀
        signal(platform.findSshPids(), OsConstants.SIGKILL)
        return awaitPortFree(500)
    }

    /** sshd 自行退出（配置错误、崩溃）时释放锁并刷新通知。 */
    private fun watch(process: Process) {
        Thread({
            try {
                process.waitFor()
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
                return@Thread
            }
            platform.postMain {
                if (sshProcess !== process) return@postMain
                sshProcess = null
                listener.onSshChanged()
            }
        }, "ubox-sshd-watch").apply {
            isDaemon = true
            start()
        }
    }

    private fun signal(
        pids: List<Int>,
        signal: Int,
    ) {
        for (pid in pids) platform.signal(pid, signal)
    }

    private fun awaitPortFree(timeoutMs: Long): Boolean =
        awaitPortFree(
            timeoutMs = timeoutMs,
            now = { platform.now() },
            sleep = { platform.sleep(it) },
            isPortListening = { platform.isPortListening() },
        )

    companion object {
        /** /proc 里命令行含 ubox-sshd（proot 外壳）或 /usr/sbin/sshd -D（guest 内 sshd）的进程。 */
        internal fun findSshPids(
            procDir: File,
            selfPid: Int,
        ): List<Int> {
            val pids = ArrayList<Int>()
            val entries = procDir.listFiles() ?: return pids
            for (entry in entries) {
                val name = entry.name
                if (name.isEmpty() || !name[0].isDigit()) continue
                val pid =
                    try {
                        name.toInt()
                    } catch (ignored: NumberFormatException) {
                        continue
                    }
                if (pid == selfPid) continue
                val cmdline = readCmdline(File(entry, "cmdline"))
                if (cmdline.contains("ubox-sshd") ||
                    (cmdline.contains("/usr/sbin/sshd") && cmdline.contains("-D"))
                ) {
                    pids.add(pid)
                }
            }
            return pids
        }

        private fun readCmdline(file: File): String =
            try {
                FileInputStream(file).use { `in` ->
                    // proot 的完整命令行（含各 -b 绑定）可能超过 1KB，必须整段读完才能匹配到 ubox-sshd
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(1024)
                    var read = `in`.read(chunk)
                    while (read > 0) {
                        buffer.write(chunk, 0, read)
                        if (buffer.size() >= 4096) break
                        read = `in`.read(chunk)
                    }
                    String(buffer.toByteArray(), StandardCharsets.UTF_8).replace('\u0000', ' ')
                }
            } catch (unreadable: IOException) {
                ""
            }

        /** 轮询端口释放；[now]/[sleep] 可注入以便测试时间窗口。 */
        internal fun awaitPortFree(
            timeoutMs: Long,
            now: () -> Long,
            sleep: (Long) -> Unit,
            isPortListening: () -> Boolean,
        ): Boolean {
            val deadline = now() + timeoutMs
            while (now() < deadline) {
                if (!isPortListening()) return true
                sleep(100)
            }
            return !isPortListening()
        }
    }
}
