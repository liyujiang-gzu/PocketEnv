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

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 底部滚动捷径：增量计算，以及缺少滚动语义节点时的点击降级。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditorScrollActionsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `回顶回底的滚动增量`() {
        assertEquals(-120f, scrollDeltaTo(current = 120f, max = 900f, toEnd = false), 0f)
        assertEquals(780f, scrollDeltaTo(current = 120f, max = 900f, toEnd = true), 0f)
        assertEquals(0f, scrollDeltaTo(current = 0f, max = 0f, toEnd = true), 0f)
        assertEquals(0f, scrollDeltaTo(current = 0f, max = 0f, toEnd = false), 0f)
    }

    @Test
    fun `回顶回底竖排`() {
        compose.setContent {
            PocketEnvTheme {
                EditorScrollActions()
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
                EditorScrollActions()
            }
        }

        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_TOP).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_BOTTOM).performClick()
    }
}
