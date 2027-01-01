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

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.GitFileStatus
import cn.qqtheme.pocketenv.shared.model.GitTreeRow
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning

@Composable
internal fun GitDirectoryRow(
    row: GitTreeRow,
    expanded: MutableState<Set<String>>,
    statusKnown: Boolean,
    busy: Boolean,
    actions: GitFileActions,
) {
    val node = row.node
    val open = expanded.value.contains(node.path)
    var menuOpen by remember(node.path, statusKnown) { mutableStateOf(false) }
    // 目录携带子树聚合状态：字母槽与文件行一致，文件夹图标同色便于扫读
    val status = node.status
    val statusLabel = status?.let { fileStatusLabel(it.marker) }
    val statusColor = status?.let { fileStatusColor(it.marker) }
    val description = if (statusLabel == null) node.path else "$statusLabel · ${node.path}"
    Box {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            expanded.value = if (open) expanded.value - node.path else expanded.value + node.path
                        },
                        onLongClick = { if (statusKnown) menuOpen = true },
                    ).heightIn(min = 48.dp)
                    .padding(start = (12 + row.depth * 16).dp, top = 6.dp, end = 12.dp, bottom = 6.dp)
                    .semantics { contentDescription = description }
                    .testTag("git_file_${node.path}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                // 目录只用圆点表达「无变动 / 有修改」，字母让位给文件夹图标
                status != null && (status.marker == 'M' || status.marker == 'H') ->
                    DirectoryStatusDot(status.marker, "git_dir_status_dot_${node.path}")
                status != null ->
                    Text(
                        text = status.marker.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(18.dp),
                    )
                else -> Spacer(Modifier.width(18.dp))
            }
            Icon(
                Icons.Default.Folder,
                contentDescription = null,
                tint = statusColor ?: LocalContentColor.current,
                modifier = Modifier.padding(start = 4.dp).size(18.dp),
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
        if (statusKnown) {
            // 目录同样支持重命名/删除；status=null 时不出现暂存/舍弃项
            GitFileMenu(
                expanded = menuOpen,
                onDismiss = { menuOpen = false },
                path = node.path,
                status = null,
                busy = busy,
                actions = actions,
                onAction = { menuOpen = false },
            )
        }
    }
}

/** 目录行状态圆点：8dp 实心圆，颜色沿用状态语义（H 绿 / M 琥珀）。 */
@Composable
private fun DirectoryStatusDot(
    status: Char,
    tag: String,
) {
    Box(modifier = Modifier.width(18.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier =
                Modifier
                    .testTag(tag)
                    .size(8.dp)
                    .background(fileStatusColor(status), CircleShape),
        )
    }
}

/** 单个文件行：状态字母 + 文件名/相对路径 + 打开箭头；长按按状态弹操作菜单。 */
@Composable
internal fun GitFileRow(
    node: GitFileNode,
    startPadding: Dp,
    statusKnown: Boolean,
    busy: Boolean,
    actions: GitFileActions,
    displayPath: Boolean,
) {
    var menuOpen by remember(node.path, statusKnown) { mutableStateOf(false) }
    val status = node.status
    val menuEnabled = statusKnown
    val statusLabel = status?.let { fileStatusLabel(it.marker) }
    val statusColor = status?.let { fileStatusColor(it.marker) }
    val description = if (statusLabel == null) node.path else "$statusLabel · ${node.path}"
    Box {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { actions.open(node.path) },
                        onLongClick = {
                            // 状态未加载时不弹菜单；其余条目（含未跟踪/忽略）都可重命名或删除
                            if (menuEnabled) menuOpen = true
                        },
                    ).heightIn(min = 48.dp)
                    .padding(start = startPadding, top = 6.dp, end = 4.dp, bottom = 6.dp)
                    .semantics { contentDescription = description }
                    .testTag("git_file_${node.path}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (status != null) {
                Text(
                    text = status.marker.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = fileStatusColor(status.marker),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(18.dp),
                )
            } else {
                Spacer(Modifier.width(18.dp))
            }
            // 文件图标颜色跟随状态字母（与目录行一致）；纯忽略文件文件名降为次要色
            val dimmed = status?.marker == '!'
            Icon(
                Icons.Default.Description,
                contentDescription = null,
                tint = statusColor ?: LocalContentColor.current,
                modifier = Modifier.padding(start = 4.dp).size(18.dp),
            )
            Text(
                text = if (displayPath) node.path else node.name,
                style = MaterialTheme.typography.bodyMedium,
                color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 6.dp),
            )
            IconButton(
                onClick = { actions.open(node.path) },
                modifier = Modifier.testTag("git_file_open_${node.path}"),
            ) {
                Icon(
                    Icons.Default.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.terminal_git_file_open) + " · ${node.path}",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (menuEnabled) {
            GitFileMenu(
                expanded = menuOpen,
                onDismiss = { menuOpen = false },
                path = node.path,
                status = status,
                busy = busy,
                actions = actions,
                onAction = { menuOpen = false },
            )
        }
    }
}

