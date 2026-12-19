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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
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
        is DialogState.Checklist -> ChecklistDialog(state, onEvent)
        is DialogState.MultiSelect -> MultiSelectDialog(state, onEvent)
        is DialogState.Menu -> MenuDialog(state, onEvent)
        is DialogState.Form -> FormDialog(state, onEvent)
        is DialogState.Output -> OutputDialog(state, onEvent)
        is DialogState.Consent -> ConsentDialog(state, onEvent)
        is DialogState.CredentialsList -> CredentialsListDialog(state, onEvent)
        is DialogState.GitLogList -> GitLogListDialog(state, onEvent)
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
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text(state.label) },
                    placeholder = { Text(state.hint) },
                    singleLine = true,
                    isError = state.error != null,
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
private fun MenuDialog(
    state: DialogState.Menu,
    onEvent: (DialogEvent) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (state.message.isNotEmpty()) {
                    Text(
                        state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                var prevRisky = false
                state.items.forEachIndexed { index, item ->
                    val risky = item.key == state.dangerKey || item.key in state.warningKeys
                    if (risky && index > 0 && !prevRisky) {
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    }
                    TextButton(
                        onClick = { onEvent(DialogEvent.MenuSelected(item.key)) },
                        modifier = Modifier.fillMaxWidth().testTag(TestTags.dialogItem(item.key)),
                    ) {
                        Text(
                            text = item.label,
                            modifier = Modifier.fillMaxWidth(),
                            color =
                                when {
                                    item.key == state.dangerKey -> MaterialTheme.colorScheme.error
                                    item.key in state.warningKeys -> LocalPocketWarning.current
                                    else -> MaterialTheme.colorScheme.primary
                                },
                        )
                    }
                    prevRisky = risky
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onEvent(DialogEvent.Dismiss) }, modifier = Modifier.testTag(TestTags.DIALOG_CANCEL)) {
                Text(stringResource(R.string.dialog_cancel), color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

/** 勾选行：Checklist 与 MultiSelect 共用，避免两处交互各自漂移。 */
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

@Composable
private fun ChecklistDialog(
    state: DialogState.Checklist,
    onEvent: (DialogEvent) -> Unit,
) {
    var selected by rememberSaveable(state.initialSelected) { mutableStateOf(state.initialSelected) }
    var text by rememberSaveable(state.initialText) { mutableStateOf(state.initialText) }
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            Column(Modifier.imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.options.forEachIndexed { index, option ->
                    CheckboxChoiceRow(
                        checked = selected.contains(index),
                        label = option,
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
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(state.textHint) },
                    singleLine = true,
                    isError = state.error != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                state.error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onEvent(
                        DialogEvent.ChecklistConfirmed(
                            selected.map { state.options[it] },
                            text,
                        ),
                    )
                },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) { Text(state.confirmLabel) }
        },
        dismissButton = { DialogDismissButton(onDismiss = { onEvent(DialogEvent.Dismiss) }) },
    )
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
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                state.options.forEachIndexed { index, option ->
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

/** 单行文本字段；有 options 时渲染为可编辑的下拉框，既可直接输入也可从列表选择。 */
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
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(field.label) },
            singleLine = !field.multiline,
            visualTransformation = visualTransformation,
            minLines = if (field.multiline) 3 else 1,
            modifier = Modifier.fillMaxWidth().testTag(TestTags.dialogField(index)),
        )
        return
    }
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(field.label) },
            singleLine = true,
            visualTransformation = visualTransformation,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier =
                Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                    .fillMaxWidth()
                    .testTag(TestTags.dialogField(index)),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            field.options.forEachIndexed { optionIndex, option ->
                DropdownMenuItem(
                    text = { Text(option) },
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

@Composable
private fun OutputDialog(
    state: DialogState.Output,
    onEvent: (DialogEvent) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!state.busy) onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // 执行中显示进度条，配合下方实时日志告知任务未结束
                if (state.busy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (state.monospace) {
                    CliLogView(
                        text = state.text,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                                .testTag(TestTags.DIALOG_OUTPUT_LOG),
                    )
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
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(DialogEvent.Dismiss) },
                enabled = !state.busy,
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) {
                Text(stringResource(R.string.dialog_close), color = LocalPocketWarning.current)
            }
        },
        dismissButton =
            if (state.busy && state.stoppable) {
                {
                    TextButton(
                        onClick = { onEvent(DialogEvent.StopPressed) },
                        modifier = Modifier.testTag(TestTags.DIALOG_STOP),
                    ) {
                        Text(stringResource(R.string.dialog_stop), color = MaterialTheme.colorScheme.error)
                    }
                }
            } else {
                null
            },
    )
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
        Text(label, color = MaterialTheme.colorScheme.error)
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
            Button(
                onClick = { onEvent(DialogEvent.CredentialsAddClicked) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) {
                Text(state.addLabel)
            }
        },
        dismissButton = { DialogDismissButton(onDismiss = { onEvent(DialogEvent.Dismiss) }) },
    )
}

/** 提交历史列表：整行可点击，右侧箭头提示进入详情；点击经事件回传 hash。 */
@Composable
private fun GitLogListDialog(
    state: DialogState.GitLogList,
    onEvent: (DialogEvent) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onEvent(DialogEvent.Dismiss) },
        title = { Text(state.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (state.items.isEmpty()) {
                    Text(
                        text = state.emptyLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    )
                } else {
                    state.items.forEach { item ->
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onEvent(DialogEvent.GitLogItemClicked(item.hash)) }
                                    .testTag(TestTags.gitLogItem(item.hash))
                                    .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = item.subject,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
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
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(DialogEvent.Dismiss) },
                modifier = Modifier.testTag(TestTags.DIALOG_CANCEL),
            ) { Text(stringResource(R.string.dialog_close)) }
        },
    )
}
