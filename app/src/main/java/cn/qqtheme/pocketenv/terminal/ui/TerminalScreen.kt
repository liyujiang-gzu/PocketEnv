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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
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
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.components.PocketDialog
import cn.qqtheme.pocketenv.shared.ui.components.SideDrawerContent
import cn.qqtheme.pocketenv.shared.ui.components.SideDrawerLayout
import cn.qqtheme.pocketenv.shared.ui.components.drawerSwipe
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketDarkTheme
import com.termux.view.TerminalView
import kotlin.math.abs

/** 终端画布底色：与模拟器默认背景一致，明亮纯白、暗夜纯黑。 */
internal val TerminalBackgroundLight = Color(TerminalPalette.LIGHT_BACKGROUND)
internal val TerminalBackgroundDark = Color(TerminalPalette.DARK_BACKGROUND)

/** 终端外壳：TopAppBar + 会话抽屉 + TerminalView（AndroidView）+ 额外按键。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(
    state: TerminalUiState,
    callbacks: TerminalCallbacks,
    terminalView: TerminalView,
    inputBox: TerminalInputBox? = null,
) {
    // 输入宿主承接系统输入法连接（普通文本多行 + 组词隔离）；未传入时复用已有宿主或按终端视图缓存一个。
    val terminalHost =
        inputBox ?: remember(terminalView) {
            (terminalView.parent as? TerminalInputBox) ?: TerminalInputBox(terminalView.context, terminalView)
        }
    SideDrawerLayout(
        open = state.drawerOpen,
        onOpen = callbacks::onOpenDrawer,
        onClose = { callbacks.onDrawerChanged(false) },
        onDrawerChanged = callbacks::onDrawerChanged,
        // 快捷键行有横向滚动：整屏侧滑会黑洞其手势，侧滑只挂在终端画布上
        swipeEnabled = false,
        drawerContent = {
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
                        workspaceDirs = state.repoWorkspaceDirs,
                    ),
                gitCallbacks =
                    GitDrawerCallbacks(
                        onAction = callbacks::onGitAction,
                        onStage = callbacks::onGitStage,
                        onUnstage = callbacks::onGitUnstage,
                        onDiscard = callbacks::onGitDiscard,
                        onRename = callbacks::onGitRename,
                        onDelete = callbacks::onGitDelete,
                        onQueryChange = callbacks::onGitQueryChange,
                        onSearch = callbacks::onGitSearch,
                        onOpenFile = callbacks::onOpenGitFile,
                        onDiff = callbacks::onGitDiff,
                        onWorkspaceDir = callbacks::onGitWorkspaceDir,
                    ),
                onClose = { callbacks.onDrawerChanged(false) },
                onNewSession = callbacks::onNewSession,
                onSwitchSession = callbacks::onSwitchSession,
                onStopSession = callbacks::onStopSession,
            )
        },
        scrimModifier = Modifier.testTag(TestTags.TERMINAL_DRAWER_OUTSIDE),
        overlay = {
            state.dialog?.let { dialog ->
                PocketDialog(
                    state = dialog,
                    onEvent = { event -> callbacks.onDialogEvent(event) },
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
                // 侧边栏入口紧挨返回箭头，右侧留给标题与溢出菜单
                leadingActions = {
                    IconButton(onClick = callbacks::onOpenDrawer) {
                        Icon(
                            Icons.AutoMirrored.Filled.ViewSidebar,
                            contentDescription = stringResource(R.string.drawer_open),
                            tint = LocalContentColor.current,
                        )
                    }
                },
                actions = { OverflowMenu(state, callbacks) },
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
                        // 画布底色交给 View 背景：TerminalRenderer 跳过默认背景格的重绘，
                        // 只有 View 背景能让整块区域换色。
                        val darkTheme = LocalPocketDarkTheme.current
                        val terminalBackground = if (darkTheme) TerminalBackgroundDark else TerminalBackgroundLight
                        // 主题切换时同步模拟器色板；会话首次挂载的应用见 TerminalViewClient.onEmulatorSet。
                        LaunchedEffect(darkTheme) {
                            callbacks.onTerminalThemeChanged(darkTheme)
                        }
                        AndroidView(
                            factory = { terminalHost },
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    // 侧滑开抽屉只挂画布：Initial 阶段先于终端 View 接管水平侧滑，
                                    // 又不波及下方快捷键行的横向滚动
                                    .drawerSwipe(state.drawerOpen) { callbacks.onOpenDrawer() }
                                    .padding(horizontal = 4.dp)
                                    .testTag(TestTags.TERMINAL_VIEW),
                            update = { it.terminalView.setBackgroundColor(terminalBackground.toArgb()) },
                        )
                        ExtraKeys(state, callbacks)
                    }
                }
            }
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
                Icon(Icons.Default.MoreHoriz, contentDescription = stringResource(R.string.menu_more))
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
            text = { Text(stringResource(R.string.terminal_menu_switch_ime)) },
            onClick = {
                expanded = false
                callbacks.onSwitchIme()
            },
            leadingIcon = { Icon(Icons.Default.Keyboard, contentDescription = stringResource(R.string.terminal_menu_switch_ime)) },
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

// ENTER/BKSP/DEL 用键盘符号显示（⏎⌫⌦）；语义标签与 TerminalSupport 映射、
// TerminalController 分支保持一致，改动任一侧必须同步。
private val ROW1 = listOf("ESC", "TAB", "SHIFT", "CTRL", "ALT", "⏎", "⌫", "⌦")
private val ROW2 = listOf("/", "-", "←", "↓", "↑", "→", "HOME", "END", "SIGINT")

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
                            ).clip(RoundedCornerShape(4.dp))
                            .clickable { callbacks.onExtraKey(key) }
                            .padding(horizontal = 1.dp, vertical = 2.dp)
                            .background(
                                if (active) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                            ).testTag(TestTags.extraKey(key))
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
