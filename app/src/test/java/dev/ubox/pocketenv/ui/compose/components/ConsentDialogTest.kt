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
package dev.ubox.pocketenv.ui.compose.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class ConsentDialogTest {
    @get:Rule val compose = createComposeRule()

    private val items =
        listOf(
            DialogState.ConsentItem("privacy", "隐私政策", "隐私正文：收集范围、用途、存储、共享、撤回同意"),
            DialogState.ConsentItem("agreement", "用户协议", "协议正文：许可与责任边界"),
        )

    private fun state(
        onDismiss: () -> Unit,
        onConfirm: (List<String>) -> Unit,
    ): DialogState.Consent =
        DialogState.Consent(
            title = "隐私与用户协议",
            message = "请阅读以下两份文档后作出选择",
            items = items,
            confirmLabel = "同意并继续",
            dismissLabel = "暂不使用",
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )

    private fun render(consent: DialogState.Consent) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(consent)
            }
        }
    }

    @Test
    fun 默认不勾选_确认禁用() {
        render(state({}, {}))

        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).assertIsNotEnabled()
    }

    @Test
    fun 两个都勾选后确认可点() {
        var confirmed: List<String>? = null
        render(state({}, { confirmed = it }))

        compose.onNodeWithTag(TestTags.dialogItem(0)).performClick()
        compose.onNodeWithTag(TestTags.dialogItem(1)).performClick()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).assertIsEnabled()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()

        assertEquals(listOf("privacy", "agreement"), confirmed)
    }

    @Test
    fun 只勾一个不能确认() {
        render(state({}, {}))

        compose.onNodeWithTag(TestTags.dialogItem(0)).performClick()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).assertIsNotEnabled()
    }

    @Test
    fun 确认按钮不触发退出回调() {
        var dismissed = false
        var confirmed = false
        render(state({ dismissed = true }, { confirmed = true }))

        compose.onNodeWithTag(TestTags.dialogItem(0)).performClick()
        compose.onNodeWithTag(TestTags.dialogItem(1)).performClick()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()

        assertTrue(confirmed)
        assertFalse(dismissed)
    }

    @Test
    fun 暂不使用按钮触发退出回调() {
        var dismissed = false
        render(state({ dismissed = true }, {}))

        compose.onNodeWithTag(TestTags.DIALOG_CANCEL).performClick()

        assertTrue(dismissed)
    }

    @Test
    fun 正文内联展示() {
        render(state({}, {}))

        compose.onNodeWithText("隐私正文：收集范围、用途、存储、共享、撤回同意").assertIsDisplayed()
        compose.onNodeWithText("协议正文：许可与责任边界").assertIsDisplayed()
    }
}
