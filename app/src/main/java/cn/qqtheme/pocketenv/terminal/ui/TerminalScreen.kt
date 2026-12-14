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
package cn.qqtheme.pocketenv.terminal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.GitOps
import cn.qqtheme.pocketenv.shared.model.GitTreeRow
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.components.PocketDialog
import cn.qqtheme.pocketenv.shared.ui.components.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning
import com.termux.view.TerminalView
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs

/** 抽屉面板宽度；外侧点击关闭层与面板保持一致。 */
private val DRAWER_WIDTH = 280.dp

/** 终端外壳：TopAppBar + 会话抽屉 + TerminalView（AndroidView）+ 额外按键。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(
    state: TerminalUiState,
    callbacks: TerminalCallbacks,
    terminalView: TerminalView,
    snackbarHostState: SnackbarHostState? = null,
    snackbarRemainingSeconds: androidx.compose.runtime.MutableState<Int>? = null,
) {
    // 命令/会话抽屉与 Git 管理抽屉共用一个面板：按当前打开者切换内容。
    val anyDrawerOpen = state.drawerOpen || state.gitDrawerOpen
    val drawerState =
        rememberDrawerState(
            initialValue = if (anyDrawerOpen) DrawerValue.Open else DrawerValue.Closed,
        )
    LaunchedEffect(anyDrawerOpen) {
        drawerState.snapTo(if (anyDrawerOpen) DrawerValue.Open else DrawerValue.Closed)
    }
    LaunchedEffect(drawerState) {
        snapshotFlow { drawerState.isOpen }.collectLatest { open ->
            callbacks.onDrawerChanged(open)
        }
    }
    // 抽屉展开时系统返回先关抽屉，不退出终端目的地。
    BackHandler(enabled = anyDrawerOpen) { callbacks.onDrawerChanged(false) }

    Box {
        // 抽屉手势挂在包裹 ModalNavigationDrawer 的祖先 Box 上：抽屉打开时 scrim 与面板
        // 会覆盖内容层，挂在内容上收不到手势；作为祖先仍能在 Initial 阶段识别水平侧滑，
        // 从而支持「右滑打开、左滑关闭」。纵向/斜向/点击仍放行给内容与抽屉列表。
        Box(
            Modifier
                .fillMaxSize()
                .drawerSwipe(drawerState.isOpen, callbacks::onToggleDrawer),
        ) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = false,
                drawerContent = {
                    ModalDrawerSheet(modifier = Modifier.width(DRAWER_WIDTH)) {
                        if (state.gitDrawerOpen) GitDrawerContent(state, callbacks) else DrawerContent(state, callbacks)
                    }
                },
            ) {
                Box(Modifier.fillMaxSize()) {
                    PageScaffold(
                        title = state.title,
                        onBack = callbacks::onBack,
                        snackbarHostState = snackbarHostState,
                        snackbarRemainingSeconds = snackbarRemainingSeconds,
                        // 终端是主工作区：宽屏也保持全宽，多出的列宽直接给终端
                        maxContentWidth = Dp.Infinity,
                        actions = {
                            IconButton(onClick = callbacks::onToggleDrawer) {
                                Icon(
                                    painterResource(R.drawable.ic_sessions),
                                    contentDescription = stringResource(R.string.terminal_drawer_title),
                                    tint = LocalContentColor.current,
                                )
                            }
                            OverflowMenu(state, callbacks)
                        },
                    ) { padding ->
                        Column(
                            Modifier
                                .padding(padding)
                                .consumeWindowInsets(padding)
                                .imePadding()
                                .fillMaxSize(),
                        ) {
                            if (state.installVisible) {
                                InstallPanel(state)
                            } else {
                                // AndroidView 会被绘制在 Compose 之上，抽屉展开时先移除终端视图，
                                // 否则抽屉内容会被终端画布遮挡。
                                if (drawerState.isOpen) {
                                    Box(Modifier.weight(1f).fillMaxWidth())
                                } else {
                                    AndroidView(
                                        factory = { terminalView },
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp)
                                                .testTag(TestTags.TERMINAL_VIEW),
                                    )
                                }
                                if (!drawerState.isOpen) ExtraKeys(state, callbacks)
                            }
                        }
                    }
                }
            }
            // 抽屉打开时覆盖面板外区域：点击即关闭。放在手势祖先内部，
            // 保证左滑关闭仍由 drawerSwipe 优先处理。
            if (drawerState.isOpen) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(start = DRAWER_WIDTH)
                        .pointerInput(Unit) { detectTapGestures { callbacks.onToggleDrawer() } }
                        .testTag(TestTags.TERMINAL_DRAWER_OUTSIDE),
                )
            }
        }
        state.dialog?.let { dialog ->
            PocketDialog(
                state = dialog,
                snackbarHostState = snackbarHostState,
                onEvent = { event -> callbacks.onDialogEvent(event) },
            )
        }
    }
}

@Composable
private fun OverflowMenu(
    state: TerminalUiState,
    callbacks: TerminalCallbacks,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.testTag(TestTags.TERMINAL_MENU)) {
            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.menu_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_settings)) },
                onClick = {
                    expanded = false
                    callbacks.onOpenSettings()
                },
                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.menu_settings)) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.terminal_menu_git)) },
                onClick = {
                    expanded = false
                    callbacks.onGitManagement()
                },
                leadingIcon = { Icon(Icons.Default.Code, contentDescription = stringResource(R.string.terminal_menu_git)) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.terminal_menu_keyboard)) },
                onClick = {
                    expanded = false
                    callbacks.onShowKeyboard()
                },
                leadingIcon = { Icon(Icons.Default.Keyboard, contentDescription = stringResource(R.string.terminal_menu_keyboard)) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.terminal_menu_keep_awake)) },
                trailingIcon = {
                    if (state.wakeLock) {
                        Icon(Icons.Default.Check, contentDescription = null)
                    }
                },
                leadingIcon = { Icon(Icons.Default.Power, contentDescription = stringResource(R.string.terminal_menu_keep_awake)) },
                onClick = {
                    expanded = false
                    callbacks.onToggleWakeLock()
                },
                modifier = Modifier.semantics { selected = state.wakeLock },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.terminal_menu_restart), color = LocalPocketWarning.current) },
                onClick = {
                    expanded = false
                    callbacks.onRestartEnvironment()
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.RestartAlt,
                        contentDescription = stringResource(R.string.terminal_menu_restart),
                        tint = LocalPocketWarning.current,
                    )
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.terminal_menu_exit), color = MaterialTheme.colorScheme.error) },
                onClick = {
                    expanded = false
                    callbacks.onExit()
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Logout,
                        contentDescription = stringResource(R.string.terminal_menu_exit),
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
            )
        }
    }
}

@Composable
private fun InstallPanel(state: TerminalUiState) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = state.installStatus,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(bottom = 16.dp),
        )
        LinearProgressIndicator(
            progress = { state.installProgress / 1000f },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private val ROW1 = listOf("ESC", "TAB", "SHIFT", "CTRL", "ALT", "ENTER", "BKSP", "DEL")
private val ROW2 = listOf("←", "↓", "↑", "→", "HOME", "END", "CLEAR", "SIGINT")

@Composable
private fun ExtraKeys(
    state: TerminalUiState,
    callbacks: TerminalCallbacks,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 4.dp),
    ) {
        KeyRow(ROW1, state, callbacks)
        KeyRow(ROW2, state, callbacks)
    }
}

@Composable
private fun KeyRow(
    keys: List<String>,
    state: TerminalUiState,
    callbacks: TerminalCallbacks,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(48.dp)) {
        // 每键至少 48dp：宽度够就平分填满，不够（窄屏/大字号）则横向滚动保证触控目标。
        val needScroll = maxWidth < 48.dp * keys.size
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (needScroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
        ) {
            keys.forEach { key ->
                val active =
                    when (key) {
                        "CTRL" -> state.ctrlDown
                        "ALT" -> state.altDown
                        "SHIFT" -> state.shiftDown
                        else -> false
                    }
                val stateDesc = if (active) stringResource(R.string.state_activated) else stringResource(R.string.state_deactivated)
                Box(
                    modifier =
                        Modifier
                            .then(
                                if (needScroll) {
                                    Modifier.widthIn(min = 48.dp).fillMaxHeight()
                                } else {
                                    Modifier.weight(1f).fillMaxHeight()
                                },
                            ).padding(horizontal = 1.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { callbacks.onExtraKey(key) }
                            .testTag(TestTags.extraKey(key))
                            .semantics {
                                this.role = Role.Button
                                this.stateDescription = stateDesc
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = key,
                        style = MaterialTheme.typography.labelMedium,
                        color =
                            if (active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerContent(
    state: TerminalUiState,
    callbacks: TerminalCallbacks,
) {
    Column(Modifier.fillMaxSize()) {
        DrawerHeader(callbacks)
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
        ) {
            SectionLabel(R.string.terminal_section_commands, state.commands.size)
            if (state.commands.isEmpty()) {
                DrawerHint(R.string.terminal_no_commands)
            } else {
                state.commands.forEachIndexed { index, command ->
                    CommandRow(index, command, callbacks)
                }
            }
            SectionLabel(R.string.terminal_section_sessions, state.sessions.size)
            if (state.sessions.isEmpty()) {
                DrawerHint(R.string.terminal_no_sessions)
            } else {
                state.sessions.forEachIndexed { index, session ->
                    SessionRow(index, session, callbacks)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = callbacks::onNewCommand,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = LocalContentColor.current)
                Text(
                    text = stringResource(R.string.terminal_action_new_command),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            Button(
                onClick = callbacks::onNewSession,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = LocalContentColor.current)
                Text(
                    text = stringResource(R.string.terminal_action_new_session),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}

/** Git 管理抽屉：顶部工具栏（拉取/提交/推送/历史）+ 全仓库受版本管理文件树。 */
@Composable
private fun GitDrawerContent(
    state: TerminalUiState,
    callbacks: TerminalCallbacks,
) {
    Column(Modifier.fillMaxSize()) {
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
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = callbacks::onToggleDrawer,
                modifier = Modifier.testTag(TestTags.TERMINAL_GIT_DRAWER_CLOSE),
            ) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.terminal_drawer_close))
            }
        }
        if (!state.repoRoot.isNullOrBlank()) {
            GitToolbar(callbacks)
        }
        if (state.repoLoading) {
            DrawerHint(R.string.terminal_git_loading)
        } else if (state.repoFiles.isEmpty()) {
            DrawerHint(R.string.terminal_git_no_files)
        } else {
            GitFileTree(state.repoFiles, callbacks)
        }
    }
}

