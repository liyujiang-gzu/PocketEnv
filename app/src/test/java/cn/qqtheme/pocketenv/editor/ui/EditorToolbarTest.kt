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

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.editor.awaitSoraLayoutIdle
import cn.qqtheme.pocketenv.editor.model.EditorPreferences
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import io.github.rosemoe.sora.widget.CodeEditor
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
 * 编辑工具栏：只读切换、保存、sora 撤销/重做与菜单顺序。
 *
 * <p>撤销/重做直接驱动 sora [CodeEditor]；[revision] 触发重组以刷新 canUndo/canRedo
 * （sora 撤销栈非 Compose 状态，由页面在内容变化时自增修订号）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class EditorToolbarTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    /** 建一个完成 measure/layout 的编辑器：sora 的行布局需先测量，commitText 才不越界。 */
    private fun laidOutEditor(text: String): CodeEditor {
        val editor = CodeEditor(context).apply { setText(text) }
        val width = 1080
        val height = 2000
        editor.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        editor.layout(0, 0, width, height)
        // sora 行布局测量在后台线程池异步完成，等其空闲再允许 commitText，避免偶发越界。
        awaitSoraLayoutIdle()
        return editor
    }

    private fun render(
        editor: CodeEditor? = null,
        readOnly: Boolean = false,
        onReadOnlyChange: (Boolean) -> Unit = {},
        canSave: Boolean = false,
        onSave: () -> Unit = {},
        revision: Int = 0,
        onPreferencesChange: (EditorPreferences) -> Unit = {},
    ) {
        compose.setContent {
            PocketEnvTheme {
                EditorToolbar(
                    editor = editor,
                    readOnly = readOnly,
                    onReadOnlyChange = onReadOnlyChange,
                    canSave = canSave,
                    onSave = onSave,
                    revision = revision,
                    preferences = EditorPreferences(),
                    onPreferencesChange = onPreferencesChange,
                )
            }
        }
    }

    @Test
    fun 未编辑时撤销与重做置灰() {
        render()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_UNDO).assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_REDO).assertIsNotEnabled()
    }

    @Test
    fun 编辑后撤销恢复原文() {
        val editor = laidOutEditor("val a = 1")
        editor.commitText("// ")
        render(editor = editor, revision = 1)

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_UNDO).assertIsEnabled().performClick()
        assertEquals("val a = 1", editor.text.toString())
    }

    @Test
    fun 撤销后可重做恢复编辑() {
        val editor = laidOutEditor("val a = 1")
        editor.commitText("// ")
        editor.undo()
        render(editor = editor, revision = 2)

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_REDO).assertIsEnabled().performClick()
        // commitText 在光标 (0,0) 处插入，故重做后为 `// val a = 1`
        assertEquals("// val a = 1", editor.text.toString())
    }

    @Test
    fun 工具栏顺序为只读保存撤销重做菜单() {
        render()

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
        render()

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
        render(canSave = false)
        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsNotEnabled()
    }

    @Test
    fun 可保存时点击触发保存() {
        var saves = 0
        render(canSave = true, onSave = { saves++ })
        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsEnabled().performClick()
        assertEquals(1, saves)
    }

    @Test
    fun 只读切换往返() {
        var readOnly by mutableStateOf(true)
        compose.setContent {
            PocketEnvTheme {
                EditorToolbar(
                    editor = null,
                    readOnly = readOnly,
                    onReadOnlyChange = { readOnly = it },
                    canSave = false,
                    onSave = {},
                    revision = 0,
                    preferences = EditorPreferences(),
                    onPreferencesChange = {},
                )
            }
        }

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).assertIsSelected()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).performClick()
        compose.waitForIdle()
        assertFalse(readOnly)
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).assertIsNotSelected()
    }
}
