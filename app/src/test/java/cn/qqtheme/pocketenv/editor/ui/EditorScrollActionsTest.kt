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
package cn.qqtheme.pocketenv.editor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.scrollButtonsVisible
import cn.qqtheme.pocketenv.shared.ui.components.scrollDeltaTo
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import io.github.rosemoe.sora.widget.CodeEditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 底部滚动捷径：增量计算、sora 原生导航（jumpToLine），以及缺少滚动语义节点时的点击降级。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditorScrollActionsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `回顶回底的滚动增量`() {
        assertEquals(-120f, scrollDeltaTo(current = 120f, max = 900f, toEnd = false), 0f)
        assertEquals(780f, scrollDeltaTo(current = 120f, max = 900f, toEnd = true), 0f)
        assertEquals(0f, scrollDeltaTo(current = 0f, max = 0f, toEnd = true), 0f)
        assertEquals(0f, scrollDeltaTo(current = 0f, max = 0f, toEnd = false), 0f)
    }

    @Test
    fun `sora 原生导航回顶回底`() {
        val editor =
            CodeEditor(context).apply {
                setText((1..300).joinToString("\n") { "line $it" })
            }

        scrollEditorTo(editor, toEnd = true)
        assertEquals("回底应跳到末行", editor.lineCount - 1, editor.cursor.leftLine)

        scrollEditorTo(editor, toEnd = false)
        assertEquals("回顶应跳到首行", 0, editor.cursor.leftLine)
    }

    @Test
    fun `回顶回底竖排`() {
        compose.setContent {
            PocketEnvTheme {
                EditorScrollActions(editor = null)
            }
        }

        val top = compose.onNodeWithTag(TestTags.EDITOR_SCROLL_TOP).getBoundsInRoot()
        val bottom = compose.onNodeWithTag(TestTags.EDITOR_SCROLL_BOTTOM).getBoundsInRoot()
        assertEquals("两按钮左边缘应对齐", top.left.value, bottom.left.value, 0.5f)
        assertTrue("回顶应位于回底上方", top.bottom <= bottom.top)
    }

    @Test
    fun `无垂直滚动语义节点时点击回顶回底安全降级`() {
        compose.setContent {
            PocketEnvTheme {
                EditorScrollActions(editor = null)
            }
        }

        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_TOP).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_BOTTOM).performClick()
    }

    @Test
    fun `到位即隐藏的可见性推导`() {
        assertEquals("中间位置两按钮都显示", true to true, scrollButtonsVisible(450f, 900f))
        assertEquals("顶部隐藏回顶", false to true, scrollButtonsVisible(0f, 900f))
        assertEquals("底部隐藏回底", true to false, scrollButtonsVisible(900f, 900f))
        assertEquals("内容不满一屏全部隐藏", false to false, scrollButtonsVisible(0f, 0f))
    }

    @Test
    fun `顶部隐藏回顶 滚到底隐藏回底`() {
        var fakeScroll = 0f
        var fakeMax = 900f
        compose.setContent {
            PocketEnvTheme {
                Box(Modifier.size(200.dp, 400.dp)) {
                    // 伪造垂直滚动容器的语义（编辑器无滚动语义节点时走语义树回退）
                    Box(
                        Modifier
                            .fillMaxSize()
                            .semantics {
                                verticalScrollAxisRange =
                                    ScrollAxisRange(value = { fakeScroll }, maxValue = { fakeMax })
                                scrollBy { _, _ -> true }
                            },
                    )
                    EditorScrollActions(editor = null, modifier = Modifier.align(Alignment.BottomEnd))
                }
            }
        }

        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_TOP).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_BOTTOM).assertExists()

        compose.runOnIdle { fakeScroll = 900f }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_BOTTOM).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_TOP).assertExists()

        compose.runOnIdle { fakeScroll = 450f }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_TOP).assertExists()
        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_BOTTOM).assertExists()
    }
}