/** Git 管理抽屉工具栏：拉取/提交/推送/历史，动作经 [TerminalCallbacks.onGitAction] 在仓库根执行。 */
@Composable
private fun GitToolbar(callbacks: TerminalCallbacks) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        GitToolbarButton(R.string.terminal_git_pull, "pull", callbacks)
        GitToolbarButton(R.string.terminal_git_commit, "commit", callbacks)
        GitToolbarButton(R.string.terminal_git_push, "push", callbacks)
        GitToolbarButton(R.string.terminal_git_log, "log", callbacks)
    }
}

@Composable
private fun RowScope.GitToolbarButton(
    labelRes: Int,
    key: String,
    callbacks: TerminalCallbacks,
) {
    TextButton(
        onClick = { callbacks.onGitAction(key) },
        modifier = Modifier.weight(1f).testTag("git_action_$key"),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
    ) {
        Text(stringResource(labelRes), style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

/** 文件树：按展开集展平为行，目录点击折叠/展开，文件点击交给宿主打开编辑器。 */
@Composable
private fun ColumnScope.GitFileTree(
    nodes: List<GitFileNode>,
    callbacks: TerminalCallbacks,
) {
    val expanded = remember { mutableStateOf(setOf<String>()) }
    val rows = GitOps.visibleRows(nodes, expanded.value)
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        items(rows) { row ->
            GitFileTreeRow(row, expanded, callbacks)
        }
    }
}

@Composable
private fun GitFileTreeRow(
    row: GitTreeRow,
    expanded: MutableState<Set<String>>,
    callbacks: TerminalCallbacks,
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
                        callbacks.onOpenGitFile(node.path)
                    }
                }.padding(start = (12 + row.depth * 16).dp, top = 8.dp, end = 12.dp, bottom = 8.dp)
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

@Composable
private fun DrawerHeader(callbacks: TerminalCallbacks) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.terminal_drawer_title),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = callbacks::onToggleDrawer,
            modifier = Modifier.testTag(TestTags.TERMINAL_DRAWER_CLOSE),
        ) {
            Icon(
                Icons.Default.Close,
                contentDescription = stringResource(R.string.terminal_drawer_close),
            )
        }
    }
}

