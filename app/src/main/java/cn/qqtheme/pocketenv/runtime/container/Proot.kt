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
package cn.qqtheme.pocketenv.runtime.container

import android.annotation.SuppressLint
import android.content.Context
import android.system.ErrnoException
import android.system.Os
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.shared.util.Io
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.ArrayList
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.function.Consumer

/**
 * 组装进入 rootfs 的 proot 命令行。参数与 DSHA 的 ContainerRuntime.Proot 一致：
 * Termux 版 proot 放在 jniLibs 里随 APK 解压到 nativeLibraryDir（Android 10+ 只允许从那里 exec）。
 */
class Proot(
    context: Context,
    internal val rootfs: Rootfs,
    /** 硬链接探测结果的覆盖值：仅供测试注入，避免单测依赖宿主文件系统的 SELinux 策略。 */
    hardlinksOverride: Boolean? = null,
) {
    companion object {
        @JvmField
        val GUEST_PATH = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"

        /** 超时错误文案：集中定义（调用方若需本地化，应由此取统一入口而非再硬编码）。 */
        const val TIMEOUT_MESSAGE = "命令超时"

        /** 校验命令退出码：非 0 视为失败，抛 [IOException] 并携带命令输出（供界面展示真实错误）。 */
        @JvmStatic
        @Throws(IOException::class)
        fun ensureSuccess(
            exitCode: Int,
            output: String?,
        ) {
            if (exitCode == 0) return
            val detail = if (output == null) "" else output.trim()
            throw IOException(
                if (detail.isEmpty()) {
                    "命令失败（退出码 $exitCode）"
                } else {
                    "命令失败（退出码 $exitCode）: $detail"
                },
            )
        }

        private fun bind(
            argv: MutableList<String>,
            host: String,
            guest: String,
        ) {
            if (!File(host).exists()) return
            argv.add("-b")
            argv.add(if (host == guest) host else host + ":" + guest)
        }

        @Throws(IOException::class)
        private fun copyIfChanged(
            source: File,
            target: File,
        ) {
            if (target.isFile &&
                target.length() == source.length() &&
                target.lastModified() >= source.lastModified()
            ) {
                return
            }
            val parentFile = target.parentFile
            if (parentFile != null) parentFile.mkdirs()
            val partial = File(target.path + ".part")
            FileInputStream(source).use { `in` ->
                FileOutputStream(partial).use { out -> Io.transferTo(`in`, out) }
            }
            if (!partial.renameTo(target)) throw IOException("无法写入 $target")
        }
    }

    private val nativeDir: File = File(context.applicationInfo.nativeLibraryDir)

    /** guest `/sdcard` 与 `/storage/emulated/0` 都指向应用专属可写目录。 */
    private val storage = StorageBridge(context.applicationContext)
    private var hardlinks: Boolean? = hardlinksOverride

    fun executable(): File = File(nativeDir, "libproot.so")

    /** proot 依赖 libtalloc.so.2 / libandroid-shmem.so，jniLibs 里只能用 lib*.so 命名，所以复制一份改名。 */
    @Throws(IOException::class)
    fun prepare() {
        copyIfChanged(File(nativeDir, "libtalloc.so"), File(rootfs.lib, "libtalloc.so.2"))
        copyIfChanged(File(nativeDir, "libandroidshmem.so"), File(rootfs.lib, "libandroid-shmem.so"))
    }

    /** 完整 argv（argv[0] 为 proot 本身），guest 内用 env -i 得到干净的环境再执行命令。
     * 这里把宿主的共享存储映射进 guest 的 /sdcard，是 proot 容器的既定布局，属有意设计。 */
    @SuppressLint("SdCardPath")
    fun argv(vararg guestCommand: String): Array<String> {
        val argv = ArrayList<String>()
        argv.add(executable().absolutePath)
        if (!hardlinksSupported()) {
            // Android 拒绝 link() 时由 proot 用符号链接模拟硬链接（dpkg 需要）
            argv.add("--link2symlink")
            // 模拟出的链接指向宿主绝对路径，容器内必须能按同一路径访问，否则 dpkg chown/stat 报 ENOENT
            val l2s = File(rootfs.rootfs, ".l2s")
            if (!l2s.exists()) l2s.mkdirs()
            argv.add("-b")
            argv.add(l2s.absolutePath)
        }
        argv.add("-L")
        argv.add("--kill-on-exit")
        argv.add("-0")
        argv.add("--rootfs=" + rootfs.rootfs.absolutePath)
        argv.add("--cwd=/root")
        // Android 自带的工具（如 ping）需要 bionic linker 和系统库
        bind(argv, "/system", "/system")
        bind(argv, "/apex", "/apex")
        bind(argv, "/dev", "/dev")
        bind(argv, "/proc", "/proc")
        bind(argv, "/sys", "/sys")
        bind(argv, "/dev/urandom", "/dev/random")
        bind(argv, "/proc/self/fd", "/dev/fd")
        bind(argv, "/proc/self/fd/0", "/dev/stdin")
        bind(argv, "/proc/self/fd/1", "/dev/stdout")
        bind(argv, "/proc/self/fd/2", "/dev/stderr")
        bind(argv, File(rootfs.rootfs, "tmp").absolutePath, "/dev/shm")
        for (name in arrayOf("loadavg", "stat", "uptime", "version", "vmstat")) {
            if (!File("/proc/" + name).canRead()) {
                bind(argv, rootfs.fakeProc(name).absolutePath, "/proc/" + name)
            }
        }
        storage.prepareGuestDirs()
        bind(argv, storage.guestRoot.absolutePath, StorageBridge.SDCARD)
        bind(argv, storage.guestRoot.absolutePath, StorageBridge.EXTERNAL_STORAGE)
        if (storage.restoreDir.isDirectory) {
            val mountPoint = File(rootfs.rootfs, StorageBridge.RESTORE_GUEST_DIR.removePrefix("/"))
            mountPoint.mkdirs()
            bind(argv, storage.restoreDir.absolutePath, StorageBridge.RESTORE_GUEST_DIR)
        }
        argv.add("/usr/bin/env")
        argv.add("-i")
        argv.add("HOME=/root")
        argv.add("USER=root")
        argv.add("LOGNAME=root")
        argv.add("SHELL=/bin/bash")
        argv.add("TERM=xterm-256color")
        argv.add("COLORTERM=truecolor")
        argv.add("LANG=C.UTF-8")
        argv.add("TMPDIR=/tmp")
        argv.add("PATH=" + GUEST_PATH)
        if (guestCommand.isEmpty()) {
            argv.add("/bin/bash")
            argv.add("-l")
        } else {
            Collections.addAll(argv, *guestCommand)
        }
        return argv.toTypedArray()
    }

    /** proot 自身的环境变量（不会传进 guest，guest 由 env -i 重建）。 */
    fun environment(): Array<String> {
        val loader = File(nativeDir, "libprootloader.so").absolutePath
        val env = ArrayList<String>()
        env.add("PROOT_TMP_DIR=" + rootfs.tmp.absolutePath)
        env.add("PROOT_LOADER=" + loader)
        val loader32 = File(nativeDir, "libprootloader32.so")
        if (loader32.isFile) env.add("PROOT_LOADER_32=" + loader32.absolutePath)
        env.add("LD_LIBRARY_PATH=" + rootfs.lib.absolutePath + ":" + nativeDir.absolutePath)
        if (!hardlinksSupported()) {
            val l2s = File(rootfs.rootfs, ".l2s")
            l2s.mkdirs()
            env.add("PROOT_L2S_DIR=" + l2s.absolutePath)
        }
        env.add("HOME=/root")
        env.add("TERM=xterm-256color")
        return env.toTypedArray()
    }

    /** 非交互地在 guest 里执行一段 bash 脚本，stdout/stderr 合并读取。 */
    @Throws(IOException::class, InterruptedException::class)
    fun run(
        script: String,
        timeoutMs: Long,
    ): String {
        val builder = ProcessBuilder(*argv("/bin/bash", "-c", script)).redirectErrorStream(true)
        builder.redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
        UbuntuProcess.applyEnvironment(builder, this)
        val process = builder.start()
        val output = ByteArrayOutputStream()
        val reader =
            Thread({
                try {
                    process.inputStream.use { `in` -> Io.transferTo(`in`, output) }
                } catch (ignored: IOException) {
                    // 进程被结束时流会关闭
                }
            }, "proot-run-output").apply {
                isDaemon = true
                start()
            }
        if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
            process.destroyForcibly()
            throw IOException(TIMEOUT_MESSAGE)
        }
        try {
            reader.join(2000)
        } catch (interrupted: InterruptedException) {
            reader.interrupt()
            Thread.currentThread().interrupt()
        }
        if (reader.isAlive) reader.interrupt()
        // 退出码非 0 说明命令确实失败（如 apt 安装失败、git clone 失败），必须上抛，
        // 否则调用方会把失败当成成功静默跳过。状态检测脚本按设计恒退出 0，不受影响。
        ensureSuccess(process.exitValue(), Io.decodeUtf8(output.toByteArray()))
        return Io.decodeUtf8(output.toByteArray())
    }

    /** 流式执行：逐行读取输出并回调 onLine，完成后返回全部输出。 */
    @Throws(IOException::class, InterruptedException::class)
    fun runStreaming(
        script: String,
        timeoutMs: Long,
        onLine: Consumer<String>,
    ): String {
        val builder = ProcessBuilder(*argv("/bin/bash", "-c", script)).redirectErrorStream(true)
        builder.redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
        UbuntuProcess.applyEnvironment(builder, this)
        val process = builder.start()
        // 长任务弹窗的「终止」需要拿到进程句柄发送 SIGINT
        RunningCommand.attach(process)
        val output = StringBuilder()
        try {
            val reader =
                Thread({
                    try {
                        process.inputStream
                            .bufferedReader(StandardCharsets.UTF_8)
                            .use { `in` ->
                                var line = `in`.readLine()
                                while (line != null) {
                                    synchronized(output) {
                                        output.append(line).append('\n')
                                    }
                                    onLine.accept(line)
                                    line = `in`.readLine()
                                }
                            }
                    } catch (ignored: IOException) {
                        // 进程被结束时流会关闭
                    }
                }, "proot-run-streaming").apply {
                    isDaemon = true
                    start()
                }
            if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly()
                throw IOException(TIMEOUT_MESSAGE)
            }
            try {
                reader.join(2000)
            } catch (interrupted: InterruptedException) {
                reader.interrupt()
                Thread.currentThread().interrupt()
            }
            if (reader.isAlive) reader.interrupt()
            val fullOutput = synchronized(output) { output.toString() }
            ensureSuccess(process.exitValue(), fullOutput)
            return fullOutput
        } finally {
            RunningCommand.detach(process)
        }
    }

    /** 实测当前存储能否创建硬链接；部分 Android 版本的 SELinux 策略会拒绝。 */
    fun hardlinksSupported(): Boolean {
        if (hardlinks != null) return hardlinks!!
        val a = File(rootfs.tmp, "link-probe-a")
        val b = File(rootfs.tmp, "link-probe-b")
        var supported: Boolean
        try {
            rootfs.tmp.mkdirs()
            a.delete()
            b.delete()
            FileOutputStream(a).close()
            Os.link(a.absolutePath, b.absolutePath)
            supported = true
        } catch (denied: IOException) {
            supported = false
        } catch (denied: ErrnoException) {
            supported = false
        } finally {
            a.delete()
            b.delete()
        }
        hardlinks = supported
        return supported
    }
}
