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
package cn.qqtheme.pocketenv.project.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import cn.qqtheme.pocketenv.runtime.container.UbuntuProcess
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Shell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * DSH Web 模式的进程管理：在 guest 工作目录执行 `dsh --profile web --no-open`，
 * 监听输出中的访问地址并回调宿主用内置浏览器打开；地址仅保留在当前进程生命周期内，
 * 进程退出后清理。
 */
internal object DshLauncher {
    interface Listener {
        fun onDshUrl(url: String)

        fun onDshExit()

        fun onDshError(message: String)

        /** 启动过程中的实时输出行；默认忽略，便于旧调用方保持兼容。 */
        fun onDshLog(line: String) {}
    }

    private const val DSH_COMMAND = "dsh --profile web --no-open"
    private const val MAX_BUFFER_CHARS = 16 * 1024
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    @Volatile
    private var process: Process? = null

    @Volatile
    private var url: String? = null

    @Volatile
    private var listener: Listener? = null

    @Volatile
    private var starting: Boolean = false

    private var generation: Int = 0

    /** 测试注入：启动 guest 进程；生产默认进入 proot 执行 DSH。 */
    internal var processStarter: (Context, String) -> Process = ::startProcess

    /** 测试注入：主线程回调；生产默认投递到主线程 Handler。 */
    internal var mainPost: ((() -> Unit) -> Unit) = { action -> mainHandler.post(action) }

    /** 已运行且拿到地址时直接重新打开；否则启动新的 DSH 进程。 */
    fun launchOrOpen(
        context: Context,
        workspace: String,
        listener: Listener,
    ) {
        val current = process
        if (current != null && current.isAlive) {
            val saved = url
            if (!saved.isNullOrBlank()) mainPost { listener.onDshUrl(saved) }
            return
        }
        synchronized(this) {
            if (starting) {
                // 启动中再次点击：沿用当前启动过程，但把后续日志与结果回调切到新的等待弹窗
                this.listener = listener
                return
            }
            starting = true
            val gen = ++generation
            this.listener = listener
            url = null
            scope.launch {
                try {
                    val proc = processStarter(context, workspace)
                    val stale =
                        synchronized(this@DshLauncher) {
                            if (gen != generation) {
                                true
                            } else {
                                process = proc
                                starting = false
                                false
                            }
                        }
                    if (stale) {
                        proc.destroy()
                        return@launch
                    }
                    watch(proc)
                } catch (error: Exception) {
                    starting = false
                    process = null
                    val message = error.message ?: error.toString()
                    val target = this@DshLauncher.listener
                    this@DshLauncher.listener = null
                    mainPost { target?.onDshError(message) }
                }
            }
        }
    }

    /** 停止当前 DSH 进程并清理记住的地址。 */
    fun stop() {
        val proc =
            synchronized(this) {
                generation++
                val current = process
                process = null
                url = null
                listener = null
                starting = false
                current
            }
        proc?.destroy()
    }

    internal fun resetForTest() {
        stop()
        processStarter = ::startProcess
        mainPost = { action -> mainHandler.post(action) }
    }

    private fun startProcess(
        context: Context,
        workspace: String,
    ): Process {
        val proot = UbuntuProcess.newProot(context.applicationContext)
        val command = "cd " + Shell.quote(workspace) + " && exec " + DSH_COMMAND
        val builder =
            ProcessBuilder(*proot.argv("/bin/bash", "-lc", command))
                .redirectErrorStream(true)
                .redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
        UbuntuProcess.applyEnvironment(builder, proot)
        return builder.start()
    }

    private fun watch(proc: Process) {
        val buffer = StringBuilder()
        try {
            proc.inputStream.bufferedReader(StandardCharsets.UTF_8).use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    if (process !== proc) break
                    if (url == null) {
                        val logTarget = listener
                        mainPost { logTarget?.onDshLog(line) }
                        synchronized(buffer) {
                            buffer.append(line).append('\n')
                            if (buffer.length > MAX_BUFFER_CHARS) {
                                buffer.delete(0, buffer.length - MAX_BUFFER_CHARS)
                            }
                        }
                        val found = Projects.devServerUrlFromOutput(buffer.toString())
                        if (found != null) {
                            url = found
                            synchronized(buffer) { buffer.setLength(0) }
                            val target = listener
                            mainPost { target?.onDshUrl(found) }
                        }
                    }
                    line = reader.readLine()
                }
            }
            val exitCode = proc.waitFor()
            if (url == null && exitCode != 0) {
                val message =
                    synchronized(buffer) {
                        buffer
                            .toString()
                            .trim()
                            .lineSequence()
                            .lastOrNull()
                            .orEmpty()
                    }
                val target = listener
                mainPost { target?.onDshError(message.ifBlank { "退出码 $exitCode" }) }
            }
        } catch (_: Exception) {
            // 进程被终止或输出流关闭时按退出处理，统一走 finally 清理。
        } finally {
            val current =
                synchronized(this) {
                    if (process === proc) {
                        process = null
                        url = null
                        val target = listener
                        listener = null
                        target
                    } else {
                        null
                    }
                }
            if (current != null) mainPost { current.onDshExit() }
        }
    }
}
