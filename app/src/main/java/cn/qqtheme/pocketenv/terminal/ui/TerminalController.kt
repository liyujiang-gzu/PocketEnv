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

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Typeface
import android.os.IBinder
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import androidx.core.content.FileProvider
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.editor.repository.ToGuestPath
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.runtime.service.TerminalService
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitOps
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.ui.components.SessionItem
import cn.qqtheme.pocketenv.shared.ui.components.SideDrawerTab
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType
import cn.qqtheme.pocketenv.shared.util.AndroidCompat
import cn.qqtheme.pocketenv.system.host.AppExit
import cn.qqtheme.pocketenv.system.host.AppHost
import cn.qqtheme.pocketenv.system.host.AppRestart
import cn.qqtheme.pocketenv.system.nav.AppNavigator
import cn.qqtheme.pocketenv.terminal.ui.TerminalCallbacks
import cn.qqtheme.pocketenv.terminal.ui.TerminalRoute
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * 终端页业务逻辑宿主（单 Activity 下承接原 TerminalActivity）。
 *
 * <p>面向 [AppHost] 编排：TerminalView 创建、会话/服务绑定、IME/额外按键、Termux 回调
 * 与会话管理全部下沉到本类。Compose 挂载在 [MainNavHost] 的 Terminal 目的地，
 * 跨页导航经 [AppNavigator]（不再单独 Activity）。
 *
 * <p>[onAttach]/[onDetach] 由宿主在进入/离开 Terminal 目的地时调用，管理服务绑定与
 * 会话客户端切换（离开时 `detachClient` 空实现，会话在服务内继续运行）。
 */
