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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import cn.qqtheme.pocketenv.shared.ui.theme.PocketLogoBackground
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 关于页身份卡图标：底色固定为品牌深青 #00666E，不随界面深浅变化。
 * 用像素断言守住「配色函数 → 实际绘制」这段接线；需 Robolectric 原生图形才能截取矢量图形。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AboutLogoThemeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun 身份卡图标固定品牌主色() {
        var mode by mutableStateOf(ThemeMode.DARK)
        compose.setContent {
            PocketEnvTheme(themeMode = mode, useDynamicColor = false) {
                AboutIdentityCard(
                    state = SettingsUiState().apply { appVersion = "1.0 (1)" },
                    onCheckUpdate = {},
                )
            }
        }

        val darkTile = captureTileColor()
        mode = ThemeMode.LIGHT
        compose.waitForIdle()
        val lightTile = captureTileColor()

        assertTrue("深色界面图标底色应为品牌主色，实际 $darkTile", darkTile == PocketLogoBackground)
        assertTrue("浅色界面图标底色应为品牌主色，实际 $lightTile", lightTile == PocketLogoBackground)
    }

    /** 取图标上缘中点像素：避开圆角与居中图形，只剩方块底色。 */
    private fun captureTileColor(): Color {
        val image = compose.onNodeWithTag(TestTags.settingsRow("about_logo")).captureToImage()
        return image.toPixelMap()[image.width / 2, 3]
    }
}
