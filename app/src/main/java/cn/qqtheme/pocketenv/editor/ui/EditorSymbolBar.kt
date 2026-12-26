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
import io.github.rosemoe.sora.widget.CodeEditor

/** 底部快捷符号：两行、每行八键，顺序即界面从左到右、从上到下。 */
private val SYMBOL_ROWS =
    listOf(
        listOf("/", "-", "_", "=", "`", "'", "\"", ","),
        listOf(";", ":", "<", ">", "()", "[]", "{}", "#"),
    )

/** 成对符号：插入后光标停在两个字符之间。 */
private val PAIRED_SYMBOLS = setOf("()", "[]", "{}")

/** 符号栏高度（两行按钮）。 */
private val SymbolBarHeight = 48.dp

/** 单个符号键最小触控宽度：窄屏不足时整行横向滚动。 */
private val MinSymbolKeyWidth = 48.dp

/**
 * 编辑器底部快捷符号栏：两行八列，点击在光标处插入符号。
 *
 * <p>只读模式下整栏禁用；成对符号插入后光标停在中间，选区非空时替换选区。
 * 视觉沿用终端额外按键的键盒语言：surface 背景、surfaceContainer 键盒、4dp 圆角。
 */
@Composable
internal fun EditorSymbolBar(
    editor: CodeEditor?,
    readOnly: Boolean,
    modifier: Modifier = Modifier,
) {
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
                onClick = { symbol -> editor?.let { insertSymbol(it, symbol) } },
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
    BoxWithConstraints(Modifier.fillMaxWidth().height(SymbolBarHeight)) {
        // 每键至少最小宽度：宽度够就平分填满，不够（窄屏/大字号）则横向滚动保证触控目标。
        val needScroll = maxWidth < MinSymbolKeyWidth * symbols.size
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
                                    Modifier.widthIn(min = MinSymbolKeyWidth).fillMaxHeight()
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

/**
 * 在 sora 编辑器光标处插入快捷符号；成对符号光标停在中间，有选区时先替换选区再插入。
 * 直接操作 [CodeEditor.text]，走 ContentListener 触发脏标记。
 * Content 的插入/替换接口以（行, 列）定位：用光标左右端行列坐标，避免按扁平索引换算。
 */
internal fun insertSymbol(
    editor: CodeEditor,
    symbol: String,
) {
    val cursor = editor.cursor
    val startLine = cursor.leftLine
    val startColumn = cursor.leftColumn
    if (cursor.isSelected) {
        editor.text.replace(startLine, startColumn, cursor.rightLine, cursor.rightColumn, symbol)
    } else {
        editor.text.insert(startLine, startColumn, symbol)
    }
    val newColumn = startColumn + if (symbol in PAIRED_SYMBOLS) 1 else symbol.length
    editor.setSelection(startLine, newColumn)
}
