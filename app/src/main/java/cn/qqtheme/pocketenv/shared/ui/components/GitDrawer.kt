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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.GitFileStatus
import cn.qqtheme.pocketenv.shared.model.GitOpsTree
import cn.qqtheme.pocketenv.shared.model.GitSearchHit
import cn.qqtheme.pocketenv.shared.model.GitSearchState
import cn.qqtheme.pocketenv.shared.model.GitTreeRow
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDir
import cn.qqtheme.pocketenv.shared.ui.GitDrawerAction
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning

/** Git 管理抽屉宽度；终端页与项目台保持一致。 */
val GitDrawerWidth = 280.dp

/** Git 管理抽屉状态：仓库根、含状态的文件树、变动汇总、提交信息与进行中的操作。 */
data class GitDrawerState(
    val repoRoot: String? = null,
    val files: List<GitFileNode> = emptyList(),
    /** 已暂存/未暂存/未跟踪变动；null 表示尚未加载完成或加载失败。 */
    val changes: GitChanges? = null,
    /** 无受版本管理文件时展示的工作区一级目录（已排序）。 */
    val workspaceDirs: List<GitWorkspaceDir> = emptyList(),
    /** 文件树状态是否已成功加载；false 时 null 状态不代表干净已跟踪文件，隐藏长按菜单。 */
    val statusKnown: Boolean = false,
    val loading: Boolean = false,
    val search: GitSearchState = GitSearchState(),
    val commitMessage: String = "",
    /** 暂存/取消暂存/放弃/重命名/删除等动作进行中，长按菜单操作禁用。 */
    val busy: Boolean = false,
)

/** Git 分组交互入口：由统一抽屉转发给终端页与项目台的回调。 */
data class GitDrawerCallbacks(
    val onAction: (String) -> Unit,
    val onMessageChange: (String) -> Unit,
    val onCommit: () -> Unit,
    val onStage: (String) -> Unit,
    val onUnstage: (String, String?) -> Unit,
    val onDiscard: (String, GitChangeKind, String?) -> Unit,
    val onRename: (String) -> Unit,
    val onDelete: (String) -> Unit,
    val onQueryChange: (String) -> Unit,
    val onSearch: (String) -> Unit,
    val onOpenFile: (String) -> Unit,
    /** 查看变动文件差异：按暂存/未暂存分组执行 `git diff`。 */
    val onDiff: (String, GitChangeKind) -> Unit = { _, _ -> },
    /** 点击工作区目录：切换 Git 分组到该目录（非仓库目录由上层提示或初始化）。 */
    val onWorkspaceDir: (GitWorkspaceDir) -> Unit = {},
)

