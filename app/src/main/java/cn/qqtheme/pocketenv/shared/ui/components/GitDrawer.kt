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

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitChangeFile
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.GitOps
import cn.qqtheme.pocketenv.shared.model.GitSearchHit
import cn.qqtheme.pocketenv.shared.model.GitSearchState
import cn.qqtheme.pocketenv.shared.model.GitTreeRow
import cn.qqtheme.pocketenv.shared.ui.TestTags
import kotlinx.coroutines.delay

/** Git 管理抽屉宽度；终端页与项目台保持一致。 */
val GitDrawerWidth = 280.dp

/** Git 管理抽屉状态：仓库根、受版本管理的文件树、变动分组、提交信息与进行中的操作。 */
data class GitDrawerState(
    val repoRoot: String? = null,
    val files: List<GitFileNode> = emptyList(),
    /** 已暂存/未暂存/未跟踪变动；null 表示尚未加载完成或加载失败。 */
    val changes: GitChanges? = null,
    val loading: Boolean = false,
    val search: GitSearchState = GitSearchState(),
    val commitMessage: String = "",
    /** 暂存/取消暂存/放弃更改等动作进行中，行内按钮禁用避免重复提交。 */
    val busy: Boolean = false,
)

/** 内容搜索防抖：输入停顿该时长后自动执行 git grep。 */
private const val SEARCH_DEBOUNCE_MILLIS = 300L

/** 可用高度低于该阈值时视为紧凑高度（IME 弹出或横屏矮屏），只保留当前输入相关区域。 */
private val GIT_COMPACT_HEIGHT = 420.dp

/** 紧凑高度下的聚焦模式：搜索优先保留搜索与结果，提交优先保留提交框与变动列表。 */
private enum class GitCompactFocus { NONE, SEARCH, COMMIT }

/**
 * Git 管理抽屉：VSCode 风格源码管理面板。
 *
 * <p>顶部提交信息 + 紧凑操作栏，中部「已暂存 / 更改」分组与行内暂存操作，
 * 底部可折叠的仓库文件搜索与文件树。终端页与项目台共用本组件。
 *
 * @param onClose 点击标题栏关闭按钮
 * @param onGitAction 操作 key：refresh / pull / push / log
 * @param onGitMessageChange 提交信息输入变化
 * @param onGitCommit 点击提交：只提交已暂存内容
 * @param onGitStage 暂存单个文件
 * @param onGitStageAll 暂存全部变动文件（「更改」分组标题批量动作）
 * @param onGitUnstage 取消暂存单个文件
 * @param onGitUnstageAll 取消暂存全部文件（「已暂存」分组标题批量动作）
 * @param onGitDiff 点击变动文件：按分组展示该文件的 git diff（只展示差异，不展示命令）
 */
@Composable
fun GitDrawerContent(
    state: GitDrawerState,
    onClose: () -> Unit,
    onGitAction: (key: String) -> Unit,
    onGitMessageChange: (message: String) -> Unit,
    onGitCommit: () -> Unit,
    onGitStage: (path: String) -> Unit,
    onGitStageAll: () -> Unit,
    onGitUnstage: (path: String, originPath: String?) -> Unit,
    onGitUnstageAll: () -> Unit,
    onGitDiscard: (path: String, kind: GitChangeKind, originPath: String?) -> Unit,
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
    var searchFocused by remember { mutableStateOf(false) }
    var commitFocused by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        val compact = maxHeight < GIT_COMPACT_HEIGHT
        val focusMode =
            when {
                compact && searchFocused -> GitCompactFocus.SEARCH
                compact && commitFocused -> GitCompactFocus.COMMIT
                else -> GitCompactFocus.NONE
            }
        Column(Modifier.fillMaxSize()) {
            GitDrawerHeader(state, onGitAction, onClose)
            if (state.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                DrawerHint(R.string.terminal_git_loading)
                return@Column
            }
            if (state.repoRoot.isNullOrBlank()) {
                DrawerHint(R.string.terminal_git_no_files)
                return@Column
            }
            if (focusMode != GitCompactFocus.SEARCH) {
                GitCommitBox(state, onGitMessageChange, onGitCommit) { commitFocused = it }
            }
            if (state.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth().heightIn(max = 2.dp))
            }
            if (focusMode == GitCompactFocus.NONE && !compact) {
                GitActionRow(onGitAction, enabled = !state.busy)
            }
            if (focusMode != GitCompactFocus.SEARCH) {
                state.changes?.let { changes ->
                    GitChangesSection(
                        repoRoot = state.repoRoot,
                        changes = changes,
                        busy = state.busy,
                        onGitDiff = onGitDiff,
                        onGitStage = onGitStage,
                        onGitStageAll = onGitStageAll,
                        onGitUnstage = onGitUnstage,
                        onGitUnstageAll = onGitUnstageAll,
                        onGitDiscard = onGitDiscard,
                    )
                }
            }
            if (focusMode != GitCompactFocus.COMMIT) {
                GitFilesSection(
                    state = state,
                    showToggle = focusMode != GitCompactFocus.SEARCH,
                    onGitQueryChange = onGitQueryChange,
                    onGitSearch = onGitSearch,
                    onOpenGitFile = onOpenGitFile,
                ) { searchFocused = it }
            }
        }
    }
}

