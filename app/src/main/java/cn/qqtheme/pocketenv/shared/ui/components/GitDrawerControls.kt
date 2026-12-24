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

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.GitDrawerAction
import cn.qqtheme.pocketenv.shared.ui.TestTags

/** 顶部提交栏：胶囊输入框 + 右端内嵌「提交 (n)」按钮；由上层在文件树存在变动时展示，按钮按暂存数启用。 */
@Composable
internal fun GitCommitBox(
    state: GitDrawerState,
    onMessageChange: (String) -> Unit,
    onCommit: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
) {
    val stagedCount = state.changes?.staged?.size ?: 0
    // 按钮同时给出可提交数与总变动数，未暂存时也能看出还有多少文件没进提交
    val totalCount = state.changes?.fileCount ?: 0
    GitCompactTextField(
        value = state.commitMessage,
        onValueChange = onMessageChange,
        label = stringResource(R.string.terminal_git_commit_hint),
        placeholder = stringResource(R.string.terminal_git_commit_placeholder),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 6.dp)
                .testTag("git_commit_message"),
        enabled = !state.busy,
        // 上下 0 内边距，让内嵌提交按钮与输入框同高融为一体（按钮在 trailingIcon 槽内填满容器）
        contentPadding = PaddingValues(start = 12.dp, top = 0.dp, end = 0.dp, bottom = 0.dp),
        trailingIcon = {
            Button(
                onClick = onCommit,
                enabled = !state.busy && stagedCount > 0,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.fillMaxHeight().testTag("git_commit_button"),
            ) {
                Text(
                    text = stringResource(R.string.terminal_git_commit_count, stagedCount, totalCount),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onCommit() }),
        onFocusChanged = onFocusChanged,
    )
}

/**
 * 抽屉内紧凑输入框：44dp 高、16dp 圆角的描边样式，替代默认 56dp 的 OutlinedTextField。
 *
 * <p>复用 M3 的 [OutlinedTextFieldDefaults.DecorationBox] 与 [OutlinedTextFieldDefaults.Container]，
 * 保留浮动标签与前后图标槽，仅压缩内容内边距与容器形状。
 *
 * <p>[contentPadding] 可覆盖默认上下 4dp 内边距：提交栏用上下 0 让内嵌按钮与输入框融为一体。
 */
@Composable
private fun GitCompactTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    onFocusChanged: (Boolean) -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(start = 12.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
) {
    val interactionSource = remember { MutableInteractionSource() }
    val colors = OutlinedTextFieldDefaults.colors()
    // 椭圆角（完全圆角胶囊）：44dp 高两端呈半圆
    val shape = CircleShape
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.height(44.dp).onFocusChanged { onFocusChanged(it.isFocused) },
        enabled = enabled,
        singleLine = true,
        // BasicTextField 不会自动取 M3 的 onSurface 色，缺省黑字在深色抽屉里看不见
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = interactionSource,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { inner ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = value,
                innerTextField = inner,
                enabled = enabled,
                singleLine = true,
                visualTransformation = VisualTransformation.None,
                interactionSource = interactionSource,
                isError = false,
                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
                prefix = null,
                suffix = null,
                supportingText = null,
                colors = colors,
                contentPadding = contentPadding,
                container = {
                    OutlinedTextFieldDefaults.Container(
                        enabled = enabled,
                        isError = false,
                        interactionSource = interactionSource,
                        modifier = Modifier,
                        colors = colors,
                        shape = shape,
                    )
                },
            )
        },
    )
}

/** 紧凑操作栏：拉取 / 推送 / 历史，替代原来占满一行的四个文字按钮。 */
@Composable
internal fun GitActionRow(
    onGitAction: (String) -> Unit,
    enabled: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        GitActionButton(R.string.terminal_git_pull, Icons.Default.ArrowDownward, GitDrawerAction.PULL, enabled, onGitAction)
        GitActionButton(R.string.terminal_git_push, Icons.Default.ArrowUpward, GitDrawerAction.PUSH, enabled, onGitAction)
        GitActionButton(R.string.terminal_git_log, Icons.Default.History, GitDrawerAction.LOG, enabled, onGitAction)
    }
}

@Composable
private fun RowScope.GitActionButton(
    labelRes: Int,
    icon: ImageVector,
    key: String,
    enabled: Boolean,
    onGitAction: (String) -> Unit,
) {
    TextButton(
        onClick = { onGitAction(key) },
        enabled = enabled,
        modifier = Modifier.weight(1f).testTag("git_action_$key"),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(labelRes), style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

/** 搜索框：输入即过滤文件名，停顿后自动搜内容；尾部清除按钮恢复文件树。 */
@Composable
internal fun GitSearchBar(
    query: String,
    onQueryChange: (query: String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onSearch: () -> Unit,
) {
    GitCompactTextField(
        value = query,
        onValueChange = onQueryChange,
        label = stringResource(R.string.terminal_git_search_label),
        placeholder = stringResource(R.string.terminal_git_search_hint),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 4.dp)
                .testTag(TestTags.TERMINAL_GIT_SEARCH),
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon =
            if (query.isEmpty()) {
                null
            } else {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            Icons.Default.Clear,
                            contentDescription = stringResource(R.string.terminal_git_search_clear),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        onFocusChanged = onFocusChanged,
    )
}
