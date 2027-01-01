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
import cn.qqtheme.pocketenv.settings.ui.playwrightBrowserOptions
import cn.qqtheme.pocketenv.shared.model.DEFAULT_PLAYWRIGHT_DEVICE
import cn.qqtheme.pocketenv.shared.model.PLAYWRIGHT_BROWSERS
import cn.qqtheme.pocketenv.shared.model.PLAYWRIGHT_DEVICES
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.ToolboxStatus
import cn.qqtheme.pocketenv.shared.model.installCommand
import cn.qqtheme.pocketenv.shared.model.playwrightBrowserDownloadCommand
import cn.qqtheme.pocketenv.shared.model.playwrightBrowserInstallCommand
import cn.qqtheme.pocketenv.shared.model.playwrightBrowserRemoveCommand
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
    fun `卸载时只清理指向playwright缓存的chrome软链`() {
        val command = playwright.removeCommand()
        assertTrue("chrome 软链仅在指向 playwright 缓存时清理", command.contains("[ -L /usr/local/bin/chrome ]"))
        assertTrue("匹配缓存前缀才删", command.contains("\"\$HOME/.cache/ms-playwright/\"*"))
        assertTrue("用 rm -f 清软链", command.contains("rm -f /usr/local/bin/chrome"))
    }

    @Test
    fun `浏览器下载命令先确保Playwright主包已安装`() {
        val command = playwrightBrowserDownloadCommand("firefox", "https://cdn.npmmirror.com/binaries/playwright")
        assertTrue("缺少主包兜底安装", command.startsWith("command -v playwright >/dev/null 2>&1 || ubox-install npm-install playwright\n"))
        assertTrue("应带下载源与所选浏览器", command.contains("PLAYWRIGHT_DOWNLOAD_HOST="))
        assertTrue(command.endsWith("playwright install --with-deps firefox"))
    }

    @Test
    fun `chromium装完无头shell后补建chrome软链`() {
        val command = playwrightBrowserInstallCommand("chromium", null)
        assertTrue("安装成功才建软链", command.contains("playwright install --with-deps --only-shell chromium &&"))
        assertTrue("软链落 /usr/local/bin", command.contains("ln -sf \"\$b\" /usr/local/bin/chrome"))
        assertTrue("指向无头 shell 二进制目录", command.contains("chromium_headless_shell-*/chrome-linux/headless_shell"))
    }

    @Test
    fun `firefox与webkit安装不建chrome软链`() {
        assertFalse("Firefox 无独立 shell 组件", playwrightBrowserInstallCommand("firefox", null).contains("ln -sf"))
        assertFalse("WebKit 无独立 shell 组件", playwrightBrowserInstallCommand("webkit", null).contains("ln -sf"))
    }

    @Test
    fun `chromium建chrome软链不覆盖已有槽位`() {
        val command = playwrightBrowserInstallCommand("chromium", null)
        assertTrue("已有有效槽位（-e 跟随链接）不应被覆盖", command.contains("[ -e /usr/local/bin/chrome ]"))
        assertTrue("槽位被占用时跳过并提示", command.contains("chrome 槽位已占用"))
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
    fun `chromium状态检测兼容headless shell目录`() {
        val line =
            ToolboxStatus
                .statusScript()
                .lines()
                .first { it.startsWith("if ") && it.contains("pw_chromium") }
        assertTrue("chromium 应识别完整版目录", line.contains("chromium-\"*"))
        assertTrue("chromium 应识别 --only-shell 落地的 headless shell 目录", line.contains("chromium_headless_shell-"))
        assertFalse("headless shell 目录不应被当成独立浏览器", line.contains("pw_chromium_headless"))
    }

    @Test
    fun `浏览器配置项按安装状态标记单选与安装入口`() {
        val context = RuntimeEnvironment.getApplication()
        val state =
            SettingsUiState().apply {
                playwrightBrowsers = mapOf("chromium" to true)
            }
        val options = playwrightBrowserOptions(state, context)
        assertEquals("只列三个浏览器，不带下载源", PLAYWRIGHT_BROWSERS.size, options.size)
        assertTrue("选项 id 即浏览器 id", options.map { it.id } == PLAYWRIGHT_BROWSERS)
        assertTrue(
            "已下载的浏览器可单选",
            options.filter { it.id == "chromium" }.all { it.installed },
        )
        assertTrue(
            "未下载的浏览器单选禁用并显示安装",
            options.filter { it.id != "chromium" }.none { it.installed },
        )
    }

    @Test
    fun `MCP命令按选择传递browser与device参数`() {
        val chromium =
            Toolbox.connectorConfigScript(
                "playwright-mcp",
                setOf("opencode"),
                browser = "chromium",
                device = "iPhone 15",
            )!!
        assertTrue("chromium 映射为 chrome", chromium.contains("playwright mcp --headless --browser=chrome --device=\"iPhone 15\""))
        val firefox =
            Toolbox.connectorConfigScript(
                "playwright-mcp",
                setOf("opencode"),
                browser = "firefox",
                device = "Desktop Firefox",
            )!!
        assertTrue(firefox.contains("--browser=firefox --device=\"Desktop Firefox\""))
        val webkit =
            Toolbox.connectorConfigScript(
                "playwright-mcp",
                setOf("opencode"),
                browser = "webkit",
                device = "iPad Pro 11",
            )!!
        assertTrue(webkit.contains("--browser=webkit --device=\"iPad Pro 11\""))
    }

    @Test
    fun `MCP命令对非法浏览器与设备回退默认值`() {
        val script = Toolbox.connectorConfigScript("playwright-mcp", setOf("opencode"), browser = "bad", device = "bad")!!
        assertTrue(script.contains("--browser=chrome --device=\"$DEFAULT_PLAYWRIGHT_DEVICE\""))
    }

    @Test
    fun `设备列表固定七项且默认iPhone 15`() {
        assertEquals(
            listOf(
                "iPhone 15",
                "iPhone 15 Pro Max",
                "iPad Pro 11",
                "Pixel 7",
                "Desktop Chrome",
                "Desktop Firefox",
                "Desktop Safari",
            ),
            PLAYWRIGHT_DEVICES,
        )
        assertEquals("iPhone 15", DEFAULT_PLAYWRIGHT_DEVICE)
    }

    @Test
    fun `按浏览器卸载只清理对应缓存`() {
        val firefox = playwrightBrowserRemoveCommand("firefox")
        assertTrue("只删 firefox 缓存", firefox.contains("rm -rf \"\$HOME/.cache/ms-playwright/firefox-\"*"))
        assertFalse("不误删其他浏览器", firefox.contains("chromium-"))
        assertFalse("不清理 chrome 软链", firefox.contains("/usr/local/bin/chrome"))

        val chromium = playwrightBrowserRemoveCommand("chromium")
        assertTrue("删除完整版与 headless shell 缓存", chromium.contains("chromium-\"*") && chromium.contains("chromium_headless_shell-\"*"))
        assertTrue("仅在指向缓存时清理 chrome 软链", chromium.contains("[ -L /usr/local/bin/chrome ]"))
        assertFalse("不误删 firefox", chromium.contains("firefox-"))
    }
}
