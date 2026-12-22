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
package cn.qqtheme.pocketenv.onboarding.repository

import android.content.Context
import cn.qqtheme.pocketenv.api.GuestScriptApi
import cn.qqtheme.pocketenv.runtime.container.UbuntuProcess
import java.util.function.Consumer

/**
 * 首次安装流程的 guest 数据源：封装 apt/工具的流式脚本执行。
 *
 * <p>脚本内容由 Toolbox 纯函数承担；本类只负责在 guest 中流式执行并把每行输出交给 [onLine]。
 */
open class OnboardingRepository(
    private val context: Context,
    private val scriptApi: GuestScriptApi = UbuntuProcess,
) {
    /** 切换 APT 源并安装常用工具（apt 输出可能很多，节流后交给 [onLine]）。 */
    open fun installTools(
        script: String,
        timeoutMs: Long,
        onLine: Consumer<String>,
    ): String = runStreaming(script, timeoutMs, onLine)

    /** 安装编程环境子项：Node.js / Python / 编程智能体（输出节流后交给 [onLine]）。 */
    open fun installEnv(
        script: String,
        timeoutMs: Long,
        onLine: Consumer<String>,
    ): String = runStreaming(script, timeoutMs, onLine)

    /** 在 guest 中流式执行脚本并返回最终输出。 */
    open fun runStreaming(
        script: String,
        timeoutMs: Long,
        onLine: Consumer<String>,
    ): String = scriptApi.runScriptStreaming(context, script, timeoutMs, onLine)
}
