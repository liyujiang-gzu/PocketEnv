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
package cn.qqtheme.pocketenv.host

import cn.qqtheme.pocketenv.api.TerminalLauncherApi

/**
 * 全局导航契约：单 Activity 导航图内的目的地切换。
 *
 * <p>特征层（project/settings/terminal）只面向本接口导航，不依赖组合根里的实现；
 * 实现持路由与返回栈知识，居于 `system.nav`（由 `MainNavHost` 组合期注入栈）。
 * [TerminalRoute] 同居本包，是跨特征跳转终端的唯一路由类型。
 */
interface Navigator : TerminalLauncherApi {
    /** 进入设置页并定位到分区 tab（0 系统 / 1 环境 / 2 智能 / 3 关于）；[tab] 为 null 时沿用上次分区。[openGitConfig] 时进入后展开一次常用工具里的 Git 卡。 */
    fun openSettings(
        tab: Int? = null,
        openGitConfig: Boolean = false,
    )

    /** 进终端页；终端为单例目的地，实现负责先清旧路由再入栈。 */
    fun navigateToTerminal(route: TerminalRoute)

    /** 打开官网专业版介绍页：应用内内置浏览器展示，不跳外部浏览器。 */
    fun openProfessional()

    /** 打开官网PADE规划页：应用内内置浏览器展示，不跳外部浏览器。 */
    fun openDesktop()

    /** 用应用内内置浏览器打开任意 http(s) 地址（如 Vite 开发服务器预览）。 */
    fun openWebPage(
        url: String,
        title: String,
    )

    /** 打开代码编辑器：`guestPath` 为 rootfs 内绝对路径，`title` 为展示用相对路径。 */
    fun openEditor(
        guestPath: String,
        title: String,
    )

    /** 重置环境的第一步：回到根项目页（删除 rootfs 与重建由组合根注入的重置动作执行）。 */
    fun navigateToProjectReset()

    /** 返回上一目的地；已在根则无操作。 */
    fun back()
}