/** 文件行动作集合，避免在各层重复拆装长参数列表。 */
internal class GitFileActions(
    val open: (String) -> Unit,
    val stage: (String) -> Unit,
    val unstage: (String, String?) -> Unit,
    val discard: (String, GitChangeKind, String?) -> Unit,
    val diff: (String, GitChangeKind) -> Unit,
    val rename: (String) -> Unit,
    val delete: (String) -> Unit,
)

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
        trailingIcon = {
            Button(
                onClick = onCommit,
                enabled = !state.busy && stagedCount > 0,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp).testTag("git_commit_button"),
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
                contentPadding = PaddingValues(start = 12.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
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

/**
 * 文件树展开集缓存（仓库根 → 展开集）：打开编辑器等页面切换会销毁抽屉组合，
 * 按仓库根复用展开状态，返回后保持原样。仅 Compose 主线程读写，进程内有效即可。
 */
private val gitTreeExpansion = mutableMapOf<String, MutableState<Set<String>>>()

/** 无受版本管理文件时的工作区目录列表：点击切换 Git 分组到该目录。 */
internal fun LazyListScope.workspaceDirItems(
    dirs: List<GitWorkspaceDir>,
    onPick: (GitWorkspaceDir) -> Unit,
) {
    items(dirs, key = { "git-workspace-dir-${it.path}" }) { dir ->
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable { onPick(dir) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp)
                    .testTag("git_workspace_dir_${dir.name}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = dir.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/** 取仓库根对应的展开集（进程内复用，离开页面后仍保持）。 */
internal fun gitExpansionState(repoRoot: String): MutableState<Set<String>> = gitTreeExpansion.getOrPut(repoRoot) { mutableStateOf(setOf()) }

/** Git 分组加载态：进度条 + 提示。 */
@Composable
internal fun GitLoadingHint(textRes: Int) {
    LinearProgressIndicator(Modifier.fillMaxWidth())
    DrawerHint(textRes)
}

/** Git 分组操作进行中的细进度条。 */
@Composable
internal fun GitBusyIndicator() {
    LinearProgressIndicator(Modifier.fillMaxWidth().heightIn(max = 2.dp))
}

/** Git 分组的文件树/过滤/内容命中条目：供统一抽屉的 LazyColumn 直接消费。 */
internal fun LazyListScope.gitContentItems(
    state: GitDrawerState,
    actions: GitFileActions,
    expanded: MutableState<Set<String>>,
    onWorkspaceDir: (GitWorkspaceDir) -> Unit = {},
) {
    val search = state.search
    when {
        state.files.isEmpty() && state.workspaceDirs.isNotEmpty() -> workspaceDirItems(state.workspaceDirs, onWorkspaceDir)
        state.files.isEmpty() -> item(key = "git-empty-hint") { DrawerHint(R.string.terminal_git_empty_hint) }
        search.searched != null && search.searched == search.query -> {
            when {
                search.searching -> item(key = "git-searching") { DrawerHint(R.string.terminal_git_searching) }
                search.hits.isEmpty() -> item(key = "git-hits-empty") { DrawerHint(R.string.terminal_git_search_empty) }
                else ->
                    items(search.hits, key = { "git-hit-${it.path}:${it.line}" }) { hit ->
                        GitHitRow(hit, actions)
                    }
            }
        }

        search.query.isNotBlank() -> {
            val matched = flatFiles(GitOpsTree.filterTree(state.files, search.query))
            if (matched.isEmpty()) {
                item(key = "git-filter-empty") { DrawerHint(R.string.terminal_git_search_no_file) }
            } else {
                items(matched, key = { "git-filter-${it.path}" }) { file ->
                    GitFileRow(
                        node = file,
                        startPadding = 12.dp,
                        statusKnown = state.statusKnown,
                        busy = state.busy,
                        actions = actions,
                        displayPath = true,
                    )
                }
            }
        }

        else -> {
            val rows = GitOpsTree.visibleRows(state.files, expanded.value)
            items(rows, key = { "git-tree-${it.node.path}" }) { row ->
                if (row.node.isDir) {
                    GitDirectoryRow(
                        row = row,
                        expanded = expanded,
                        statusKnown = state.statusKnown,
                        busy = state.busy,
                        actions = actions,
                    )
                } else {
                    GitFileRow(
                        node = row.node,
                        startPadding = (12 + row.depth * 16).dp,
                        statusKnown = state.statusKnown,
                        busy = state.busy,
                        actions = actions,
                        displayPath = false,
                    )
                }
            }
        }
    }
}

/** 内容搜索命中：路径:行号 + 行内容，点击打开文件。 */
@Composable
private fun GitHitRow(
    hit: GitSearchHit,
    actions: GitFileActions,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { actions.open(hit.path) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("git_hit_${hit.path}:${hit.line}"),
    ) {
        Text(
            text = "${hit.path}:${hit.line}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = hit.text.trim().ifEmpty { " " },
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 展平文件树为文件列表（过滤结果平铺展示）。 */
private fun flatFiles(nodes: List<GitFileNode>): List<GitFileNode> {
    val files = ArrayList<GitFileNode>()

    fun walk(items: List<GitFileNode>) {
        for (item in items) {
            if (item.isDir) walk(item.children) else files.add(item)
        }
    }
    walk(nodes)
    return files
}

@Composable
private fun GitDirectoryRow(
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
            if (status != null) {
                Text(
                    text = status.marker.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(18.dp),
                )
            } else {
                Spacer(Modifier.width(18.dp))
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
            // 目录同样支持重命名/删除；status=null 时不出现暂存/放弃项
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

/** 单个文件行：状态字母 + 文件名/相对路径 + 打开箭头；长按按状态弹操作菜单。 */
@Composable
private fun GitFileRow(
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
        // 未跟踪（无暂存变动）：只提供暂存或放弃；已跟踪变动：暂存/取消暂存/放弃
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
            // 修改过的文件可先看差异再决定暂存或放弃；有工作区改动时看未暂存差异，否则看已暂存差异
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
        // 所有条目（含未跟踪、忽略与目录）都支持重命名/删除
        GitMenuItem("rename", path, R.string.terminal_git_rename, busy) {
            onAction()
            actions.rename(path)
        }
        GitMenuItem("delete", path, R.string.terminal_git_delete, busy, danger = true) {
            onAction()
            actions.delete(path)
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
private fun fileStatusLabel(status: Char): String =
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
private fun fileStatusWord(status: Char): String =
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
private fun fileStatusColor(status: Char): Color =
    when (status) {
        'M', 'A', '?' -> LocalPocketWarning.current
        'H' -> MaterialTheme.colorScheme.tertiary
        'D', 'U' -> MaterialTheme.colorScheme.error
        'R', 'C' -> MaterialTheme.colorScheme.secondary
        '!' -> MaterialTheme.colorScheme.outlineVariant
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

/** 文件列表说明弹层宽度：容纳字符、英文全称、中文含义三列，同时避免在抽屉里过宽。 */
internal val GitLegendPopupWidth = 220.dp

/** 文件列表说明弹层内容：标题 + 长按操作提示 + 已跟踪/未跟踪两组字母对照。 */
@Composable
internal fun GitLegend() {
    Text(
        text = stringResource(R.string.terminal_git_legend_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = stringResource(R.string.terminal_hint_long_press_menu),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    // 已跟踪文件状态：H 无变动，其余为暂存/工作区变动
    GitLegendRow('H')
    GitLegendRow('M')
    GitLegendRow('A')
    GitLegendRow('D')
    GitLegendRow('R')
    GitLegendRow('C')
    GitLegendRow('U')
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    // 未纳入版本管理的条目
    GitLegendRow('?')
    GitLegendRow('!')
}

@Composable
private fun GitLegendRow(marker: Char) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = marker.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = fileStatusColor(marker),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(24.dp),
        )
        Spacer(Modifier.width(12.dp))
        // porcelain 字母的完整英文单词（词表固定，不随语言变化）+ 本地化含义；
        // 英文下两者相同（如 Modified），只显示一次避免重复。
        val word = fileStatusWord(marker)
        val label = fileStatusLabel(marker)
        Text(text = word, style = MaterialTheme.typography.bodyMedium)
        if (label != word) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 抽屉内提示文本。 */
@Composable
fun DrawerHint(textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
