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

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.input.TextFieldValue
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import io.ma7moud3ly.nemo.InternalNemoApi
import io.ma7moud3ly.nemo.model.CodeState
import io.ma7moud3ly.nemo.model.EditorSettings
import io.ma7moud3ly.nemo.model.Language
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 编辑器工具栏：撤销/重做可用性、字号与缩进调节、只读切换。
 *
 * <p>限定 411dp 真机宽度：后段按钮可横向滚动触达，验证窄屏路径。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
// handleTextChange 是 nemo 的内部输入入口，测试用它模拟一次真实编辑以产生撤销记录。
@OptIn(InternalNemoApi::class)
class EditorToolbarTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val state = CodeState(initialCode = "val a = 1", language = Language.KOTLIN)

    private fun render(settings: EditorSettings) {
        compose.setContent {
            PocketEnvTheme {
                EditorToolbar(codeState = state, settings = settings)
            }
        }
    }

    /** 只读切换在行尾，窄屏下先滚到可见再点。 */
    private fun scrollToReadOnly() {
        compose
            .onNodeWithTag(TestTags.EDITOR_TOOLBAR)
            .performScrollToNode(hasTestTag(TestTags.EDITOR_TOOL_READ_ONLY))
    }

    /** 缩进减按钮靠后，窄屏下先滚到可见再点。 */
    private fun scrollToTabDecrease() {
        compose
            .onNodeWithTag(TestTags.EDITOR_TOOLBAR)
            .performScrollToNode(hasTestTag(TestTags.EDITOR_TOOL_TAB_DECREASE))
    }

    @Test
    fun 未编辑时撤销与重做置灰() {
        render(EditorSettings())

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_UNDO).assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_REDO).assertIsNotEnabled()
    }

    @Test
    fun 渲染后编辑撤销即时解禁() {
        render(EditorSettings())
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_UNDO).assertIsNotEnabled()

        // canUndo 基于普通列表；工具栏靠读取快照文本触发重组，编辑后必须无需重开菜单即解禁
        state.handleTextChange(TextFieldValue("val a = 12"))
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_UNDO).assertIsEnabled()
    }

    @Test
    fun 编辑后撤销恢复原文() {
        state.handleTextChange(TextFieldValue("val a = 12"))
        render(EditorSettings())

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_UNDO).assertIsEnabled().performClick()

        assertEquals("val a = 1", state.code)
    }

    @Test
    fun 删空文档后撤销仍可用() {
        // 全选删除后文档为空，但撤销栈仍有历史；可用性不得以「文档非空」为门
        state.handleTextChange(TextFieldValue(""))
        render(EditorSettings())

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_UNDO).assertIsEnabled()
    }

    @Test
    fun 撤销后可重做恢复编辑() {
        state.handleTextChange(TextFieldValue("val a = 12"))
        state.undo()
        render(EditorSettings())

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_REDO).assertIsEnabled().performClick()

        assertEquals("val a = 12", state.code)
    }

    @Test
    fun 字号加减落在构造区间() {
        val settings = EditorSettings(fontSize = 13)
        render(settings)

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_FONT_INCREASE).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_FONT_INCREASE).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_FONT_DECREASE).performClick()

        assertEquals(14, settings.fontSizeState.value)
    }

    @Test
    fun 缩进加减落在构造区间() {
        val settings = EditorSettings(tabSize = 4)
        render(settings)

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_TAB_INCREASE).performClick()
        scrollToTabDecrease()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_TAB_DECREASE).performClick()
        scrollToTabDecrease()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_TAB_DECREASE).performClick()

        assertEquals(3, settings.tabSizeState.value)
    }

    @Test
    fun 只读切换往返() {
        // 编辑器页每次打开默认只读（toSettings(readOnly = true)）
        val settings = EditorSettings(readOnly = true)
        render(settings)
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).assertExists()

        scrollToReadOnly()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).performClick()
        assertFalse(settings.readOnlyState.value)

        scrollToReadOnly()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).performClick()
        assertTrue(settings.readOnlyState.value)
    }

    @Test
    fun 工具栏各动作文字标签齐全() {
        // 图标带 contentDescription = null（避免 TalkBack 与文字重复播报），语义树不可断言，
        // 属编译期保障；此处回归的是「图标+文字」需求里的文字半边与动作齐全性。
        render(EditorSettings(readOnly = true))

        // 文字标签全部存在（前四个在窄屏首屏内可见）
        compose.onNodeWithText(context.getString(R.string.editor_tool_undo)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.editor_tool_redo)).assertIsDisplayed()
        compose
            .onNodeWithText(context.getString(R.string.editor_tool_font_increase))
            .assertIsDisplayed()
        compose
            .onNodeWithText(context.getString(R.string.editor_tool_font_decrease))
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.editor_tool_tab_increase)).assertExists()
        compose.onNodeWithText(context.getString(R.string.editor_tool_tab_decrease)).assertExists()
        compose.onNodeWithText(context.getString(R.string.editor_tool_read_only)).assertExists()
    }
}
