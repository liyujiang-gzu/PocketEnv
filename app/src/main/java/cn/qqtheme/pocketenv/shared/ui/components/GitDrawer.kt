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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.GitOpsTree
import cn.qqtheme.pocketenv.shared.model.GitSearchHit
import cn.qqtheme.pocketenv.shared.model.GitSearchState
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDir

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
    /** 提交弹窗的草稿：上次未成功提交的信息，打开弹窗时预填，提交成功后清空。 */
    val commitMessage: String = "",
    /** 暂存/取消暂存/放弃/重命名/删除等动作进行中，长按菜单操作禁用。 */
    val busy: Boolean = false,
)

/** Git 分组交互入口：由统一抽屉转发给终端页与项目台的回调。 */
data class GitDrawerCallbacks(
    val onAction: (String) -> Unit,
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
        // 加载中文件树为空不代表真的没有受版本管理文件，由上方进度条表达加载态
        state.files.isEmpty() && state.loading -> Unit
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
            val rows = GitOpsTree.visibleRows(GitOpsTree.compact(state.files), expanded.value)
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
