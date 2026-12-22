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

import cn.qqtheme.pocketenv.shared.ui.summary
import cn.qqtheme.pocketenv.shared.ui.title
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Playwright 工具：Vue 3 等 Web 项目 E2E 测试用，位于「其他」分区第一位。 */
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
    fun `playwright 安装命令先npm装包再下载浏览器与系统依赖`() {
        val install = tool.installCommand()
        assertTrue("应通过 npm 安装 playwright 包", install.startsWith("ubox-install npm playwright"))
        assertTrue("应下载 Chromium 并补系统依赖", install.contains("playwright install --with-deps chromium"))
        assertTrue(
            "浏览器下载应在 npm 装包之后",
            install.indexOf("npm playwright") < install.indexOf("--with-deps"),
        )
    }

    @Test
    fun `playwright 卸载移除包并清理浏览器缓存`() {
        assertEquals(listOf("\$HOME/.cache/ms-playwright"), tool.userData()?.toList())
        assertTrue(tool.removeCommand().contains("ubox-install npm-remove playwright"))
    }

    @Test
    fun `playwright 文案已映射到资源且不再提示开发中`() {
        assertEquals("Playwright", tool.title(app))
        assertNotEquals("tool_playwright_summary", tool.summary(app))
        assertFalse("已实现安装，不应再提示开发中", tool.summary(app).contains("开发中"))
    }
}
