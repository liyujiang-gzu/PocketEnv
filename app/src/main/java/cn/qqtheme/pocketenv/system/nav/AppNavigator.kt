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
import cn.qqtheme.pocketenv.editor.ui.EditorRoute
import cn.qqtheme.pocketenv.host.Navigator
import cn.qqtheme.pocketenv.host.TerminalRoute
import cn.qqtheme.pocketenv.settings.ui.SettingsRoute

/**
 * 单 Activity 下的全局导航。
 *
 * <p>承接原「跨 Activity Intent + setResult」协议：`Settings`/`Project`/`Terminal` 不再
 * `finish()` 回传，而是经本类在当前导航图内切换目的地。
 *
 * <p>在 `MainActivity` 中构造，由 `MainNavHost` 在组合期注入当前 `NavBackStack`；
 * Compose 外的逻辑（Controller）经构造入参持有本实例，导航即经 `backStack` 生效。
 * 特征层面向 [Navigator] 契约，本实现持路由知识居于组合根。
 */
class AppNavigator : Navigator {
    /** 当前导航返回栈；由 MainNavHost 在组合期注入（进入设置/回根/返回用）。 */
    var backStack: NavBackStack<NavKey>? = null

    /** 一次性标记：下次进入设置页时展开常用工具里的 Git 卡，不随路由持久化，避免返回设置页重复展开。 */
    private var pendingGitConfigOpen = false

    /** 一次性标记：下次进入设置页时定位到的分区，不随路由持久化，避免从专业版/桌面版网页返回时被重置。 */
    private var pendingSettingsTab: Int? = null

    override fun openSettings(
        tab: Int?,
        openGitConfig: Boolean,
    ) {
        val stack = backStack ?: return
        pendingSettingsTab = tab
        if (openGitConfig) pendingGitConfigOpen = true
        // 设置页为单例目的地：先清旧路由再入栈，避免重复进入导致一次返回仍停留在设置页
        stack.removeAll { it is SettingsRoute }
        stack.add(SettingsRoute())
    }

    /** 消费一次“进入设置页后展开常用工具里的 Git 卡”的待办标记。 */
    fun consumeGitConfigOpen(): Boolean {
        val pending = pendingGitConfigOpen
        pendingGitConfigOpen = false
        return pending
    }

    /** 消费一次“进入设置页后定位到的分区”的待办标记。 */
    fun consumeSettingsTab(): Int? {
        val pending = pendingSettingsTab
        pendingSettingsTab = null
        return pending
    }

    /** 进终端页；终端为单例目的地，先清旧路由再入栈。
     *
     *  <p>整条路由一次传入，避免调用方按位置记忆「会话下标 / 新建 / 构建后安装」等多个参数。
     */
    override fun navigateToTerminal(route: TerminalRoute) {
        val stack = backStack ?: return
        stack.removeAll { it is TerminalRoute }
        stack.add(route)
    }

    /** [TerminalLauncherApi] 实现：开普通会话（不执行命令）。 */
    override fun open(
        name: String?,
        command: String?,
    ) = navigateToTerminal(TerminalRoute(name = name, command = command))

    /** 打开官网专业版介绍页：应用内内置浏览器展示。 */
    override fun openProfessional() {
        backStack?.add(ProRoute)
    }

    /** 打开官网PADE规划页：应用内内置浏览器展示。 */
    override fun openDesktop() {
        backStack?.add(DesktopRoute)
    }

    /** 用应用内内置浏览器打开 http(s) 地址（开发服务器预览）。 */
    override fun openWebPage(
        url: String,
        title: String,
    ) {
        backStack?.add(WebRoute(title, url))
    }

    /** 打开代码编辑器：`guestPath` 为 rootfs 内绝对路径，`title` 为展示用相对路径。 */
    override fun openEditor(
        guestPath: String,
        title: String,
    ) {
        backStack?.add(EditorRoute(guestPath, title))
    }

    /** 重置环境的第一步：回到根项目页（删除 rootfs 与重建由组合根注入的重置动作执行）。 */
    override fun navigateToProjectReset() {
        // 回到根：清空后重建 Project 根路由
        val stack = backStack ?: return
        stack.clear()
        stack.add(ProjectRoute)
    }

    /** 返回上一目的地；保留栈底根路由，已在根则无操作。 */
    override fun back() {
        val stack = backStack ?: return
        if (stack.size > 1) stack.removeLastOrNull()
    }
}
