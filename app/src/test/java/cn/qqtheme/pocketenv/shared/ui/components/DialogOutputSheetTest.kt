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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 输出弹窗（命令日志与 git diff 共用）为半屏底部形态：无关闭按钮，busy 禁关、停止入口保留。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class DialogOutputSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `输出弹窗为底部形态且无关闭按钮`() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(DialogState.Output("差异标题", "diff 内容", true, diff = true), onEvent = {})
            }
        }

        compose.onNodeWithText("差异标题").assertDoesNotExist()
        compose.onNodeWithTag(TestTags.DIALOG_OUTPUT_LOG).assertExists()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.DIALOG_CANCEL).assertDoesNotExist()
    }

    @Test
    fun `busy且stoppable显示停止按钮且不响应关闭请求`() {
        var dismissed = false
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Output("任务标题", "输出中…", true, busy = true, stoppable = true),
                    onEvent = { dismissed = true },
                )
            }
        }

        compose.onNodeWithTag(TestTags.DIALOG_STOP).assertIsDisplayed()
        assertFalse(dismissed)
    }

    @Test
    fun `busy输出弹窗不显示滚动捷径`() {
        // 执行中输出弹窗内容不满一屏（或已自动置底）时，滚动捷径按显隐规则不出现
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Output("任务标题", "输出中…", true, busy = true, stoppable = true),
                    onEvent = {},
                )
            }
        }

        compose.onNodeWithTag(TestTags.DIALOG_STOP).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SHEET_SCROLL_TOP).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.SHEET_SCROLL_BOTTOM).assertDoesNotExist()
    }

    @Test
    fun `busy输出弹窗下滑收起手势后停止按钮仍可见`() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Output("任务标题", "输出中…", true, busy = true, stoppable = true),
                    onEvent = {},
                )
            }
        }

        // M3 关闭路径先动画到 Hidden 再回调：busy 时必须连视觉收起一起拒绝，否则「停止」不可达
        compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).performTouchInput {
            swipe(center, Offset(center.x, bottom + 800f))
        }
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.DIALOG_STOP).assertIsDisplayed()
    }
}
