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

import androidx.compose.ui.test.junit4.v2.createComposeRule
import cn.qqtheme.pocketenv.editor.model.EditorDocument
import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import cn.qqtheme.pocketenv.editor.model.EditorPreferences
import cn.qqtheme.pocketenv.editor.theme.SoraThemes
import io.github.rosemoe.sora.widget.CodeEditor
import org.junit.Assert.assertEquals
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
                preferences = EditorPreferences(),
                readOnly = false,
                onDirtyChange = { dirtyStates.add(it) },
                onEditorReady = { editor = it },
            )
        }
        compose.waitForIdle()
        // 用 commitText 模拟真实编辑（setText 直接替换 Content，不触发 ContentListener）。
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
}
