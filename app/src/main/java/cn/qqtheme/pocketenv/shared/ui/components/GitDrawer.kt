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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import cn.qqtheme.pocketenv.shared.model.GitOps
import cn.qqtheme.pocketenv.shared.model.GitSearchHit
import cn.qqtheme.pocketenv.shared.model.GitSearchState
import cn.qqtheme.pocketenv.shared.model.GitTreeRow
import cn.qqtheme.pocketenv.shared.ui.TestTags
import kotlinx.coroutines.delay

/** Git 管理抽屉宽度；终端页与项目台保持一致。 */
val GitDrawerWidth = 280.dp

/** Git 管理抽屉状态：仓库根、含状态的文件树、变动汇总、提交信息与进行中的操作。 */
data class GitDrawerState(
    val repoRoot: String? = null,
    val files: List<GitFileNode> = emptyList(),
    /** 已暂存/未暂存/未跟踪变动；null 表示尚未加载完成或加载失败。 */
    val changes: GitChanges? = null,
    /** 文件树状态是否已成功加载；false 时 null 状态不代表干净已跟踪文件，隐藏长按菜单。 */
    val statusKnown: Boolean = false,
    val loading: Boolean = false,
    val search: GitSearchState = GitSearchState(),
    val commitMessage: String = "",
    /** 暂存/取消暂存/放弃/重命名/删除等动作进行中，长按菜单操作禁用。 */
    val busy: Boolean = false,
)

/** 内容搜索防抖：输入停顿该时长后自动执行 git grep。 */
private const val SEARCH_DEBOUNCE_MILLIS = 300L

/** 可用高度低于该阈值时视为紧凑高度（IME 弹出或横屏矮屏），只保留当前输入相关区域。 */
private val GIT_COMPACT_HEIGHT = 420.dp

/** 紧凑高度下的聚焦模式：搜索优先保留搜索与结果，提交优先保留提交框与文件树。 */
private enum class GitCompactFocus { NONE, SEARCH, COMMIT }

/**
 * Git 管理抽屉：VSCode 风格源码管理面板。
 *
 * <p>顶部有暂存变动时显示提交信息 + 紧凑操作栏，下方为含 A/M/D/R/C/U/I 状态的仓库文件树；
 * 点击文件或右侧箭头打开编辑器，长按文件按状态弹出暂存/取消暂存/放弃/重命名/删除菜单。
 * 终端页与项目台共用本组件。
 *
 * @param onClose 点击标题栏关闭按钮
 * @param onGitConfig 点击标题栏齿轮：跳转设置页并打开 Git 配置菜单
 * @param onGitAction 操作 key：refresh / pull / push / log
 * @param onGitMessageChange 提交信息输入变化
 * @param onGitCommit 点击提交：只提交已暂存内容
 * @param onGitStage 暂存单个文件
 * @param onGitUnstage 取消暂存单个文件（重命名/复制带旧路径）
 * @param onGitDiscard 放弃单个文件的未提交改动（重命名/复制带旧路径）
 * @param onGitRename 重命名/移动已跟踪文件（弹窗输入完整相对路径）
 * @param onGitDelete 删除已跟踪文件（弹窗二次确认）
 */
@Composable
fun GitDrawerContent(
    state: GitDrawerState,
    onClose: () -> Unit,
    onGitConfig: () -> Unit,
    onGitAction: (key: String) -> Unit,
    onGitMessageChange: (message: String) -> Unit,
    onGitCommit: () -> Unit,
    onGitStage: (path: String) -> Unit,
    onGitUnstage: (path: String, originPath: String?) -> Unit,
    onGitDiscard: (path: String, kind: GitChangeKind, originPath: String?) -> Unit,
    onGitRename: (path: String) -> Unit,
    onGitDelete: (path: String) -> Unit,
    onGitQueryChange: (query: String) -> Unit,
    onGitSearch: (query: String) -> Unit,
    onOpenGitFile: (path: String) -> Unit,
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
    val actions =
        remember(onGitStage, onGitUnstage, onGitDiscard, onGitRename, onGitDelete, onOpenGitFile) {
            GitFileActions(
                open = onOpenGitFile,
                stage = onGitStage,
                unstage = onGitUnstage,
                discard = onGitDiscard,
                rename = onGitRename,
                delete = onGitDelete,
            )
        }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        val compact = maxHeight < GIT_COMPACT_HEIGHT
        // 只有已暂存内容才能提交：没有可提交项时整块提交栏隐藏
        val hasStagedChanges =
            state.changes
                ?.staged
                .orEmpty()
                .isNotEmpty()
        val focusMode =
            when {
                compact && searchFocused -> GitCompactFocus.SEARCH
                compact && commitFocused && hasStagedChanges -> GitCompactFocus.COMMIT
                else -> GitCompactFocus.NONE
            }
        Column(Modifier.fillMaxSize()) {
            GitDrawerHeader(state, onGitConfig, onGitAction, onClose)
            if (state.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                DrawerHint(R.string.terminal_git_loading)
                return@Column
            }
            if (state.repoRoot.isNullOrBlank()) {
                DrawerHint(R.string.terminal_git_no_files)
                return@Column
            }
            if (focusMode != GitCompactFocus.SEARCH && hasStagedChanges) {
                GitCommitBox(state, onGitMessageChange, onGitCommit) { commitFocused = it }
            }
            if (state.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth().heightIn(max = 2.dp))
            }
            if (focusMode == GitCompactFocus.NONE && !compact) {
                GitActionRow(onGitAction, enabled = !state.busy)
            }
            GitFilesSection(
                state = state,
                actions = actions,
                showSearch = focusMode != GitCompactFocus.COMMIT,
                onGitQueryChange = onGitQueryChange,
                onGitSearch = onGitSearch,
            ) { searchFocused = it }
        }
    }
}

