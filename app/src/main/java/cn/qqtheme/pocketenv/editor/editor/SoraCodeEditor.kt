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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import cn.qqtheme.pocketenv.editor.language.EditorLanguages
import cn.qqtheme.pocketenv.editor.model.EditorDocument
import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import cn.qqtheme.pocketenv.editor.model.EditorPreferences
import cn.qqtheme.pocketenv.editor.model.toSoraConfig
import cn.qqtheme.pocketenv.editor.theme.SoraThemes
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.text.ContentListener
import io.github.rosemoe.sora.widget.CodeEditor

/**
 * sora-editor 的 Compose 适配层：把 [CodeEditor]（原生 View）接入 Compose 树。
 *
 * <p>职责：初始化正文/语法/配色/字号/制表符/行号/缩进高亮/只读/软换行，挂 sora 内置
 * 双指缩放（[CodeEditor.setScaleTextSizes] clamp 8..50），并监听内容变化回调脏标记。
 * 工具栏撤销/重做/滚动/插入等交互经 [onEditorReady] 拿到的 [CodeEditor] 实例由 UI 层驱动。
 *
 * <p>语法/配色切换只替换 tokenizer/配色（[CodeEditor.setEditorLanguage]/
 * [CodeEditor.setColorScheme]），不重建编辑器，正文与脏标记原样保留。
 */
@Composable
fun SoraCodeEditor(
    document: EditorDocument,
    language: EditorLanguage,
    preferences: EditorPreferences,
    readOnly: Boolean,
    onDirtyChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    baseline: String = document.text,
    onEditorReady: (CodeEditor) -> Unit = {},
) {
    val config = remember(preferences) { preferences.toSoraConfig() }
    // 语法/配色实例稳定：仅当 language/colorSchema 变化时重建，避免每次重组重复 setEditorLanguage。
    val targetLanguage =
        remember(language, config.enableAutocomplete) {
            EditorLanguages.newLanguage(language, config.enableAutocomplete)
        }
    val targetScheme = remember(config.colorSchema) { SoraThemes.colorSchemeFor(config.colorSchema) }
    val initialText = remember(document) { document.text }
    // 保持最新回调与基线，避免 ContentListener 捕获过期 lambda。
    // 基线是「最后加载/保存的干净正文」：保存后页面更新 baseline，脏标记随之归零。
    val latestDirty = rememberUpdatedState(onDirtyChange)
    val latestBaseline = rememberUpdatedState(baseline)
    val context = LocalContext.current

    AndroidView(
        factory = { ctx ->
            CodeEditor(ctx).apply {
                setText(initialText)
                setEditorLanguage(targetLanguage)
                setColorScheme(targetScheme)
                setTextSize(config.fontSizeSp)
                setTabWidth(config.tabSize)
                setLineNumberEnabled(config.showLineNumbers)
                setHighlightCurrentLine(true)
                setEditable(!readOnly)
                setWordwrap(config.wordWrap)
                setUndoEnabled(true)
                // 双指缩放 clamp 8..50（sora 内置，EditorTouchEventHandler 内收敛）。
                val scaledDensity = ctx.resources.displayMetrics.scaledDensity
                setScaleTextSizes(
                    EditorPreferences.MIN_FONT_SIZE * scaledDensity,
                    EditorPreferences.MAX_FONT_SIZE * scaledDensity,
                )
                // 脏标记：内容与初始正文不一致即 dirty。注册在 setText 之后，加载本身不算脏。
                text.addContentListener(
                    object : ContentListener {
                        override fun beforeReplace(content: Content) = Unit

                        override fun afterInsert(
                            content: Content,
                            startLine: Int,
                            startColumn: Int,
                            endLine: Int,
                            endColumn: Int,
                            insertedCharSequence: CharSequence,
                        ) {
                            latestDirty.value(text.toString() != latestBaseline.value)
                        }

                        override fun afterDelete(
                            content: Content,
                            startLine: Int,
                            startColumn: Int,
                            endLine: Int,
                            endColumn: Int,
                            deletedCharSequence: CharSequence,
                        ) {
                            latestDirty.value(text.toString() != latestBaseline.value)
                        }
                    },
                )
                onEditorReady(this)
            }
        },
        update = { editor ->
            // 只读/软换行/字号/制表符/行号/语法/配色响应偏好与语言变化；正文与脏标记原样保留。
            editor.setEditable(!readOnly)
            editor.setWordwrap(config.wordWrap)
            editor.setTextSize(config.fontSizeSp)
            editor.setTabWidth(config.tabSize)
            editor.setLineNumberEnabled(config.showLineNumbers)
            editor.setUndoEnabled(true)
            if (editor.editorLanguage !== targetLanguage) editor.setEditorLanguage(targetLanguage)
            if (editor.colorScheme !== targetScheme) editor.setColorScheme(targetScheme)
        },
        modifier = modifier,
    )
}
