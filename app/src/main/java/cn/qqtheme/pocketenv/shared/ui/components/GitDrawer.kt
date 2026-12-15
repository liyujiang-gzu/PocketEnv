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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.GitOps
import cn.qqtheme.pocketenv.shared.model.GitTreeRow

/** Git 管理抽屉宽度；终端页与项目台保持一致。 */
val GitDrawerWidth = 280.dp

/** Git 管理抽屉状态：仓库根、受版本管理的文件树、是否加载中。 */
data class GitDrawerState(
    val repoRoot: String? = null,
    val files: List<GitFileNode> = emptyList(),
    val loading: Boolean = false,
)

/**
 * Git 管理抽屉：标题 + 工具栏（拉取/提交/推送/历史）+ 全仓库文件树。
 *
 * <p>终端页会话抽屉与项目台共用本组件，差异只在上层的抽屉容器与回调实现。
 *
 * @param onClose 点击标题栏关闭按钮
 * @param onGitAction 工具栏动作 key：pull / commit / push / log
 * @param onOpenGitFile 点击文件：以仓库相对路径打开代码编辑器
 */
@Composable
fun GitDrawerContent(
    state: GitDrawerState,
    onClose: () -> Unit,
    onGitAction: (key: String) -> Unit,
    onOpenGitFile: (path: String) -> Unit,
) {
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
        } else {
            GitFileTree(state.repoRoot.orEmpty(), state.files, onOpenGitFile)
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
