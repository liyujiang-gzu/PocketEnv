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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.compose.foundation.layout.height as layoutHeight

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class BottomSheetDialogTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `长内容初始半屏且可上拉近全屏滚到底`() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                BottomSheetDialog(
                    title = "标题",
                    onDismiss = {},
                    content = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Spacer(Modifier.layoutHeight(2000.dp))
                            Text("末行", modifier = Modifier.testTag("tail"))
                        }
                    },
                )
            }
        }

        compose.onNodeWithText("标题").assertExists()
        val screenHeight = compose.activity.resources.configuration.screenHeightDp
        // 初始半屏档：标题（sheet 顶部）位于约 50% 屏高处，长内容不全展
        val titleTop =
            compose
                .onNodeWithText("标题")
                .getBoundsInRoot()
                .top.value
        assertTrue("初始应在半屏档(标题top=$titleTop, 屏高=$screenHeight)", titleTop >= screenHeight * 0.4f)
        // 上拉近全屏：sheet 顶部顶到屏幕上部
        compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).performTouchInput {
            swipe(Offset(center.x, bottom), Offset(center.x, 0f))
        }
        compose.waitForIdle()
        val pulledTop =
            compose
                .onNodeWithText("标题")
                .getBoundsInRoot()
                .top.value
        assertTrue(
            "上拉到顶后标题应在顶端空隙与把手之下(标题top=$pulledTop)",
            pulledTop <= screenHeight * 0.20f + DRAG_HANDLE_HEIGHT.value + 2f,
        )
        // 长内容可滚到底
        compose.onNodeWithTag("tail").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `长内容展开上限80%屏高且显示滚动捷径`() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                BottomSheetDialog(
                    title = "标题",
                    onDismiss = {},
                    content = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Spacer(Modifier.layoutHeight(2000.dp))
                            Text("末行", modifier = Modifier.testTag("tail"))
                        }
                    },
                )
            }
        }

        compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).performTouchInput {
            swipe(Offset(center.x, bottom), Offset(center.x, 0f))
        }
        compose.waitForIdle()
        val screenHeight = compose.activity.resources.configuration.screenHeightDp
        // 以可见内容节点为基准（Surface 的语义 bounds 不含绘制位移，不可靠）：
        // 弹窗顶端 = 内容顶 − 把手高
        val content = compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).getBoundsInRoot()
        // 拉到顶应为底对齐：底端贴屏底、空隙全部留在顶部（而非顶对齐底部空屏）
        assertTrue(
            "拉满后弹窗底端(${content.bottom.value})应贴屏底($screenHeight)",
            content.bottom.value >= screenHeight - 2f,
        )
        assertTrue(
            "拉满后弹窗顶端(${content.top.value - DRAG_HANDLE_HEIGHT.value})应至少留出20%屏高空隙",
            content.top.value - DRAG_HANDLE_HEIGHT.value >= screenHeight * 0.20f - 2f,
        )
        // 把手 + 内容总高不超过 80% 屏高：到顶即锚点尽头，拉不过 80%
        assertTrue(
            "弹窗总高(${content.bottom.value - content.top.value + DRAG_HANDLE_HEIGHT.value})应不超过80%屏高($screenHeight)",
            content.bottom.value - content.top.value + DRAG_HANDLE_HEIGHT.value <= screenHeight * 0.80f + 2f,
        )
        // 滚动重排瞬态可能读到 max=0 使按钮短暂隐藏；推进时钟让 250ms 轮询跑稳再断言
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(cn.qqtheme.pocketenv.shared.ui.components.POLL_MILLIS * 3)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        // 上拉手势伴随内容滚动到顶，回顶按钮按「顶部无回顶」规则隐藏；回底必在
        compose.onNodeWithTag(TestTags.SHEET_SCROLL_BOTTOM).assertExists()
    }

    @Test
    fun `点回底末行可见且底部隐藏回底`() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                BottomSheetDialog(
                    title = "标题",
                    onDismiss = {},
                    content = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Spacer(Modifier.layoutHeight(2000.dp))
                            Text("末行", modifier = Modifier.testTag("tail"))
                        }
                    },
                )
            }
        }

        // 先上拉展开：半屏态下 M3 嵌套滚动会把滚动手势先用于展开 sheet，点击回底到不了底；
        // 展开后 delta 全部给内容，一次到位（与真实使用「先展开再看完整内容」一致）
        compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).performTouchInput {
            swipe(Offset(center.x, bottom), Offset(center.x, 0f))
        }
        compose.mainClock.advanceTimeBy(cn.qqtheme.pocketenv.shared.ui.components.POLL_MILLIS * 3)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.SHEET_SCROLL_BOTTOM).performClick()
        compose.mainClock.advanceTimeBy(cn.qqtheme.pocketenv.shared.ui.components.POLL_MILLIS * 3)
        compose.waitForIdle()
        compose.onNodeWithTag("tail").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SHEET_SCROLL_BOTTOM).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.SHEET_SCROLL_TOP).assertExists()
    }

    @Test
    fun `短内容不显示滚动捷径且不撑高`() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                BottomSheetDialog("标题", onDismiss = {}, content = { Text("一行") })
            }
        }

        compose.onNodeWithText("一行").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SHEET_SCROLL_TOP).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.SHEET_SCROLL_BOTTOM).assertDoesNotExist()
        // 80% 是上限不是定高：短内容按内容自然高 wrap，不得撑到上限
        val sheet = compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).getBoundsInRoot()
        val screenHeight = compose.activity.resources.configuration.screenHeightDp
        assertTrue(
            "短内容高度(${sheet.bottom.value - sheet.top.value})不应撑过50%屏高($screenHeight)",
            (sheet.bottom.value - sheet.top.value) <= screenHeight * 0.5f,
        )
    }

    @Test
    fun `把手下滑收起触发关闭`() {
        var dismissed = false
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                BottomSheetDialog("标题", onDismiss = { dismissed = true }, content = {})
            }
        }

        // 空内容时 sheet 很矮，默认 swipeDown 行程不足，拖到节点外下方确保超过收起阈值
        compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).performTouchInput {
            swipe(center, Offset(center.x, bottom + 800f))
        }
        compose.waitForIdle()
        assertTrue(dismissed)
    }
}
