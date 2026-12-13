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
package dev.ubox.pocketenv.terminal.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.ubox.pocketenv.shared.state.DialogState
import dev.ubox.pocketenv.shared.model.GitFileNode

/** 抽屉里的一条会话快照；索引对应点击时的服务会话列表。 */
data class SessionItem(
    val label: String,
    val running: Boolean,
    val current: Boolean,
)

/**
 * 终端页可观察状态。Activity 负责终端会话与命令存储，Compose 只读取这里渲染。
 * 会话/命令使用快照列表，避免 Compose 直接持有 Termux 对象。
 */
class TerminalUiState {
    var title by mutableStateOf("")
    var installVisible by mutableStateOf(false)
    var installStatus by mutableStateOf("")
    var installProgress by mutableIntStateOf(0)

    var drawerOpen by mutableStateOf(false)
    var sessions by mutableStateOf<List<SessionItem>>(emptyList())
    var commands by mutableStateOf<List<String>>(emptyList())

    /** Git 管理抽屉是否展开（与 [drawerOpen] 互斥，共用同一抽屉面板）。 */
    var gitDrawerOpen by mutableStateOf(false)

    /** Git 管理：仓库根（guest 绝对路径）。 */
    var repoRoot by mutableStateOf<String?>(null)

    /** Git 管理：全仓库文件树（受版本管理的文件）。 */
    var repoFiles by mutableStateOf<List<GitFileNode>>(emptyList())

    /** Git 管理：正在加载文件清单。 */
    var repoLoading by mutableStateOf(false)

    var ctrlDown by mutableStateOf(false)
    var altDown by mutableStateOf(false)
    var shiftDown by mutableStateOf(false)
    var wakeLock by mutableStateOf(false)

    /** 当前弹窗；null 表示无弹窗。 */
    var dialog by mutableStateOf<DialogState?>(null)

    /** 当前会话目录是否为 Git 项目（当前或任意上级含 .git）。
     *  预留：后续「Git 管理」内的 Git 子项据此门控；「Git 管理」菜单项本身始终显示。 */
    var isGitProject by mutableStateOf(false)
}

/** 终端页全部交互入口，由 Activity 实现。 */
interface TerminalCallbacks {
    fun onBack()

    fun onDrawerChanged(open: Boolean)

    fun onToggleDrawer()

    fun onOpenSettings()

    /** 打开 Git 管理抽屉（定位仓库根并加载文件树）。 */
    fun onGitManagement()

    /** Git 管理抽屉工具栏动作：pull/commit/push/log。 */
    fun onGitAction(key: String)

    fun onShowKeyboard()

    fun onToggleWakeLock()

    fun onRestartEnvironment()

    fun onExit()

    fun onExtraKey(label: String)

    fun onNewCommand()

    fun onNewSession()

    fun onRunCommand(index: Int)

    fun onEditCommand(index: Int)

    fun onDeleteCommand(index: Int)

    fun onSwitchSession(index: Int)

    fun onStopSession(index: Int)
}
