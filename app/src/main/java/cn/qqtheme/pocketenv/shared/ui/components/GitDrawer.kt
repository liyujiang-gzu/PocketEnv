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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitDiff
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.GitOps
import cn.qqtheme.pocketenv.shared.model.GitSearchHit
import cn.qqtheme.pocketenv.shared.model.GitSearchState
import cn.qqtheme.pocketenv.shared.model.GitTreeRow
import cn.qqtheme.pocketenv.shared.ui.TestTags
import kotlinx.coroutines.delay

/** Git 管理抽屉宽度；终端页与项目台保持一致。 */
val GitDrawerWidth = 280.dp

/** Git 管理抽屉状态：仓库根、受版本管理的文件树、变动分组、是否加载中，以及搜索框与内容命中。 */
data class GitDrawerState(
    val repoRoot: String? = null,
    val files: List<GitFileNode> = emptyList(),
    /** 已暂存/未暂存变动；null 表示尚未加载完成，抽屉暂不显示「变动」分组。 */
    val changes: GitDiff? = null,
    val loading: Boolean = false,
    val search: GitSearchState = GitSearchState(),
)

/** 内容搜索防抖：输入停顿该时长后自动执行 git grep。 */
private const val SEARCH_DEBOUNCE_MILLIS = 300L

/**
 * Git 管理抽屉：标题 + 变动分组 + 搜索框 + 工具栏（拉取/提交/推送/历史）+ 全仓库文件树/搜索命中。
 *
 * <p>终端页会话抽屉与项目台共用本组件，差异只在上层的抽屉容器与回调实现。
 *
 * @param onClose 点击标题栏关闭按钮
 * @param onGitAction 工具栏动作 key：pull / commit / push / log
 * @param onGitQueryChange 搜索框输入变化：同时用于文件名过滤
 * @param onGitSearch 执行内容搜索（停顿后自动触发，键盘搜索键立即触发）
 * @param onOpenGitFile 点击文件树文件或命中：以仓库相对路径打开代码编辑器
 * @param onGitDiff 点击变动文件：按分组展示该文件的 git diff
 */
@Composable
fun GitDrawerContent(
    state: GitDrawerState,
    onClose: () -> Unit,
    onGitAction: (key: String) -> Unit,
    onGitQueryChange: (query: String) -> Unit,
    onGitSearch: (query: String) -> Unit,
    onOpenGitFile: (path: String) -> Unit,
    onGitDiff: (path: String, kind: GitChangeKind) -> Unit,
) {
    // 输入停顿即搜：只以关键字为 key，失败回退 searched 不会重启搜索；等待结束后再校验一次，
    // 键盘搜索键已立即触发时不再重复执行
    val searched by rememberUpdatedState(state.search.searched)
    LaunchedEffect(state.search.query) {
        val query = state.search.query
        if (query.isBlank() || searched == query) return@LaunchedEffect
        delay(SEARCH_DEBOUNCE_MILLIS)
        if (searched == query) return@LaunchedEffect
        onGitSearch(query)
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(start = 16.dp, end = 4.dp, top = 16.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.terminal_menu_git),
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag(TestTags.TERMINAL_GIT_DRAWER_CLOSE),
            ) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.terminal_drawer_close))
            }
        }
        if (!state.repoRoot.isNullOrBlank()) {
            state.changes?.let { GitChangesSection(state.repoRoot, it, onGitDiff) }
            if (!state.loading) {
                GitSearchBar(state.search.query, onGitQueryChange) { onGitSearch(state.search.query) }
            }
            GitToolbar(onGitAction)
        }
        if (state.loading) {
            DrawerHint(R.string.terminal_git_loading)
        } else if (state.files.isEmpty()) {
            // 仓库已定位但无受版本管理文件（如刚 git init）：引导提交以开始版本控制
            if (state.repoRoot.isNullOrBlank()) {
                DrawerHint(R.string.terminal_git_no_files)
            } else {
                EmptyState(
                    text = stringResource(R.string.terminal_git_empty_hint),
                    actionLabel = stringResource(R.string.terminal_git_commit),
                    onAction = { onGitAction("commit") },
                )
            }
        } else if (state.search.searched != null && state.search.searched == state.search.query) {
            when {
                state.search.searching -> DrawerHint(R.string.terminal_git_searching)
                state.search.hits.isEmpty() -> DrawerHint(R.string.terminal_git_search_empty)
                else -> GitHitList(state.search.hits, onOpenGitFile)
            }
        } else if (state.search.query.isNotBlank()) {
            GitFilterList(state.files, state.search.query, onOpenGitFile)
        } else {
            GitFileTree(state.repoRoot.orEmpty(), state.files, onOpenGitFile)
        }
    }
}

