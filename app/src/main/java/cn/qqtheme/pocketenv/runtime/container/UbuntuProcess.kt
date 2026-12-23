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

import android.content.Context
import cn.qqtheme.pocketenv.api.GuestScriptApi
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.function.Consumer

/**
 * 在 guest 环境中执行命令的统一入口。
 *
 * <p>封装 proot 进程构建与环境变量注入，替代 Proot.run 与 TerminalService.startSsh
 * 中各自手写的 ProcessBuilder 逻辑。
 *
 * <p>companion 实现 [GuestScriptApi]，供各 Repository 依赖接口执行脚本。
 */
class UbuntuProcess private constructor() {
    companion object : GuestScriptApi {
        /** 非交互地在 guest 里执行一段 bash 脚本，stdout/stderr 合并返回。 */
        @JvmStatic
        @Throws(IOException::class, InterruptedException::class)
        override fun runScript(
            context: Context,
            script: String,
            timeoutMs: Long,
        ): String {
            val proot = newProot(context)
            return proot.run(script, timeoutMs)
        }

        /**
         * 流式执行脚本：每读到一行输出即回调 onLine；完成后返回完整输出。
         * 用于安装日志等需要实时展示的场景。
         */
        @JvmStatic
        @Throws(IOException::class, InterruptedException::class)
        override fun runScriptStreaming(
            context: Context,
            script: String,
            timeoutMs: Long,
            onLine: Consumer<String>,
        ): String {
            val proot = newProot(context)
            return proot.runStreaming(script, timeoutMs, onLine)
        }

        /** 构建一个后台长驻进程（如 sshd），输出重定向到指定日志文件。 */
        @JvmStatic
        @Throws(IOException::class)
        fun startDetached(
            context: Context,
            guestCommand: Array<String>,
            logFile: File,
        ): Process {
            val proot = newProot(context)
            val builder =
                ProcessBuilder(*proot.argv(*guestCommand))
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.to(logFile))
                    .redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
            applyEnvironment(builder, proot)
            return builder.start()
        }

        @JvmStatic
        @Throws(IOException::class)
        fun newProot(context: Context): Proot {
            val rootfs = Rootfs(context)
            // 未安装时不得刷新脚本：否则会在空 rootfs 下落骨架，后续 proot 报 /usr/bin/env 不存在
            if (!rootfs.isInstalled()) throw IOException(UNINSTALLED_MESSAGE)
            rootfs.refreshGuestFiles(context)
            val proot = Proot(context, rootfs)
            proot.prepare()
            return proot
        }

        /** 把 proot 的 KEY=VALUE 环境数组注入 ProcessBuilder。 */
        @JvmStatic
        fun applyEnvironment(
            builder: ProcessBuilder,
            proot: Proot,
        ) {
            builder.environment().clear()
            for (entry in proot.environment()) {
                val split = entry.indexOf('=')
                builder.environment().put(entry.substring(0, split), entry.substring(split + 1))
            }
        }

        @JvmStatic
        fun timeoutMs(seconds: Long): Long = TimeUnit.SECONDS.toMillis(seconds)

        private const val UNINSTALLED_MESSAGE = "Ubuntu 环境尚未安装"
    }
}