class TerminalController(
    private val host: AppHost,
    private val navigator: AppNavigator,
) : TerminalCallbacks {
    companion object {
        private const val TAG = "PocketEnv"
    }

    private val viewModel get() = host.terminalViewModel
    val ui: TerminalUiState get() = viewModel.ui.value

    /** 终端状态流：Compose 侧经 collectAsState 收集，[ui] 仅供同步读取。 */
    val uiState: kotlinx.coroutines.flow.StateFlow<TerminalUiState> get() = viewModel.ui
    private val activity get() = host.activity

    /** 宿主事件与瞬时反馈的收集协程：进入终端目的地时启动，离开时取消。 */
    private var collectorJob: Job? = null

    /** 终端视图：进程级单例，跨导航复用（会话在服务内，不随目的地销毁）。 */
    val terminalView: TerminalView by lazy {
        TerminalView(activity, null).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            setTerminalViewClient(viewClient)
            setTextSize(textSize)
            setTypeface(Typeface.MONOSPACE)
        }
    }

    /** 项目页拉起 agent 时经路由传入的命令与会话名；连接服务后消费一次。 */
    private var pendingCommand: String? = null
    private var pendingName: String? = null
    private var pendingDir: String? = null

    /** 项目台会话列表指定的目标会话下标；连接服务后消费一次。 */
    private var pendingSessionIndex: Int? = null

    /** 项目台会话列表「新建会话」：连接服务后消费一次，无条件新建并附加。 */
    private var pendingNewSession: Boolean = false

    /** 项目页「运行」一次性命令完成后是否需要安装 APK。 */
    private var pendingInstallAfterBuild: Boolean = false

    /** 正在执行项目一次性命令的会话；仅该会话结束后重绑事件。 */
    private var installAfterBuildSession: TerminalSession? = null

    /** 会话 → 项目目录：agent 拉起的会话记录项目路径，Git 管理按当前会话定位仓库。 */
    private val sessionDirs = SessionDirectories<TerminalSession>()

    /** 最近一次挂载的路由实例；用于区分「首次进入」与「从二级页返回」，后者不重放启动命令。 */
    private var attachedRoute: TerminalRoute? = null
    private var service: TerminalService? = null
    private var bound: Boolean = false
    private var textSize: Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, host.activity.resources.displayMetrics).toInt()
    private var ctrlDown: Boolean = false
    private var altDown: Boolean = false
    private var shiftDown: Boolean = false

    /** 由宿主在进入 Terminal 目的地时调用：首次进入消费路由命令，返回复用时只重绑服务。 */
    fun onAttach(route: TerminalRoute) {
        val fresh = route !== attachedRoute
        attachedRoute = route
        startHostCollectors()
        AndroidCompat.requestNotificationPermission(activity, 1)
        if (fresh) {
            pendingCommand = route.command
            pendingName = route.name
            pendingDir = route.dir
            pendingSessionIndex = route.session
            pendingNewSession = route.newSession
            pendingInstallAfterBuild = route.installAfterBuild
        }
        startTerminal()
    }

    /** 由宿主在离开 Terminal 目的地时调用：解绑服务并切换到空回调。 */
    fun onDetach() {
        collectorJob?.cancel()
        collectorJob = null
        val svc = service
        if (svc != null) {
            svc.setOnExit(null)
            svc.detachClient(SilentSessionClient())
        }
        if (bound) host.unbindTerminalService(connection)
        bound = false
    }

    /**
     * 收集 ViewModel 的宿主侧事件（退出/重启/结束会话），由宿主执行真正动作；
     * 离开目的地时取消收集（弹窗与事件属于终端目的地作用域）。瞬时反馈经全局
     * [cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager] 投递，与目的地无关，
     * 故离开终端页后仍能展示。
     */
    private fun startHostCollectors() {
        collectorJob?.cancel()
        collectorJob =
            host.lifecycleScope.launch {
                viewModel.hostEvents.collect { event ->
                    when (event) {
                        TerminalHostEvent.ExitRequested -> AppExit.exit(activity, service)
                        TerminalHostEvent.RestartRequested ->
                            AppRestart.restart(activity, service, host.restartTarget)

                        is TerminalHostEvent.StopSession -> stopSessionByIndex(event.index)
                    }
                }
            }
    }

    /** 在项目目录拉起一次性命令会话并附加；失败时回退到普通空会话。 */
    private fun runCommandSession(
        command: String,
        name: String?,
        dir: String?,
    ) {
        try {
            val session = service!!.createSession(sessionClient, name, command)
            sessionDirs.remember(session, dir)
            if (pendingInstallAfterBuild) {
                installAfterBuildSession = session
                pendingInstallAfterBuild = false
            }
            attach(session)
        } catch (error: IOException) {
            Log.e(TAG, "agent session failed", error)
            SnackbarManager.error(activity.getString(R.string.terminal_start_failed, error.message))
            newSession()
        } catch (error: RuntimeException) {
            Log.e(TAG, "agent session failed", error)
            SnackbarManager.error(activity.getString(R.string.terminal_start_failed, error.message))
            newSession()
        }
    }

    private val connection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName,
                binder: IBinder,
            ) {
                val svc = (binder as TerminalService.LocalBinder).service()
                service = svc
                svc.setOnExit { host.finishAndRemoveTask() }
                for (session in svc.sessions()) session.updateTerminalSessionClient(sessionClient)
                // 项目台会话列表「新建会话」：无论现有会话多少，直接新建并附加。
                if (pendingNewSession) {
                    pendingNewSession = false
                    pendingCommand = null
                    pendingName = null
                    pendingDir = null
                    pendingSessionIndex = null
                    newSession()
                    refreshSessions()
                    return
                }
                // 项目台会话列表切换：按目标下标附加，下标失效则回退默认行为。
                val sessionIndex = pendingSessionIndex
                pendingSessionIndex = null
                if (sessionIndex != null) {
                    val sessions = svc.sessions()
                    if (sessionIndex in sessions.indices) {
                        attach(sessions[sessionIndex])
                        refreshSessions()
                        return
                    }
                }
                // 项目页拉起：同名会话仍在运行则直接复用，否则按传入命令新建。
                if (pendingCommand != null) {
                    val command = pendingCommand!!
                    val sessionName = pendingName
                    val dir = pendingDir
                    val installAfter = pendingInstallAfterBuild
                    pendingCommand = null
                    pendingName = null
                    pendingDir = null
                    pendingInstallAfterBuild = false
                    val existing =
                        sessionName?.let { name ->
                            svc.sessions().firstOrNull { it.mSessionName == name && it.isRunning() }
                        }
                    if (existing != null) {
                        // 同名会话复用：项目目录以本次路由为准，避免工作区变更后仍指向旧路径
                        sessionDirs.remember(existing, dir)
                        if (installAfter) installAfterBuildSession = existing
                        attach(existing)
                    } else {
                        pendingInstallAfterBuild = installAfter
                        runCommandSession(command, sessionName, dir)
                    }
                    return
                }
                val sessions = svc.sessions()
                val previousIndex = terminalView.currentSession?.let { sessions.indexOf(it) } ?: -1
                val index = TerminalSupport.restoreSessionIndex(sessions.size, previousIndex)
                if (index < 0) {
                    newSession()
                } else {
                    // 从设置/编辑器等二级页返回时沿用离开前的当前会话；它已被移除才回退到最后一个
                    attach(sessions[index])
                }
                refreshSessions()
            }

            override fun onServiceDisconnected(name: ComponentName) {
                service = null
                refreshSessions()
            }
        }

    private fun startTerminal() {
        viewModel.mutate { it.copy(installVisible = false) }
        val intent = Intent(activity, TerminalService::class.java)
        activity.startForegroundService(intent)
        val svc = service
        if (!bound) {
            bound = host.bindTerminalService(connection)
        } else if (svc != null && svc.sessions().isEmpty()) {
            newSession()
        }
    }

    private fun newSession() {
        if (service == null) return
        createSessionAttached()
    }

    /** 新建会话并附加到终端；失败时提示并返回 null。空会话按工作区定位 Git 管理。 */
    private fun createSessionAttached(): TerminalSession? =
        try {
            val session = service!!.createSession(sessionClient)
            sessionDirs.remember(session, workspaceDir())
            attach(session)
            session
        } catch (error: IOException) {
            Log.e(TAG, "session failed", error)
            SnackbarManager.error(activity.getString(R.string.terminal_start_failed, error.message))
            null
        } catch (error: RuntimeException) {
            Log.e(TAG, "session failed", error)
            SnackbarManager.error(activity.getString(R.string.terminal_start_failed, error.message))
            null
        }

    private fun attach(session: TerminalSession) {
        terminalView.attachSession(session)
        terminalView.requestFocus()
        updateTitle()
        refreshSessions()
        refreshIsGitProject()
    }

    private fun updateTitle() {
        val session = terminalView.currentSession ?: return
        val name = TerminalSupport.sessionLabel(activity, sessionNumber(session), session.mSessionName, session.title)
        viewModel.mutate { it.copy(title = if (session.isRunning()) name else activity.getString(R.string.terminal_title_exited, name)) }
    }

    /** 会话在当前列表中的序号（从 1 开始）；回调时会话可能已被移除，兜底为 1。 */
    private fun sessionNumber(session: TerminalSession): Int {
        val sessions = service?.sessions() ?: emptyList()
        val index = sessions.indexOf(session)
        return if (index < 0) 1 else index + 1
    }

    /** 结束会话后统一选择接替会话；返回是否因没有剩余会话而新建了会话。 */
    private fun afterSessionRemoved(wasCurrent: Boolean): Boolean {
        val sessions = service?.sessions() ?: emptyList()
        if (sessions.isEmpty()) {
            newSession()
            return true
        }
        if (wasCurrent) attach(sessions[sessions.size - 1])
        return false
    }

    /** 已退出的会话保留输出，按回车后才关闭，便于看到错误信息。 */
    private fun closeIfFinished(session: TerminalSession?): Boolean {
        val svc = service
        if (session == null || session.isRunning() || svc == null) return false
        svc.removeSession(session)
        sessionDirs.forget(session)
        afterSessionRemoved(true)
        refreshSessions()
        return true
    }

    // ---------------------------------------------------------------- 回调

    override fun onOpenSettings() {
        navigator.openSettings(0)
    }

    /** 抽屉齿轮：收起抽屉，带环境 Tab 进入设置页并自动打开 Git 配置菜单。 */
    override fun onGitConfig() {
        closeDrawers()
        navigator.openSettings(1, openGitConfig = true)
    }

    override fun onBack() {
        if (ui.drawerOpen) {
            closeDrawers()
        } else {
            navigator.back()
        }
    }

    override fun onDrawerChanged(open: Boolean) {
        // 抽屉物理关闭（点 scrim / 系统返回）时同步收起状态。
        if (!open) closeDrawers()
    }

    override fun onToggleDrawer() {
        if (ui.drawerOpen) {
            closeDrawers()
        } else {
            manageSessions()
        }
    }

    override fun onDrawerTabSelected(tab: SideDrawerTab) {
        if (tab == SideDrawerTab.SESSIONS) {
            viewModel.mutate { it.copy(drawerOpen = true, drawerTab = tab) }
            return
        }
        // 立即切到 Git 页签展示加载态；失败时回退会话页签，避免停留在空 Git 页。
        viewModel.mutate { it.copy(drawerOpen = true, drawerTab = SideDrawerTab.GIT) }
        viewModel.openGitManagement(
            gitWorkingDir(),
            onError = {
                viewModel.mutate {
                    if (it.drawerTab == SideDrawerTab.GIT) it.copy(drawerTab = SideDrawerTab.SESSIONS) else it
                }
            },
        ) {}
    }

    /** 打开/收起抽屉；每次新打开（以及关闭）都回到默认会话页签。 */
    private fun setDrawerOpen(open: Boolean) {
        viewModel.mutate { it.copy(drawerOpen = open, drawerTab = SideDrawerTab.SESSIONS) }
    }

    private fun closeDrawers() {
        viewModel.mutate { it.copy(drawerOpen = false, drawerTab = SideDrawerTab.SESSIONS) }
    }

    override fun onShowKeyboard() {
        showKeyboard()
    }

    override fun onToggleWakeLock() {
        val svc = service ?: return
        svc.setWakeLock(!svc.isWakeLockHeld())
        viewModel.mutate { it.copy(wakeLock = svc.isWakeLockHeld()) }
    }

    /** 依据 Git 工作目录刷新「是否 Git 项目」标记：目录自身或任一上级含 .git。 */
    private fun refreshIsGitProject() {
        val dir = gitWorkingDir()
        viewModel.mutate { it.copy(isGitProject = GitOps.isInsideGitRepo(Rootfs(activity).rootfs, dir)) }
    }

    /** Git 管理抽屉操作：刷新/拉取/推送/历史，动作在仓库根执行。 */
    override fun onGitAction(key: String) {
        val root = ui.repoRoot ?: return
        when (key) {
            "refresh" -> viewModel.refreshGitDrawer()
            "pull" -> viewModel.gitPull(root)
            "push" -> viewModel.gitPush(root)
            "log" -> viewModel.startGitLog(root)
        }
    }

    override fun onGitMessageChange(message: String) {
        viewModel.setGitCommitMessage(message)
    }

    override fun onGitCommit() {
        val root = ui.repoRoot ?: return
        viewModel.commitGit(root, ui.repoCommitMessage)
    }

    override fun onGitStage(path: String) {
        val root = ui.repoRoot ?: return
        viewModel.stageGit(root, path)
    }

    override fun onGitUnstage(
        path: String,
        originPath: String?,
    ) {
        val root = ui.repoRoot ?: return
        viewModel.unstageGit(root, path, originPath)
    }

    override fun onGitDiscard(
        path: String,
        kind: GitChangeKind,
        originPath: String?,
    ) {
        val root = ui.repoRoot ?: return
        viewModel.discardGit(root, path, kind, originPath)
    }

    override fun onGitQueryChange(query: String) {
        // 输入变化即清空上次命中：旧关键字的结果不再展示，等待停顿后重新搜索
        viewModel.mutate { it.copy(gitSearch = it.gitSearch.withQuery(query)) }
    }

    override fun onGitSearch(query: String) {
        viewModel.searchGitContent(query)
    }

    /** 点击文件树文件：仓库根 + 相对路径拼成 guest 绝对路径，交给编辑器页打开。 */
    override fun onOpenGitFile(path: String) {
        val root = ui.repoRoot ?: return
        val guestPath = ToGuestPath.join(root, path)
        navigator.openEditor(guestPath, path)
    }

    override fun onGitRename(path: String) {
        val root = ui.repoRoot ?: return
        viewModel.showGitRename(root, path)
    }

    override fun onGitDelete(path: String) {
        val root = ui.repoRoot ?: return
        viewModel.confirmGitDelete(root, path)
    }

    /** Git 管理定位目录：当前会话记录的项目目录优先；空会话/未记录时回退到路由目录，
     * 最后回退到项目台配置的工作区。不再从 /proc 解析会话实时 cwd（proot 子进程扫描在真机不可靠）。 */
    private fun gitWorkingDir(): String =
        sessionDirs.dirOf(terminalView.currentSession)
            ?: attachedRoute?.dir
            ?: workspaceDir()

    /** 项目台配置的工作区（未配置时为默认工作区）。 */
    private fun workspaceDir(): String = Projects.resolveWorkspace(host.projectViewModel.workspace)

    /** 弹窗用户动作（单向数据流事件侧）：转发给 ViewModel 路由副作用。 */
    override fun onDialogEvent(event: DialogEvent) {
        viewModel.onDialogEvent(event)
    }

    /** 构建会话结束：安装脚本标记的本次构建产物（`UBOX_APK=` 行），不按目录里最新的包猜。 */
    private fun installBuiltApk(output: String) {
        val apk = Projects.apkFromOutput(output) ?: return
        try {
            val uri = FileProvider.getUriForFile(activity, activity.packageName + ".fileprovider", File(apk))
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    clipData = ClipData.newRawUri("apk", uri)
                }
            host.startActivity(intent)
        } catch (error: Exception) {
            Log.e(TAG, "install apk failed", error)
        }
    }

    /** 会话管理侧边栏抽屉：每行一个会话，可切换或结束。 */
    private fun manageSessions() {
        val svc = service ?: return
        if (svc.sessions().isEmpty()) {
            newSession()
            return
        }
        refreshSessions()
        setDrawerOpen(true)
    }

    // ---------------------------------------------------------------- 会话

    /** 刷新抽屉会话快照与唤醒状态。 */
    private fun refreshSessions() {
        val items = ArrayList<SessionItem>()
        val svc = service
        if (svc != null) {
            val current = terminalView.currentSession
            for (session in svc.sessions().toList()) {
                val label = TerminalSupport.sessionLabel(activity, sessionNumber(session), session.mSessionName, session.title)
                items.add(SessionItem(label, session.isRunning(), session == current))
            }
            viewModel.mutate { it.copy(wakeLock = svc.isWakeLockHeld(), sessions = items) }
        } else {
            viewModel.mutate { it.copy(sessions = items) }
        }
    }

    override fun onSwitchSession(index: Int) {
        val svc = service ?: return
        val sessions = svc.sessions()
        if (index < 0 || index >= sessions.size) return
        attach(sessions[index])
        setDrawerOpen(false)
    }

    override fun onStopSession(index: Int) {
        val svc = service ?: return
        val sessions = svc.sessions()
        if (index < 0 || index >= sessions.size) return
        deleteSession(sessions[index])
    }

    override fun onNewSession() {
        setDrawerOpen(false)
        newSession()
    }

    /** 结束会话；运行中的会话先经 ViewModel 确认弹窗，避免误点终止正在执行的安装或编译。 */
    private fun deleteSession(session: TerminalSession) {
        val svc = service ?: return
        if (!session.isRunning()) {
            doDeleteSession(session)
            return
        }
        val index = svc.sessions().indexOf(session)
        if (index < 0) return
        val sessionTitle = TerminalSupport.sessionLabel(activity, sessionNumber(session), session.mSessionName, session.title)
        viewModel.confirmStopSession(index, sessionTitle)
    }

    /** 宿主事件：按服务会话列表下标结束会话（确认弹窗由 ViewModel 承载）。 */
    private fun stopSessionByIndex(index: Int) {
        val sessions = service?.sessions() ?: return
        if (index !in sessions.indices) return
        doDeleteSession(sessions[index])
    }

    private fun doDeleteSession(session: TerminalSession) {
        val svc = service ?: return
        val current = session == terminalView.currentSession
        svc.removeSession(session)
        sessionDirs.forget(session)
        if (afterSessionRemoved(current)) setDrawerOpen(false)
        refreshSessions()
    }

    /** 重置环境：删除整个环境，重启任务回到启动页重新解压安装。 */
    fun resetEnvironment() {
        val svc = service
        if (svc != null) {
            svc.setOnExit(null)
            for (s in svc.sessions().toList()) svc.removeSession(s)
        }
        sessionDirs.clear()
        viewModel.mutate { it.copy(installVisible = true, installStatus = activity.getString(R.string.terminal_deleting_old)) }
        host.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { Rootfs(activity).delete() }
                // 清空任务重建宿主：根目的地重新走「未安装 → 安装向导」，避免旧项目台状态残留
                activity.startActivity(AppRestart.restartIntent(activity, host.restartTarget))
            } catch (error: Exception) {
                viewModel.mutate { it.copy(installStatus = activity.getString(R.string.terminal_delete_failed, error.message)) }
            }
        }
    }

    private fun showKeyboard() {
        terminalView.requestFocus()
        activity.getSystemService(InputMethodManager::class.java).showSoftInput(terminalView, 0)
    }

    // ---------------------------------------------------------------- 额外按键

    /** 额外按键点击：修饰键切换状态，其余直接发送按键/控制序列。 */
    override fun onExtraKey(label: String) {
        when (label) {
            "SHIFT" -> {
                shiftDown = !shiftDown
                refreshModifiers()
            }
            "CTRL" -> {
                ctrlDown = !ctrlDown
                refreshModifiers()
            }
            "ALT" -> {
                altDown = !altDown
                refreshModifiers()
            }
            // 常用 Ctrl 组合一键直达，避免先点 CTRL 粘滞键再找字母
            // 中断属高危操作，先弹 Snackbar 二次确认，确认才生效
            "SIGINT" ->
                confirmExtraKey(R.string.terminal_confirm_sigint) {
                    terminalView.inputCodePoint('C'.code, true, false)
                }
            "/" ->
                terminalView.inputCodePoint('/'.code, false, false)
            else -> {
                val keyCode = TerminalSupport.extraKeyKeyCode(label)
                if (keyCode != -1) {
                    sendKey(keyCode)
                }
            }
        }
    }

    /**
     * 高危快捷键（中断）二次确认：弹带「确认」按钮的 Snackbar，点击才执行 [action]。
     *
     * <p>高优先级：用户必须看到并作答，不能被页面上正在展示的信息类提示压住。
     */
    private fun confirmExtraKey(
        messageRes: Int,
        action: Runnable,
    ) {
        SnackbarManager.show(
            message = activity.getString(messageRes),
            type = SnackbarType.WARNING,
            actionLabel = activity.getString(R.string.terminal_confirm_action),
            onAction = action,
            highPriority = true,
        )
    }

    private fun sendKey(keyCode: Int) {
        terminalView.onKeyDown(keyCode, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
    }

    private fun refreshModifiers() {
        viewModel.mutate { it.copy(ctrlDown = ctrlDown, altDown = altDown, shiftDown = shiftDown) }
    }

    // ---------------------------------------------------------------- Termux 回调

    private val viewClient =
        object : TerminalViewClient {
            override fun onScale(scale: Float): Float {
                if (scale < 0.9f || scale > 1.1f) {
                    val step =
                        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1f, host.activity.resources.displayMetrics).toInt()
                    val min = step * 6
                    val max = step * 32
                    textSize = maxOf(min, minOf(max, textSize + (if (scale > 1f) step else -step)))
                    terminalView.setTextSize(textSize)
                    return 1.0f
                }
                return scale
            }

            override fun onSingleTapUp(e: MotionEvent) {
                showKeyboard()
            }

            override fun shouldBackButtonBeMappedToEscape(): Boolean = false

            override fun shouldEnforceCharBasedInput(): Boolean = true

            override fun shouldUseCtrlSpaceWorkaround(): Boolean = false

            override fun isTerminalViewSelected(): Boolean = true

            override fun copyModeChanged(copyMode: Boolean) {}

            override fun onKeyDown(
                keyCode: Int,
                e: KeyEvent,
                session: TerminalSession,
            ): Boolean {
                if (keyCode == KeyEvent.KEYCODE_ENTER && closeIfFinished(session)) return true
                return false
            }

            override fun onKeyUp(
                keyCode: Int,
                e: KeyEvent,
            ): Boolean = false

            override fun onLongPress(event: MotionEvent): Boolean = false

            // 与 Termux 一致：读取即消费，粘滞键只作用于下一次按键
            override fun readControlKey(): Boolean {
                val value = ctrlDown
                if (value) {
                    ctrlDown = false
                    refreshModifiers()
                }
                return value
            }

            override fun readAltKey(): Boolean {
                val value = altDown
                if (value) {
                    altDown = false
                    refreshModifiers()
                }
                return value
            }

            override fun readShiftKey(): Boolean {
                val value = shiftDown
                if (value) {
                    shiftDown = false
                    refreshModifiers()
                }
                return value
            }

            override fun readFnKey(): Boolean = false

            override fun onCodePoint(
                codePoint: Int,
                ctrlDown: Boolean,
                session: TerminalSession,
            ): Boolean = (codePoint == '\r'.code || codePoint == '\n'.code) && closeIfFinished(session)

            override fun onEmulatorSet() {}

            override fun logError(
                tag: String,
                message: String,
            ) {
                Log.e(tag, message)
            }

            override fun logWarn(
                tag: String,
                message: String,
            ) {
                Log.w(tag, message)
            }

            override fun logInfo(
                tag: String,
                message: String,
            ) {
                Log.i(tag, message)
            }

            override fun logDebug(
                tag: String,
                message: String,
            ) {}

            override fun logVerbose(
                tag: String,
                message: String,
            ) {}

            override fun logStackTraceWithMessage(
                tag: String,
                message: String,
                e: Exception,
            ) {
                Log.e(tag, message, e)
            }

            override fun logStackTrace(
                tag: String,
                e: Exception,
            ) {
                Log.e(tag, "error", e)
            }
        }

    private val sessionClient =
        object : SilentSessionClient() {
            override fun onTextChanged(session: TerminalSession) {
                if (session == terminalView.currentSession) terminalView.onScreenUpdated()
            }

            override fun onTitleChanged(session: TerminalSession) {
                if (session == terminalView.currentSession) updateTitle()
            }

            override fun onSessionFinished(session: TerminalSession) {
                if (session == terminalView.currentSession) updateTitle()
                if (session == installAfterBuildSession) {
                    installAfterBuildSession = null
                    installBuiltApk(session.emulator?.screen?.getTranscriptText() ?: "")
                }
                refreshSessions()
            }

            override fun onCopyTextToClipboard(
                session: TerminalSession,
                text: String,
            ) {
                activity
                    .getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("terminal", text))
            }

            override fun onPasteTextFromClipboard(session: TerminalSession?) {
                val clip = activity.getSystemService(ClipboardManager::class.java).primaryClip ?: return
                if (clip.itemCount == 0 || session == null) return
                val text = clip.getItemAt(0).coerceToText(activity)
                if (text != null && session.emulator != null) {
                    session.emulator.paste(text.toString())
                }
            }

            override fun onColorsChanged(session: TerminalSession) {
                if (session == terminalView.currentSession) terminalView.invalidate()
            }
        }
}

