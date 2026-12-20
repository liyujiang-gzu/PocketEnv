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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.shared.ui.TestTags
import io.ma7moud3ly.nemo.model.CodeState
import io.ma7moud3ly.nemo.model.EditorSettings
import io.ma7moud3ly.nemo.model.FindReplaceAction

/** 底部快捷符号：两行、每行八键，顺序即界面从左到右、从上到下。 */
private val SYMBOL_ROWS =
    listOf(
        listOf("/", "-", "_", "=", "`", "'", "\"", ","),
        listOf(";", ":", "<", ">", "()", "[]", "{}", "?"),
    )

/** 成对符号：插入后光标停在两个字符之间。 */
private val PAIRED_SYMBOLS = setOf("()", "[]", "{}")

/**
 * 编辑器底部快捷符号栏：两行八列，点击在光标处插入符号。
 *
 * <p>只读模式下整栏禁用；成对符号插入后光标停在中间，选区非空时替换选区。
 * 视觉沿用终端额外按键的键盒语言：surface 背景、surfaceContainer 键盒、4dp 圆角。
 */
@Composable
internal fun EditorSymbolBar(
    codeState: CodeState,
    settings: EditorSettings,
    modifier: Modifier = Modifier,
) {
    val readOnly = settings.readOnlyState.value
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .testTag(TestTags.EDITOR_SYMBOL_BAR),
    ) {
        SYMBOL_ROWS.forEachIndexed { rowIndex, symbols ->
            SymbolRow(
                rowIndex = rowIndex,
                symbols = symbols,
                readOnly = readOnly,
                onClick = { symbol -> insertSymbol(codeState, symbol) },
            )
        }
    }
}

@Composable
private fun SymbolRow(
    rowIndex: Int,
    symbols: List<String>,
    readOnly: Boolean,
    onClick: (String) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(48.dp)) {
        // 每键至少 48dp：宽度够就平分填满，不够（窄屏/大字号）则横向滚动保证触控目标。
        val needScroll = maxWidth < 48.dp * symbols.size
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (needScroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
        ) {
            symbols.forEachIndexed { column, symbol ->
                val index = rowIndex * symbols.size + column
                Box(
                    modifier =
                        Modifier
                            .then(
                                if (needScroll) {
                                    Modifier.widthIn(min = 48.dp).fillMaxHeight()
                                } else {
                                    Modifier.weight(1f).fillMaxHeight()
                                },
                            ).clip(RoundedCornerShape(4.dp))
                            .clickable(enabled = !readOnly) { onClick(symbol) }
                            .padding(horizontal = 1.dp, vertical = 2.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .testTag(TestTags.editorSymbol(index))
                            .semantics {
                                role = Role.Button
                                if (readOnly) disabled()
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = symbol,
                        style = MaterialTheme.typography.labelMedium,
                        color =
                            if (readOnly) {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 在光标处插入快捷符号；成对符号光标停在中间，有选区时先删除选区再插入。 */
internal fun insertSymbol(
    codeState: CodeState,
    symbol: String,
) {
    val code = codeState.code
    val selection = codeState.selection
    val start = minOf(selection.start, selection.end).coerceIn(0, code.length)
    val end = maxOf(selection.start, selection.end).coerceIn(start, code.length)
    val updated = code.replaceRange(start, end, symbol)
    val cursor = start + if (symbol in PAIRED_SYMBOLS) 1 else symbol.length
    if (start == end) {
        codeState.recordAction(FindReplaceAction.Insert(start, symbol))
    } else {
        // 删除与插入分别入撤销栈：先撤销插入恢复选区内容前的空位，再撤销删除还原原文。
        codeState.recordAction(FindReplaceAction.Delete(start, code.substring(start, end)))
        codeState.recordAction(FindReplaceAction.Insert(start, symbol))
    }
    codeState.updateText(updated, cursor)
}
