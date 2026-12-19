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

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import io.ma7moud3ly.nemo.model.CodeState
import io.ma7moud3ly.nemo.model.EditorSettings
import io.ma7moud3ly.nemo.model.Language
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 编辑器顶栏菜单：开关类选项与只读切换（调节类已移至工具栏，见 [EditorToolbarTest]）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class EditorMenuTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val state = CodeState(initialCode = "val a = 1", language = Language.KOTLIN)

    private fun render(settings: EditorSettings) {
        compose.setContent {
            PocketEnvTheme {
                EditorMenu(codeState = state, settings = settings)
            }
        }
    }

    @Test
    fun 切换缩进参考线() {
        val settings = EditorSettings()
        render(settings)

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_indent_guides)).performClick()

        assertFalse(settings.showIndentGuidesState.value)
    }

    @Test
    fun 只读开关切换会话临时态() {
        val settings = EditorSettings()
        render(settings)

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_read_only)).performClick()

        assertTrue(settings.readOnlyState.value)
    }

    @Test
    fun 菜单只保留开关类不重复工具栏动作() {
        render(EditorSettings())

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()

        // 撤销/重做/字号/缩进调节已移至工具栏，菜单里不应再出现
        compose
            .onAllNodesWithText(context.getString(R.string.editor_tool_undo))
            .assertCountEquals(0)
        compose
            .onAllNodesWithText(context.getString(R.string.editor_tool_font_increase))
            .assertCountEquals(0)
        compose
            .onAllNodesWithText(context.getString(R.string.editor_tool_tab_increase))
            .assertCountEquals(0)
    }
}
