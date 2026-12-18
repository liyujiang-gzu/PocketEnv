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

    /** 一次性标记：下次进入设置页时弹出 Git 配置菜单，不随路由持久化，避免返回设置页重复弹出。 */
    private var pendingGitConfigOpen = false

    /** 进入设置页并定位到分区 tab（0 系统 / 1 环境 / 2 智能 / 3 关于）；[openGitConfig] 时进入后弹一次 Git 配置菜单。 */
    @JvmOverloads
    fun openSettings(
        tab: Int,
        openGitConfig: Boolean = false,
    ) {
        val stack = backStack ?: return
        if (openGitConfig) pendingGitConfigOpen = true
        stack.add(SettingsRoute(tab))
    }

    /** 消费一次“进入设置页后打开 Git 配置菜单”的待办标记。 */
    fun consumeGitConfigOpen(): Boolean {
        val pending = pendingGitConfigOpen
        pendingGitConfigOpen = false
        return pending
    }

    /** 进终端页；终端为单例目的地，先清旧路由再入栈。
     *
     *  <p>整条路由一次传入，避免调用方按位置记忆「会话下标 / 新建 / 构建后安装」等多个参数。
     */
    fun navigateToTerminal(route: TerminalRoute) {
        val stack = backStack ?: return
        stack.removeAll { it is TerminalRoute }
        stack.add(route)
    }

    /** [TerminalLauncherApi] 实现：开普通会话（不执行命令）。 */
    override fun open(
        name: String?,
        command: String?,
    ) = navigateToTerminal(TerminalRoute(name = name, command = command))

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