/** 搜索框：输入即过滤文件名，停顿后自动搜内容；尾部清除按钮恢复文件树。 */
@Composable
private fun GitSearchBar(
    query: String,
    onQueryChange: (query: String) -> Unit,
    onSearch: () -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 4.dp)
                .testTag(TestTags.TERMINAL_GIT_SEARCH),
        placeholder = {
            Text(stringResource(R.string.terminal_git_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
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
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
    )
}

/** 「变动」分组展开集缓存（仓库根 → 是否展开）：页面切换销毁组合后仍保持原样。 */
private val gitChangesExpansion = mutableMapOf<String, MutableState<Boolean>>()

/**
 * 抽屉顶部「变动」分组：分「已暂存 / 未暂存 / 未跟踪」列出变动文件（来自 git status），
 * 点击文件查看该文件的 git diff。
 *
 * <p>文件较多时分组内独立滚动，避免撑高整个抽屉；默认展开，折叠状态按仓库根缓存。
 */
@Composable
private fun GitChangesSection(
    repoRoot: String,
    changes: GitDiff,
    onGitDiff: (path: String, kind: GitChangeKind) -> Unit,
) {
    val expanded = remember(repoRoot) { gitChangesExpansion.getOrPut(repoRoot) { mutableStateOf(true) } }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable { expanded.value = !expanded.value }
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 12.dp)
                    .testTag("git_changes"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (expanded.value) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text =
                    stringResource(R.string.terminal_git_changes) +
                        " (${changes.staged.size + changes.unstaged.size + changes.untracked.size})",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        if (!expanded.value) return@Column
        if (changes.isEmpty) {
            DrawerHint(R.string.terminal_git_changes_empty)
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                GitChangeGroup(R.string.terminal_git_changes_staged, changes.staged, GitChangeKind.STAGED, onGitDiff)
                GitChangeGroup(R.string.terminal_git_changes_unstaged, changes.unstaged, GitChangeKind.UNSTAGED, onGitDiff)
                GitChangeGroup(
                    R.string.terminal_git_changes_untracked,
                    changes.untracked,
                    GitChangeKind.UNTRACKED,
                    onGitDiff,
                )
            }
        }
    }
}

/** 变动分组下的一段（已暂存、未暂存或未跟踪）：段标题 + 文件行，空段不显示。 */
@Composable
private fun GitChangeGroup(
    labelRes: Int,
    paths: List<String>,
    kind: GitChangeKind,
    onGitDiff: (path: String, kind: GitChangeKind) -> Unit,
) {
    if (paths.isEmpty()) return
    Text(
        text = stringResource(labelRes) + " (${paths.size})",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 32.dp, top = 4.dp, bottom = 2.dp),
    )
    for (path in paths) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable { onGitDiff(path, kind) }
                    .heightIn(min = 40.dp)
                    .padding(start = 36.dp, end = 12.dp)
                    .testTag("git_change_${kind.name.lowercase()}_$path"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = path,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Git 管理抽屉工具栏：拉取/提交/推送/历史，动作在仓库根执行。 */
@Composable
private fun GitToolbar(onGitAction: (key: String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        GitToolbarButton(R.string.terminal_git_pull, "pull", onGitAction)
        GitToolbarButton(R.string.terminal_git_commit, "commit", onGitAction)
        GitToolbarButton(R.string.terminal_git_push, "push", onGitAction)
        GitToolbarButton(R.string.terminal_git_log, "log", onGitAction)
    }
}

@Composable
private fun RowScope.GitToolbarButton(
    labelRes: Int,
    key: String,
    onGitAction: (key: String) -> Unit,
) {
    TextButton(
        onClick = { onGitAction(key) },
        modifier = Modifier.weight(1f).testTag("git_action_$key"),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
    ) {
        Text(stringResource(labelRes), style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

/**
 * 文件树展开集缓存（仓库根 → 展开集）：打开编辑器等页面切换会销毁抽屉组合，
 * 按仓库根复用展开状态，返回后保持原样。仅 Compose 主线程读写，进程内有效即可。
 */
private val gitTreeExpansion = mutableMapOf<String, MutableState<Set<String>>>()

/** 文件名过滤结果：平铺命中文件（显示相对路径），点击打开；无命中时提示。 */
@Composable
private fun ColumnScope.GitFilterList(
    files: List<GitFileNode>,
    query: String,
    onOpenGitFile: (path: String) -> Unit,
) {
    val matched = remember(files, query) { flatFiles(GitOps.filterTree(files, query)) }
    if (matched.isEmpty()) {
        DrawerHint(R.string.terminal_git_search_no_file)
        return
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        items(matched) { file ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenGitFile(file.path) }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("git_file_${file.path}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    text = file.path,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/** 内容搜索命中：路径:行号 + 行内容，点击打开文件。 */
@Composable
private fun ColumnScope.GitHitList(
    hits: List<GitSearchHit>,
    onOpenGitFile: (path: String) -> Unit,
) {
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        items(hits, key = { "${it.path}:${it.line}" }) { hit ->
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenGitFile(hit.path) }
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

/** 文件树：按展开集展平为行，目录点击折叠/展开，文件点击交给宿主打开编辑器。 */
@Composable
private fun ColumnScope.GitFileTree(
    repoRoot: String,
    nodes: List<GitFileNode>,
    onOpenGitFile: (path: String) -> Unit,
) {
    val expanded =
        remember(repoRoot) {
            gitTreeExpansion.getOrPut(repoRoot) { mutableStateOf(setOf<String>()) }
        }
    val rows = GitOps.visibleRows(nodes, expanded.value)
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        items(rows) { row ->
            GitFileTreeRow(row, expanded, onOpenGitFile)
        }
    }
}

@Composable
private fun GitFileTreeRow(
    row: GitTreeRow,
    expanded: MutableState<Set<String>>,
    onOpenGitFile: (path: String) -> Unit,
) {
    val node = row.node
    val open = node.isDir && expanded.value.contains(node.path)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable {
                    if (node.isDir) {
                        expanded.value = if (open) expanded.value - node.path else expanded.value + node.path
                    } else {
                        onOpenGitFile(node.path)
                    }
                }.heightIn(min = 48.dp)
                .padding(start = (12 + row.depth * 16).dp, top = 8.dp, end = 12.dp, bottom = 8.dp)
                .testTag("git_file_${node.path}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (node.isDir) {
            Icon(
                imageVector = if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Icon(
                Icons.Default.Folder,
                contentDescription = null,
                modifier = Modifier.padding(start = 4.dp).size(18.dp),
            )
        } else {
            Spacer(Modifier.size(18.dp))
            Icon(
                Icons.Default.Description,
                contentDescription = null,
                modifier = Modifier.padding(start = 4.dp).size(18.dp),
            )
        }
        Text(
            text = node.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
