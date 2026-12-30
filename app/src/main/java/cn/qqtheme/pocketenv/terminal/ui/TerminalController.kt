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
import android.content.Intent
import android.content.ServiceConnection
import android.content.res.Configuration
import android.graphics.Typeface
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import androidx.core.content.FileProvider
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.host.AppExit
import cn.qqtheme.pocketenv.host.AppHost
import cn.qqtheme.pocketenv.host.AppRestart
import cn.qqtheme.pocketenv.host.Navigator
import cn.qqtheme.pocketenv.host.TerminalRoute
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitOpsStatus
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDir
import cn.qqtheme.pocketenv.shared.model.LaunchAction
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.ui.GitDrawerAction
import cn.qqtheme.pocketenv.shared.ui.TerminalSupport
import cn.qqtheme.pocketenv.shared.ui.components.SessionItem
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType
import cn.qqtheme.pocketenv.shared.util.AndroidCompat
import cn.qqtheme.pocketenv.shared.util.ByteSize
import cn.qqtheme.pocketenv.shared.util.ToGuestPath
import cn.qqtheme.pocketenv.terminal.ui.TerminalCallbacks
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * 终端页业务逻辑宿主（单 Activity 下承接原 TerminalActivity）。
 *
 * <p>面向 [AppHost] 编排：TerminalView 创建、会话/服务绑定、IME/额外按键、Termux 回调
 * 与会话管理全部下沉到本类。Compose 挂载在 [MainNavHost] 的 Terminal 目的地，
 * 跨页导航经 [Navigator]（不再单独 Activity）。
 *
 * <p>[onAttach]/[onDetach] 由宿主在进入/离开 Terminal 目的地时调用，管理服务绑定与
 * 会话客户端切换（离开时 `detachClient` 空实现，会话在服务内继续运行）。
 */
