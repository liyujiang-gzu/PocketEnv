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
import dev.ubox.pocketenv.ui.compose.license.LicenseComponent
import dev.ubox.pocketenv.ui.compose.license.ThirdPartyScreen
import dev.ubox.pocketenv.ui.compose.license.ThirdPartyUiState
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThirdPartyScreenTest {
    @get:Rule val compose = createComposeRule()

    private var back = false
    private var clicked: LicenseComponent? = null

    private fun render(state: ThirdPartyUiState) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                ThirdPartyScreen(
                    state = state,
                    onBack = { back = true },
                    onComponentClick = { clicked = it },
                )
            }
        }
    }

    private val sample =
        listOf(
            LicenseComponent("Retrofit", "2.11.0", "Apache-2.0", null, null),
            LicenseComponent("proot", null, "GPL-2.0", "https://proot.me", "licenses/proot-COPYING.txt"),
        )

    @Test
    fun 列表展示组件名与许可版本() {
        render(ThirdPartyUiState().apply { components = sample })

        compose.onNodeWithText("Retrofit").assertIsDisplayed()
        compose.onNodeWithText("Apache-2.0 · 2.11.0").assertIsDisplayed()
        compose.onNodeWithText("proot").assertIsDisplayed()
        compose.onNodeWithText("GPL-2.0").assertIsDisplayed()
    }

    @Test
    fun 点击条目回调对应组件() {
        render(ThirdPartyUiState().apply { components = sample })

        compose.onNodeWithTag(TestTags.license(1)).performClick()
        assertEquals(sample[1], clicked)
    }

    @Test
    fun 无数据时展示空态() {
        render(ThirdPartyUiState().apply { loadError = "清单损坏" })

        compose.onNodeWithTag(TestTags.LICENSE_EMPTY).assertIsDisplayed()
        compose.onNodeWithText("清单损坏").assertIsDisplayed()
    }

    @Test
    fun 返回箭头触发回调() {
        render(ThirdPartyUiState())

        compose.onNodeWithTag(TestTags.BACK).performClick()
        assertTrue(back)
    }
}
