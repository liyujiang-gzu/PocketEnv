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

import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.GitSearchState
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.components.SessionItem

/**
 * 终端页可观察状态（不可变快照，经 [TerminalViewModel.ui] 的 StateFlow 单向流出）。
 * 会话/命令使用快照列表，避免 Compose 直接持有 Termux 对象。
 */
data class TerminalUiState(
    val title: String = "",
    val installVisible: Boolean = false,
    val installStatus: String = "",
    val installProgress: Int = 0,
    val drawerOpen: Boolean = false,
    /** Git 管理抽屉是否展开（与 [drawerOpen] 互斥，共用同一抽屉面板）。 */
    val gitDrawerOpen: Boolean = false,
    /** Git 管理：仓库根（guest 绝对路径）。 */
    val repoRoot: String? = null,
    /** Git 管理：全仓库文件树（受版本管理的文件）。 */
    val repoFiles: List<GitFileNode> = emptyList(),
    /** Git 管理：已暂存/未暂存变动；null 表示尚未加载完成。 */
    val repoChanges: GitChanges? = null,
    /** Git 管理：正在加载文件清单。 */
    val repoLoading: Boolean = false,
    /** Git 管理：顶部提交信息输入。 */
    val repoCommitMessage: String = "",
    /** Git 管理：暂存/取消暂存/放弃等动作进行中。 */
    val repoBusy: Boolean = false,
    /** Git 管理：搜索框、已搜索关键字与命中。 */
    val gitSearch: GitSearchState = GitSearchState(),
    val sessions: List<SessionItem> = emptyList(),
    val ctrlDown: Boolean = false,
    val altDown: Boolean = false,
    val shiftDown: Boolean = false,
    val wakeLock: Boolean = false,
    /** 当前弹窗；null 表示无弹窗。 */
    val dialog: DialogState? = null,
    /** 当前会话目录是否为 Git 项目（当前或任意上级含 .git）。
     *  预留：后续「Git 管理」内的 Git 子项据此门控；「Git 管理」菜单项本身始终显示。 */
    val isGitProject: Boolean = false,
)

/** 终端页全部交互入口，由宿主 Controller 实现。 */
interface TerminalCallbacks {
    fun onBack()

    fun onDrawerChanged(open: Boolean)

    fun onToggleDrawer()

    fun onOpenSettings()

    /** 打开 Git 管理抽屉（定位仓库根并加载文件树）。 */
    fun onGitManagement()

    /** Git 管理抽屉操作：refresh / pull / push / log。 */
    fun onGitAction(key: String)

    /** 顶部提交信息输入变化。 */
    fun onGitMessageChange(message: String)

    /** 点击提交：只提交已暂存内容。 */
    fun onGitCommit()

    /** 暂存单个变动文件。 */
    fun onGitStage(path: String)

    /** 暂存全部变动文件（「更改」分组标题的批量动作）。 */
    fun onGitStageAll()

    /** 取消暂存单个文件；重命名/复制同时带旧路径。 */
    fun onGitUnstage(
        path: String,
        originPath: String?,
    )

    /** 取消暂存全部文件（「已暂存」分组标题的批量动作）。 */
    fun onGitUnstageAll()

    /** 放弃单个文件的未提交改动（调用方先确认）；重命名/复制同时带旧路径。 */
    fun onGitDiscard(
        path: String,
        kind: GitChangeKind,
        originPath: String?,
    )

    /** 点击 Git 文件树中的文件：以仓库相对路径打开代码编辑器。 */
    fun onOpenGitFile(path: String)

    /** 点击变动文件：按分组查看该文件的 git diff。 */
    fun onGitDiff(
        path: String,
        kind: GitChangeKind,
    )

    /** Git 搜索框输入变化：同时用于文件名过滤。 */
    fun onGitQueryChange(query: String)

    /** 执行 Git 内容搜索（输入停顿后自动触发，键盘搜索键立即触发）。 */
    fun onGitSearch(query: String)

    fun onShowKeyboard()

    fun onToggleWakeLock()

    fun onRestartEnvironment()

    fun onExit()

    fun onExtraKey(label: String)

    fun onSwitchSession(index: Int)

    fun onStopSession(index: Int)

    /** 新建会话：关闭抽屉并在终端页新建一个会话。 */
    fun onNewSession()

    /** 弹窗用户动作（单向数据流事件侧）：转发给 ViewModel 路由副作用。 */
    fun onDialogEvent(event: DialogEvent)
}
