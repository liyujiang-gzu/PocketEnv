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

    var ctrlDown by mutableStateOf(false)
    var altDown by mutableStateOf(false)
    var shiftDown by mutableStateOf(false)
    var wakeLock by mutableStateOf(false)

    /** 当前弹窗；null 表示无弹窗。 */
    var dialog by mutableStateOf<DialogState?>(null)

    /** 当前会话目录是否为 Git 项目（当前或任意上级含 .git）。
     *  预留：后续「源码管理」内的 Git 子项据此门控；「源码管理」菜单项本身始终显示。 */
    var isGitProject by mutableStateOf(false)
}

/** 终端页全部交互入口，由 Activity 实现。 */
interface TerminalCallbacks {
    fun onBack()

    fun onDrawerChanged(open: Boolean)

    fun onToggleDrawer()

    fun onOpenSettings()

    fun onSourceManagement()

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
