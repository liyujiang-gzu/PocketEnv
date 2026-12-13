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
package dev.ubox.pocketenv.system.nav

import android.content.Context
import android.content.Intent
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import dev.ubox.pocketenv.terminal.ui.TerminalActivity
import dev.ubox.pocketenv.settings.ui.SettingsRoute
import dev.ubox.pocketenv.api.TerminalLauncher

/**
 * 单 Activity 下的全局导航。
 *
 * <p>承接原「跨 Activity Intent + setResult」协议：`Settings`/`Project` 不再 `finish()`
 * 回传，而是经本类在当前导航图内切换。`Terminal` 因阶段③暂缓仍为独立 Activity，
 * [navigateToTerminal] 用 intent 拉起，保留现有 EXTRA 协议。
 *
 * <p>在 `MainActivity` 的 Compose 组合内构造，注入当前 `NavBackStack`；Compose 外的
 * 逻辑（Controller）经构造入参持有本实例，导航即经 `backStack` 生效。
 */
class AppNavigator(
    private val context: Context,
) : TerminalLauncher {
    /** 当前导航返回栈；由 MainNavHost 在组合期注入（进入设置/回根/返回用）。 */
    var backStack: NavBackStack<NavKey>? = null

    /** 进入设置页并定位到分区 tab（0 系统 / 1 环境 / 2 智能 / 3 关于）。 */
    fun openSettings(tab: Int) {
        backStack?.add(SettingsRoute(tab))
    }

    /** 进终端页执行命令；name 为空时开普通会话。Terminal 独立 Activity，经 intent 拉起。 */
    fun navigateToTerminal(
        name: String?,
        command: String?,
    ) {
        val intent = Intent(context, TerminalActivity::class.java)
        if (command != null) {
            intent.putExtra(TerminalActivity.EXTRA_COMMAND, command)
            intent.putExtra(TerminalActivity.EXTRA_NAME, name)
        }
        context.startActivity(intent)
    }

    /** [TerminalLauncher] 实现：与 [navigateToTerminal] 等价。 */
    override fun open(
        name: String?,
        command: String?,
    ) = navigateToTerminal(name, command)

    /** 重置环境：回到根项目页，由根目的地触发重装。 */
    fun navigateToProjectReset() {
        // 回到根：清空后重建 Project 根路由
        val stack = backStack ?: return
        stack.clear()
        stack.add(ProjectRoute)
    }

    /** 返回上一目的地；已在根则无操作。 */
    fun back() {
        backStack?.removeLastOrNull()
    }
}
