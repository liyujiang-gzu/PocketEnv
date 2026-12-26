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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import cn.qqtheme.pocketenv.shared.ui.TestTags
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

/** 编辑器底部快捷符号栏：两行八列顺序、sora 光标插入与选区替换、只读禁用。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class EditorSymbolBarTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    private fun newEditor(text: String = "val a = 1"): CodeEditor = CodeEditor(context).apply { setText(text) }

    private fun render(
        editor: CodeEditor? = null,
        readOnly: Boolean = false,
    ) {
        compose.setContent {
            PocketEnvTheme {
                EditorSymbolBar(editor = editor, readOnly = readOnly)
            }
        }
    }

    @Test
    fun 两行八键按约定顺序展示() {
        render()

        val expected =
            listOf(
                "/",
                "-",
                "_",
                "=",
                "`",
                "'",
                "\"",
                ",",
                ";",
                ":",
                "<",
                ">",
                "()",
                "[]",
                "{}",
                "#",
            )
        expected.forEachIndexed { index, symbol ->
            compose.onNodeWithTag(TestTags.editorSymbol(index)).assertTextEquals(symbol)
        }

        val firstRowTop = compose.onNodeWithTag(TestTags.editorSymbol(0)).getBoundsInRoot().top
        for (index in 1..7) {
            assertEquals(
                "第一行第 ${index + 1} 键应与首键同高",
                firstRowTop.value,
                compose
                    .onNodeWithTag(TestTags.editorSymbol(index))
                    .getBoundsInRoot()
                    .top.value,
                0.5f,
            )
        }
        val secondRowTop = compose.onNodeWithTag(TestTags.editorSymbol(8)).getBoundsInRoot().top
        assertTrue("第二行应位于第一行下方", secondRowTop > firstRowTop)
        for (index in 9..15) {
            assertEquals(
                "第二行第 ${index - 7} 键应与首键同高",
                secondRowTop.value,
                compose
                    .onNodeWithTag(TestTags.editorSymbol(index))
                    .getBoundsInRoot()
                    .top.value,
                0.5f,
            )
        }
    }

    @Test
    fun 光标处插入单个符号() {
        val editor = newEditor().apply { setSelection(0, 3) }
        render(editor)

        compose.onNodeWithTag(TestTags.editorSymbol(0)).performClick()

        assertEquals("val/ a = 1", editor.text.toString())
        assertEquals("单个符号光标停在插入点之后", 0, editor.cursor.leftLine)
        assertEquals(4, editor.cursor.leftColumn)
    }

    @Test
    fun 成对符号光标停在中间并可继续输入() {
        val editor = newEditor().apply { setSelection(0, 3) }
        render(editor)

        compose.onNodeWithTag(TestTags.editorSymbol(12)).performClick()
        assertEquals("val() a = 1", editor.text.toString())
        assertEquals("成对符号光标应停在中间", 4, editor.cursor.leftColumn)

        compose.onNodeWithTag(TestTags.editorSymbol(2)).performClick()
        assertEquals("val(_) a = 1", editor.text.toString())
        assertEquals(5, editor.cursor.leftColumn)
    }

    @Test
    fun 选中文本后点击符号替换选区() {
        val editor = newEditor().apply { setSelectionRegion(0, 0, 0, 3) }
        render(editor)

        compose.onNodeWithTag(TestTags.editorSymbol(1)).performClick()

        assertEquals("- a = 1", editor.text.toString())
        assertEquals("替换后光标停在插入点之后", 1, editor.cursor.leftColumn)
    }

    @Test
    fun 只读模式禁用并在切回编辑后恢复() {
        val editor = newEditor()
        var readOnly by mutableStateOf(true)
        compose.setContent {
            PocketEnvTheme {
                EditorSymbolBar(editor = editor, readOnly = readOnly)
            }
        }

        for (index in 0 until 16) {
            compose.onNodeWithTag(TestTags.editorSymbol(index)).assertIsNotEnabled()
        }

        compose.runOnIdle { readOnly = false }
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.editorSymbol(0)).assertIsEnabled().performClick()
        assertEquals("/val a = 1", editor.text.toString())
    }
}
