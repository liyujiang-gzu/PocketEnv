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
package cn.qqtheme.pocketenv.shared.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitFileStatus
import cn.qqtheme.pocketenv.shared.model.GitOpsTree
import cn.qqtheme.pocketenv.shared.state.ChangeSetMode
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning

@Composable
fun PocketDialog(
    state: DialogState,
    onEvent: (DialogEvent) -> Unit,
) {
    when (state) {
        is DialogState.Confirm -> ConfirmDialog(state, onEvent)
        is DialogState.Input -> InputDialog(state, onEvent)
        is DialogState.Choose -> ChooseDialog(state, onEvent)
        is DialogState.ChangeSet -> ChangeSetDialog(state, onEvent)
        is DialogState.MultiSelect -> MultiSelectDialog(state, onEvent)
        is DialogState.BrowserConfig -> BrowserConfigDialog(state, onEvent)
        is DialogState.Form -> FormDialog(state, onEvent)
        is DialogState.Output -> OutputDialog(state, onEvent)
        is DialogState.Consent -> ConsentDialog(state, onEvent)
        is DialogState.CredentialsList -> CredentialsListDialog(state, onEvent)
        is DialogState.GitLogList -> GitLogListDialog(state, onEvent)
        is DialogState.RestoreCopies -> RestoreCopiesDialog(state, onEvent)
        is DialogState.RestoreBackups -> RestoreBackupsDialog(state, onEvent)
        is DialogState.LocalBackups -> LocalBackupsDialog(state, onEvent)
    }
}

@Composable
private fun ConfirmDialog(
    state: DialogState.Confirm,
    onEvent: (DialogEvent) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = { Text(state.message) },
        confirmButton = {
            TextButton(onClick = { onEvent(DialogEvent.ConfirmPressed) }, modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM)) {
                Text(
                    state.confirmLabel,
                    color =
                        when {
                            state.danger -> MaterialTheme.colorScheme.error
                            state.warning -> LocalPocketWarning.current
                            else -> MaterialTheme.colorScheme.primary
                        },
                )
            }
        },
        dismissButton = {
            state.dismissLabel?.let { label ->
                DialogDismissButton(onDismiss = { onEvent(DialogEvent.Dismiss) }, label = label)
            }
        },
    )
}

@Composable
private fun InputDialog(
    state: DialogState.Input,
    onEvent: (DialogEvent) -> Unit,
) {
    var value by rememberSaveable(state.initial) { mutableStateOf(state.initial) }
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            Column(Modifier.imePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PocketTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = state.label,
                    placeholder = state.hint,
                    isError = state.error != null,
                    trailingIcon = { ClearInputIcon(value, onClear = { value = "" }) },
                    modifier = Modifier.fillMaxWidth().testTag(TestTags.DIALOG_INPUT),
                )
                state.error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(DialogEvent.InputSubmitted(value)) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) { Text(state.confirmLabel) }
        },
        dismissButton = { DialogDismissButton(onDismiss = { onEvent(DialogEvent.Dismiss) }) },
    )
}

@Composable
private fun ChooseDialog(
    state: DialogState.Choose,
    onEvent: (DialogEvent) -> Unit,
) {
    var selected by rememberSaveable(state.selected) { mutableIntStateOf(state.selected) }
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                state.message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                state.options.forEachIndexed { index, option ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .testTag(TestTags.dialogItem(index))
                                .clickable { selected = index },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected == index, onClick = { selected = index })
                        Text(option, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(DialogEvent.Picked(selected)) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) {
                Text(
                    state.confirmLabel
                        ?: stringResource(R.string.dialog_ok),
                )
            }
        },
        dismissButton = { DialogDismissButton(onDismiss = { onEvent(DialogEvent.Dismiss) }) },
    )
}

