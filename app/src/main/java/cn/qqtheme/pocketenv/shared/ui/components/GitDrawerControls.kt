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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.GitDrawerAction
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning

/** 紧凑操作栏：提交 / 拉取 / 推送 / 历史。提交按钮带「暂存数/变更数」计数，无变更时禁用。 */
@Composable
internal fun GitActionRow(
    state: GitDrawerState,
    onGitAction: (String) -> Unit,
) {
    val enabled = !state.busy
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        GitCommitActionButton(state, onGitAction)
        GitActionButton(R.string.terminal_git_pull, Icons.Default.ArrowDownward, GitDrawerAction.PULL, enabled, onGitAction)
        GitActionButton(R.string.terminal_git_push, Icons.Default.ArrowUpward, GitDrawerAction.PUSH, enabled, onGitAction)
        GitActionButton(R.string.terminal_git_log, Icons.Default.History, GitDrawerAction.LOG, enabled, onGitAction)
    }
}

/** 提交计数文字颜色：有变更（非 0/0）时用警告色提醒，无变更保持默认文字色。 */
internal fun gitCommitCountColor(
    totalCount: Int,
    warning: Color,
    normal: Color,
): Color = if (totalCount > 0) warning else normal

/** 提交按钮：文案「暂存数/变更数 提交」；无变更（0/0）时禁用，点击弹窗勾选提交。 */
@Composable
private fun RowScope.GitCommitActionButton(
    state: GitDrawerState,
    onGitAction: (String) -> Unit,
) {
    // 按钮同时给出可提交数与总变动数，未暂存时也能看出还有多少文件没进提交
    val stagedCount = state.changes?.staged?.size ?: 0
    val totalCount = state.changes?.fileCount ?: 0
    TextButton(
        onClick = { onGitAction(GitDrawerAction.COMMIT) },
        enabled = !state.busy && totalCount > 0,
        modifier = Modifier.weight(1f).testTag("git_action_${GitDrawerAction.COMMIT}"),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
    ) {
        // 不带图标，给「数字/数字 提交」留宽度；数字过大时省略号截断
        Text(
            stringResource(R.string.terminal_git_commit_count, stagedCount, totalCount),
            style = MaterialTheme.typography.labelMedium,
            color = gitCommitCountColor(totalCount, LocalPocketWarning.current, LocalContentColor.current),
            maxLines = 1,
        )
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
    PocketTextField(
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
        trailingIcon = { ClearInputIcon(query, onClear = { onQueryChange("") }, iconSize = 18.dp) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        onFocusChanged = onFocusChanged,
    )
}
