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

import android.system.Os
import android.system.OsConstants
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * 当前正在执行的流式命令进程（proot 句柄）。
 *
 * <p>项目弹窗走的是管道而非终端页的 PTY，拿不到前台进程组，所以「终止」直接向
 * proot 进程发 SIGINT（等价 Ctrl+C）；proot 启动时带 `--kill-on-exit`，进程退出
 * 会连带清理 guest 内的 tracee。若信号未被及时响应，守护线程在宽限期后升级为
 * SIGTERM / SIGKILL，避免弹窗永久卡在执行中。
 */
object RunningCommand {
    private val process = AtomicReference<Process?>()

    /** 信号投递接缝：生产走 `Os.kill`，测试可注入假实现避免依赖真实 pid/权限。 */
    @Volatile
    internal var signaler: (pid: Int, signal: Int) -> Unit = { pid, signal -> Os.kill(pid, signal) }

    /** 记录刚启动的命令进程，供 [sigint] 定位。 */
    fun attach(started: Process) {
        process.set(started)
    }

    /** 命令结束后解除绑定（仅当仍是同一个进程时）。 */
    fun detach(finished: Process) {
        process.compareAndSet(finished, null)
    }

    /**
     * 向当前命令发送 SIGINT。
     *
     * @return false 表示当前没有在途命令；true 表示中断已发出。
     */
    fun sigint(): Boolean {
        val running = process.get() ?: return false
        val pid = pidOf(running)
        val sent =
            if (pid > 0) {
                try {
                    signaler(pid, OsConstants.SIGINT)
                    true
                } catch (gone: Exception) {
                    // 进程已退出或无权信号：退回 destroy
                    false
                }
            } else {
                false
            }
        if (!sent) {
            // 拿不到 pid（极少数实现）或进程已退出：直接结束，至少让弹窗脱离执行中状态
            running.destroy()
            return true
        }
        Thread({ escalate(running) }, "running-command-escalate").apply { isDaemon = true }.start()
        return true
    }

    /**
     * 从 [Process.toString] 解析 pid。
     *
     * <p>Android 的 `java.lang.Process` 没有公开 `pid()`，但底层 `UNIXProcess`
     * 的 `toString()` 固定为 `Process[pid=123, hasExited=false]`，据此定位。
     */
    private fun pidOf(running: Process): Int =
        PID
            .find(running.toString())
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull() ?: -1

    /** SIGINT 未被响应时的兜底：宽限期后 SIGTERM，再不行 SIGKILL。 */
    private fun escalate(running: Process) {
        try {
            if (running.waitFor(3, TimeUnit.SECONDS)) return
            running.destroy()
            if (running.waitFor(2, TimeUnit.SECONDS)) return
            running.destroyForcibly()
        } catch (ignored: InterruptedException) {
            running.destroyForcibly()
            Thread.currentThread().interrupt()
        }
    }

    private val PID = Regex("pid=(\\d+)")
}