@Composable
private fun CheckboxChoiceRow(
    checked: Boolean,
    label: String,
    tag: String,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag(tag).clickable(onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}

/** 多选弹窗里的未安装项：下载图标 + 文案，点击整行发起下载（不参与勾选）。 */
@Composable
private fun DownloadChoiceRow(
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag(tag).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.Download,
            contentDescription = stringResource(R.string.dialog_download),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}

/** 变更条目均可查看差异：未跟踪与空文件比较；忽略项不进入变更列表。 */
private fun isDiffable(status: Char): Boolean = status != '!'

/** Git 变更情况弹窗：可勾选带状态文件树 + 提交/舍弃单选 + 条件提交消息。 */
@Composable
private fun ChangeSetDialog(
    state: DialogState.ChangeSet,
    onEvent: (DialogEvent) -> Unit,
) {
    val kindById = state.entries.associate { it.id to it.kind }
    val tree =
        remember(state.entries) {
            GitOpsTree.compact(
                GitOpsTree.buildTree(
                    state.entries.map { it.id },
                    state.entries.associate { it.id to GitFileStatus(marker = it.status) },
                ),
            )
        }
    var selected by rememberSaveable(state.initialSelected) { mutableStateOf(state.initialSelected) }
    var mode by rememberSaveable(state.initialMode) { mutableStateOf(state.initialMode) }
    var text by rememberSaveable(state.initialText) { mutableStateOf(state.initialText) }
    var expanded by rememberSaveable(state.entries) { mutableStateOf(GitOpsTree.dirPaths(tree)) }
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            // 内容（树 + 模式 + 说明 + 输入框）整体可滚动，避免小屏或长树时底部说明与输入框被裁
            Column(
                Modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(8.dp))
                        .padding(vertical = 4.dp),
                ) {
                    GitOpsTree.visibleRows(tree, expanded).forEach { row ->
                        val node = row.node
                        if (node.isDir) {
                            val open = expanded.contains(node.path)
                            val expandState =
                                stringResource(
                                    if (open) R.string.settings_section_expanded else R.string.settings_section_collapsed,
                                )
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("changeset_dir_${node.path}")
                                        .clickable {
                                            expanded = if (open) expanded - node.path else expanded + node.path
                                        }.semantics { stateDescription = expandState }
                                        .padding(start = (12 + row.depth * 16).dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = node.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(start = 6.dp),
                                )
                                // 折叠向右、展开向下；箭头固定在行尾，与文件行的打开箭头同侧
                                Icon(
                                    imageVector = if (open) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            val diffable = isDiffable(node.status?.marker ?: 'H')
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .testTag("changeset_item_${node.path}")
                                        .then(
                                            if (diffable) {
                                                Modifier.clickable {
                                                    onEvent(
                                                        DialogEvent.ChangeSetDiffRequested(
                                                            node.path,
                                                            kindById.getValue(node.path),
                                                            selected,
                                                            mode,
                                                            text,
                                                        ),
                                                    )
                                                }
                                            } else {
                                                Modifier
                                            },
                                        ).padding(start = (12 + row.depth * 16).dp, end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = selected.contains(node.path),
                                    onCheckedChange = {
                                        selected = if (selected.contains(node.path)) selected - node.path else selected + node.path
                                    },
                                    modifier = Modifier.testTag("changeset_check_${node.path}"),
                                )
                                val marker = node.status?.marker ?: 'H'
                                Text(
                                    marker.toString(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = fileStatusColor(marker),
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                                Text(
                                    text = node.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (diffable) {
                                    Icon(
                                        Icons.Default.KeyboardArrowRight,
                                        contentDescription = stringResource(R.string.terminal_git_view_diff),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChangeSetModeRow(ChangeSetMode.COMMIT, mode) { mode = it }
                    ChangeSetModeRow(ChangeSetMode.DISCARD, mode) { mode = it }
                }
                // 动态说明：随模式与勾选数量变化，让提交/舍弃范围一目了然
                Text(
                    text =
                        stringResource(
                            if (mode == ChangeSetMode.COMMIT) {
                                R.string.terminal_git_changeset_summary_commit
                            } else {
                                R.string.terminal_git_changeset_summary_discard
                            },
                            selected.size,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("changeset_summary"),
                )
                if (mode == ChangeSetMode.COMMIT) {
                    PocketTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = state.textHint,
                        trailingIcon = { ClearInputIcon(text, onClear = { text = "" }) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(DialogEvent.ChangeSetConfirmed(selected.sorted(), mode, text)) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) { Text(stringResource(R.string.dialog_ok)) }
        },
        dismissButton = { DialogDismissButton(onDismiss = { onEvent(DialogEvent.Dismiss) }) },
    )
}

/** 变更情况模式单选行：提交/舍弃二选一。 */
@Composable
private fun ChangeSetModeRow(
    value: ChangeSetMode,
    current: ChangeSetMode,
    onSelect: (ChangeSetMode) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .testTag("changeset_mode_${if (value == ChangeSetMode.COMMIT) "commit" else "discard"}")
                .clickable { onSelect(value) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = current == value, onClick = { onSelect(value) })
        Text(
            stringResource(if (value == ChangeSetMode.COMMIT) R.string.terminal_git_changeset_mode_commit else R.string.terminal_git_changeset_mode_discard),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MultiSelectDialog(
    state: DialogState.MultiSelect,
    onEvent: (DialogEvent) -> Unit,
) {
    var selected by rememberSaveable(state.initialSelected) { mutableStateOf(state.initialSelected) }
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(state.itemSpacing.dp)) {
                state.message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                state.status?.let { status ->
                    FormStatusRow(status, onEvent)
                }
                state.options.forEachIndexed { index, option ->
                    if (option.downloadable) {
                        // 未安装项：不参与勾选，点击整行进入下载流程
                        DownloadChoiceRow(
                            label = option.label,
                            tag = TestTags.dialogItem(index),
                            onClick = { onEvent(DialogEvent.MultiSelectDownloadRequested(option.id)) },
                        )
                    } else {
                        CheckboxChoiceRow(
                            checked = selected.contains(index),
                            label = option.label,
                            tag = TestTags.dialogItem(index),
                            onToggle = {
                                selected =
                                    if (selected.contains(index)) {
                                        selected - index
                                    } else {
                                        selected + index
                                    }
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(DialogEvent.MultiSelectConfirmed(selected.sorted().map { state.options[it].id })) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) { Text(state.confirmLabel) }
        },
        dismissButton = { DialogDismissButton(onDismiss = { onEvent(DialogEvent.Dismiss) }) },
    )
}

/** 浏览器自动化配置弹窗：已安装浏览器单选 + 行内安装/卸载 + 设备名称下拉。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowserConfigDialog(
    state: DialogState.BrowserConfig,
    onEvent: (DialogEvent) -> Unit,
) {
    var selected by rememberSaveable(state.initialSelected) { mutableStateOf(state.initialSelected) }
    var device by rememberSaveable(state.initialDevice) { mutableStateOf(state.initialDevice) }
    var deviceExpanded by remember { mutableStateOf(false) }
    val optionSelectedDesc = stringResource(R.string.dialog_option_selected)
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                state.status?.let { status ->
                    FormStatusRow(status, onEvent)
                }
                state.options.forEachIndexed { index, option ->
                    Row(
                        modifier = Modifier.fillMaxWidth().testTag(TestTags.dialogItem(index)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected == option.id,
                            enabled = option.installed,
                            onClick = if (option.installed) ({ selected = option.id }) else null,
                            // 禁用的单选不带最小触摸尺寸，固定占位让三行单选圈与文本左对齐
                            modifier = Modifier.size(48.dp),
                        )
                        Text(
                            text = option.label,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .padding(start = 8.dp)
                                    .then(
                                        if (option.installed) {
                                            Modifier.clickable { selected = option.id }
                                        } else {
                                            Modifier
                                        },
                                    ),
                        )
                        TextButton(
                            onClick = { onEvent(DialogEvent.BrowserActionPressed(option.id)) },
                            colors = ButtonDefaults.textButtonColors(contentColor = if (option.installed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
                            modifier = Modifier.testTag(TestTags.dialogBrowserAction(option.id)),
                        ) {
                            Text(
                                stringResource(
                                    if (option.installed) R.string.settings_uninstall else R.string.settings_install,
                                ),
                            )
                        }
                    }
                }
                ExposedDropdownMenuBox(
                    expanded = deviceExpanded,
                    onExpandedChange = { deviceExpanded = it },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    PocketTextField(
                        value = device,
                        onValueChange = {},
                        label = stringResource(R.string.settings_playwright_device_label),
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = deviceExpanded) },
                        modifier =
                            Modifier
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag(TestTags.dialogBrowserDevice()),
                    )
                    ExposedDropdownMenu(
                        expanded = deviceExpanded,
                        onDismissRequest = { deviceExpanded = false },
                    ) {
                        state.devices.forEachIndexed { index, item ->
                            val current = item == device
                            DropdownMenuItem(
                                text = { Text(item) },
                                trailingIcon =
                                    if (current) {
                                        {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = optionSelectedDesc,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                onClick = {
                                    device = item
                                    deviceExpanded = false
                                },
                                modifier = Modifier.testTag(TestTags.dialogBrowserDeviceOption(index)),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(DialogEvent.BrowserConfigConfirmed(selected.orEmpty(), device)) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) { Text(state.confirmLabel) }
        },
        dismissButton = { DialogDismissButton(onDismiss = { onEvent(DialogEvent.Dismiss) }) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormDialog(
    state: DialogState.Form,
    onEvent: (DialogEvent) -> Unit,
) {
    var values by rememberSaveable(state.fields) { mutableStateOf(state.fields.map { it.initial }) }
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            Column(
                Modifier.imePadding().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.message?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
                state.status?.let { status ->
                    FormStatusRow(status, onEvent)
                }
                state.fields.forEachIndexed { index, field ->
                    FormField(
                        field = field,
                        value = values.getOrElse(index) { "" },
                        index = index,
                        onValueChange = { updated ->
                            values = values.toMutableList().also { it[index] = updated }
                        },
                    )
                    state.actions.filter { it.fieldIndex == index }.forEach { action ->
                        TextButton(
                            onClick = { onEvent(DialogEvent.FormActionPressed(action.fieldIndex, values)) },
                            modifier =
                                Modifier
                                    .align(Alignment.End)
                                    .testTag(TestTags.dialogFieldAction(index)),
                        ) { Text(action.label) }
                    }
                }
                state.error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(DialogEvent.FormConfirmed(values)) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) { Text(state.confirmLabel) }
        },
        dismissButton = { DialogDismissButton(onDismiss = { onEvent(DialogEvent.Dismiss) }) },
    )
}

/** 表单顶部状态行：已安装显示勾，未安装显示可点击的下载图标。 */
@Composable
private fun FormStatusRow(
    status: DialogState.FormStatus,
    onEvent: (DialogEvent) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag(TestTags.dialogFormStatus()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            status.label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (status.installed) {
            Icon(
                Icons.Default.Check,
                contentDescription = status.installedDescription,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        } else {
            IconButton(onClick = { onEvent(DialogEvent.FormStatusPressed) }) {
                Icon(
                    Icons.Default.Download,
                    contentDescription = status.downloadDescription,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** 单行文本字段；有 options 时渲染下拉框，selectOnly 时只能从列表选择，当前项以勾标识。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormField(
    field: DialogState.Field,
    value: String,
    index: Int,
    onValueChange: (String) -> Unit,
) {
    val visualTransformation =
        if (field.password) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        }
    if (field.options.isEmpty()) {
        PocketTextField(
            value = value,
            onValueChange = onValueChange,
            label = field.label,
            enabled = !field.readOnly,
            singleLine = !field.multiline,
            minLines = if (field.multiline) 3 else 1,
            visualTransformation = visualTransformation,
            // 只读字段（如固定主机）不提供清空按钮，避免清空后无法修复只能取消重进
            trailingIcon =
                if (field.readOnly) {
                    null
                } else {
                    { ClearInputIcon(value, onClear = { onValueChange("") }) }
                },
            modifier = Modifier.fillMaxWidth().testTag(TestTags.dialogField(index)),
        )
        return
    }
    val optionSelectedDesc = stringResource(R.string.dialog_option_selected)
    var expanded by remember { mutableStateOf(false) }
    val anchorType =
        if (field.selectOnly) {
            ExposedDropdownMenuAnchorType.PrimaryNotEditable
        } else {
            ExposedDropdownMenuAnchorType.PrimaryEditable
        }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        PocketTextField(
            value = value,
            onValueChange = if (field.selectOnly) ({}) else onValueChange,
            label = field.label,
            enabled = !field.readOnly,
            readOnly = field.selectOnly,
            visualTransformation = visualTransformation,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier =
                Modifier
                    .menuAnchor(anchorType)
                    .fillMaxWidth()
                    .testTag(TestTags.dialogField(index)),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            field.options.forEachIndexed { optionIndex, option ->
                val selected = option == value
                DropdownMenuItem(
                    text = { Text(option) },
                    trailingIcon =
                        if (selected) {
                            {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = optionSelectedDesc,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                    onClick = {
                        onValueChange(option)
                        expanded = false
                    },
                    modifier = Modifier.testTag(TestTags.dialogFieldOption(index, optionIndex)),
                )
            }
        }
    }
}

/** 输出弹窗（命令日志与 git diff 共用）：半屏底部形态，执行中禁关、可停止，无文字关闭按钮。 */
@Composable
private fun OutputDialog(
    state: DialogState.Output,
    onEvent: (DialogEvent) -> Unit,
) {
    BottomSheetDialog(
        onDismiss = { if (!state.busy) onEvent(DialogEvent.Dismiss) },
        dismissEnabled = !state.busy,
        actions =
            when {
                state.busy && state.stoppable -> {
                    {
                        TextButton(
                            onClick = { onEvent(DialogEvent.StopPressed) },
                            modifier = Modifier.testTag(TestTags.DIALOG_STOP),
                        ) {
                            Text(stringResource(R.string.dialog_stop), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                // 完成后携带待打开文件（如导出归档）时，提供「打开」动作交由系统 Intent 拉起
                !state.busy && state.openUri != null -> {
                    {
                        TextButton(
                            onClick = { onEvent(DialogEvent.OpenPressed) },
                            modifier = Modifier.testTag(TestTags.DIALOG_OPEN),
                        ) {
                            Text(stringResource(R.string.dialog_open))
                        }
                    }
                }
                else -> {
                    {}
                }
            },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // 执行中显示进度条，配合下方实时日志告知任务未结束
            if (state.busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (state.monospace) {
                val modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag(TestTags.DIALOG_OUTPUT_LOG)
                if (state.diff) {
                    DiffLogView(text = state.text, modifier = modifier)
                } else {
                    CliLogView(text = state.text, modifier = modifier)
                }
            } else {
                SelectionContainer {
                    Text(
                        state.text,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                    )
                }
            }
        }
    }
}

/** 首次启动同意弹窗：文档以链接行展示、默认不勾选、拒绝不强制退出；点文档标题打开全屏阅读页。 */
@Composable
private fun ConsentDialog(
    state: DialogState.Consent,
    onEvent: (DialogEvent) -> Unit,
) {
    var checked by remember { mutableStateOf(emptySet<Int>()) }
    var viewing by remember { mutableStateOf<DialogState.ConsentItem?>(null) }
    val browsing = remember { mutableStateOf<String?>(null) }
    val allChecked = checked.size == state.items.size
    val current = viewing
    val browserUrl = browsing.value
    if (current != null && browserUrl != null) {
        WebPageScreen(
            title = stringResource(R.string.web_browser_title),
            initialUrl = browserUrl,
            onBack = { browsing.value = null },
        )
        return
    }
    if (current != null) {
        // 全屏阅读页：系统返回与顶栏返回一致回到弹窗，勾选状态保留（同层 remember 不随切换丢失）
        WebPageScreen(
            title = current.label,
            initialUrl = current.url,
            onBack = { viewing = null },
            onOpenExternal = { browsing.value = it },
        )
        return
    }
    AlertDialog(
        // 不可点击外部关闭，只能「同意并继续」或「暂不使用（退出）」
        onDismissRequest = {},
        title = { Text(state.title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(state.message, style = MaterialTheme.typography.bodyMedium)
                state.items.forEachIndexed { index, item ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked.contains(index),
                            onCheckedChange = {
                                checked =
                                    if (checked.contains(index)) {
                                        checked - index
                                    } else {
                                        checked + index
                                    }
                            },
                            modifier = Modifier.testTag(TestTags.dialogItem(index)),
                        )
                        Text(
                            text = stringResource(R.string.consent_item_toggle, item.label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            textDecoration = TextDecoration.Underline,
                            modifier =
                                Modifier
                                    .clickable { viewing = item }
                                    .testTag(TestTags.docLink(index))
                                    .padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onEvent(
                        DialogEvent.ConsentConfirmed(
                            state.items.mapIndexedNotNull { i, item ->
                                if (checked.contains(i)) item.id else null
                            },
                        ),
                    )
                },
                enabled = allChecked,
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) { Text(state.confirmLabel) }
        },
        dismissButton = {
            TextButton(
                onClick = { onEvent(DialogEvent.Dismiss) },
                modifier = Modifier.testTag(TestTags.DIALOG_CANCEL),
            ) { Text(state.dismissLabel, color = MaterialTheme.colorScheme.error) }
        },
    )
}

/** 弹窗统一的取消按钮，默认使用「取消」文案。 */
@Composable
private fun DialogDismissButton(
    onDismiss: () -> Unit,
    label: String = stringResource(R.string.dialog_cancel),
) {
    TextButton(onClick = onDismiss, modifier = Modifier.testTag(TestTags.DIALOG_CANCEL)) {
        Text(label, color = LocalPocketWarning.current)
    }
}

/** 凭据列表弹窗：顶部说明 + 中间列表（每行右侧编辑/删除） + 底部「取消 + 新增凭据」。点击操作后弹窗保持打开。 */
@Composable
private fun CredentialsListDialog(
    state: DialogState.CredentialsList,
    onEvent: (DialogEvent) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.message.isNotEmpty()) {
                    Text(
                        state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                // 凭据列表
                if (state.items.isEmpty()) {
                    Text(
                        text = state.emptyLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.items.forEach { item ->
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .testTag(TestTags.dialogItem(item.key)),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // 凭据信息：不可点击
                                Text(
                                    text = item.display,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp),
                                )
                                // 编辑按钮
                                TextButton(
                                    onClick = { onEvent(DialogEvent.CredentialEditClicked(item.key)) },
                                    modifier = Modifier.testTag(TestTags.credentialEdit(item.key)),
                                ) {
                                    Text(state.editLabel, color = MaterialTheme.colorScheme.primary)
                                }
                                // 删除按钮（危险色）
                                TextButton(
                                    onClick = { onEvent(DialogEvent.CredentialDeleteClicked(item.key)) },
                                    modifier = Modifier.testTag(TestTags.credentialDelete(item.key)),
                                ) {
                                    Text(state.deleteLabel, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            // 与「取消」同排放在弹窗底部，不占满整行
            TextButton(
                onClick = { onEvent(DialogEvent.CredentialsAddClicked) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) {
                Text(state.addLabel)
            }
        },
        dismissButton = { DialogDismissButton(onDismiss = { onEvent(DialogEvent.Dismiss) }) },
    )
}

/** 待恢复副本弹窗：列出全部副本及校验/大小/时间，逐项提供重新恢复与删除，底部可稍后处理。 */
@Composable
private fun RestoreCopiesDialog(
    state: DialogState.RestoreCopies,
    onEvent: (DialogEvent) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    state.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.items.forEach { item ->
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(8.dp))
                                .padding(10.dp)
                                .testTag(TestTags.restoreCopyItem(item.name)),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val sha = if (item.sha256.isEmpty()) stringResource(R.string.settings_restore_copy_sha_missing) else item.sha256
                        Text(
                            text = stringResource(R.string.settings_restore_copy_sha256, sha),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = stringResource(R.string.settings_restore_copy_size, item.size),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = stringResource(R.string.settings_restore_copy_time, item.modifiedAt),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = { onEvent(DialogEvent.RestoreCopyRestoreClicked(item.name)) },
                                modifier = Modifier.testTag(TestTags.restoreCopyRestore(item.name)),
                            ) {
                                Text(state.restoreLabel, color = MaterialTheme.colorScheme.primary)
                            }
                            TextButton(
                                onClick = { onEvent(DialogEvent.RestoreCopyDeleteClicked(item.name)) },
                                modifier = Modifier.testTag(TestTags.restoreCopyDelete(item.name)),
                            ) {
                                Text(state.deleteLabel, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { DialogDismissButton(onDismiss = { onEvent(DialogEvent.Dismiss) }, label = state.dismissLabel) },
    )
}

/** 恢复备份列表：首项可为系统文件选择器兜底，其余单选备份并展示文件名、hash、时间与大小。 */
@Composable
private fun RestoreBackupsDialog(
    state: DialogState.RestoreBackups,
    onEvent: (DialogEvent) -> Unit,
) {
    val pickerOffset = if (state.pickerLabel != null) 1 else 0
    var selected by rememberSaveable(state.items, state.pickerLabel) { mutableIntStateOf(pickerOffset) }
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (state.pickerLabel != null) {
                    RestoreOptionRow(
                        selected = selected == 0,
                        onClick = { selected = 0 },
                        tag = TestTags.RESTORE_BACKUP_PICKER,
                        title = state.pickerLabel,
                        details = emptyList(),
                    )
                }
                state.items.forEachIndexed { index, item ->
                    val position = index + pickerOffset
                    RestoreOptionRow(
                        selected = selected == position,
                        onClick = { selected = position },
                        tag = TestTags.restoreBackupItem(item.name),
                        title = item.name,
                        details = listOf(item.hash, item.time, item.size),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(DialogEvent.RestoreBackupPicked(selected)) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) { Text(state.confirmLabel) }
        },
        dismissButton = { DialogDismissButton(onDismiss = { onEvent(DialogEvent.Dismiss) }) },
    )
}

@Composable
private fun RestoreOptionRow(
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    title: String,
    details: List<String>,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(tag)
                .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(
            modifier = Modifier.weight(1f).padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            details.forEachIndexed { index, detail ->
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = if (index == 0) FontFamily.Monospace else FontFamily.Default,
                    color = if (index == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 未持久化备份列表：逐文件展示文件名、hash、时间、大小，并提供持久保存/删除备份。 */
@Composable
private fun LocalBackupsDialog(
    state: DialogState.LocalBackups,
    onEvent: (DialogEvent) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.message.isNotEmpty()) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                state.items.forEach { item ->
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(8.dp))
                                .padding(12.dp)
                                .testTag(TestTags.localBackupItem(item.id)),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = item.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.hash,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                        )
                        Text(
                            text = item.time,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = item.size,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = { onEvent(DialogEvent.LocalBackupSaveClicked(item.id)) },
                                modifier = Modifier.testTag(TestTags.localBackupSave(item.id)),
                            ) {
                                Text(state.saveLabel, color = MaterialTheme.colorScheme.primary)
                            }
                            TextButton(
                                onClick = { onEvent(DialogEvent.LocalBackupDeleteClicked(item.id)) },
                                modifier = Modifier.testTag(TestTags.localBackupDelete(item.id)),
                            ) {
                                Text(state.deleteLabel, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            DialogDismissButton(
                onDismiss = { onEvent(DialogEvent.Dismiss) },
                label = state.dismissLabel ?: stringResource(R.string.dialog_cancel),
            )
        },
    )
}

/** 分支泳道图色板：固定鲜明色循环，按泳道取色（与主题无关，深浅色下都可读）。 */
private val GIT_GRAPH_COLORS =
    listOf(
        Color(0xFF2D7FF9),
        Color(0xFF34A853),
        Color(0xFFF9AB00),
        Color(0xFFE5484D),
        Color(0xFF9A5CF5),
        Color(0xFF00B8D9),
    )

/** 泳道宽与整图的封顶泳道数：窄屏下复杂分叉截断展示。 */
private val GIT_GRAPH_LANE_WIDTH = 12.dp
private const val GIT_GRAPH_MAX_LANES = 6

/** 历史列表分支标签最多展示的个数，超出折叠为 +N。 */
private const val GIT_LOG_MAX_REFS = 3

/** 单行图线的一段：从 [fromLane] 顶部连到 [toLane] 底部，按 [colorLane] 取色。 */
internal data class GitGraphSegment(
    val fromLane: Int,
    val toLane: Int,
    val colorLane: Int,
)

/**
 * 把 `git log --graph` 一行的前缀字符转成泳道线段与提交点泳道。
 *
 * <p>`\` / `/` 位于两条泳道之间，须连接相邻两行各自的泳道中心（如 `|\` 后接 `| *`，
 * 斜线从泳道 0 连到泳道 2），并与分支竖线同色，才能与主线闭合。
 */
internal fun gitGraphRow(graph: String): Pair<List<GitGraphSegment>, Int?> {
    val segments = mutableListOf<GitGraphSegment>()
    var dotLane: Int? = null
    for ((i, ch) in graph.withIndex()) {
        when (ch) {
            '*', '|' -> segments += GitGraphSegment(i, i, i)
            '\\' -> segments += GitGraphSegment(i - 1, i + 1, i + 1)
            '/' -> segments += GitGraphSegment(i + 1, i - 1, i + 1)
        }
        if (ch == '*') dotLane = i
    }
    return segments to dotLane
}

/** 泳道数：全列表统一，按最宽一行取并封顶，保证各行列宽一致、泳道纵向对齐。 */
private fun graphColumnLanes(items: List<DialogState.GitLogItem>): Int =
    items
        .maxOfOrNull { item ->
            gitGraphRow(item.graph).first.maxOfOrNull { maxOf(it.fromLane, it.toLane) + 1 } ?: 0
        }?.coerceAtLeast(1)
        ?.coerceAtMost(GIT_GRAPH_MAX_LANES)
        ?: 1

/**
 * 分支泳道图：把 `git log --graph` 的前缀字符画成泳道——
 * `*` 圆点（提交）、`|` 竖线（分支延续）、`\`/`/` 跨行斜线（分叉/合流），按泳道着色。
 */
@Composable
private fun GitGraphCanvas(
    graph: String,
    lanes: Int,
    modifier: Modifier = Modifier,
) {
    val laneWidth = with(LocalDensity.current) { GIT_GRAPH_LANE_WIDTH.toPx() }
    val stroke = with(LocalDensity.current) { 2.dp.toPx() }
    val dotRadius = with(LocalDensity.current) { 3.dp.toPx() }
    Canvas(modifier) {
        val cell = laneWidth

        fun laneX(lane: Int) = (lane + 0.5f) * cell

        fun colorOf(lane: Int) = GIT_GRAPH_COLORS[lane % GIT_GRAPH_COLORS.size]
        val (segments, dotLane) = gitGraphRow(graph)
        for (segment in segments) {
            if (maxOf(segment.fromLane, segment.toLane) >= lanes) continue
            drawLine(
                colorOf(segment.colorLane),
                Offset(laneX(segment.fromLane), 0f),
                Offset(laneX(segment.toLane), size.height),
                stroke,
            )
        }
        if (dotLane != null && dotLane < lanes) {
            val color = colorOf(dotLane)
            val cx = laneX(dotLane)
            drawCircle(Color.White, dotRadius + stroke * 0.5f, Offset(cx, size.height / 2f))
            drawCircle(color, dotRadius, Offset(cx, size.height / 2f))
        }
    }
}

/** 提交历史列表：半屏底部形态，整行可点击，右侧箭头提示进入详情；点击经事件回传 hash，无文字关闭按钮。 */
@Composable
private fun GitLogListDialog(
    state: DialogState.GitLogList,
    onEvent: (DialogEvent) -> Unit,
) {
    BottomSheetDialog(
        onDismiss = { onEvent(DialogEvent.Dismiss) },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (state.items.isEmpty()) {
                Text(
                    text = state.emptyLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                )
            } else {
                val lanes = graphColumnLanes(state.items)
                val graphWidth = GIT_GRAPH_LANE_WIDTH * lanes + 8.dp
                state.items.forEach { item ->
                    val clickable = item.hash.isNotEmpty()
                    // 行本身不留纵向间距，内边距下沉到文字内容（下方 Column），使泳道线跨行连续
                    val rowModifier =
                        if (clickable) {
                            Modifier
                                .fillMaxWidth()
                                .clickable { onEvent(DialogEvent.GitLogItemClicked(item.hash)) }
                                .testTag(TestTags.gitLogItem(item.hash))
                        } else {
                            Modifier.fillMaxWidth()
                        }
                    Row(
                        modifier = rowModifier.height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (item.graph.isNotEmpty()) {
                            GitGraphCanvas(
                                graph = item.graph,
                                lanes = lanes,
                                modifier =
                                    Modifier
                                        .width(graphWidth)
                                        .then(
                                            if (clickable) {
                                                Modifier.fillMaxHeight()
                                            } else {
                                                Modifier.height(16.dp)
                                            },
                                        ).padding(end = 8.dp),
                            )
                        }
                        if (clickable) {
                            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                                Text(
                                    text = item.subject,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (item.refs.isNotEmpty()) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(top = 2.dp),
                                    ) {
                                        item.refs.take(GIT_LOG_MAX_REFS).forEach { ref ->
                                            Text(
                                                text = ref,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier =
                                                    Modifier
                                                        .background(
                                                            MaterialTheme.colorScheme.secondaryContainer,
                                                            RoundedCornerShape(6.dp),
                                                        ).padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                        if (item.refs.size > GIT_LOG_MAX_REFS) {
                                            Text(
                                                text = "+" + (item.refs.size - GIT_LOG_MAX_REFS),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = item.meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (item.undoable) {
                                TextButton(
                                    onClick = { onEvent(DialogEvent.GitLogUndoClicked(item.hash)) },
                                    modifier = Modifier.testTag(TestTags.gitLogUndo(item.hash)),
                                ) {
                                    Text(
                                        text = state.undoLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
