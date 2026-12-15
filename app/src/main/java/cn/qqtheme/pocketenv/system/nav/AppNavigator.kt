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
package cn.qqtheme.pocketenv.system.nav

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import cn.qqtheme.pocketenv.api.TerminalLauncherApi
import cn.qqtheme.pocketenv.editor.ui.EditorRoute
import cn.qqtheme.pocketenv.settings.ui.SettingsRoute
import cn.qqtheme.pocketenv.terminal.ui.TerminalRoute

/**
 * 单 Activity 下的全局导航。
 *
 * <p>承接原「跨 Activity Intent + setResult」协议：`Settings`/`Project`/`Terminal` 不再
 * `finish()` 回传，而是经本类在当前导航图内切换目的地。
 *
 * <p>在 `MainActivity` 中构造，由 `MainNavHost` 在组合期注入当前 `NavBackStack`；
 * Compose 外的逻辑（Controller）经构造入参持有本实例，导航即经 `backStack` 生效。
 */
class AppNavigator : TerminalLauncherApi {
    /** 当前导航返回栈；由 MainNavHost 在组合期注入（进入设置/回根/返回用）。 */
    var backStack: NavBackStack<NavKey>? = null

    /** 进入设置页并定位到分区 tab（0 系统 / 1 环境 / 2 智能 / 3 关于）。 */
    fun openSettings(tab: Int) {
        backStack?.add(SettingsRoute(tab))
    }

    /** 进终端页执行命令；name 为空时开普通会话。终端为单例目的地，先清旧路由再入栈。
     *  [dir] 为 Git 管理定位用的项目目录（null 时由终端控制器回退到默认工作区）。
     *  [session] 为项目台会话列表切换的目标会话下标（null 时保持终端默认行为）。 */
    fun navigateToTerminal(
        name: String?,
        command: String?,
        dir: String? = null,
        session: Int? = null,
        newSession: Boolean = false,
        installAfterBuild: Boolean = false,
    ) {
        val stack = backStack ?: return
        stack.removeAll { it is TerminalRoute }
        stack.add(TerminalRoute(name, command, dir, session, newSession, installAfterBuild))
    }

    /** [TerminalLauncherApi] 实现：与 [navigateToTerminal] 等价。 */
    override fun open(
        name: String?,
        command: String?,
    ) = navigateToTerminal(name, command)

    /** 打开代码编辑器：`guestPath` 为 rootfs 内绝对路径，`title` 为展示用相对路径。 */
    fun openEditor(
        guestPath: String,
        title: String,
    ) {
        backStack?.add(EditorRoute(guestPath, title))
    }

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
