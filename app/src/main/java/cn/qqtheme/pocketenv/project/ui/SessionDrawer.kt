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

import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.host.AppHost
import cn.qqtheme.pocketenv.shared.model.LaunchAction
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.ui.TerminalSupport
import cn.qqtheme.pocketenv.shared.ui.components.SessionItem
import com.termux.terminal.TerminalSession

/** 项目台会话抽屉适配：维护会话快照、侧滑开合与切换/结束会话。 */
class SessionDrawer(
    private val host: AppHost,
    private val viewModel: ProjectViewModel,
    private val enterTerminal: (
        name: String?,
        command: String?,
        dir: String?,
        session: Int?,
        newSession: Boolean,
        action: LaunchAction,
    ) -> Unit,
) {
    private val ui get() = viewModel.ui
    private val activity get() = host.activity
    private val workspace: String? get() = viewModel.workspace

    fun onDrawerChanged(open: Boolean) {
        ui.drawerOpen = open
        if (open) {
            // 物理打开时静默重载当前跟踪目录（原地刷新，保留文件树与提交信息）：
            // 项目菜单打开时是项目目录，未指定时回退工作区；职责与终端页按当前会话目录加载一致
            viewModel.openGitManagement(ui.gitDir ?: Projects.resolveWorkspace(workspace), silent = true)
        }
    }

    fun onOpenDrawer() {
        refreshSessions()
        ui.drawerOpen = true
        // 抽屉打开动画期间尚未触发 onDrawerChanged 加载，先置加载态避免误显示「无受版本管理的文件」
        ui.gitDrawer = ui.gitDrawer.copy(loading = true)
    }

    fun onSwitchSession(index: Int) {
        val sessions = host.terminalSessionApi?.sessions() ?: return
        if (index !in sessions.indices) return
        ui.drawerOpen = false
        enterTerminal(null, null, null, index, false, LaunchAction.NONE)
    }

    fun onNewSession() {
        ui.drawerOpen = false
        // 路由携带 newSession：进入终端后无论现有会话多少都新建并附加
        enterTerminal(null, null, Projects.resolveWorkspace(workspace), null, true, LaunchAction.NONE)
    }

    fun onStopSession(index: Int) {
        val sessions = host.terminalSessionApi?.sessions() ?: return
        if (index !in sessions.indices) return
        deleteSession(sessions[index])
    }

    /** 刷新会话列表抽屉快照：经 [TerminalSessionApi] 读取同进程会话（项目台不绑定服务）。 */
    fun refreshSessions() {
        val sessions =
            host.terminalSessionApi
                ?.sessions()
                ?.toList()
                .orEmpty()
        ui.sessions =
            sessions.mapIndexed { index, session ->
                SessionItem(
                    label = TerminalSupport.sessionLabel(activity, index + 1, session.mSessionName, session.title),
                    running = session.isRunning(),
                    // 项目台没有挂载 TerminalView，无法判定「当前」会话
                    current = false,
                )
            }
        // 状态条 chip 与会话快照同源刷新：导航返回、抽屉结束会话等所有刷新点都会同步计数
        ui.runningSessions = ui.sessions.count { it.running }
    }

    /** 结束会话；运行中的会话先经 ViewModel 确认弹窗，避免误终止正在执行的安装或编译。 */
    private fun deleteSession(session: TerminalSession) {
        val api = host.terminalSessionApi ?: return
        if (!session.isRunning()) {
            removeSession(api, session)
            return
        }
        val index = api.sessions().indexOf(session)
        if (index < 0) return
        val label = TerminalSupport.sessionLabel(activity, index + 1, session.mSessionName, session.title)
        viewModel.confirmStopSession(index, label) { stopSessionByIndex(index) }
    }

    /** 确认弹窗后按服务会话列表下标结束会话。 */
    private fun stopSessionByIndex(index: Int) {
        val api = host.terminalSessionApi ?: return
        val sessions = api.sessions()
        if (index in sessions.indices) removeSession(api, sessions[index])
    }

    private fun removeSession(
        api: TerminalSessionApi,
        session: TerminalSession,
    ) {
        api.removeSession(session)
        refreshSessions()
        // 结束最后一个会话：关闭抽屉并留在项目台，不自动进入终端
        if (ui.sessions.isEmpty()) ui.drawerOpen = false
    }
}