/** 文件行动作集合，避免在各层重复拆装长参数列表。 */
private class GitFileActions(
    val open: (String) -> Unit,
    val stage: (String) -> Unit,
    val unstage: (String, String?) -> Unit,
    val discard: (String, GitChangeKind, String?) -> Unit,
    val rename: (String) -> Unit,
    val delete: (String) -> Unit,
)

/** 标题栏：标题 + 配置 + 刷新 + 关闭。 */
@Composable
private fun GitDrawerHeader(
    state: GitDrawerState,
    onGitConfig: () -> Unit,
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
            onClick = onGitConfig,
            modifier = Modifier.testTag("git_config"),
        ) {
            Icon(
                Icons.Default.Settings,
                contentDescription = stringResource(R.string.settings_git_config),
                modifier = Modifier.size(20.dp),
            )
        }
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

/** 顶部提交栏：胶囊输入框 + 右端内嵌「提交 (n)」按钮；由上层在存在暂存内容时展示。 */
@Composable
private fun GitCommitBox(
    state: GitDrawerState,
    onMessageChange: (String) -> Unit,
    onCommit: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
) {
    val stagedCount = state.changes?.staged?.size ?: 0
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
                    text = stringResource(R.string.terminal_git_commit_count, stagedCount),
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
    val shape = RoundedCornerShape(16.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.height(44.dp).onFocusChanged { onFocusChanged(it.isFocused) },
        enabled = enabled,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium,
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
private fun GitActionRow(
    onGitAction: (String) -> Unit,
    enabled: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement =
            androidx.compose.foundation.layout.Arrangement
                .spacedBy(4.dp),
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

/**
 * 底部文件区：搜索框 + 文件树/过滤/内容命中。
 *
 * <p>文件区吸收剩余高度；紧凑模式下提交聚焦只保留文件树，搜索聚焦保留搜索与结果。
 */
@Composable
private fun ColumnScope.GitFilesSection(
    state: GitDrawerState,
    actions: GitFileActions,
    showSearch: Boolean,
    onGitQueryChange: (query: String) -> Unit,
    onGitSearch: (query: String) -> Unit,
    onSearchFocusChanged: (Boolean) -> Unit,
) {
    if (showSearch) {
        GitSearchBar(state.search.query, onGitQueryChange, onSearchFocusChanged) { onGitSearch(state.search.query) }
    }
    val search = state.search
    when {
        state.files.isEmpty() -> DrawerHint(R.string.terminal_git_empty_hint)
        showSearch && search.searched != null && search.searched == search.query -> {
            when {
                search.searching -> DrawerHint(R.string.terminal_git_searching)
                search.hits.isEmpty() -> DrawerHint(R.string.terminal_git_search_empty)
                else -> GitHitList(search.hits, actions)
            }
        }
        showSearch && search.query.isNotBlank() -> GitFilterList(state.files, search.query, state.statusKnown, state.busy, actions)
        else -> GitFileTree(state.repoRoot.orEmpty(), state.files, state.statusKnown, state.busy, actions)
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

/** 文件名过滤结果：平铺命中文件（显示相对路径），支持打开与长按操作；无命中时提示。 */
@Composable
private fun ColumnScope.GitFilterList(
    files: List<GitFileNode>,
    query: String,
    statusKnown: Boolean,
    busy: Boolean,
    actions: GitFileActions,
) {
    val matched = remember(files, query) { flatFiles(GitOps.filterTree(files, query)) }
    if (matched.isEmpty()) {
        DrawerHint(R.string.terminal_git_search_no_file)
        return
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        items(matched, key = { it.path }) { file ->
            GitFileRow(
                node = file,
                startPadding = 12.dp,
                statusKnown = statusKnown,
                busy = busy,
                actions = actions,
                displayPath = true,
            )
        }
    }
}

/** 内容搜索命中：路径:行号 + 行内容，点击打开文件。 */
@Composable
private fun ColumnScope.GitHitList(
    hits: List<GitSearchHit>,
    actions: GitFileActions,
) {
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        items(hits, key = { "${it.path}:${it.line}" }) { hit ->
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

/** 文件树：按展开集展平为行，目录点击折叠/展开，文件点击/长按交给对应动作。 */
@Composable
private fun ColumnScope.GitFileTree(
    repoRoot: String,
    nodes: List<GitFileNode>,
    statusKnown: Boolean,
    busy: Boolean,
    actions: GitFileActions,
) {
    val expanded =
        remember(repoRoot) {
            gitTreeExpansion.getOrPut(repoRoot) { mutableStateOf(setOf<String>()) }
        }
    val rows = GitOps.visibleRows(nodes, expanded.value)
    LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("git_file_tree")) {
        items(rows, key = { it.node.path }) { row ->
            if (row.node.isDir) {
                GitDirectoryRow(row, expanded)
            } else {
                GitFileRow(
                    node = row.node,
                    startPadding = (12 + row.depth * 16).dp,
                    statusKnown = statusKnown,
                    busy = busy,
                    actions = actions,
                    displayPath = false,
                )
            }
        }
    }
}

@Composable
private fun GitDirectoryRow(
    row: GitTreeRow,
    expanded: MutableState<Set<String>>,
) {
    val node = row.node
    val open = expanded.value.contains(node.path)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable {
                    expanded.value = if (open) expanded.value - node.path else expanded.value + node.path
                }.heightIn(min = 48.dp)
                .padding(start = (12 + row.depth * 16).dp, top = 6.dp, end = 12.dp, bottom = 6.dp)
                .testTag("git_file_${node.path}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(18.dp))
        Icon(
            Icons.Default.Folder,
            contentDescription = null,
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
    // 纯忽略文件不提供菜单；暂存删除与工作区忽略并存的合并态仍允许取消暂存/放弃
    val ignoredOnly = status?.ignored == true && !status.staged && !status.unstaged
    val menuEnabled = statusKnown && !ignoredOnly
    val statusLabel = status?.let { fileStatusLabel(it.marker) }
    val description = if (statusLabel == null) node.path else "$statusLabel · ${node.path}"
    Box {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { actions.open(node.path) },
                        onLongClick = {
                            // 状态未知或忽略文件不提供长按菜单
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
            Icon(
                Icons.Default.Description,
                contentDescription = null,
                modifier = Modifier.padding(start = 4.dp).size(18.dp),
            )
            Text(
                text = if (displayPath) node.path else node.name,
                style = MaterialTheme.typography.bodyMedium,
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
    ) {
        val current = status
        // 纯未跟踪：可暂存或放弃（删除未跟踪文件），不提供重命名/删除；
        // 若同一路径同时有暂存删除，则继续按已跟踪变动提供取消暂存/放弃
        if (current != null && current.untracked && !current.staged && !current.unstaged) {
            GitMenuItem("stage", path, R.string.terminal_git_stage, busy) {
                onAction()
                actions.stage(path)
            }
            GitMenuItem("discard", path, R.string.terminal_git_discard, busy, danger = true) {
                onAction()
                actions.discard(path, GitChangeKind.UNTRACKED, null)
            }
            return@DropdownMenu
        }
        if (current != null) {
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
        // 已确认的已跟踪文件（干净或变动，且非未跟踪/忽略）支持重命名/删除
        if (current == null || (!current.untracked && !current.ignored)) {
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
            'U' -> R.string.terminal_git_status_untracked
            'I' -> R.string.terminal_git_status_ignored
            else -> R.string.terminal_git_status_other
        },
    )

/** VSCode 风格状态色：新增/未跟踪绿，删除红，重命名/复制靛，修改/忽略中性灰（不占用主操作青蓝）。 */
@Composable
private fun fileStatusColor(status: Char): Color =
    when (status) {
        'A', 'U' -> MaterialTheme.colorScheme.tertiary
        'D' -> MaterialTheme.colorScheme.error
        'R', 'C' -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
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
