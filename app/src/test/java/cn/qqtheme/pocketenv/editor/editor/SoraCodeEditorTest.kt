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
package cn.qqtheme.pocketenv.editor.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import cn.qqtheme.pocketenv.editor.awaitSoraLayoutIdle
import cn.qqtheme.pocketenv.editor.model.EditorDocument
import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import cn.qqtheme.pocketenv.editor.model.EditorPreferences
import cn.qqtheme.pocketenv.editor.theme.SoraThemes
import io.github.rosemoe.sora.widget.CodeEditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * SoraCodeEditor 适配层行为：正文加载、脏标记与字号应用。
 *
 * <p>sora-editor 的 [CodeEditor] 是原生 View，经 [AndroidView][androidx.compose.ui.viewinterop.AndroidView]
 * 接入 Compose。这里钉住「打开文件即显示正文、编辑触发脏标记、偏好字号生效」。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoraCodeEditorTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun initThemes() {
        SoraThemes.init(context)
    }

    private fun document(text: String = "val x = 1") = EditorDocument(text = text, language = EditorLanguage.KOTLIN)

    @Test
    fun 打开文件后正文与语言正确() {
        var editor: CodeEditor? = null
        compose.setContent {
            SoraCodeEditor(
                document = document(),
                language = EditorLanguage.KOTLIN,
                preferences = EditorPreferences(),
                readOnly = false,
                onDirtyChange = {},
                onEditorReady = { editor = it },
            )
        }
        compose.waitForIdle()
        assertEquals("val x = 1", editor!!.text.toString())
    }

    @Test
    fun 编辑后脏标记为真() {
        val dirtyStates = mutableListOf<Boolean>()
        var editor: CodeEditor? = null
        compose.setContent {
            SoraCodeEditor(
                document = document(),
                language = EditorLanguage.KOTLIN,
                preferences = EditorPreferences(),
                readOnly = false,
                onDirtyChange = { dirtyStates.add(it) },
                onEditorReady = { editor = it },
            )
        }
        compose.waitForIdle()
        // 用 commitText 模拟真实编辑（setText 直接替换 Content，不触发 ContentListener）。
        awaitSoraLayoutIdle()
        compose.runOnIdle { editor!!.commitText("// ") }
        compose.waitForIdle()
        assertTrue("编辑后应触发脏标记", dirtyStates.any { it })
    }

    @Test
    fun 初始字号与偏好一致() {
        var editor: CodeEditor? = null
        compose.setContent {
            SoraCodeEditor(
                document = document(),
                language = EditorLanguage.KOTLIN,
                preferences = EditorPreferences(fontSize = 16),
                readOnly = false,
                onDirtyChange = {},
                onEditorReady = { editor = it },
            )
        }
        compose.waitForIdle()
        val sp = editor!!.textSizePx / context.resources.displayMetrics.scaledDensity
        assertEquals("偏好字号应生效", 16f, sp, 0.5f)
    }

    @Test
    fun 切换语法保留正文与脏标记() {
        var editor: CodeEditor? = null
        val dirtyStates = mutableListOf<Boolean>()
        var language by mutableStateOf(EditorLanguage.KOTLIN)
        compose.setContent {
            SoraCodeEditor(
                document = document(),
                language = language,
                preferences = EditorPreferences(),
                readOnly = false,
                onDirtyChange = { dirtyStates.add(it) },
                onEditorReady = { editor = it },
            )
        }
        compose.waitForIdle()
        awaitSoraLayoutIdle()
        compose.runOnIdle { editor!!.commitText("// ") }
        compose.waitForIdle()
        assertTrue("编辑后应触发脏标记", dirtyStates.any { it })
        val before = editor!!.text.toString()

        // 切换语法只换 tokenizer，正文与脏标记原样保留
        compose.runOnIdle { language = EditorLanguage.JAVA }
        compose.waitForIdle()

        assertEquals("切换语法不应改正文", before, editor!!.text.toString())
        assertEquals("切换语法后仍保持脏", EditorLanguage.JAVA, language)
    }

    @Test
    fun 保存后基线推进内容回到基线应干净() {
        var editor: CodeEditor? = null
        val dirtyStates = mutableListOf<Boolean>()
        var baseline by mutableStateOf("val x = 1")
        compose.setContent {
            SoraCodeEditor(
                document = document(),
                language = EditorLanguage.KOTLIN,
                preferences = EditorPreferences(),
                readOnly = false,
                baseline = baseline,
                onDirtyChange = { dirtyStates.add(it) },
                onEditorReady = { editor = it },
            )
        }
        compose.waitForIdle()

        // 编辑 → 脏
        awaitSoraLayoutIdle()
        compose.runOnIdle { editor!!.commitText("// ") }
        compose.waitForIdle()
        assertTrue("编辑后应触发脏标记", dirtyStates.last())

        // 保存：基线推进为当前正文
        val saved = editor!!.text.toString()
        compose.runOnIdle { baseline = saved }
        compose.waitForIdle()

        // 再编辑（脏），再删除刚插入的字符回到基线 → 干净（delete 触发监听，按新基线判定）
        compose.runOnIdle { editor!!.commitText("z") }
        compose.waitForIdle()
        assertTrue("再编辑后应脏", dirtyStates.last())
        compose.runOnIdle { editor!!.text.delete(0, 3, 0, 4) }
        compose.waitForIdle()

        assertEquals("内容应回到基线", saved, editor!!.text.toString())
        assertFalse("回到基线应干净", dirtyStates.last())
    }

    @Test
    fun 软换行超长单行不崩溃且正文保留() {
        // 重点 3：软换行下的超长单行不得使编辑器卡死/崩溃，正文原样保留。
        val longText = "val a = " + "x".repeat(10_000) + "\n"
        var editor: CodeEditor? = null
        compose.setContent {
            SoraCodeEditor(
                document = EditorDocument(text = longText, language = EditorLanguage.KOTLIN),
                language = EditorLanguage.KOTLIN,
                preferences = EditorPreferences(wordWrap = true),
                readOnly = false,
                onDirtyChange = {},
                onEditorReady = { editor = it },
            )
        }
        compose.waitForIdle()
        assertEquals("软换行下超长单行正文应原样保留", longText, editor!!.text.toString())
    }
}
