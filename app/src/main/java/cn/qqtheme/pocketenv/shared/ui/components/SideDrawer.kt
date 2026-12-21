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

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.ui.GitDrawerAction
import cn.qqtheme.pocketenv.shared.ui.TestTags
import kotlinx.coroutines.delay
import kotlin.math.abs

/** 内容搜索防抖：输入停顿该时长后自动执行 git grep。 */
private const val SEARCH_DEBOUNCE_MILLIS = 300L

/** 可用高度低于该阈值时视为紧凑高度（IME 弹出或横屏矮屏），只保留当前输入相关区域。 */
private val GIT_COMPACT_HEIGHT = 420.dp

/** 紧凑高度下的聚焦模式：搜索优先保留搜索与结果，提交优先保留提交框与文件树。 */
private enum class GitCompactFocus { NONE, SEARCH, COMMIT }

/**
 * 侧边栏统一抽屉：顶部标题 + 关闭按钮，下方为一个整体滚动的列表。
 *
 * <p>列表按「会话列表 → 源码控制」两个分组排列，共用同一条 LazyColumn，
 * 终端页与项目台共用本组件；项目台没有挂载 TerminalView，会话快照的
 * [SessionItem.current] 恒为 false。
 *
 * @param sessions 会话快照
 * @param git Git 分组状态
 * @param gitCallbacks Git 分组交互入口
 * @param onClose 点击关闭按钮
 * @param onNewSession 点击「会话列表」分组标题右侧的新建按钮
 * @param onSwitchSession 点击会话行切换
 * @param onStopSession 长按会话行结束该会话；非 null 时会话分组标题才提供 ⓘ 长按提示（项目台未接入传 null）
 */
@Composable
fun SideDrawerContent(
    sessions: List<SessionItem>,
    git: GitDrawerState,
    gitCallbacks: GitDrawerCallbacks,
    onClose: () -> Unit,
    onNewSession: () -> Unit,
    onSwitchSession: (index: Int) -> Unit,
    onStopSession: ((index: Int) -> Unit)? = null,
) {
    val fileActions =
        remember(gitCallbacks) {
            GitFileActions(
                open = gitCallbacks.onOpenFile,
                stage = gitCallbacks.onStage,
                unstage = gitCallbacks.onUnstage,
                discard = gitCallbacks.onDiscard,
                diff = gitCallbacks.onDiff,
                rename = gitCallbacks.onRename,
                delete = gitCallbacks.onDelete,
            )
        }
    val searched by rememberUpdatedState(git.search.searched)
    LaunchedEffect(git.search.query) {
        val query = git.search.query
        if (query.isBlank() || searched == query) return@LaunchedEffect
        delay(SEARCH_DEBOUNCE_MILLIS)
        if (searched == query) return@LaunchedEffect
        gitCallbacks.onSearch(query)
    }
    var searchFocused by remember { mutableStateOf(false) }
    var commitFocused by remember { mutableStateOf(false) }
    val expanded = remember(git.repoRoot) { gitExpansionState(git.repoRoot.orEmpty()) }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        val compact = maxHeight < GIT_COMPACT_HEIGHT
        // 有非 H/! 状态的文件时显示提交栏；提交按钮仍只在存在暂存内容时可用
        val hasChanges = git.files.any { it.hasPendingChange() }
        val focusMode =
            when {
                // 提交栏与搜索框二选一：搜索只在无变动时出现，聚焦提交只在有变动时生效
                compact && !hasChanges && searchFocused -> GitCompactFocus.SEARCH
                compact && hasChanges && commitFocused -> GitCompactFocus.COMMIT
                else -> GitCompactFocus.NONE
            }
        Column(Modifier.fillMaxSize()) {
            DrawerHeader(onClose)
            LazyColumn(Modifier.fillMaxSize().testTag(TestTags.DRAWER_LIST)) {
                // 紧凑高度下聚焦 Git 输入（搜索/提交）时收起会话分组，把空间让给当前输入与结果
                if (focusMode == GitCompactFocus.NONE) {
                    sessionGroup(sessions, onNewSession, onSwitchSession, onStopSession)
                }
                gitGroup(
                    state = git,
                    callbacks = gitCallbacks,
                    actions = fileActions,
                    expanded = expanded,
                    focusMode = focusMode,
                    hasChanges = hasChanges,
                    onSearchFocusChanged = { searchFocused = it },
                    onCommitFocusChanged = { commitFocused = it },
                )
            }
        }
    }
}

