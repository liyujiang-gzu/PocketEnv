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
package cn.qqtheme.pocketenv

import cn.qqtheme.pocketenv.settings.ui.SettingsUiState
import cn.qqtheme.pocketenv.settings.ui.playwrightBrowserChoices
import cn.qqtheme.pocketenv.shared.model.PLAYWRIGHT_BROWSERS
import cn.qqtheme.pocketenv.shared.model.ToolSource
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.ToolboxStatus
import cn.qqtheme.pocketenv.shared.model.installCommand
import cn.qqtheme.pocketenv.shared.model.removeCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 浏览器自动化连接器：主包装卸命令、浏览器安装状态检测与菜单下载标记。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaywrightBrowserTest {
    private val playwright = Toolbox.require("playwright-mcp")

    @Test
    fun `重装只装 Playwright 主包不装浏览器`() {
        val command = playwright.installCommand()
        assertTrue("应安装 npm 主包", command.contains("ubox-install npm-install playwright"))
        assertFalse("重装不应顺带下载浏览器", command.contains("playwright install "))
    }

    @Test
    fun `卸载主包并清理无头浏览器缓存`() {
        val command = playwright.removeCommand()
        assertTrue("应卸载 npm 主包", command.contains("ubox-install npm-remove playwright"))
        assertTrue("应清理浏览器缓存", command.contains("rm -rf \"\$HOME/.cache/ms-playwright\""))
    }

    @Test
    fun `状态脚本覆盖全部浏览器安装标记`() {
        val script = ToolboxStatus.statusScript()
        PLAYWRIGHT_BROWSERS.forEach { browser ->
            assertTrue("状态脚本应检测 $browser", script.contains("pw_$browser"))
        }
    }

    @Test
    fun `状态脚本各行独立不粘连`() {
        val script = ToolboxStatus.statusScript()
        PLAYWRIGHT_BROWSERS.forEach { browser ->
            assertTrue(
                "$browser 检测应独占一行",
                script.lines().any { it.startsWith("if ls -d \"\$HOME/.cache/ms-playwright/$browser-\"") },
            )
        }
    }

    @Test
    fun `浏览器菜单按安装状态标记下载入口`() {
        val context = RuntimeEnvironment.getApplication()
        val state =
            SettingsUiState().apply {
                playwrightBrowsers = mapOf("chromium" to true)
            }
        val choices = playwrightBrowserChoices(state, context)
        assertEquals(
            "每个浏览器 × 每个下载源各一项",
            PLAYWRIGHT_BROWSERS.size * ToolSource.PLAYWRIGHT_MIRRORS.size,
            choices.size,
        )
        assertTrue(
            "已下载的浏览器可直接勾选",
            choices.filter { it.key.startsWith("chromium_") }.none { it.downloadable },
        )
        assertTrue(
            "未下载的浏览器显示下载图标",
            choices.filter { it.key.startsWith("firefox_") }.all { it.downloadable },
        )
    }
}
