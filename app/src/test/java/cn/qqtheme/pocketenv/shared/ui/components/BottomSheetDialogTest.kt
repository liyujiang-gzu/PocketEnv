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
        assertTrue("上拉后应近全屏(标题top=$pulledTop)", pulledTop <= screenHeight * 0.2f)
        // 长内容可滚到底
        compose.onNodeWithTag("tail").performScrollTo().assertIsDisplayed()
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