/** 会话分组：分组标题（含 ⓘ 长按提示与「＋ 新建会话」）+ 空态提示 + 会话行。 */
private fun LazyListScope.sessionGroup(
    sessions: List<SessionItem>,
    onNewSession: () -> Unit,
    onSwitchSession: (index: Int) -> Unit,
    onStopSession: ((index: Int) -> Unit)?,
) {
    item(key = "drawer-sessions-header") {
        DrawerGroupHeader(R.string.terminal_drawer_title) {
            // 长按操作是隐藏手势：接入结束菜单的页面（终端页与项目台）提供 ⓘ 弹层告知
            if (onStopSession != null) {
                var hintOpen by remember { mutableStateOf(false) }
                AnchoredInfoPopup(
                    expanded = hintOpen,
                    onDismissRequest = { hintOpen = false },
                    width = 200.dp,
                    anchor = {
                        IconButton(
                            onClick = { hintOpen = true },
                            modifier = Modifier.testTag("session_action_hint"),
                        ) {
                            Icon(
                                Icons.Outlined.Info,
                                contentDescription = stringResource(R.string.terminal_hint_long_press_menu),
                            )
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.terminal_hint_long_press_menu),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            IconButton(
                onClick = onNewSession,
                modifier = Modifier.testTag(TestTags.SESSION_NEW),
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = stringResource(R.string.terminal_action_new_session),
                )
            }
        }
    }
    if (sessions.isEmpty()) {
        item(key = "drawer-sessions-empty") { DrawerHint(R.string.terminal_no_sessions) }
    }
    itemsIndexed(sessions, key = { index, _ -> "drawer-session-$index" }) { index, session ->
        SessionRow(index, session, onSwitchSession, onStopSession)
    }
}

/**
 * Git 分组：分组标题 + 加载态/空态，或（操作栏 + 提交栏/搜索框 + 文件树/命中）。
 *
 * <p>操作栏（拉取/推送/历史）在上，提交栏与搜索框在它下方二选一：有变动时显示提交栏，
 * 无变动时显示搜索框。紧凑高度下聚焦搜索只保留搜索与结果，聚焦提交只保留提交框与文件树。
 */
private fun LazyListScope.gitGroup(
    state: GitDrawerState,
    callbacks: GitDrawerCallbacks,
    actions: GitFileActions,
    expanded: MutableState<Set<String>>,
    focusMode: GitCompactFocus,
    hasChanges: Boolean,
    onSearchFocusChanged: (Boolean) -> Unit,
    onCommitFocusChanged: (Boolean) -> Unit,
) {
    item(key = "drawer-git-header") {
        HorizontalDivider(Modifier.padding(top = 8.dp))
        DrawerGroupHeader(R.string.terminal_menu_git) {
            // 仓库已加载时提供字母对照与手动刷新；首次加载或忙碌期间禁用刷新
            if (state.repoRoot != null) {
                var legendOpen by remember { mutableStateOf(false) }
                AnchoredInfoPopup(
                    expanded = legendOpen,
                    onDismissRequest = { legendOpen = false },
                    width = GitLegendPopupWidth,
                    anchor = {
                        IconButton(
                            onClick = { legendOpen = true },
                            modifier = Modifier.testTag("git_action_legend"),
                        ) {
                            Icon(
                                Icons.Outlined.Info,
                                contentDescription = stringResource(R.string.terminal_git_legend_title),
                            )
                        }
                    },
                ) { GitLegend() }
                IconButton(
                    onClick = { callbacks.onAction(GitDrawerAction.REFRESH) },
                    enabled = !state.busy && !state.loading,
                    modifier = Modifier.testTag("git_action_refresh"),
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.terminal_git_refresh),
                    )
                }
            }
        }
    }
    when {
        // 首次加载无数据时显示完整加载提示；已有数据的原地刷新仅显示细进度条，避免文件树闪烁
        state.loading && state.repoRoot.isNullOrBlank() ->
            item(key = "drawer-git-loading") { GitLoadingHint(R.string.terminal_git_loading) }

        state.repoRoot.isNullOrBlank() ->
            if (state.workspaceDirs.isEmpty()) {
                item(key = "drawer-git-empty") { DrawerHint(R.string.terminal_git_no_files) }
            } else {
                workspaceDirItems(state.workspaceDirs, callbacks.onWorkspaceDir)
            }

        else -> {
            if (state.loading) {
                item(key = "drawer-git-refreshing") { GitBusyIndicator() }
            }
            if (state.busy) {
                item(key = "drawer-git-busy") { GitBusyIndicator() }
            }
            if (focusMode == GitCompactFocus.NONE) {
                item(key = "drawer-git-actions") {
                    GitActionRow(callbacks.onAction, enabled = !state.busy)
                }
            }
            // 提交栏与搜索框占用同一位置，放在拉取/推送/历史工具栏之下：有变动先提交，无变动再搜索
            if (hasChanges) {
                item(key = "drawer-git-commit") {
                    GitCommitBox(state, callbacks.onMessageChange, callbacks.onCommit, onCommitFocusChanged)
                }
            } else {
                item(key = "drawer-git-search") {
                    GitSearchBar(
                        query = state.search.query,
                        onQueryChange = callbacks.onQueryChange,
                        onFocusChanged = onSearchFocusChanged,
                        onSearch = { callbacks.onSearch(state.search.query) },
                    )
                }
            }
            gitContentItems(state = state, actions = actions, expanded = expanded, onWorkspaceDir = callbacks.onWorkspaceDir)
        }
    }
}

