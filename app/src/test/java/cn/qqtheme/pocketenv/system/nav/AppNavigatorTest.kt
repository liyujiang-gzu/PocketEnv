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
import cn.qqtheme.pocketenv.settings.ui.SettingsRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** AppNavigator 导航单测：Git 配置深链只消费一次，不随路由持久携带。 */
class AppNavigatorTest {
    @Test
    fun `openSettings 携带的 Git 配置入口只消费一次`() {
        val navigator = AppNavigator()
        val stack = NavBackStack<NavKey>(ProjectRoute)
        navigator.backStack = stack

        navigator.openSettings(1, openGitConfig = true)
        assertEquals(listOf<NavKey>(ProjectRoute, SettingsRoute()), stack.toList())
        assertEquals("显式分区应在进入设置页时消费一次", 1, navigator.consumeSettingsTab())
        assertNull(navigator.consumeSettingsTab())
        assertTrue(navigator.consumeGitConfigOpen())
        assertFalse(navigator.consumeGitConfigOpen())
        assertEquals("路由不应持久携带一次性标记", SettingsRoute(), stack.last())
    }

    @Test
    fun `从专业版或桌面版网页返回设置页不再重置分区`() {
        val navigator = AppNavigator()
        val stack = NavBackStack<NavKey>(ProjectRoute)
        navigator.backStack = stack

        navigator.openSettings(1)
        assertEquals(1, navigator.consumeSettingsTab())

        navigator.openProfessional()
        navigator.back()
        assertNull("从专业版返回设置页不应再次定位分区", navigator.consumeSettingsTab())

        navigator.openDesktop()
        navigator.back()
        assertNull("从桌面版返回设置页不应再次定位分区", navigator.consumeSettingsTab())
        assertEquals(SettingsRoute(), stack.last())
    }

    @Test
    fun `普通进入设置页不触发 Git 配置菜单`() {
        val navigator = AppNavigator()
        navigator.backStack = NavBackStack<NavKey>(ProjectRoute)

        navigator.openSettings(0)

        assertFalse(navigator.consumeGitConfigOpen())
    }

    @Test
    fun `不指定分区进入设置页时路由不覆盖分区`() {
        val navigator = AppNavigator()
        val stack = NavBackStack<NavKey>(ProjectRoute)
        navigator.backStack = stack

        navigator.openSettings()

        assertEquals("未指定分区时应由页面沿用上次分区", SettingsRoute(), stack.last())
    }

    @Test
    fun `openDesktop 推入内置智能体环境网页路由`() {
        val navigator = AppNavigator()
        val stack = NavBackStack<NavKey>(ProjectRoute)
        navigator.backStack = stack

        navigator.openDesktop()

        assertEquals(listOf<NavKey>(ProjectRoute, DesktopRoute), stack.toList())
        navigator.back()
        assertEquals(ProjectRoute, stack.last())
    }

    @Test
    fun `openWebPage 推入携带标题与地址的内置浏览器路由`() {
        val navigator = AppNavigator()
        val stack = NavBackStack<NavKey>(ProjectRoute)
        navigator.backStack = stack

        navigator.openWebPage("http://localhost:5173/", "开发预览")

        assertEquals(listOf<NavKey>(ProjectRoute, WebRoute("开发预览", "http://localhost:5173/")), stack.toList())
        navigator.back()
        assertEquals(ProjectRoute, stack.last())
    }

    @Test
    fun `根路由返回不弹出栈底`() {
        val navigator = AppNavigator()
        val stack = NavBackStack<NavKey>(ProjectRoute)
        navigator.backStack = stack

        navigator.back()
        navigator.back()

        assertEquals("根路由应保留，返回栈不能为空", listOf<NavKey>(ProjectRoute), stack.toList())
    }

    @Test
    fun `重复进入设置页只保留一个路由且返回一次回项目台`() {
        val navigator = AppNavigator()
        val stack = NavBackStack<NavKey>(ProjectRoute)
        navigator.backStack = stack

        navigator.openSettings(0)
        navigator.openSettings(1)
        assertEquals("重复打开设置页不应叠加路由", listOf<NavKey>(ProjectRoute, SettingsRoute()), stack.toList())

        navigator.back()
        assertEquals("设置页返回一次应回到项目台", listOf<NavKey>(ProjectRoute), stack.toList())
    }

    @Test
    fun `openProfessional 推入内置专业版网页路由`() {
        val navigator = AppNavigator()
        val stack = NavBackStack<NavKey>(ProjectRoute)
        navigator.backStack = stack

        navigator.openProfessional()

        assertEquals(listOf<NavKey>(ProjectRoute, ProRoute), stack.toList())
        navigator.back()
        assertEquals(ProjectRoute, stack.last())
    }
}
