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
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.runtime.container.Rootfs
import dev.ubox.pocketenv.runtime.service.TerminalService
import dev.ubox.pocketenv.shared.model.GitOps
import dev.ubox.pocketenv.shared.state.DialogEvent
import dev.ubox.pocketenv.shared.util.AndroidCompat
import dev.ubox.pocketenv.system.host.AppExit
import dev.ubox.pocketenv.system.host.AppHost
import dev.ubox.pocketenv.system.host.AppRestart
import dev.ubox.pocketenv.system.host.MainActivity
import dev.ubox.pocketenv.system.nav.AppNavigator
import dev.ubox.pocketenv.terminal.repository.CommandExecutor
import dev.ubox.pocketenv.terminal.repository.CommandStore
import dev.ubox.pocketenv.terminal.ui.SessionItem
import dev.ubox.pocketenv.terminal.ui.TerminalCallbacks
import dev.ubox.pocketenv.terminal.ui.TerminalRoute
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
    private val snacker get() = host.snacker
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

    /** 最近一次挂载的路由实例；用于区分「首次进入」与「从二级页返回」，后者不重放启动命令。 */
    private var attachedRoute: TerminalRoute? = null
    private lateinit var commandExecutor: CommandExecutor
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
        viewModel.bind(CommandStore(activity))
        startHostCollectors()
        commandExecutor =
            CommandExecutor(
                { terminalView.currentSession },
                ::createSessionAttached,
            ) { session, cmd ->
                val data = (cmd + "\n").toByteArray(Charsets.UTF_8)
                session.write(data, 0, data.size)
            }
        AndroidCompat.requestNotificationPermission(activity, 1)
        if (fresh) {
            pendingCommand = route.command
            pendingName = route.name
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
     * 离开目的地时取消收集（弹窗与事件属于终端目的地作用域）。瞬时反馈经
     * [dev.ubox.pocketenv.shared.snackbar.SnackStream] 由 MainActivity 统一合并收集，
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
                            AppRestart.restart(activity, service, MainActivity::class.java)

                        is TerminalHostEvent.StopSession -> stopSessionByIndex(event.index)
                    }
                }
            }
    }

    /** 在项目目录拉起 agent 命令会话并附加；失败时回退到普通空会话。 */
    private fun runCommandSession(
        command: String,
        name: String?,
    ) {
        try {
            val session = service!!.createSession(sessionClient, name, command)
            attach(session)
        } catch (error: IOException) {
            Log.e(TAG, "agent session failed", error)
            snacker.emit(activity.getString(R.string.terminal_start_failed, error.message), true)
            newSession()
        } catch (error: RuntimeException) {
            Log.e(TAG, "agent session failed", error)
            snacker.emit(activity.getString(R.string.terminal_start_failed, error.message), true)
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
                // 项目页拉起：用传入命令在指定目录开一个会话（无既有会话时），否则走默认逻辑
                if (pendingCommand != null) {
                    val command = pendingCommand!!
                    val sessionName = pendingName
                    pendingCommand = null
                    pendingName = null
                    runCommandSession(command, sessionName)
                    return
                }
                val sessions = svc.sessions()
                if (sessions.isEmpty()) {
                    newSession()
                } else {
                    attach(sessions[sessions.size - 1])
                }
                refreshSessions()
                refreshCommands()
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

    /** 新建会话并附加到终端；失败时提示并返回 null。 */
    private fun createSessionAttached(): TerminalSession? =
        try {
            val session = service!!.createSession(sessionClient)
            attach(session)
            session
        } catch (error: IOException) {
            Log.e(TAG, "session failed", error)
            snacker.emit(activity.getString(R.string.terminal_start_failed, error.message), true)
            null
        } catch (error: RuntimeException) {
            Log.e(TAG, "session failed", error)
            snacker.emit(activity.getString(R.string.terminal_start_failed, error.message), true)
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
        afterSessionRemoved(true)
        refreshSessions()
        return true
    }

    // ---------------------------------------------------------------- 回调

    override fun onOpenSettings() {
        navigator.openSettings(0)
    }

    override fun onBack() {
        if (ui.drawerOpen || ui.gitDrawerOpen) {
            closeDrawers()
        } else {
            navigator.back()
        }
    }

    override fun onDrawerChanged(open: Boolean) {
        // 抽屉物理关闭（点 scrim / 系统返回）时两个抽屉面板一并收；打开方向由各入口显式设定。
        if (!open) closeDrawers()
    }

    override fun onToggleDrawer() {
        if (ui.drawerOpen || ui.gitDrawerOpen) {
            closeDrawers()
        } else {
            viewModel.mutate { it.copy(gitDrawerOpen = false) }
            manageSessions()
        }
    }

    private fun setDrawerOpen(open: Boolean) {
        viewModel.mutate { it.copy(drawerOpen = open) }
    }

    /** 两个抽屉面板共用一个 ModalNavigationDrawer，关闭时一并收起。 */
    private fun closeDrawers() {
        viewModel.mutate { it.copy(drawerOpen = false, gitDrawerOpen = false) }
    }

    override fun onShowKeyboard() {
        showKeyboard()
    }

    override fun onToggleWakeLock() {
        val svc = service ?: return
        svc.setWakeLock(!svc.isWakeLockHeld())
        viewModel.mutate { it.copy(wakeLock = svc.isWakeLockHeld()) }
    }

    override fun onRestartEnvironment() {
        if (service != null) viewModel.showRestartConfirm()
    }

    override fun onExit() {
        viewModel.showExitConfirm()
    }

    /** 依据当前会话目录刷新「是否 Git 项目」标记：目录自身或任一上级含 .git。 */
    private fun refreshIsGitProject() {
        val dir = currentSessionGuestDir()
        viewModel.mutate { it.copy(isGitProject = dir.path != null && GitOps.isInsideGitRepo(Rootfs(activity).rootfs, dir.path)) }
    }

    /** 打开 Git 管理抽屉：以会话 cwd 定位仓库根，加载全仓库文件树后展开抽屉。 */
    override fun onGitManagement() {
        val dir = currentSessionGuestDir()
        if (dir.path.isNullOrBlank()) {
            // 不再静默早退：定位失败也要明确提示原因，便于用户排查。
            snacker.emit(activity.getString(dir.reasonRes ?: R.string.terminal_git_no_cwd), true)
            return
        }
        viewModel.mutate { it.copy(drawerOpen = false) }
        viewModel.openGitManagement(dir.path) { viewModel.mutate { it.copy(gitDrawerOpen = true) } }
    }

    /** Git 管理抽屉工具栏：拉取/提交/推送/历史，动作在仓库根执行。 */
    override fun onGitAction(key: String) {
        val root = ui.repoRoot ?: return
        when (key) {
            "pull" -> viewModel.gitPull(root)
            "commit" -> viewModel.startGitCommit(root)
            "push" -> viewModel.gitPush(root)
            "log" -> viewModel.startGitLog(root)
        }
    }

    /** 当前会话目录换算为 guest 内路径（git 在 guest 内执行）；失败返回 [SessionDir.path] 为 null 并给出可展示原因。
     * proot 进程自身 cwd 恒为启动目录、不随会话 cd 变化，故需定位它追踪的 shell 子进程读其 cwd。 */
    private fun currentSessionGuestDir(): SessionDir {
        val session = terminalView.currentSession
            ?: return SessionDir(null, R.string.terminal_no_sessions)
        val prootPid = session.getPid()
        if (prootPid < 1) return SessionDir(null, R.string.terminal_no_sessions)
        val rootfs = Rootfs(activity)
        // 子进程 pid 恒大于父进程：跳过更小的 pid，命中第一个 cwd 落在 rootfs 内的进程即 shell。
        for (name in File("/proc").list() ?: return SessionDir(null, R.string.terminal_git_no_cwd)) {
            val pid = name.toIntOrNull() ?: continue
            if (pid <= prootPid || parentPid(pid) != prootPid) continue
            val guest = rootfs.toGuestPath("/proc/$pid/cwd")
            if (guest != null) return SessionDir(guest, null)
        }
        // 找不到会话 shell 子进程的 cwd：记录日志便于排查，并给用户明确提示。
        Log.e(TAG, "cannot resolve session cwd: prootPid=$prootPid rootfs=${rootfs.rootfs}")
        return SessionDir(null, R.string.terminal_git_no_cwd)
    }

    /** 进程父进程 pid；读取失败返回 -1。 */
    private fun parentPid(pid: Int): Int =
        try {
            File("/proc/$pid/status")
                .readLines()
                .firstOrNull { it.startsWith("PPid:") }
                ?.substringAfter(":")
                ?.trim()
                ?.toIntOrNull() ?: -1
        } catch (error: IOException) {
            -1
        }

    /** 弹窗用户动作（单向数据流事件侧）：转发给 ViewModel 路由副作用。 */
    override fun onDialogEvent(event: DialogEvent) {
        viewModel.onDialogEvent(event)
    }

    /** 会话管理侧边栏抽屉：每行一个会话，可切换或结束。 */
    private fun manageSessions() {
        val svc = service ?: return
        if (svc.sessions().isEmpty()) {
            newSession()
            return
        }
        refreshCommands()
        refreshSessions()
        setDrawerOpen(true)
    }

    // ---------------------------------------------------------------- 命令与会话

    /** 刷新抽屉命令列表（从持久化存储读取）。 */
    private fun refreshCommands() {
        viewModel.refreshCommands()
    }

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

    override fun onRunCommand(index: Int) {
        if (service == null) return
        val commands = viewModel.commands()
        if (index !in commands.indices) return
        if (commandExecutor.execute(commands[index])) setDrawerOpen(false)
    }

    override fun onNewCommand() {
        viewModel.promptNewCommand()
    }

    override fun onEditCommand(index: Int) {
        viewModel.promptEditCommand(index)
    }

    override fun onDeleteCommand(index: Int) {
        viewModel.confirmDeleteCommand(index)
    }

    override fun onNewSession() {
        setDrawerOpen(false)
        newSession()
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
        viewModel.mutate { it.copy(installVisible = true, installStatus = activity.getString(R.string.terminal_deleting_old)) }
        host.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { Rootfs(activity).delete() }
                // 清空任务重建宿主：根目的地重新走「未安装 → 安装向导」，避免旧项目台状态残留
                activity.startActivity(AppRestart.restartIntent(activity, MainActivity::class.java))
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
            // 清屏 / 中断属高危操作，先弹 Snackbar 二次确认，确认才生效
            "CLEAR" ->
                confirmExtraKey(R.string.terminal_confirm_clear) {
                    terminalView.inputCodePoint('L'.code, true, false)
                }
            "SIGINT" ->
                confirmExtraKey(R.string.terminal_confirm_sigint) {
                    terminalView.inputCodePoint('C'.code, true, false)
                }
            else -> {
                val keyCode = TerminalSupport.extraKeyKeyCode(label)
                if (keyCode != -1) {
                    sendKey(keyCode)
                }
            }
        }
    }

    /** 高危快捷键（清屏 / 中断）二次确认：弹带「确认」按钮的 Snackbar，点击才执行 [action]。 */
    private fun confirmExtraKey(
        messageRes: Int,
        action: Runnable,
    ) {
        snacker.emit(
            activity.getString(messageRes),
            false,
            activity.getString(R.string.terminal_confirm_action),
            action,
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

/** 会话 cwd 解析结果：[path] 为 guest 内路径；解析失败时 [path] 为 null、[reasonRes] 为提示文案资源 id。 */
private data class SessionDir(
    val path: String?,
    val reasonRes: Int?,
)
