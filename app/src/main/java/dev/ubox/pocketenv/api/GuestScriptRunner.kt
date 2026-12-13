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
package dev.ubox.pocketenv.api

import android.content.Context
import java.io.IOException
import java.util.function.Consumer

/**
 * guest 脚本执行接口（跨 feature 隔离）。
 *
 * <p>由 `runtime.container.UbuntuProcess` 实现；各 feature 的 Repository 依赖本接口执行
 * 容器内脚本，而非直接依赖进程层实现。
 */
interface GuestScriptRunner {
    @Throws(IOException::class, InterruptedException::class)
    fun runScript(
        context: Context,
        script: String,
        timeoutMs: Long,
    ): String

    /** 流式执行脚本：每读到一行输出即回调 [onLine]；完成后返回完整输出。 */
    @Throws(IOException::class, InterruptedException::class)
    fun runScriptStreaming(
        context: Context,
        script: String,
        timeoutMs: Long,
        onLine: Consumer<String>,
    ): String
}