@Composable
private fun SectionLabel(
    titleRes: Int,
    count: Int,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DrawerHint(textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun CommandRow(
    index: Int,
    command: String,
    callbacks: TerminalCallbacks,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .heightIn(min = 56.dp)
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = command,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
            )
            DrawerMoreMenu(
                label = command,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(TestTags.commandMenu(index)),
            ) { dismiss ->
                DrawerMenuItem(
                    R.string.terminal_run,
                    Icons.Default.PlayArrow,
                    color = MaterialTheme.colorScheme.primary,
                    onClick = {
                        dismiss()
                        callbacks.onRunCommand(index)
                    },
                    modifier = Modifier.testTag(TestTags.commandRun(index)),
                )
                DrawerMenuItem(R.string.terminal_edit, Icons.Default.Edit) {
                    dismiss()
                    callbacks.onEditCommand(index)
                }
                DrawerMenuItem(
                    R.string.terminal_delete,
                    Icons.Default.Delete,
                    color = MaterialTheme.colorScheme.error,
                ) {
                    dismiss()
                    callbacks.onDeleteCommand(index)
                }
            }
        }
    }
}

@Composable
private fun SessionRow(
    index: Int,
    session: SessionItem,
    callbacks: TerminalCallbacks,
) {
    val foreground =
        if (session.current) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    val label =
        if (session.running) {
            session.label
        } else {
            stringResource(R.string.terminal_session_exited, session.label)
        }
    val state =
        stringResource(
            if (session.running) R.string.terminal_session_running else R.string.terminal_session_exited_state,
        )
    Surface(
        color =
            if (session.current) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .heightIn(min = 56.dp)
                    .semantics(mergeDescendants = true) { stateDescription = state }
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (session.running) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    ),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (session.current) {
                Text(
                    text = stringResource(R.string.terminal_current),
                    style = MaterialTheme.typography.labelMedium,
                    color = foreground,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            DrawerMoreMenu(
                label = session.label,
                tint = if (session.current) foreground else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(TestTags.sessionMenu(index)),
            ) { dismiss ->
                if (!session.current) {
                    DrawerMenuItem(
                        R.string.terminal_switch,
                        Icons.Default.PlayArrow,
                        color = MaterialTheme.colorScheme.primary,
                        onClick = {
                            dismiss()
                            callbacks.onSwitchSession(index)
                        },
                        modifier = Modifier.testTag(TestTags.sessionSwitch(index)),
                    )
                }
                DrawerMenuItem(
                    R.string.terminal_stop,
                    Icons.Default.Stop,
                    color = LocalPocketWarning.current,
                ) {
                    dismiss()
                    callbacks.onStopSession(index)
                }
            }
        }
    }
}

@Composable
private fun DrawerIconAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun DrawerMoreMenu(
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    content: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        DrawerIconAction(
            icon = Icons.Default.MoreVert,
            label = stringResource(R.string.terminal_more_named, label),
            tint = tint,
            modifier = modifier,
        ) { menuOpen = true }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            content { menuOpen = false }
        }
    }
}

@Composable
private fun DrawerMenuItem(
    labelRes: Int,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(labelRes), color = color) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = color) },
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * 只识别水平侧滑的抽屉手势：纵向或明显斜向的滑动交给终端处理，避免误触抽屉。
 * 在 Initial 阶段判断，能在 TerminalView 消费事件前决定是否接管。
 */
private fun Modifier.drawerSwipe(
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
