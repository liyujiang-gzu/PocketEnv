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
package cn.qqtheme.pocketenv.shared.model

import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.summary
import cn.qqtheme.pocketenv.shared.ui.title
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Playwright 工具：安装只装 CLI，浏览器（Chromium/Firefox）由配置入口按源下载。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ToolboxPlaywrightTest {
    private val app = RuntimeEnvironment.getApplication()
    private val tool = Toolbox.require("playwright")

    @Test
    fun `playwright 归入其他分区第一位且依赖node`() {
        val other = Toolbox.SECTIONS.first { it.titleKey() == Toolbox.SECTION_OTHER_KEY }
        assertEquals("playwright", other.tools().first().id())
        assertEquals(Toolbox.Kind.NPM, tool.kind())
        assertTrue("E2E 跑浏览器需要 node", tool.needsNode())
        assertEquals("状态检测走 playwright 命令", "playwright", tool.check())
    }

    @Test
    fun `playwright 安装命令仅装CLI不下载浏览器`() {
        val install = tool.installCommand()
        assertTrue("应通过 npm 安装 playwright 包", install.startsWith("ubox-install npm playwright"))
        assertFalse("浏览器下载移到配置入口，安装不得包含", install.contains("playwright install"))
        assertFalse("安装不应有下载源选择", tool.sources().isNotEmpty())
    }

    @Test
    fun `chromium下载命令注入镜像变量且仅装无头shell`() {
        val mirror = ToolSource.PLAYWRIGHT_MIRRORS.first { it.id == "npmmirror" }
        assertEquals(
            "PLAYWRIGHT_DOWNLOAD_HOST='" + mirror.url + "' playwright install --with-deps --only-shell chromium",
            playwrightBrowserInstallCommand("chromium", mirror.url),
        )
    }

    @Test
    fun `firefox与webkit官方源不注入变量`() {
        assertEquals(
            "playwright install --with-deps firefox",
            playwrightBrowserInstallCommand("firefox", null),
        )
        assertEquals(
            "playwright install --with-deps webkit",
            playwrightBrowserInstallCommand("webkit", null),
        )
    }

    @Test
    fun `webkit镜像源同样注入变量`() {
        val mirror = ToolSource.PLAYWRIGHT_MIRRORS.first { it.id == "npmmirror" }
        assertEquals(
            "PLAYWRIGHT_DOWNLOAD_HOST='" + mirror.url + "' playwright install --with-deps webkit",
            playwrightBrowserInstallCommand("webkit", mirror.url),
        )
    }

    @Test
    fun `非法浏览器名拒绝生成命令`() {
        // browser 直接拼进 shell 命令，白名单外的值一律拒绝（防未来输入域扩大时注入）
        assertThrows(IllegalStateException::class.java) {
            playwrightBrowserInstallCommand("chromium; rm -rf /", null)
        }
        assertThrows(IllegalStateException::class.java) {
            playwrightBrowserInstallCommand("", null)
        }
    }

    @Test
    fun `浏览器下载源含镜像与官方两项`() {
        assertEquals(listOf("npmmirror", "official"), ToolSource.PLAYWRIGHT_MIRRORS.map { it.id })
    }

    @Test
    fun `playwright 卸载移除包并清理浏览器缓存`() {
        assertEquals(listOf("\$HOME/.cache/ms-playwright"), tool.userData()?.toList())
        assertTrue(tool.removeCommand().contains("ubox-install npm-remove playwright"))
    }

    @Test
    fun `playwrightMcp连接器文案已映射到资源`() {
        val mcp = Toolbox.require("playwright-mcp")
        // 断言映射的 key 指向正确资源，而非具体文案（文案随产品迭代，字面断言会在改名时误报）
        assertEquals(app.getString(R.string.tool_playwright_mcp_title), mcp.title(app))
        assertNotEquals("tool_playwright_mcp_summary", mcp.summary(app))
    }

    @Test
    fun `playwright 安装后摘要来自资源且不含开发中文案`() {
        assertEquals("Playwright", tool.title(app))
        assertNotEquals("tool_playwright_summary", tool.summary(app))
        assertFalse("摘要应来自资源映射，不应含开发中占位文案", tool.summary(app).contains("开发中"))
    }
}