/** 标题栏：标题 + 刷新 + 关闭。 */
@Composable
private fun GitDrawerHeader(
    state: GitDrawerState,
    onGitAction: (String) -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.terminal_menu_git),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).basicMarquee(),
        )
        IconButton(
            onClick = { onGitAction("refresh") },
            enabled = !state.busy && !state.loading,
            modifier = Modifier.testTag("git_action_refresh"),
        ) {
            Icon(
                Icons.Default.Refresh,
                contentDescription = stringResource(R.string.terminal_git_refresh),
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.testTag(TestTags.TERMINAL_GIT_DRAWER_CLOSE),
        ) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.terminal_drawer_close))
        }
    }
}

/** 顶部提交栏：提交信息输入 + 「提交 (n)」按钮；无暂存内容时按钮禁用。 */
@Composable
private fun GitCommitBox(
    state: GitDrawerState,
    onMessageChange: (String) -> Unit,
    onCommit: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
) {
    val stagedCount = state.changes?.staged?.size ?: 0
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = state.commitMessage,
            onValueChange = onMessageChange,
            modifier =
                Modifier
                    .weight(1f)
                    .onFocusChanged { onFocusChanged(it.isFocused) }
                    .testTag("git_commit_message"),
            label = {
                Text(stringResource(R.string.terminal_git_commit_hint), maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            placeholder = {
                Text(stringResource(R.string.terminal_git_commit_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            singleLine = true,
            enabled = !state.busy,
            textStyle = MaterialTheme.typography.bodyMedium,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onCommit() }),
        )
        Spacer(Modifier.size(8.dp))
        Button(
            onClick = onCommit,
            enabled = !state.busy && stagedCount > 0,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.testTag("git_commit_button"),
        ) {
            Text(
                text = stringResource(R.string.terminal_git_commit_count, stagedCount),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
    }
}

/** 紧凑操作栏：拉取 / 推送 / 历史，替代原来占满一行的四个文字按钮。 */
@Composable
private fun GitActionRow(
    onGitAction: (String) -> Unit,
    enabled: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        GitActionButton(R.string.terminal_git_pull, Icons.Default.ArrowDownward, "pull", enabled, onGitAction)
        GitActionButton(R.string.terminal_git_push, Icons.Default.ArrowUpward, "push", enabled, onGitAction)
        GitActionButton(R.string.terminal_git_log, Icons.Default.History, "log", enabled, onGitAction)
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

/** 「已暂存 / 更改」分组展开集缓存（仓库根 + 分组 → 是否展开）。 */
private val gitChangesExpansion = mutableMapOf<String, MutableState<Boolean>>()

/** 变动条目 + 所属分组，决定点击 diff 的基准与行内操作。 */
private data class GitChangeItem(
    val file: GitChangeFile,
    val kind: GitChangeKind,
)

/**
 * 中部变动分组：按 VSCode 分为「已暂存」和「更改」（未暂存 + 未跟踪合并，以状态字母区分）。
 *
 * <p>点击文件查看 diff；已暂存行可取消暂存，更改行可暂存或放弃更改。
 */
@Composable
private fun ColumnScope.GitChangesSection(
    repoRoot: String,
    changes: GitChanges,
    busy: Boolean,
    onGitDiff: (path: String, kind: GitChangeKind) -> Unit,
    onGitStage: (path: String) -> Unit,
    onGitStageAll: () -> Unit,
    onGitUnstage: (path: String, originPath: String?) -> Unit,
    onGitUnstageAll: () -> Unit,
    onGitDiscard: (path: String, kind: GitChangeKind, originPath: String?) -> Unit,
) {
    if (changes.isEmpty) {
        DrawerHint(R.string.terminal_git_changes_empty)
        return
    }
    val stagedExpanded = remember(repoRoot) { expansionState("$repoRoot:staged") }
    val changesExpanded = remember(repoRoot) { expansionState("$repoRoot:changes") }
    val staged = changes.staged.map { GitChangeItem(it, GitChangeKind.STAGED) }
    val working =
        changes.unstaged.map { GitChangeItem(it, GitChangeKind.UNSTAGED) } +
            changes.untracked.map { GitChangeItem(it, GitChangeKind.UNTRACKED) }
    // 懒加载：-uall 下未跟踪目录可能展开成上千行，避免每次重组全量组合
    LazyColumn(
        Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .heightIn(max = 240.dp)
            .testTag("git_changes_list"),
    ) {
        changeGroup(
            labelRes = R.string.terminal_git_changes_staged,
            groupKey = "staged",
            items = staged,
            expanded = stagedExpanded.value,
            onToggle = { stagedExpanded.value = !stagedExpanded.value },
            busy = busy,
            batchLabelRes = R.string.terminal_git_unstage_all,
            onBatch = onGitUnstageAll,
            onGitDiff = onGitDiff,
            onGitStage = onGitStage,
            onGitUnstage = onGitUnstage,
            onGitDiscard = onGitDiscard,
        )
        changeGroup(
            labelRes = R.string.terminal_git_changes_group,
            groupKey = "changes",
            items = working,
            expanded = changesExpanded.value,
            onToggle = { changesExpanded.value = !changesExpanded.value },
            busy = busy,
            batchLabelRes = R.string.terminal_git_stage_all,
            onBatch = onGitStageAll,
            onGitDiff = onGitDiff,
            onGitStage = onGitStage,
            onGitUnstage = onGitUnstage,
            onGitDiscard = onGitDiscard,
        )
    }
}

private fun expansionState(key: String): MutableState<Boolean> = gitChangesExpansion.getOrPut(key) { mutableStateOf(true) }

/** 变动分组下的一段：可折叠标题（右侧批量动作）+ 文件行，空段不显示。 */
private fun LazyListScope.changeGroup(
    labelRes: Int,
    groupKey: String,
    items: List<GitChangeItem>,
    expanded: Boolean,
    onToggle: () -> Unit,
    busy: Boolean,
    batchLabelRes: Int,
    onBatch: () -> Unit,
    onGitDiff: (path: String, kind: GitChangeKind) -> Unit,
    onGitStage: (path: String) -> Unit,
    onGitUnstage: (path: String, originPath: String?) -> Unit,
    onGitDiscard: (path: String, kind: GitChangeKind, originPath: String?) -> Unit,
) {
    if (items.isEmpty()) return
    item(key = "label_$groupKey") {
        val toggleLabel = stringResource(if (expanded) R.string.terminal_git_expanded else R.string.terminal_git_collapsed)
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(start = 12.dp, end = 4.dp)
                    .clickable(onClick = onToggle)
                    .semantics { stateDescription = toggleLabel }
                    .testTag("git_changes_group_$groupKey"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(labelRes) + " (${items.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(start = 4.dp).weight(1f),
            )
            TextButton(
                onClick = onBatch,
                enabled = !busy,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.testTag("git_changes_${groupKey}_batch"),
            ) {
                Text(
                    text = stringResource(batchLabelRes),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
    }
    if (!expanded) return
    items(items, key = { "${it.kind.name}:${it.file.path}" }) { item ->
        GitChangeRow(item, busy, onGitDiff, onGitStage, onGitUnstage, onGitDiscard)
    }
}

/** 单个变动文件行：状态字母 + 文件名/目录 + 行内操作。 */
@Composable
private fun GitChangeRow(
    item: GitChangeItem,
    busy: Boolean,
    onGitDiff: (path: String, kind: GitChangeKind) -> Unit,
    onGitStage: (path: String) -> Unit,
    onGitUnstage: (path: String, originPath: String?) -> Unit,
    onGitDiscard: (path: String, kind: GitChangeKind, originPath: String?) -> Unit,
) {
    val file = item.file
    val name = file.path.substringAfterLast('/')
    val dir = file.path.substringBeforeLast('/', "")
    val statusLabel = changeStatusLabel(file.status)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onGitDiff(file.path, item.kind) }
                .semantics { contentDescription = "$statusLabel · ${file.path}" }
                .heightIn(min = 48.dp)
                .padding(start = 10.dp, end = 4.dp)
                .testTag("git_change_${item.kind.name.lowercase()}_${file.path}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = file.status.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = changeStatusColor(file.status),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(18.dp),
        )
        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (dir.isNotEmpty()) {
                Text(
                    text = dir,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (item.kind == GitChangeKind.STAGED) {
            IconButton(
                onClick = { onGitUnstage(file.path, file.originPath) },
                enabled = !busy,
                modifier = Modifier.testTag("git_unstage_${file.path}"),
            ) {
                Icon(
                    Icons.Default.Remove,
                    contentDescription = stringResource(R.string.terminal_git_unstage) + " · ${file.path}",
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            IconButton(
                onClick = { onGitStage(file.path) },
                enabled = !busy,
                modifier = Modifier.testTag("git_stage_${file.path}"),
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = stringResource(R.string.terminal_git_stage) + " · ${file.path}",
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = { onGitDiscard(file.path, item.kind, file.originPath) },
                enabled = !busy,
                modifier = Modifier.testTag("git_discard_${file.path}"),
            ) {
                Icon(
                    imageVector = if (item.kind == GitChangeKind.UNTRACKED) Icons.Default.Delete else Icons.Default.Undo,
                    contentDescription =
                        if (item.kind == GitChangeKind.UNTRACKED) {
                            stringResource(R.string.terminal_git_delete_untracked) + " · ${file.path}"
                        } else {
                            stringResource(R.string.terminal_git_discard) + " · ${file.path}"
                        },
                    tint =
                        if (item.kind == GitChangeKind.UNTRACKED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            LocalContentColor.current
                        },
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** 状态字母的本地化语义，供读屏播报整行与状态图例。 */
@Composable
private fun changeStatusLabel(status: Char): String =
    stringResource(
        when (status) {
            'A' -> R.string.terminal_git_status_added
            'M' -> R.string.terminal_git_status_modified
            'D' -> R.string.terminal_git_status_deleted
            'R' -> R.string.terminal_git_status_renamed
            'C' -> R.string.terminal_git_status_copied
            'U' -> R.string.terminal_git_status_untracked
            else -> R.string.terminal_git_status_other
        },
    )

/** VSCode 风格状态色：新增/未跟踪绿，删除红，重命名/复制靛，修改中性灰（不占用主操作青蓝）。 */
@Composable
private fun changeStatusColor(status: Char): Color =
    when (status) {
        'A', 'U' -> MaterialTheme.colorScheme.tertiary
        'D' -> MaterialTheme.colorScheme.error
        'R', 'C' -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

/** 文件区展开集缓存（仓库根 → 是否展开）；默认展开，点击标题可收起给变动列表让出空间。 */
private val gitFilesExpansion = mutableMapOf<String, MutableState<Boolean>>()

/**
 * 底部文件区：可折叠标题 + 搜索框 + 文件树/过滤/内容命中。
 *
 * <p>文件区吸收剩余高度，搜索与文件树仍复用既有逻辑。
 */
@Composable
private fun ColumnScope.GitFilesSection(
    state: GitDrawerState,
    showToggle: Boolean,
    onGitQueryChange: (query: String) -> Unit,
    onGitSearch: (query: String) -> Unit,
    onOpenGitFile: (path: String) -> Unit,
    onSearchFocusChanged: (Boolean) -> Unit,
) {
    val expanded = remember(state.repoRoot) { gitFilesExpansion.getOrPut(state.repoRoot.orEmpty()) { mutableStateOf(true) } }
    val filesStateLabel = stringResource(if (expanded.value) R.string.terminal_git_expanded else R.string.terminal_git_collapsed)
    if (showToggle) {
        HorizontalDivider(Modifier.padding(top = 4.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable { expanded.value = !expanded.value }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp)
                    .semantics { stateDescription = filesStateLabel }
                    .testTag("git_files_toggle"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (expanded.value) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.terminal_git_files),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
    if (showToggle && !expanded.value) return
    GitSearchBar(state.search.query, onGitQueryChange, onSearchFocusChanged) { onGitSearch(state.search.query) }
    when {
        state.files.isEmpty() -> DrawerHint(R.string.terminal_git_empty_hint)
        state.search.searched != null && state.search.searched == state.search.query -> {
            when {
                state.search.searching -> DrawerHint(R.string.terminal_git_searching)
                state.search.hits.isEmpty() -> DrawerHint(R.string.terminal_git_search_empty)
                else -> GitHitList(state.search.hits, onOpenGitFile)
            }
        }
        state.search.query.isNotBlank() -> GitFilterList(state.files, state.search.query, onOpenGitFile)
        else -> GitFileTree(state.repoRoot.orEmpty(), state.files, onOpenGitFile)
    }
}

/** 搜索框：输入即过滤文件名，停顿后自动搜内容；尾部清除按钮恢复文件树。 */
@Composable
private fun GitSearchBar(
    query: String,
    onQueryChange: (query: String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onSearch: () -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 4.dp)
                .onFocusChanged { onFocusChanged(it.isFocused) }
                .testTag(TestTags.TERMINAL_GIT_SEARCH),
        label = {
            Text(stringResource(R.string.terminal_git_search_label), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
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
                        .padding(horizontal = 12.dp, vertical = 6.dp)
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
                .padding(start = (12 + row.depth * 16).dp, top = 6.dp, end = 12.dp, bottom = 6.dp)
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
