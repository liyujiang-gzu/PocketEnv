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
package cn.qqtheme.pocketenv.project.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerState
import cn.qqtheme.pocketenv.shared.ui.components.SessionItem

/** AI Agent 检测进度：区分「检测中 / 完成 / 失败」，避免把未加载完误报成「未安装」。 */
enum class AgentLoadState { LOADING, DONE, FAILED }

/**
 * 项目台的可观察状态。Activity 负责业务与异步，Compose 只读取这里的状态渲染；
 * 两边都在主线程更新，无需额外同步。
 */
class ProjectUiState {
    var workspace by mutableStateOf("")
    var projects by mutableStateOf<List<Projects.Project>>(emptyList())
    var loading by mutableStateOf(true)
    var scanError by mutableStateOf<String?>(null)
    var agentState by mutableStateOf(AgentLoadState.LOADING)
    var installedAgents by mutableStateOf<List<Toolbox.Tool>>(emptyList())
    var agentError by mutableStateOf<String?>(null)

    /** SSH 服务运行状态，由 Activity 从 TerminalService 获取。 */
    var sshRunning by mutableStateOf(false)

    /** 当前弹窗；null 表示无弹窗。 */
    var dialog by mutableStateOf<DialogState?>(null)

    /** Git 管理抽屉是否展开。 */
    var gitDrawerOpen by mutableStateOf(false)

    /** Git 管理抽屉内容：仓库根与受版本管理的文件树。 */
    var gitDrawer by mutableStateOf(GitDrawerState())

    /** 会话列表抽屉是否展开（与 Git 抽屉互斥，共用同一抽屉面板）。 */
    var sessionDrawerOpen by mutableStateOf(false)

    /** 会话快照；由 TerminalService 的会话列表生成，项目台没有挂载终端视图，故无「当前」会话。 */
    var sessions by mutableStateOf<List<SessionItem>>(emptyList())
}

/** 项目台顶栏与列表的交互入口，由 Activity 实现。 */
interface ProjectHubCallbacks {
    fun onEditWorkspace()

    fun onCloneProject()

    fun onNewProject()

    /** 单击项目：直接以 Agent 打开，多 Agent 时退化为操作菜单。 */
    fun onProjectClick(project: Projects.Project)

    fun onProjectLongClick(project: Projects.Project)

    fun onOpenTerminal()

    fun onOpenSettings()

    fun onRestartEnvironment()

    fun onExit()

    /** 打开/关闭 Git 管理抽屉；false 由外侧点击、返回键或关闭按钮触发。 */
    fun onGitDrawerChanged(open: Boolean)

    /** 打开/关闭会话列表抽屉；无会话时直接进入终端。 */
    fun onToggleSessions()

    /** 会话列表抽屉物理关闭（外侧点击/关闭按钮）时同步状态。 */
    fun onSessionDrawerChanged(open: Boolean)

    /** 从会话列表切换到指定会话：关闭抽屉并进入终端页。 */
    fun onSwitchSession(index: Int)

    /** 结束指定会话；运行中的会话先弹确认。 */
    fun onStopSession(index: Int)

    /** 新建会话：进入终端页并新建一个会话。 */
    fun onNewSession()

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

    /** 弹窗用户动作（单向数据流事件侧）：转发给 ViewModel 路由副作用。 */
    fun onDialogEvent(event: DialogEvent)
}
