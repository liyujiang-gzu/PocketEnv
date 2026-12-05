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
package dev.ubox.pocketenv.ui.compose.license

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.ubox.pocketenv.ui.compose.components.TestTags
import dev.ubox.pocketenv.ui.compose.license.LicenseDetailScreen
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LicenseDetailScreenTest {
    @get:Rule val compose = createComposeRule()

    private var back = false

    private fun render(
        title: String,
        body: String,
    ) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                LicenseDetailScreen(title = title, body = body, onBack = { back = true })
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
    fun 返回箭头触发回调() {
        render("标题", "正文")

        compose.onNodeWithTag(TestTags.BACK).performClick()
        assertTrue(back)
    }
}
