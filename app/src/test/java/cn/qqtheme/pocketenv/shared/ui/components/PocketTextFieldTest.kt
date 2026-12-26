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
package cn.qqtheme.pocketenv.shared.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PocketTextFieldTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `单行输入框对齐抽屉搜索框为44dp高并可输入`() {
        val value = mutableStateOf("")
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketTextField(
                    value = value.value,
                    onValueChange = { value.value = it },
                    label = "搜索",
                    placeholder = "输入关键词",
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    modifier = Modifier.testTag("field"),
                )
            }
        }

        compose.onNodeWithTag("field").assertIsDisplayed().assertHeightIsEqualTo(44.dp)
        compose.onNodeWithText("搜索").assertIsDisplayed()
        compose.onNodeWithTag("field").performTextInput("node")
        assertEquals("node", value.value)
    }

    @Test
    fun `多行输入框跟随内容增高`() {
        val value = mutableStateOf("")
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketTextField(
                    value = value.value,
                    onValueChange = { value.value = it },
                    label = "提交信息",
                    singleLine = false,
                    minLines = 3,
                    modifier = Modifier.testTag("multiline"),
                )
            }
        }

        compose.onNodeWithTag("multiline").performTextInput("first\nsecond\nthird")
        assertEquals("first\nsecond\nthird", value.value)
        compose.onNodeWithTag("multiline").assertIsDisplayed()
    }
}
