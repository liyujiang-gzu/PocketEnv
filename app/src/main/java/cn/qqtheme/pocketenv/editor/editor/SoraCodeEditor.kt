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
 * <p>语法/配色/字号切换后应整体重建（compose 层用 `key(document.language, preferences)`），
 * 见任务 6 的菜单接线。
 */
@Composable
fun SoraCodeEditor(
    document: EditorDocument,
    preferences: EditorPreferences,
    readOnly: Boolean,
    onDirtyChange: (Boolean) -> Unit,
    onEditorReady: (CodeEditor) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val config = remember(preferences) { preferences.toSoraConfig() }
    val initialText = remember(document) { document.text }
    // 保持最新回调，避免 ContentListener 捕获过期 lambda。
    val latestDirty = rememberUpdatedState(onDirtyChange)
    val context = LocalContext.current

    AndroidView(
        factory = { ctx ->
            CodeEditor(ctx).apply {
                setText(initialText)
                setEditorLanguage(
                    EditorLanguages.newLanguage(document.language, config.enableAutocomplete),
                )
                setColorScheme(SoraThemes.colorSchemeFor(config.colorSchema))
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
                            latestDirty.value(text.toString() != initialText)
                        }

                        override fun afterDelete(
                            content: Content,
                            startLine: Int,
                            startColumn: Int,
                            endLine: Int,
                            endColumn: Int,
                            deletedCharSequence: CharSequence,
                        ) {
                            latestDirty.value(text.toString() != initialText)
                        }
                    },
                )
                onEditorReady(this)
            }
        },
        update = { editor ->
            // 只读与软换行响应偏好变化；语法/配色/字号切换由外部重建（任务 6 接线）。
            editor.setEditable(!readOnly)
            editor.setWordwrap(config.wordWrap)
            editor.setUndoEnabled(true)
        },
        modifier = modifier,
    )
}