/** 文件长按菜单：按状态映射可用操作，忙碌时全部禁用。 */
@Composable
private fun GitFileMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    path: String,
    status: GitFileStatus?,
    busy: Boolean,
    actions: GitFileActions,
    onAction: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 180.dp),
        shadowElevation = ContextMenuShadowElevation,
        border = contextMenuBorder(),
    ) {
        val current = status
        // 未跟踪（无暂存变动）：只提供暂存或舍弃；已跟踪变动：暂存/取消暂存/舍弃
        if (current != null && current.untracked && !current.staged && !current.unstaged) {
            GitMenuItem("stage", path, R.string.terminal_git_stage, busy) {
                onAction()
                actions.stage(path)
            }
            GitMenuItem("discard", path, R.string.terminal_git_discard, busy, danger = true) {
                onAction()
                actions.discard(path, GitChangeKind.UNTRACKED, null)
            }
        } else if (current != null && (current.staged || current.unstaged)) {
            // 修改过的文件可先看差异再决定暂存或舍弃；有工作区改动时看未暂存差异，否则看已暂存差异
            if (current.marker == 'M') {
                GitMenuItem("diff", path, R.string.terminal_git_view_diff, busy) {
                    onAction()
                    actions.diff(path, if (current.unstaged) GitChangeKind.UNSTAGED else GitChangeKind.STAGED)
                }
            }
            if (current.unstaged) {
                GitMenuItem("stage", path, R.string.terminal_git_stage, busy) {
                    onAction()
                    actions.stage(path)
                }
            }
            if (current.staged) {
                GitMenuItem("unstage", path, R.string.terminal_git_unstage, busy) {
                    onAction()
                    actions.unstage(path, current.originPath)
                }
            }
            val kind =
                when {
                    current.staged -> GitChangeKind.STAGED
                    current.unstaged -> GitChangeKind.UNSTAGED
                    else -> GitChangeKind.UNTRACKED
                }
            GitMenuItem("discard", path, R.string.terminal_git_discard, busy, danger = true) {
                onAction()
                actions.discard(path, kind, current.originPath)
            }
        }
        // 所有条目（含未跟踪、忽略与目录）都支持重命名；已是删除状态的文件不再提供删除
        GitMenuItem("rename", path, R.string.terminal_git_rename, busy) {
            onAction()
            actions.rename(path)
        }
        if (current?.marker != 'D') {
            GitMenuItem("delete", path, R.string.terminal_git_delete, busy, danger = true) {
                onAction()
                actions.delete(path)
            }
        }
    }
}

@Composable
private fun GitMenuItem(
    action: String,
    path: String,
    labelRes: Int,
    busy: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                text = stringResource(labelRes),
                color = if (danger) MaterialTheme.colorScheme.error else LocalContentColor.current,
            )
        },
        onClick = onClick,
        enabled = !busy,
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 180.dp)
                .testTag("git_menu_${action}_$path"),
    )
}

/** 状态字母的本地化语义，供读屏播报整行。 */
@Composable
internal fun fileStatusLabel(status: Char): String =
    stringResource(
        when (status) {
            'A' -> R.string.terminal_git_status_added
            'M' -> R.string.terminal_git_status_modified
            'D' -> R.string.terminal_git_status_deleted
            'R' -> R.string.terminal_git_status_renamed
            'C' -> R.string.terminal_git_status_copied
            'U' -> R.string.terminal_git_status_unmerged
            '?' -> R.string.terminal_git_status_untracked
            '!' -> R.string.terminal_git_status_ignored
            'H' -> R.string.terminal_git_status_clean
            else -> R.string.terminal_git_status_other
        },
    )

/** 状态字母对应的完整英文单词：porcelain 词表固定，两种语言同文。 */
@Composable
internal fun fileStatusWord(status: Char): String =
    stringResource(
        when (status) {
            'A' -> R.string.terminal_git_word_added
            'M' -> R.string.terminal_git_word_modified
            'D' -> R.string.terminal_git_word_deleted
            'R' -> R.string.terminal_git_word_renamed
            'C' -> R.string.terminal_git_word_copied
            'U' -> R.string.terminal_git_word_unmerged
            '?' -> R.string.terminal_git_word_untracked
            '!' -> R.string.terminal_git_word_ignored
            'H' -> R.string.terminal_git_word_clean
            else -> R.string.terminal_git_word_changed
        },
    )

/** VSCode 风格状态色：修改/新增/未跟踪琥珀，无变动绿，冲突/删除红，重命名/复制靛，忽略深灰（不占用主操作青蓝）。 */
@Composable
internal fun fileStatusColor(status: Char): Color =
    when (status) {
        'M', 'A', '?' -> LocalPocketWarning.current
        'H' -> MaterialTheme.colorScheme.tertiary
        'D', 'U' -> MaterialTheme.colorScheme.error
        'R', 'C' -> MaterialTheme.colorScheme.secondary
        '!' -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
