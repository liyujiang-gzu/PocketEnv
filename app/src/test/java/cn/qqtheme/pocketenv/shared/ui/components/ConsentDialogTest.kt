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

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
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
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val items =
        listOf(
            DialogState.ConsentItem(
                "privacy",
                "隐私政策",
                ConsentSection.PRIVACY_URL,
            ),
            DialogState.ConsentItem(
                "agreement",
                "用户服务协议",
                ConsentSection.AGREEMENT_URL,
            ),
        )

    private fun state(): DialogState.Consent =
        DialogState.Consent(
            title = "隐私与用户服务协议",
            message = "请阅读以下两份文档后作出选择",
            items = items,
            confirmLabel = "同意并继续",
            dismissLabel = "暂不使用",
        )

    private fun render(
        consent: DialogState.Consent,
        onEvent: (DialogEvent) -> Unit = {},
    ) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(consent, onEvent = onEvent)
            }
        }
    }

    @Test
    fun 默认不勾选_确认禁用() {
        render(state())

        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).assertIsNotEnabled()
    }

    @Test
    fun 两个都勾选后确认可点() {
        var confirmed: List<String>? = null
        render(state()) { event ->
            if (event is DialogEvent.ConsentConfirmed) confirmed = event.acceptedIds
        }

        compose.onNodeWithTag(TestTags.dialogItem(0)).performClick()
        compose.onNodeWithTag(TestTags.dialogItem(1)).performClick()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).assertIsEnabled()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()

        assertEquals(listOf("privacy", "agreement"), confirmed)
    }

    @Test
    fun 只勾一个不能确认() {
        render(state())

        compose.onNodeWithTag(TestTags.dialogItem(0)).performClick()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).assertIsNotEnabled()
    }

    @Test
    fun 确认按钮不触发退出回调() {
        var dismissed = false
        var confirmed = false
        render(state()) { event ->
            when (event) {
                is DialogEvent.ConsentConfirmed -> confirmed = true
                DialogEvent.Dismiss -> dismissed = true
                else -> Unit
            }
        }

        compose.onNodeWithTag(TestTags.dialogItem(0)).performClick()
        compose.onNodeWithTag(TestTags.dialogItem(1)).performClick()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()

        assertTrue(confirmed)
        assertFalse(dismissed)
    }

    @Test
    fun 暂不使用按钮触发退出回调() {
        var dismissed = false
        render(state()) { event ->
            if (event is DialogEvent.Dismiss) dismissed = true
        }

        compose.onNodeWithTag(TestTags.DIALOG_CANCEL).performClick()

        assertTrue(dismissed)
    }

    @Test
    fun 正文不再内嵌而是链接行() {
        render(state())

        // 弹窗内不展示正文全文，只保留「同意《...》」链接行（按 tag 定位，locale 无关）
        compose.onNodeWithTag(TestTags.docLink(0)).assertExists()
        compose.onNodeWithTag(TestTags.docLink(1)).assertExists()
    }

    @Test
    fun 点击文档链接打开全屏详情_返回后回到弹窗() {
        render(state())

        compose.onNodeWithTag(TestTags.docLink(0)).performClick()

        // 全屏阅读页出现（返回箭头在顶栏），标题为文档名
        compose.onNodeWithTag(TestTags.BACK).assertExists()
        compose.onNodeWithText("隐私政策").assertExists()
        // 文档由 WebView 加载
        compose.onNodeWithTag(TestTags.WEB_PAGE).assertExists()

        compose.onNodeWithTag(TestTags.BACK).performClick()

        // 返回后回到弹窗，链接行仍在
        compose.onNodeWithTag(TestTags.docLink(0)).assertExists()
    }

    @Test
    fun 返回详情后勾选状态保留() {
        render(state())

        compose.onNodeWithTag(TestTags.dialogItem(0)).performClick()
        compose.onNodeWithTag(TestTags.docLink(0)).performClick()
        compose.onNodeWithTag(TestTags.BACK).performClick()

        // 勾选状态不丢，且仍未全选，确认按钮保持禁用
        compose.onNodeWithTag(TestTags.dialogItem(0)).assertIsOn()
        compose.onNodeWithTag(TestTags.dialogItem(1)).assertIsOff()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).assertIsNotEnabled()
    }

    @Test
    fun 系统返回键关闭详情并保留勾选状态() {
        render(state())

        compose.onNodeWithTag(TestTags.dialogItem(0)).performClick()
        compose.onNodeWithTag(TestTags.docLink(0)).performClick()
        // 详情页已打开（顶栏返回箭头存在）
        compose.onNodeWithTag(TestTags.BACK).assertExists()

        // 模拟系统返回键（BackHandler 消费，回到弹窗而非退出）
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        // 系统返回后回到弹窗：链接行仍在、勾选状态保留、仍未全选
        compose.onNodeWithTag(TestTags.docLink(0)).assertExists()
        compose.onNodeWithTag(TestTags.dialogItem(0)).assertIsOn()
        compose.onNodeWithTag(TestTags.dialogItem(1)).assertIsOff()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).assertIsNotEnabled()
    }
}
