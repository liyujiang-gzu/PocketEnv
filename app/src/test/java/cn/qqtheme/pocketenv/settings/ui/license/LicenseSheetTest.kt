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
package cn.qqtheme.pocketenv.settings.ui.license

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LicenseSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var dismissed = false

    private fun render(
        title: String,
        body: String,
    ) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                LicenseSheet(title = title, body = body, onDismiss = { dismissed = true })
            }
        }
    }

    @Test
    fun 展示标题与正文() {
        render("Retrofit", "许可：Apache-2.0\n版本：2.11.0")

        compose.onNodeWithText("Retrofit").assertIsDisplayed()
        compose.onNodeWithText("许可：Apache-2.0\n版本：2.11.0").assertIsDisplayed()
    }

    @Test
    fun 下滑收起触发关闭回调() {
        render("标题", "正文")

        compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).performTouchInput {
            swipe(center, Offset(center.x, bottom + 800f))
        }
        compose.waitForIdle()
        assertTrue(dismissed)
    }
}
