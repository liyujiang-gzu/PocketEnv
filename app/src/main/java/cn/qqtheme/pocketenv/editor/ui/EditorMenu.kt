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

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.AnchoredDropdownMenu
import io.ma7moud3ly.nemo.model.CodeState
import io.ma7moud3ly.nemo.model.EditorSettings

/**
 * 编辑器顶栏菜单：只保留开关类选项（行号、缩进参考线、自动补全、空格缩进、只读模式）。
 *
 * <p>撤销/重做与字号/缩进调节已移至标题栏下方工具栏（[EditorToolbar]）；
 * 开关直接改 [settings]，由调用方观察设置变化后落盘。
 */
@Composable
internal fun EditorMenu(
    codeState: CodeState,
    settings: EditorSettings,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    AnchoredDropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false },
        modifier = modifier,
        anchor = {
            IconButton(
                onClick = { expanded = true },
                modifier = Modifier.testTag(TestTags.EDITOR_MENU),
            ) {
                Icon(Icons.Default.Tune, contentDescription = stringResource(R.string.editor_menu))
            }
        },
    ) {
        ToggleItem(
            label = stringResource(R.string.editor_menu_line_numbers),
            checked = settings.showLineNumbersState.value,
            onToggle = {
                settings.toggleLinesNumber()
                expanded = false
            },
        )
        ToggleItem(
            label = stringResource(R.string.editor_menu_indent_guides),
            checked = settings.showIndentGuidesState.value,
            onToggle = {
                settings.toggleIndentGuides()
                expanded = false
            },
        )
        ToggleItem(
            label = stringResource(R.string.editor_menu_autocomplete),
            checked = settings.enableAutocompleteState.value,
            onToggle = {
                settings.enableAutocompleteState.value = !settings.enableAutocompleteState.value
                expanded = false
            },
        )
        ToggleItem(
            label = stringResource(R.string.editor_menu_spaces),
            checked = !settings.useTabsState.value,
            onToggle = {
                settings.useTabsState.value = !settings.useTabsState.value
                expanded = false
            },
        )
        ToggleItem(
            label = stringResource(R.string.editor_menu_read_only),
            checked = settings.readOnlyState.value,
            onToggle = {
                settings.toggleReadOnly()
                expanded = false
            },
        )
    }
}

/** 带勾选标记的开关项；[selected] 供无障碍与测试识别当前状态。 */
@Composable
private fun ToggleItem(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        trailingIcon = { if (checked) Icon(Icons.Default.Check, contentDescription = null) },
        onClick = onToggle,
        modifier = Modifier.semantics { selected = checked },
    )
}
