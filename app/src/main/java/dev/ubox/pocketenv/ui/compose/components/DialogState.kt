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
package dev.ubox.pocketenv.ui.compose.components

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.unit.dp
import dev.ubox.pocketenv.R
import java.util.function.BiConsumer
import java.util.function.Consumer
import java.util.function.IntConsumer

/**
 * 全应用统一弹窗模型。回调使用 Java 函数式接口，便于 Java Activity 构造。
 * 关闭动作由调用方负责把 state.dialog 置空。
 */
sealed interface DialogState {
    val onDismiss: Runnable

    data class Confirm(
        val title: String,
        val message: String,
        val confirmLabel: String,
        val danger: Boolean = false,
        val dismissLabel: String? = null,
        override val onDismiss: Runnable,
        val onConfirm: Runnable,
    ) : DialogState

    data class Input
        @JvmOverloads
        constructor(
            val title: String,
            val hint: String,
            val initial: String = "",
            val confirmLabel: String,
            val error: String? = null,
            override val onDismiss: Runnable,
            val onConfirm: Consumer<String>,
            /** 输入框字段名（label），须为简洁字段名而非弹窗标题。 */
            val label: String,
        ) : DialogState

    data class Choose(
        val title: String,
        val options: List<String>,
        val selected: Int = 0,
        val confirmLabel: String? = null,
        override val onDismiss: Runnable,
        val onPick: IntConsumer,
    ) : DialogState

    /** 多选项：id 供回调识别，label 用于展示。 */
    data class Choice(
        val id: String,
        val label: String,
    )

    /** 纯多选（MCP 连接器选择要注册的智能体）。 */
    data class MultiSelect(
        val title: String,
        val message: String? = null,
        val options: List<Choice>,
        val initialSelected: Set<Int>,
        val confirmLabel: String,
        override val onDismiss: Runnable,
        val onConfirm: Consumer<List<String>>,
    ) : DialogState

    /** 多选 + 单行文本（Git 提交：勾选文件 + 提交说明）。 */
    data class Checklist(
        val title: String,
        val options: List<String>,
        val initialSelected: Set<Int>,
        val textHint: String,
        val initialText: String = "",
        val confirmLabel: String,
        val error: String? = null,
        override val onDismiss: Runnable,
        val onConfirm: BiConsumer<List<String>, String>,
    ) : DialogState

    /** 菜单项：稳定 key + 展示文案。菜单区分一律走 key，避免按下标运算。 */
    data class MenuItem(
        val key: String,
        val label: String,
    )

    data class Menu
        @JvmOverloads
        constructor(
            val title: String,
            val items: List<MenuItem>,
            override val onDismiss: Runnable,
            val onSelect: Consumer<String>,
            val message: String? = null,
            /** 破坏性操作条目 key；该条目用错误色并加分隔线，null 表示没有。 */
            val dangerKey: String? = null,
        ) : DialogState

    /** 表单字段：label + 初始值；password 掩码，multiline 多行，options 非空时可下拉选择。 */
    data class Field
        @JvmOverloads
        constructor(
            val label: String,
            val initial: String = "",
            val password: Boolean = false,
            val multiline: Boolean = false,
            val options: List<String> = emptyList(),
        )

    /** 表单字段下方的操作按钮；fieldIndex 指向所属字段，点击时回传当前全部字段值。 */
    data class FormAction(
        val fieldIndex: Int,
        val label: String,
        val onClick: Consumer<List<String>>,
    )

    /** 多字段表单（Git 署名、数据库账号、SSH 公钥/密码等）。 */
    data class Form
        @JvmOverloads
        constructor(
            val title: String,
            val message: String? = null,
            val fields: List<Field>,
            val confirmLabel: String,
            val error: String? = null,
            override val onDismiss: Runnable,
            val onConfirm: Consumer<List<String>>,
            /** 字段下方的操作按钮（如获取模型列表）。 */
            val actions: List<FormAction> = emptyList(),
        ) : DialogState

    data class Output(
        val title: String,
        val text: String,
        val monospace: Boolean = false,
        /** 执行中时禁止关闭，避免用户以为任务已结束。 */
        val busy: Boolean = false,
        override val onDismiss: Runnable,
    ) : DialogState

    /** 同意弹窗的单份文档：id 供回调识别，label 用于勾选行，url 为内置 HTML 页面地址。 */
    data class ConsentItem(
        val id: String,
        val label: String,
        val url: String,
    )

    /**
     * 首次启动同意弹窗：两份文档全文内联、默认不勾选、拒绝不强制退出。
     * 底部「同意并继续」仅在所有 checkbox 都勾选后才可点击；「暂不使用」是用户主动退出。
     */
    data class Consent(
        val title: String,
        val message: String,
        val items: List<ConsentItem>,
        val confirmLabel: String,
        val dismissLabel: String,
        override val onDismiss: Runnable,
        val onConfirm: Consumer<List<String>>,
    ) : DialogState
}

@Composable
fun PocketDialog(
    state: DialogState,
    snackbarHostState: SnackbarHostState? = null,
) {
    when (state) {
        is DialogState.Confirm -> ConfirmDialog(state)
        is DialogState.Input -> InputDialog(state)
        is DialogState.Choose -> ChooseDialog(state)
        is DialogState.Checklist -> ChecklistDialog(state)
        is DialogState.MultiSelect -> MultiSelectDialog(state)
        is DialogState.Menu -> MenuDialog(state)
        is DialogState.Form -> FormDialog(state)
        is DialogState.Output -> OutputDialog(state)
        is DialogState.Consent -> ConsentDialog(state, snackbarHostState)
    }
}

