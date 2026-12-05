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
package dev.ubox.pocketenv.ui.compose.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import dev.ubox.pocketenv.ui.compose.theme.PocketCyan
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `关闭动态色时使用品牌青蓝`() {
        var primary: Color? = null
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                primary = MaterialTheme.colorScheme.primary
                Text("theme")
            }
        }
        compose.onNodeWithText("theme").assertExists()
        assertEquals(PocketCyan, primary)
    }
}
