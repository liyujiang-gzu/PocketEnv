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
import androidx.test.core.app.ApplicationProvider
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.CjkFonts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/** 中日韩字体菜单：文案映射、勾选与列表连接符。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FontMenuTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** 新增字体只改 CjkFonts.FONTS 时，文案映射缺失会回退到「未知字体」——这里保证四款都配齐。 */
    @Test
    fun `字体目录每项都有非回退文案`() {
        for (font in CjkFonts.FONTS) {
            assertNotEquals(
                "${font.id()} 缺字体名文案",
                R.string.font_unknown,
                fontStringRes(font.titleKey()),
            )
            assertNotEquals(
                "${font.id()} 缺简介文案",
                R.string.font_unknown,
                fontStringRes(font.summaryKey()),
            )
        }
        assertEquals("未知 key 应回退", R.string.font_unknown, fontStringRes("font_missing"))
    }

    @Test
    fun `菜单按目录顺序给出四项且勾选已安装`() {
        val state = SettingsUiState().apply { fonts = mapOf("noto_cjk" to true) }
        val choices = fontChoices(state, context)

        assertEquals(CjkFonts.FONTS.map { it.id() }, choices.map { it.key })
        assertEquals(listOf("noto_cjk"), choices.filter { it.selected }.map { it.key })
        assertTrue("每项都应带简介", choices.all { !it.detail.isNullOrBlank() })
    }

    @Test
    fun `菜单标注安装状态已装无状态未装显示未安装`() {
        val state = SettingsUiState().apply { fonts = mapOf("noto_cjk" to true) }
        val byId = fontChoices(state, context).associateBy { it.key }

        assertEquals("已装项不再叠加状态文本", null, byId.getValue("noto_cjk").status)
        val notInstalled = context.getString(R.string.settings_font_not_installed)
        for (key in CjkFonts.FONTS.map { it.id() } - "noto_cjk") {
            assertEquals("未装项 $key 应标注未安装", notInstalled, byId.getValue(key).status)
        }
    }

    @Test
    fun `中文字体名不夹带英文名`() {
        val zh = contextFor(Locale.SIMPLIFIED_CHINESE)
        for (font in CjkFonts.FONTS) {
            val name = zh.getString(fontStringRes(font.titleKey()))
            assertTrue(
                "「$name」不应夹带英文名：中文界面只展示本语言自然名",
                name.none { it in 'A'..'Z' || it in 'a'..'z' },
            )
        }
    }

    @Test
    fun `中文字体说明不超过12字`() {
        val zh = contextFor(Locale.SIMPLIFIED_CHINESE)
        for (font in CjkFonts.FONTS) {
            val summary = zh.getString(fontStringRes(font.summaryKey()))
            assertTrue("「$summary」超过12字，菜单条目说明应保持精炼", summary.length <= 12)
        }
    }

    @Test
    fun `副标题列出已装字体并在未装时提示`() {
        val zh = contextFor(Locale.SIMPLIFIED_CHINESE)
        val none = fontSubtitle(SettingsUiState(), zh)
        assertEquals(zh.getString(R.string.settings_fonts_none), none)

        val state =
            SettingsUiState().apply {
                fonts = mapOf("noto_cjk" to true, "lxgw_wenkai" to true, "arphic_uming" to false)
            }
        assertEquals(
            zh.getString(
                R.string.settings_fonts_installed,
                zh.getString(R.string.font_noto_cjk) + "、" + zh.getString(R.string.font_lxgw_wenkai),
            ),
            fontSubtitle(state, zh),
        )
    }

    @Test
    fun `列表连接符跟随语言`() {
        assertEquals("、", fontListSeparator(contextFor(Locale.SIMPLIFIED_CHINESE)))
        assertEquals(", ", fontListSeparator(contextFor(Locale.US)))
    }

    /** 指定语言的 Context：默认 Robolectric 语言不一定是中文，连接符断言需显式指定。 */
    private fun contextFor(locale: Locale): Context {
        val config = android.content.res.Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }
}