class TerminalController(
    private val host: AppHost,
    private val navigator: Navigator,
    private val viewModel: TerminalViewModel,
    /** 工作区路径提供者：项目台配置值变化后动态读取；不直接依赖项目台 ViewModel。 */
    private val workspace: () -> String?,
) : TerminalCallbacks {
    companion object {
        private const val TAG = "PocketEnv"

        /** 链接检测的静默时长：输出停稳这么久才认为输出结束（用户定 5 秒）。 */
        private const val LINK_IDLE_MILLIS = 5_000L
    }

    init {
        // 空态工作区目录以项目台当前工作区为根，供 ViewModel 读取时使用
        viewModel.workspaceProvider = workspace
    }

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

    /** 待处理路由意图（命令/指定会话/新建/安装后构建）；连接服务后按优先级消费一次。 */
    private val sessionRouter = TerminalSessionRouter()

    /** 正在执行项目一次性命令的会话；仅该会话结束后重绑事件。 */
    private var installAfterBuildSession: TerminalSession? = null

    /** 链接检测的静默时长：测试可注入 0 跳过等待。 */
    internal var linkIdleMillis: Long = LINK_IDLE_MILLIS

    /** 每会话的静默检测任务：新输出会重置计时（debounce）。 */
    private val linkScanJobs = mutableMapOf<TerminalSession, Job>()

    /** 每会话已弹过链接的记录：同一链接不重复弹窗，换新链接才再弹。 */
    private val promptedLinkUrls = mutableMapOf<TerminalSession, String>()

    /** Vite 发布构建会话：dist 生成后弹窗确认打包导出。 */
    private var exportDistSession: TerminalSession? = null
    private var exportDistDir: String? = null

    /** 下载目录导出桥；单测可替换。 */
    internal var storage: StorageBridge? = null

    private fun storage(): StorageBridge = storage ?: StorageBridge(activity.applicationContext).also { storage = it }

    /** 会话 → 项目目录：agent 拉起的会话记录项目路径，Git 管理按当前会话定位仓库。 */
    private val sessionDirs = SessionDirectories<TerminalSession>()

    /** 最近一次挂载的路由实例；用于区分「首次进入」与「从二级页返回」，后者不重放启动命令。 */
    private var attachedRoute: TerminalRoute? = null
    private var service: TerminalSessionApi? = null
    private var bound: Boolean = false
    private var textSize: Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, host.activity.resources.displayMetrics).toInt()
    private var ctrlDown: Boolean = false
    private var altDown: Boolean = false
    private var shiftDown: Boolean = false

    /** 当前界面解析深浅；冷启动初值取窗口配置，运行期由 [onTerminalThemeChanged] 更新。 */
    private var darkTheme: Boolean =
        (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    /** 由宿主在进入 Terminal 目的地时调用：首次进入消费路由命令，返回复用时只重绑服务。 */
    fun onAttach(route: TerminalRoute) {
        val fresh = route !== attachedRoute
        attachedRoute = route
        startHostCollectors()
        AndroidCompat.requestNotificationPermission(activity, 1)
        sessionRouter.onRoute(route, fresh)
        startTerminal()
        // 从编辑器/设置返回时抽屉可能仍打开，文件已在编辑页改动，重新可见即刷新 Git 分组
        onVisible()
    }

    /** 页面重新可见（如从编辑器返回）时调用：抽屉仍打开就静默刷新 Git 分组，未打开时无动作。 */
    fun onVisible() {
        if (!ui.drawerOpen) return
        viewModel.openGitManagement(gitWorkingDir(), silent = true) {}
    }

    /** 由宿主在离开 Terminal 目的地时调用：解绑服务并切换到空回调。 */
    fun onDetach() {
        collectorJob?.cancel()
        collectorJob = null
        // 只取消计时任务；已弹记录跨页保留，避免往返终端页后同一链接反复弹窗
        // （记录随会话移除在 forgetSession 兜底清理，不泄漏）
        linkScanJobs.values.forEach { it.cancel() }
        linkScanJobs.clear()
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
                        TerminalHostEvent.ExitRequested ->
                            AppExit.exit(activity, host.terminalSessionApi ?: service)
                        TerminalHostEvent.RestartRequested ->
                            AppRestart.restart(activity, host.terminalSessionApi ?: service, host.restartTarget)

                        is TerminalHostEvent.StopSession -> stopSessionByIndex(event.index)
                        is TerminalHostEvent.InstallApk -> launchApkInstaller(event.path)
                        is TerminalHostEvent.OpenLink ->
                            navigator.openWebPage(event.url, activity.getString(R.string.terminal_link_browser_title))

                        is TerminalHostEvent.ExportDist -> startDistExport(event.dir, event.zip)
                    }
                }
            }
    }

    /** 在项目目录拉起一次性命令会话并附加；失败时回退到普通空会话。 */
    private fun runCommandSession(
        command: String,
        name: String?,
        dir: String?,
        action: LaunchAction,
    ) {
        try {
            val session = service!!.createSession(sessionClient, name, command)
            sessionDirs.remember(session, dir)
            bindLaunchAction(session, dir, action)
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

    /** 记录本次会话对应的项目动作，供会话结束时执行安装或导出。 */
    private fun bindLaunchAction(
        session: TerminalSession,
        dir: String?,
        action: LaunchAction,
    ) {
        when (action) {
            LaunchAction.NONE -> Unit
            LaunchAction.INSTALL_APK -> installAfterBuildSession = session
            LaunchAction.DEV_SERVER -> Unit
            LaunchAction.EXPORT_DIST -> {
                exportDistSession = session
                exportDistDir = dir
            }
        }
    }

    private val connection: ServiceConnection =
        host.terminalServiceConnection(
            onConnected = { _, svc ->
                service = svc
                svc.setOnExit { host.finishAndRemoveTask() }
                for (session in svc.sessions()) session.updateTerminalSessionClient(sessionClient)
                val sessions = svc.sessions()
                val previousIndex = terminalView.currentSession?.let { sessions.indexOf(it) } ?: -1
                val snapshots = sessions.map { SessionSnapshot(it.mSessionName, it.isRunning()) }
                when (val decision = sessionRouter.onConnected(snapshots, previousIndex)) {
                    SessionRouteDecision.CreateDefault -> newSession()
                    is SessionRouteDecision.Attach -> {
                        val session = sessions[decision.index]
                        attach(session)
                        scheduleLinkScan(session)
                    }
                    is SessionRouteDecision.Reuse -> {
                        val existing = sessions[decision.index]
                        // 同名会话复用：项目目录以本次路由为准，避免工作区变更后仍指向旧路径
                        sessionDirs.remember(existing, decision.dir)
                        bindLaunchAction(existing, decision.dir, decision.action)
                        attach(existing)
                        scheduleLinkScan(existing)
                    }
                    is SessionRouteDecision.RunCommand -> {
                        runCommandSession(decision.command, decision.name, decision.dir, decision.action)
                    }
                }
                refreshSessions()
            },
            onDisconnected = {
                service = null
                refreshSessions()
            },
        )

    private fun startTerminal() {
        viewModel.mutate { it.copy(installVisible = false) }
        host.startTerminalService()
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

    /** 结束会话后统一选择接替会话；没有剩余会话时关闭终端页返回项目台，不再自动新建。 */
    private fun afterSessionRemoved(wasCurrent: Boolean) {
        val sessions = service?.sessions() ?: emptyList()
        if (sessions.isEmpty()) {
            // 最后一个会话结束：收起抽屉并关闭终端页，而不是自动新建会话
            closeDrawers()
            navigator.back()
            return
        }
        if (wasCurrent) attach(sessions[sessions.size - 1])
    }

    /** 已退出的会话保留输出，按回车后才关闭，便于看到错误信息；关闭最后一个会话时返回项目台。 */
    internal fun closeIfFinished(session: TerminalSession?): Boolean {
        val svc = service
        if (session == null || session.isRunning() || svc == null) return false
        // 幂等：会话已从服务移除（回车自动重复/连点触发二次调用）时不再回退，避免弹出栈底项目台
        if (session !in svc.sessions()) return true
        svc.removeSession(session)
        forgetSession(session)
        afterSessionRemoved(true)
        refreshSessions()
        return true
    }

    // ---------------------------------------------------------------- 回调

    override fun onOpenSettings() {
        // 不指定分区：回到上次停留的 tab
        navigator.openSettings()
    }

    override fun onOpenPro() {
        navigator.openProfessional()
    }

    override fun onBack() {
        if (ui.drawerOpen) {
            closeDrawers()
        } else {
            navigator.back()
        }
    }

    override fun onDrawerChanged(open: Boolean) {
        // 物理打开/关闭与状态对齐；打开时按当前会话目录静默重载 Git 分组（原地刷新，
        // 保留文件树与提交信息），保证终端侧改完文件后抽屉里看到的是最新状态
        if (open) {
            viewModel.mutate { it.copy(drawerOpen = true) }
            viewModel.openGitManagement(gitWorkingDir(), silent = true) {}
        } else {
            closeDrawers()
        }
    }

    override fun onOpenDrawer() {
        refreshSessions()
        setDrawerOpen(true)
        // 抽屉打开动画期间尚未触发 onDrawerChanged 加载，先置加载态避免误显示「无受版本管理的文件」
        viewModel.mutate { it.copy(repoLoading = true) }
    }

    private fun setDrawerOpen(open: Boolean) {
        viewModel.mutate { it.copy(drawerOpen = open) }
    }

    private fun closeDrawers() {
        viewModel.mutate { it.copy(drawerOpen = false) }
    }

    override fun onShowKeyboard() {
        showKeyboard()
    }

    /** 依据 Git 工作目录刷新「是否 Git 项目」标记：目录自身或任一上级含 .git。 */
    private fun refreshIsGitProject() {
        val dir = gitWorkingDir()
        viewModel.mutate { it.copy(isGitProject = GitOpsStatus.isInsideGitRepo(Rootfs(activity).rootfs, dir)) }
    }

    /** Git 管理抽屉操作：设置入口/拉取/推送/历史；除设置外动作在仓库根执行。 */
    override fun onGitAction(key: String) {
        // 设置入口不依赖仓库根目录，先于 root 解析处理
        if (key == GitDrawerAction.SETTINGS) {
            navigator.openSettings(tab = 1, openGitConfig = true)
            return
        }
        val root = ui.repoRoot ?: return
        when (key) {
            GitDrawerAction.REFRESH -> viewModel.refreshGitDrawer()
            GitDrawerAction.COMMIT -> viewModel.showGitChanges(root)
            GitDrawerAction.PULL -> viewModel.gitPull(root)
            GitDrawerAction.PUSH -> viewModel.gitPush(root)
            GitDrawerAction.LOG -> viewModel.startGitLog(root)
            else -> SnackbarManager.error(activity.getString(R.string.terminal_git_unknown_action, key))
        }
    }

    override fun onGitDiff(
        path: String,
        kind: GitChangeKind,
    ) {
        val root = ui.repoRoot ?: return
        viewModel.showGitDiff(root, path, kind)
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

    /** 点击空态工作区目录：切换到该目录的 Git 分组（仓库展示文件树，非仓库提示可初始化）。 */
    override fun onGitWorkspaceDir(dir: GitWorkspaceDir) {
        viewModel.openGitManagement(dir.path) {}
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
    private fun workspaceDir(): String = Projects.resolveWorkspace(workspace())

    /** 弹窗用户动作（单向数据流事件侧）：转发给 ViewModel 路由副作用。 */
    override fun onDialogEvent(event: DialogEvent) {
        viewModel.onDialogEvent(event)
    }

    /** 构建会话结束：弹窗确认安装脚本标记的本次构建产物（`UBOX_APK=` 行），不按目录里最新的包猜。 */
    private fun installBuiltApk(output: String) {
        val path = Projects.apkFromOutput(output) ?: return
        val apk = storage().guestToHost(path)
        if (apk == null || !apk.isFile) {
            SnackbarManager.error(activity.getString(R.string.terminal_apk_missing, path))
            return
        }
        viewModel.confirmInstallApk(path, ByteSize.format(apk.length()))
    }

    /** 用户确认安装后按 guest 路径映射到宿主文件并拉起系统安装器。 */
    private fun launchApkInstaller(path: String) {
        val apk = storage().guestToHost(path)
        if (apk == null || !apk.isFile) {
            SnackbarManager.error(activity.getString(R.string.terminal_apk_missing, path))
            return
        }
        try {
            val uri = FileProvider.getUriForFile(activity, activity.packageName + ".fileprovider", apk)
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

    // ---------------------------------------------------------------- 会话

    /** 刷新抽屉会话快照。 */
    private fun refreshSessions() {
        val items = ArrayList<SessionItem>()
        val svc = service
        if (svc != null) {
            val current = terminalView.currentSession
            for (session in svc.sessions().toList()) {
                val label = TerminalSupport.sessionLabel(activity, sessionNumber(session), session.mSessionName, session.title)
                items.add(SessionItem(label, session.isRunning(), session == current))
            }
            viewModel.mutate { it.copy(sessions = items) }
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

    override fun onNewSession() {
        setDrawerOpen(false)
        newSession()
    }

    override fun onStopSession(index: Int) {
        val sessions = service?.sessions() ?: return
        if (index !in sessions.indices) return
        deleteSession(sessions[index])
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
        forgetSession(session)
        afterSessionRemoved(current)
        refreshSessions()
    }

    /** 会话移除后清掉关联状态，避免后续会话复用旧标记。 */
    private fun forgetSession(session: TerminalSession) {
        sessionDirs.forget(session)
        linkScanJobs.remove(session)?.cancel()
        promptedLinkUrls.remove(session)
        if (session == exportDistSession) {
            exportDistSession = null
            exportDistDir = null
        }
    }

    /** 重置环境：删除整个环境，重启任务回到启动页重新解压安装。 */
    fun resetEnvironment() {
        val svc = service
        if (svc != null) {
            svc.setOnExit(null)
            for (s in svc.sessions().toList()) svc.removeSession(s)
        }
        sessionDirs.clear()
        linkScanJobs.values.forEach { it.cancel() }
        linkScanJobs.clear()
        promptedLinkUrls.clear()
        exportDistSession = null
        exportDistDir = null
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

    internal fun showKeyboard() {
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
            "-" ->
                terminalView.inputCodePoint('-'.code, false, false)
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

    /** 按当前界面深浅给模拟器套用终端色板；会话挂载与主题切换后调用。 */
    internal fun applyTerminalTheme() {
        terminalView.mEmulator?.let {
            TerminalPalette.apply(it.mColors, darkTheme)
            // 只换色不产生新输出：用 invalidate 重绘，避免 onScreenUpdated 把滚动位置拉回底部
            terminalView.invalidate()
        }
    }

    override fun onTerminalThemeChanged(dark: Boolean) {
        darkTheme = dark
        applyTerminalTheme()
    }

    /** 双指缩放：按 1sp 步进调整字号，夹在 6–32sp 之间，避免缩到不可读或撑破行宽。 */
    internal fun applyTextScale(scale: Float): Float {
        if (scale < 0.9f || scale > 1.1f) {
            val step =
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1f, activity.resources.displayMetrics).toInt()
            val min = step * 6
            val max = step * 32
            textSize = maxOf(min, minOf(max, textSize + (if (scale > 1f) step else -step)))
            terminalView.setTextSize(textSize)
            return 1.0f
        }
        return scale
    }

    /** 读取并消费粘滞修饰键；消费后立即同步界面上的按键状态。 */
    internal fun readModifier(key: ModifierKey): Boolean {
        val down =
            when (key) {
                ModifierKey.CONTROL -> ctrlDown
                ModifierKey.ALT -> altDown
                ModifierKey.SHIFT -> shiftDown
            }
        if (!down) return false
        when (key) {
            ModifierKey.CONTROL -> ctrlDown = false
            ModifierKey.ALT -> altDown = false
            ModifierKey.SHIFT -> shiftDown = false
        }
        refreshModifiers()
        return true
    }

    /** 当前会话的屏幕内容更新；非当前会话忽略。输出静默后扫描屏幕链接并弹窗提示访问。 */
    internal fun onSessionTextChanged(session: TerminalSession) {
        scheduleLinkScan(session)
        if (session == terminalView.currentSession) terminalView.onScreenUpdated()
    }

    /** 会话屏幕文本：只读当前屏可见区域，行列号来自 emulator（避免缓冲区越界异常）。 */
    private fun screenText(session: TerminalSession): String? {
        val emulator = session.emulator ?: return null
        return emulator.screen.getSelectedText(0, 0, emulator.mColumns - 1, emulator.mRows - 1)
    }

    /** 扫描会话最后一屏的最后一个可提示链接（认证/登录或本机/局域网）：同一会话同一链接只弹一次，新链接才再弹。 */
    internal fun scanSessionLink(session: TerminalSession) {
        val url = Projects.lastPromptableUrlFromScreen(screenText(session)) ?: return
        if (promptedLinkUrls[session] == url) return
        promptedLinkUrls[session] = url
        viewModel.confirmOpenLink(url)
    }

    /** 输出静默 [linkIdleMillis] 后扫描链接；期间有新输出则重置计时（debounce）。 */
    private fun scheduleLinkScan(session: TerminalSession) {
        linkScanJobs.remove(session)?.cancel()
        linkScanJobs[session] =
            host.lifecycleScope.launch {
                delay(linkIdleMillis)
                scanSessionLink(session)
            }
    }

    /** 当前会话标题变化；非当前会话忽略。 */
    internal fun onSessionTitleChanged(session: TerminalSession) {
        if (session == terminalView.currentSession) updateTitle()
    }

    /** 会话结束：刷新标题、处理安装后构建的一次性命令，并重排会话列表。 */
    internal fun onSessionFinished(session: TerminalSession) {
        if (session == terminalView.currentSession) updateTitle()
        val output = session.emulator?.screen?.getTranscriptText() ?: ""
        if (session == installAfterBuildSession) {
            installAfterBuildSession = null
            installBuiltApk(output)
        }
        if (session == exportDistSession) {
            val dir = exportDistDir
            exportDistSession = null
            exportDistDir = null
            if (dir != null && Projects.distFromOutput(output) != null) {
                viewModel.confirmExportDist(dir)
            }
        }
        linkScanJobs.remove(session)?.cancel()
        // 补扫在清记录之前：同 URL 已提示过则按去重早退，避免退出瞬间重复弹窗
        scanSessionLink(session)
        promptedLinkUrls.remove(session)
        exportArtifacts(output)
        refreshSessions()
    }

    /** 用户确认打包 Vite dist：复用导出脚本在终端运行，结束后由 [exportArtifacts] 发布到 SD 卡。 */
    private fun startDistExport(
        dir: String,
        zip: Boolean,
    ) {
        val svc = service ?: return
        val project = dir.substringAfterLast('/')
        val name = activity.getString(R.string.terminal_dist_export_session, project)
        try {
            val session = svc.createSession(sessionClient, name, Projects.viteDistExportScript(dir, zip))
            sessionDirs.remember(session, dir)
            attach(session)
        } catch (error: Exception) {
            Log.e(TAG, "dist export failed", error)
            SnackbarManager.error(activity.getString(R.string.terminal_start_failed, error.message))
        }
    }

    /** 把脚本输出的 `UBOX_EXPORT=` 产物导出到公共 Download；备份/导出归档导出后删除本地副本。 */
    private fun exportArtifacts(output: String) {
        val paths = Projects.exportsFromOutput(output)
        if (paths.isEmpty()) return
        val bridge = storage()
        host.lifecycleScope.launch(Dispatchers.IO) {
            val outcome =
                bridge.publishExports(paths) { path ->
                    path.endsWith(".apk", ignoreCase = true) || path.endsWith(".jar", ignoreCase = true)
                }
            withContext(Dispatchers.Main) {
                when {
                    outcome.exported > 0 && outcome.failed > 0 ->
                        SnackbarManager.warning(activity.getString(R.string.project_export_partial, outcome.failed))
                    outcome.exported > 0 ->
                        SnackbarManager.success(
                            activity.getString(
                                R.string.project_export_done,
                                paths.first().substringBeforeLast('/'),
                            ),
                        )
                    else -> SnackbarManager.error(activity.getString(R.string.project_export_failed))
                }
            }
        }
    }

    /** 当前会话颜色方案变化；非当前会话忽略。 */
    internal fun invalidateIfCurrent(session: TerminalSession) {
        if (session == terminalView.currentSession) terminalView.invalidate()
    }

    private val viewClient = terminalViewClient(this)
    private val sessionClient = terminalSessionClient(this, host.activity)
}

/** 粘滞修饰键：读取即消费，只作用于下一次按键。 */
internal enum class ModifierKey { CONTROL, ALT, SHIFT }
