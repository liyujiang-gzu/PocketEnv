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
package cn.qqtheme.pocketenv.settings.ui

import android.content.Context
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.settings.ui.SettingsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Playwright 配置菜单：浏览器 × 下载源组合，仅 label + 勾选，无兼容性描述。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaywrightBrowserMenuTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `菜单含浏览器乘源六项且顺序固定`() {
        val choices = playwrightBrowserChoices(SettingsUiState(), context)
        assertEquals(
            listOf(
                "chromium_npmmirror",
                "chromium_official",
                "firefox_npmmirror",
                "firefox_official",
                "webkit_npmmirror",
                "webkit_official",
            ),
            choices.map { it.key },
        )
    }

    @Test
    fun `菜单条目仅有label与勾选无描述`() {
        val choices = playwrightBrowserChoices(SettingsUiState(), context)
        assertTrue(choices.all { it.detail == null })
        assertTrue(choices.none { it.label.contains("验证") })
    }

    @Test
    fun `行尾状态对齐字体菜单已选打勾其余显示下载图标`() {
        val state = SettingsUiState().apply { playwrightBrowserChoice = "firefox_npmmirror" }
        val byKey = playwrightBrowserChoices(state, context).associateBy { it.key }

        assertTrue("上次下载的组合打勾", byKey.getValue("firefox_npmmirror").selected)
        assertFalse("选中项不显示下载图标", byKey.getValue("firefox_npmmirror").downloadable)
        val others = byKey.values.filter { !it.selected }
        assertEquals("其余组合共 5 项", 5, others.size)
        assertTrue("未选组合应显示下载图标", others.all { it.downloadable })
    }

    @Test
    fun `label为浏览器名加源名`() {
        val choices = playwrightBrowserChoices(SettingsUiState(), context)
        val mirrorLabel = context.getString(R.string.mirror_npm_alibaba)
        val officialLabel = context.getString(R.string.source_official)
        assertEquals("Chromium · $mirrorLabel", choices[0].label)
        assertEquals("Chromium · $officialLabel", choices[1].label)
        assertEquals("Firefox · $mirrorLabel", choices[2].label)
        assertEquals("Firefox · $officialLabel", choices[3].label)
        assertEquals("WebKit · $mirrorLabel", choices[4].label)
        assertEquals("WebKit · $officialLabel", choices[5].label)
    }

    @Test
    fun `勾选上次下载的组合`() {
        val state = SettingsUiState().apply { playwrightBrowserChoice = "firefox_npmmirror" }
        val choices = playwrightBrowserChoices(state, context)
        assertTrue(choices[2].selected)
        assertTrue(choices.count { it.selected } == 1)
        assertNull(choices[0].detail)
    }
}