@Composable
private fun ConfirmDialog(state: DialogState.Confirm) {
    AlertDialog(
        onDismissRequest = { state.onDismiss.run() },
        title = { Text(state.title) },
        text = { Text(state.message) },
        confirmButton = {
            TextButton(onClick = { state.onConfirm.run() }, modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM)) {
                Text(
                    state.confirmLabel,
                    color =
                        if (state.danger) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                )
            }
        },
        dismissButton = {
            state.dismissLabel?.let { label ->
                DialogDismissButton(onDismiss = { state.onDismiss.run() }, label = label)
            }
        },
    )
}

@Composable
private fun InputDialog(state: DialogState.Input) {
    var value by rememberSaveable(state.initial) { mutableStateOf(state.initial) }
    AlertDialog(
        onDismissRequest = { state.onDismiss.run() },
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
                onClick = { state.onConfirm.accept(value) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) { Text(state.confirmLabel) }
        },
        dismissButton = { DialogDismissButton(onDismiss = { state.onDismiss.run() }) },
    )
}

@Composable
private fun ChooseDialog(state: DialogState.Choose) {
    var selected by rememberSaveable(state.selected) { mutableIntStateOf(state.selected) }
    AlertDialog(
        onDismissRequest = { state.onDismiss.run() },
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
                onClick = { state.onPick.accept(selected) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) {
                Text(
                    state.confirmLabel
                        ?: stringResource(R.string.dialog_ok),
                )
            }
        },
        dismissButton = { DialogDismissButton(onDismiss = { state.onDismiss.run() }) },
    )
}

@Composable
private fun MenuDialog(state: DialogState.Menu) {
    AlertDialog(
        onDismissRequest = { state.onDismiss.run() },
        title = { Text(state.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                state.message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                state.items.forEachIndexed { index, item ->
                    if (item.key == state.dangerKey && index > 0) {
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    }
                    TextButton(
                        onClick = { state.onSelect.accept(item.key) },
                        modifier = Modifier.fillMaxWidth().testTag(TestTags.dialogItem(item.key)),
                    ) {
                        Text(
                            text = item.label,
                            modifier = Modifier.fillMaxWidth(),
                            color =
                                if (item.key == state.dangerKey) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { state.onDismiss.run() }, modifier = Modifier.testTag(TestTags.DIALOG_CANCEL)) {
                Text(stringResource(R.string.dialog_cancel))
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
private fun ChecklistDialog(state: DialogState.Checklist) {
    var selected by rememberSaveable(state.initialSelected) { mutableStateOf(state.initialSelected) }
    var text by rememberSaveable(state.initialText) { mutableStateOf(state.initialText) }
    AlertDialog(
        onDismissRequest = { state.onDismiss.run() },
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
                onClick = { state.onConfirm.accept(selected.map { state.options[it] }, text) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) { Text(state.confirmLabel) }
        },
        dismissButton = { DialogDismissButton(onDismiss = { state.onDismiss.run() }) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MultiSelectDialog(state: DialogState.MultiSelect) {
    var selected by rememberSaveable(state.initialSelected) { mutableStateOf(state.initialSelected) }
    AlertDialog(
        onDismissRequest = { state.onDismiss.run() },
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
                onClick = { state.onConfirm.accept(selected.sorted().map { state.options[it].id }) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) { Text(state.confirmLabel) }
        },
        dismissButton = { DialogDismissButton(onDismiss = { state.onDismiss.run() }) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormDialog(state: DialogState.Form) {
    var values by rememberSaveable(state.fields) { mutableStateOf(state.fields.map { it.initial }) }
    AlertDialog(
        onDismissRequest = { state.onDismiss.run() },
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
                            onClick = { action.onClick.accept(values) },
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
                onClick = { state.onConfirm.accept(values) },
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) { Text(state.confirmLabel) }
        },
        dismissButton = { DialogDismissButton(onDismiss = { state.onDismiss.run() }) },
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
private fun OutputDialog(state: DialogState.Output) {
    AlertDialog(
        onDismissRequest = { if (!state.busy) state.onDismiss.run() },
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
                onClick = { state.onDismiss.run() },
                enabled = !state.busy,
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) {
                Text(stringResource(R.string.dialog_close))
            }
        },
    )
}

/** 首次启动同意弹窗：文档以链接行展示、默认不勾选、拒绝不强制退出；点文档标题打开全屏阅读页。 */
@Composable
private fun ConsentDialog(
    state: DialogState.Consent,
    snackbarHostState: SnackbarHostState? = null,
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
            snackbarHostState = snackbarHostState,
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
            snackbarHostState = snackbarHostState,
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
                    state.onConfirm.accept(
                        state.items.mapIndexedNotNull { i, item ->
                            if (checked.contains(i)) item.id else null
                        },
                    )
                },
                enabled = allChecked,
                modifier = Modifier.testTag(TestTags.DIALOG_CONFIRM),
            ) { Text(state.confirmLabel) }
        },
        dismissButton = {
            TextButton(
                onClick = { state.onDismiss.run() },
                modifier = Modifier.testTag(TestTags.DIALOG_CANCEL),
            ) { Text(state.dismissLabel) }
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
        Text(label)
    }
}