/** 会话不在前台时使用的空回调。 */
open class SilentSessionClient : TerminalSessionClient {
    override fun onTextChanged(session: TerminalSession) {}

    override fun onTitleChanged(session: TerminalSession) {}

    override fun onSessionFinished(session: TerminalSession) {}

    override fun onCopyTextToClipboard(
        session: TerminalSession,
        text: String,
    ) {}

    override fun onPasteTextFromClipboard(session: TerminalSession?) {}

    override fun onBell(session: TerminalSession) {}

    override fun onColorsChanged(session: TerminalSession) {}

    override fun onTerminalCursorStateChange(state: Boolean) {}

    override fun getTerminalCursorStyle(): Int? = null

    override fun logError(
        tag: String,
        message: String,
    ) {
        Log.e(tag, message)
    }

    override fun logWarn(
        tag: String,
        message: String,
    ) {
        Log.w(tag, message)
    }

    override fun logInfo(
        tag: String,
        message: String,
    ) {}

    override fun logDebug(
        tag: String,
        message: String,
    ) {}

    override fun logVerbose(
        tag: String,
        message: String,
    ) {}

    override fun logStackTraceWithMessage(
        tag: String,
        message: String,
        e: Exception,
    ) {
        Log.e(tag, message, e)
    }

    override fun logStackTrace(
        tag: String,
        e: Exception,
    ) {
        Log.e(tag, "error", e)
    }
}
