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

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import io.ma7moud3ly.nemo.model.CodeState
import io.ma7moud3ly.nemo.model.EditorSettings

/**
 * 编辑器顶栏菜单：撤销/重做与当前编辑器支持的显示、缩进选项。
 *
 * <p>撤销/重做只作用于文档；其余选项修改后经 [onChanged] 通知调用方持久化。
 */
@Composable
internal fun EditorMenu(
    codeState: CodeState,
    settings: EditorSettings,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag(TestTags.EDITOR_MENU),
        ) {
            Icon(Icons.Default.Tune, contentDescription = stringResource(R.string.editor_menu))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.editor_menu_undo)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null) },
                enabled = codeState.canUndo(),
                onClick = {
                    expanded = false
                    codeState.undo()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.editor_menu_redo)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = null) },
                enabled = codeState.canRedo(),
                onClick = {
                    expanded = false
                    codeState.redo()
                },
            )
            HorizontalDivider()
            ToggleItem(
                label = stringResource(R.string.editor_menu_line_numbers),
                checked = settings.showLineNumbersState.value,
                onToggle = {
                    settings.toggleLinesNumber()
                    expanded = false
                    onChanged()
                },
            )
            ToggleItem(
                label = stringResource(R.string.editor_menu_indent_guides),
                checked = settings.showIndentGuidesState.value,
                onToggle = {
                    settings.toggleIndentGuides()
                    expanded = false
                    onChanged()
                },
            )
            ToggleItem(
                label = stringResource(R.string.editor_menu_autocomplete),
                checked = settings.enableAutocompleteState.value,
                onToggle = {
                    settings.enableAutocompleteState.value = !settings.enableAutocompleteState.value
                    expanded = false
                    onChanged()
                },
            )
            ToggleItem(
                label = stringResource(R.string.editor_menu_spaces),
                checked = !settings.useTabsState.value,
                onToggle = {
                    settings.useTabsState.value = !settings.useTabsState.value
                    expanded = false
                    onChanged()
                },
            )
            ToggleItem(
                label = stringResource(R.string.editor_menu_read_only),
                checked = settings.readOnlyState.value,
                onToggle = {
                    settings.toggleReadOnly()
                    expanded = false
                    onChanged()
                },
            )
            HorizontalDivider()
            StepItem(
                label = stringResource(R.string.editor_menu_font_increase, settings.fontSizeState.value),
                icon = Icons.Default.Add,
                onClick = {
                    settings.zoomIn(1)
                    expanded = false
                    onChanged()
                },
            )
            StepItem(
                label = stringResource(R.string.editor_menu_font_decrease, settings.fontSizeState.value),
                icon = Icons.Default.Remove,
                onClick = {
                    settings.zoomOut(1)
                    expanded = false
                    onChanged()
                },
            )
            StepItem(
                label = stringResource(R.string.editor_menu_tab_increase, settings.tabSizeState.value),
                icon = Icons.Default.Add,
                onClick = {
                    settings.increaseTabSize()
                    expanded = false
                    onChanged()
                },
            )
            StepItem(
                label = stringResource(R.string.editor_menu_tab_decrease, settings.tabSizeState.value),
                icon = Icons.Default.Remove,
                onClick = {
                    settings.decreaseTabSize()
                    expanded = false
                    onChanged()
                },
            )
        }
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

/** 数值加减项，当前值写在文案里，避免额外弹窗。 */
@Composable
private fun StepItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
    )
}