/** 抽屉标题栏：总标题 + 关闭按钮。 */
@Composable
private fun DrawerHeader(onClose: () -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(start = 24.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.terminal_drawer_title_combined),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier.testTag(TestTags.TERMINAL_DRAWER_CLOSE),
        ) {
            Icon(
                Icons.Default.Close,
                contentDescription = stringResource(R.string.terminal_drawer_close),
            )
        }
    }
}

/** 分组标题：标题 + 可选右侧动作。 */
@Composable
private fun DrawerGroupHeader(
    titleRes: Int,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}

/**
 * 只识别水平侧滑的抽屉手势：纵向或明显斜向的滑动交给内容处理，避免误触抽屉。
 * 在 Initial 阶段判断，能在 TerminalView 消费事件前决定是否接管。
 */
fun Modifier.drawerSwipe(
    open: Boolean,
    onToggle: () -> Unit,
): Modifier =
    pointerInput(open) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var totalX = 0f
            var totalY = 0f
            var horizontal = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                totalX = change.position.x - down.position.x
                totalY = change.position.y - down.position.y
                if (!horizontal) {
                    // 纵向或斜向先越界：放弃本次手势，不拦截终端滚动/选择。
                    if (abs(totalY) > slop && abs(totalY) >= abs(totalX)) break
                    if (abs(totalX) > slop) {
                        if (abs(totalX) <= abs(totalY) * 1.5f) break
                        horizontal = true
                    }
                }
                if (horizontal) change.consume()
            }
            if (horizontal && abs(totalX) > slop) {
                if (open) {
                    if (totalX < 0) onToggle()
                } else if (totalX > 0) {
                    onToggle()
                }
            }
        }
    }

/** 文件树中是否有非「无变动 H」/「忽略 !」的条目（目录按子树聚合状态判断）。 */
private fun GitFileNode.hasPendingChange(): Boolean =
    status?.let { it.marker != 'H' && it.marker != '!' } == true ||
        (isDir && children.any { it.hasPendingChange() })
