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
package cn.qqtheme.pocketenv.shared.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.v2.createComposeRule
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 主题模式选择色板与语义色：浅色/深色显式生效，跟随系统按系统深浅。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PocketThemeTest {
    @get:Rule
    val compose = createComposeRule()

    private var captured by mutableStateOf<ColorSchemeHolder?>(null)

    /** 捕获组合内的色板与语义警告色，供断言。 */
    private class ColorSchemeHolder(
        val primary: androidx.compose.ui.graphics.Color,
        val background: androidx.compose.ui.graphics.Color,
        val warning: androidx.compose.ui.graphics.Color,
    )

    @Test
    fun `浅色模式下使用浅色板与浅色警告色`() {
        compose.setContent {
            PocketEnvTheme(themeMode = ThemeMode.LIGHT) {
                captured =
                    ColorSchemeHolder(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.background,
                        LocalPocketWarning.current,
                    )
            }
        }
        assertEquals(PocketLightColors.primary, captured!!.primary)
        assertEquals(PocketLightColors.background, captured!!.background)
        assertEquals(PocketWarningLight, captured!!.warning)
    }

    @Test
    fun `深色模式不受系统深浅影响`() {
        compose.setContent {
            PocketEnvTheme(themeMode = ThemeMode.DARK) {
                captured =
                    ColorSchemeHolder(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.background,
                        LocalPocketWarning.current,
                    )
            }
        }
        assertEquals(PocketDarkColors.primary, captured!!.primary)
        assertEquals(PocketWarning, captured!!.warning)
    }

    @Test
    @Config(qualifiers = "night")
    fun `跟随系统在系统夜间下取深色`() {
        compose.setContent {
            PocketEnvTheme(themeMode = ThemeMode.SYSTEM) {
                captured =
                    ColorSchemeHolder(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.background,
                        LocalPocketWarning.current,
                    )
            }
        }
        assertEquals(PocketDarkColors.primary, captured!!.primary)
        assertEquals(PocketWarning, captured!!.warning)
    }

    @Test
    fun `品牌图标随界面深浅反色`() {
        val dark = pocketLogoColors(dark = true)
        val light = pocketLogoColors(dark = false)

        assertTrue("深色界面应为浅底", dark.tile.luminance() > 0.9f)
        assertTrue("深色界面应为深图形", dark.glyph.luminance() < 0.05f)
        assertTrue("浅色界面应为深底", light.tile.luminance() < 0.05f)
        assertTrue("浅色界面应为浅图形", light.glyph.luminance() > 0.9f)
        assertEquals("浅色界面字标沿用品牌青蓝", pocketCyan, light.wordmark)
        assertEquals("深色界面字标加深以保可读性", Color(0xFF00666E), dark.wordmark)
    }

    @Test
    fun `深浅色板都为内嵌只读区与错误容器定义了合规对比度`() {
        val schemes = listOf("深色" to PocketDarkColors, "浅色" to PocketLightColors)
        for ((name, scheme) in schemes) {
            val low = scheme.surfaceContainerLow
            assertTrue(
                "$name 板内嵌区应独立于卡片两档之外",
                low != scheme.surfaceContainer && low != scheme.surfaceContainerHigh,
            )
            assertTrue("$name 板错误容器文字应达正文对比度", contrast(scheme.onErrorContainer, scheme.errorContainer) >= 4.5)
            assertTrue("$name 板内嵌区正文应达正文对比度", contrast(scheme.onSurfaceVariant, low) >= 4.5)
        }
    }

    private fun contrast(
        a: Color,
        b: Color,
    ): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }
}
