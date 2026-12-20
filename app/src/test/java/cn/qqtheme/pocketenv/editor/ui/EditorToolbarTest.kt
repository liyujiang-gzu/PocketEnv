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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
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
 * 编辑器工具栏：只读切换、保存、撤销/重做与末尾菜单。
 *
 * <p>字号/缩进调节已收进菜单，见 [EditorMenuTest]。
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

    private fun render(
        settings: EditorSettings,
        canSave: Boolean = false,
        onSave: () -> Unit = {},
    ) {
        compose.setContent {
            PocketEnvTheme {
                EditorToolbar(codeState = state, settings = settings, canSave = canSave, onSave = onSave)
            }
        }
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
    fun 工具栏顺序为只读保存撤销重做菜单() {
        render(EditorSettings())

        val readOnly = compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).getBoundsInRoot()
        val save = compose.onNodeWithTag(TestTags.EDITOR_SAVE).getBoundsInRoot()
        val undo = compose.onNodeWithTag(TestTags.EDITOR_TOOL_UNDO).getBoundsInRoot()
        val redo = compose.onNodeWithTag(TestTags.EDITOR_TOOL_REDO).getBoundsInRoot()
        val menu = compose.onNodeWithTag(TestTags.EDITOR_MENU).getBoundsInRoot()

        assertTrue("只读应在第一位", readOnly.left < save.left)
        assertTrue("保存在撤销之前", save.left < undo.left)
        assertTrue("撤销在重做之前", undo.left < redo.left)
        assertTrue("菜单应在最后", redo.left < menu.left)
    }

    @Test
    fun 保存与菜单显示文字且菜单贴右边缘() {
        render(EditorSettings())

        compose.onNodeWithText(context.getString(R.string.editor_save)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.editor_menu)).assertIsDisplayed()
        val toolbar = compose.onNodeWithTag(TestTags.EDITOR_TOOLBAR).getBoundsInRoot()
        val redo = compose.onNodeWithTag(TestTags.EDITOR_TOOL_REDO).getBoundsInRoot()
        val menu = compose.onNodeWithTag(TestTags.EDITOR_MENU).getBoundsInRoot()

        assertTrue("菜单应贴工具栏右缘", toolbar.right - menu.right <= 8.dp)
        assertTrue("菜单与前置动作之间应留出权重空白", menu.left - redo.right > 20.dp)
    }

    @Test
    fun 不可保存时保存按钮置灰() {
        render(EditorSettings(), canSave = false)

        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsNotEnabled()
    }

    @Test
    fun 可保存时点击触发保存() {
        var saves = 0
        render(EditorSettings(), canSave = true, onSave = { saves++ })

        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsEnabled().performClick()

        assertEquals(1, saves)
    }

    @Test
    fun 只读切换往返() {
        // 编辑器页每次打开默认只读（toSettings(readOnly = true)）
        val settings = EditorSettings(readOnly = true)
        render(settings)
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).assertExists()

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).performClick()
        assertFalse(settings.readOnlyState.value)

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).performClick()
        assertTrue(settings.readOnlyState.value)
    }

    @Test
    fun 工具栏不再重复字号与缩进调节() {
        // 字号/缩进已收进菜单：工具栏只保留只读、保存、撤销/重做与菜单
        render(EditorSettings())

        compose.onNodeWithText(context.getString(R.string.editor_tool_undo)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.editor_tool_redo)).assertIsDisplayed()
        compose
            .onAllNodesWithText(context.getString(R.string.editor_tool_font_increase))
            .assertCountEquals(0)
        compose
            .onAllNodesWithText(context.getString(R.string.editor_tool_tab_increase))
            .assertCountEquals(0)
    }
}
