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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.AnchoredDropdownMenu
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerCallbacks
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerState
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerWidth
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.components.PocketDialog
import cn.qqtheme.pocketenv.shared.ui.components.SideDrawerContent
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning
import com.termux.view.TerminalView
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlin.math.abs

/** 抽屉面板宽度；外侧点击关闭层与面板保持一致。 */
private val DRAWER_WIDTH = GitDrawerWidth

/** 终端外壳：TopAppBar + 会话抽屉 + TerminalView（AndroidView）+ 额外按键。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(
    state: TerminalUiState,
    callbacks: TerminalCallbacks,
    terminalView: TerminalView,
) {
    // drawerState 为唯一真源：状态驱动 open/close 动画，返回键由官方抽屉重载处理
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    LaunchedEffect(state.drawerOpen) {
        if (state.drawerOpen) drawerState.open() else drawerState.close()
    }
    LaunchedEffect(drawerState) {
        // 丢弃新建抽屉的初始 false：它只是抽屉默认值而非用户关闭，否则返回本页会误关抽屉
        snapshotFlow { drawerState.isOpen }.drop(1).collectLatest { open ->
            callbacks.onDrawerChanged(open)
        }
    }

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
                    ModalDrawerSheet(drawerState = drawerState, modifier = Modifier.width(DRAWER_WIDTH)) {
                        SideDrawerContent(
                            sessions = state.sessions,
                            git =
                                GitDrawerState(
                                    repoRoot = state.repoRoot,
                                    files = state.repoFiles,
                                    changes = state.repoChanges,
                                    statusKnown = state.repoStatusKnown,
                                    loading = state.repoLoading,
                                    search = state.gitSearch,
                                    commitMessage = state.repoCommitMessage,
                                    busy = state.repoBusy,
                                ),
                            gitCallbacks =
                                GitDrawerCallbacks(
                                    onAction = callbacks::onGitAction,
                                    onMessageChange = callbacks::onGitMessageChange,
                                    onCommit = callbacks::onGitCommit,
                                    onStage = callbacks::onGitStage,
                                    onUnstage = callbacks::onGitUnstage,
                                    onDiscard = callbacks::onGitDiscard,
                                    onRename = callbacks::onGitRename,
                                    onDelete = callbacks::onGitDelete,
                                    onQueryChange = callbacks::onGitQueryChange,
                                    onSearch = callbacks::onGitSearch,
                                    onOpenFile = callbacks::onOpenGitFile,
                                ),
                            onClose = callbacks::onToggleDrawer,
                            onNewSession = callbacks::onNewSession,
                            onSwitchSession = callbacks::onSwitchSession,
                            onStopSession = callbacks::onStopSession,
                        )
                    }
                },
            ) {
                Box(Modifier.fillMaxSize()) {
                    PageScaffold(
                        title = state.title,
                        onBack = callbacks::onBack,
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
                                // AndroidView 会绘制在 Compose 之上，但抽屉 sheet 带 elevation
                                // 能盖住终端；故抽屉展开时不移除终端，保持其可见，只是被抽屉覆盖。
                                AndroidView(
                                    factory = { terminalView },
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp)
                                            .testTag(TestTags.TERMINAL_VIEW),
                                )
                                ExtraKeys(state, callbacks)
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
    AnchoredDropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false },
        anchor = {
            IconButton(onClick = { expanded = true }, modifier = Modifier.testTag(TestTags.TERMINAL_MENU)) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.menu_more))
            }
        },
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.menu_settings)) },
            onClick = {
                expanded = false
                callbacks.onOpenSettings()
            },
            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.menu_settings)) },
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
        // 结束会话：中断当前会话执行（运行中先弹确认），警告色与重启等破坏性操作一致
        DropdownMenuItem(
            text = { Text(stringResource(R.string.terminal_menu_stop_session), color = LocalPocketWarning.current) },
            onClick = {
                expanded = false
                callbacks.onStopCurrentSession()
            },
            leadingIcon = {
                Icon(
                    Icons.Default.Stop,
                    contentDescription = stringResource(R.string.terminal_menu_stop_session),
                    tint = LocalPocketWarning.current,
                )
            },
        )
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
private val ROW2 = listOf("/", "←", "↓", "↑", "→", "HOME", "END", "SIGINT")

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
                .then(if (needScroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                .swipeGuard(),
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
                            ).padding(horizontal = 1.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (active) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                            ).clickable { callbacks.onExtraKey(key) }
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

/**
 * 纵向滑动防护：按键行内一旦识别出明显纵向拖动，就消费后续事件，
 * 避免手指在按钮上滑动结束时被 [Modifier.clickable] 误判为点击。
 * 在 Initial 阶段消费，能先于按键的 tap 判定接管事件。
 */
private fun Modifier.swipeGuard(): Modifier =
    pointerInput(Unit) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var totalY = 0f
            var vertical = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (!vertical) {
                    totalY = change.position.y - down.position.y
                    if (abs(totalY) > slop) vertical = true
                }
                if (vertical) change.consume()
            }
        }
    }
