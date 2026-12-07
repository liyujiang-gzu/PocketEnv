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
package dev.ubox.pocketenv.activity

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.SnackbarHostState
import androidx.lifecycle.lifecycleScope
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.runtime.Rootfs
import dev.ubox.pocketenv.runtime.TerminalService
import dev.ubox.pocketenv.ui.compose.components.DialogState
import dev.ubox.pocketenv.ui.compose.terminal.SessionItem
import dev.ubox.pocketenv.ui.compose.terminal.TerminalCallbacks
import dev.ubox.pocketenv.ui.compose.terminal.TerminalUiState
import dev.ubox.pocketenv.ui.compose.terminal.showTerminalCompose
import dev.ubox.pocketenv.ui.enablePocketEdgeToEdge
import dev.ubox.pocketenv.util.AppExit
import dev.ubox.pocketenv.util.CommandExecutor
import dev.ubox.pocketenv.util.CommandStore
import dev.ubox.pocketenv.util.Snackable
import dev.ubox.pocketenv.util.SnackbarMixin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.function.Consumer

/**
 * 终端页：Compose 渲染外壳（标题栏、会话抽屉、额外按键），
 * TerminalView 由 AndroidView 承载；会话与命令操作仍在本类执行。
 */
open class TerminalActivity :
    AppCompatActivity(),
    TerminalCallbacks,
    Snackable {
    companion object {
        private const val TAG = "PocketEnv"

        /** 项目页拉起 agent 的入口：intent 携带工作目录下要执行的命令 + 会话名。 */
        const val EXTRA_COMMAND = "command"
        const val EXTRA_NAME = "name"

        /** 无标题文字显示「会话N」，有标题文字显示「N. 名称 · 标题」（名称为安装任务的自定义名）。 */
        @JvmStatic
        fun sessionLabel(
            context: Context,
            number: Int,
            name: String?,
            title: String?,
        ): String {
            val custom = name ?: ""
            val hint = title ?: ""
            if (custom.isEmpty()) {
                return if (hint.isEmpty()) {
                    context.getString(R.string.terminal_session_unnamed, number)
                } else {
                    context.getString(R.string.terminal_session_numbered, number, hint)
                }
            }
            val label = context.getString(R.string.terminal_session_numbered, number, custom)
            return if (hint.isEmpty()) label else label + " · " + hint
        }

        /**
         * 额外按键标签 → Android keyCode，仅含「直接发送按键」的项。
         *
         * 标签必须与 `TerminalScreen` 的 ROW1/ROW2 完全一致（尤其箭头 ←↓↑→ 无空格），
         * 否则点击会落入 default 被静默忽略。修饰键 SHIFT/CTRL/ALT 与 CLEAR/SIGINT 不在此组。
         * 返回 -1 表示不是直接发送按键的标签。抽成纯函数便于单测锁定标签。
         */
        @JvmStatic
        fun extraKeyKeyCode(label: String): Int =
            when (label) {
                "ESC" -> KeyEvent.KEYCODE_ESCAPE
                "TAB" -> KeyEvent.KEYCODE_TAB
                "ENTER" -> KeyEvent.KEYCODE_ENTER
                "BKSPACE" -> KeyEvent.KEYCODE_DEL
                "DEL" -> KeyEvent.KEYCODE_FORWARD_DEL
                "←" -> KeyEvent.KEYCODE_DPAD_LEFT
                "↓" -> KeyEvent.KEYCODE_DPAD_DOWN
                "↑" -> KeyEvent.KEYCODE_DPAD_UP
                "→" -> KeyEvent.KEYCODE_DPAD_RIGHT
                "HOME" -> KeyEvent.KEYCODE_MOVE_HOME
                "END" -> KeyEvent.KEYCODE_MOVE_END
                else -> -1
            }
    }

    @JvmField val ui = TerminalUiState()

    /** 应用级瞬时反馈宿主：Compose 页面挂 SnackbarHost 收集，业务代码经 snacker 投递。 */
    @JvmField val snackbarHost = SnackbarHostState()

    @JvmField val snacker = SnackbarMixin()

    override fun snackbar(): SnackbarMixin = snacker

    /** 设置页回传安装/卸载命令或重置请求。 */
    private val settingsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            result.data?.let { handleSettingsResult(it) }
        }

    private lateinit var terminalView: TerminalView

    /** 项目页拉起 agent 时通过 intent 传入：在指定目录执行的命令与会话名，连接服务后消费一次。 */
    private var pendingCommand: String? = null
    private var pendingName: String? = null
    private lateinit var commandStore: CommandStore
    private lateinit var commandExecutor: CommandExecutor
    private var service: TerminalService? = null
    private var bound: Boolean = false
    private var textSize: Int = 0
    private var ctrlDown: Boolean = false
    private var altDown: Boolean = false
    private var shiftDown: Boolean = false

    /** 在项目目录拉起 agent 命令会话并附加；失败时回退到普通空会话。冷启动与温启动共用。 */
    private fun runCommandSession(
        command: String,
        name: String?,
    ) {
        try {
            val session = service!!.createSession(sessionClient, name, command)
            attach(session)
        } catch (error: IOException) {
            Log.e(TAG, "agent session failed", error)
            snacker.show(getString(R.string.terminal_start_failed, error.message), true)
            newSession()
        } catch (error: RuntimeException) {
            Log.e(TAG, "agent session failed", error)
            snacker.show(getString(R.string.terminal_start_failed, error.message), true)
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
                svc.setOnExit(this@TerminalActivity::finishAndRemoveTask)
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

    override fun onCreate(savedInstanceState: Bundle?) {
        enablePocketEdgeToEdge()
        super.onCreate(savedInstanceState)

        terminalView = TerminalView(this, null)
        terminalView.isFocusable = true
        terminalView.isFocusableInTouchMode = true
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics).toInt()
        terminalView.setTerminalViewClient(viewClient)
        terminalView.setTextSize(textSize)
        terminalView.setTypeface(Typeface.MONOSPACE)

        commandStore = CommandStore(this)
        // 命令执行协作：当前会话 / 新建会话 / 写入（追加换行 + UTF-8）
        commandExecutor =
            CommandExecutor(
                { terminalView.currentSession },
                ::createSessionAttached,
            ) { session, command ->
                val data = (command + "\n").toByteArray(Charsets.UTF_8)
                session.write(data, 0, data.size)
            }

        showTerminalCompose(ui, this, terminalView, snackbarHost, snacker.flow())

        if (
            Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        // 返回键：抽屉展开时先关抽屉，否则交回系统默认（走预测性返回手势）
        onBackPressedDispatcher.addCallback(this, backCallback)

        // 项目页「用某 agent 打开某项目」跳转进来时，携带了要在项目目录执行的命令
        consumeLaunchCommand(intent)

        // 启动页（ProjectActivity）已确保 rootfs 安装；此处兜底：万一缺失则回启动页重装
        if (!Rootfs(this).isInstalled()) {
            startActivity(Intent(this, ProjectActivity::class.java))
            finish()
            return
        }
        startTerminal()
    }

    /**
     * 读取并暂存 intent 里的启动命令（项目页「用某 agent 打开某项目」）。
     * 命令在 `connection` 连接服务后消费一次。冷启动（onCreate）与温启动
     * （onNewIntent，singleTask 复用已存活实例）都走这里，避免温启动丢命令。
     */
    private fun consumeLaunchCommand(intent: Intent?) {
        if (intent == null) return
        pendingCommand = intent.getStringExtra(EXTRA_COMMAND)
        pendingName = intent.getStringExtra(EXTRA_NAME)
    }

    /** singleTask 温启动：实例已存在时走 onNewIntent，需重新读取并消费启动命令。 */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeLaunchCommand(intent)
        // 服务通常已连接，直接消费；若尚未连接，留待 onServiceConnected 消费
        val command = pendingCommand
        val sessionName = pendingName
        val svc = service
        if (command != null && svc != null) {
            pendingCommand = null
            pendingName = null
            runCommandSession(command, sessionName)
        }
    }

    /** 抽屉展开时拦截返回键关闭抽屉；未展开时不启用，返回键交给系统处理。 */
    private val backCallback =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                setDrawerOpen(false)
            }
        }

    /** 标题栏返回箭头：抽屉展开时先关抽屉，否则直接退回上一页。 */
    override fun onSupportNavigateUp(): Boolean {
        if (ui.drawerOpen) {
            setDrawerOpen(false)
        } else {
            finish()
        }
        return true
    }

    override fun onBack() {
        onSupportNavigateUp()
    }

    /** 同步抽屉状态与返回键拦截（Compose 手势滑动时也会回调到这里）。 */
    private fun setDrawerOpen(open: Boolean) {
        if (ui.drawerOpen != open) ui.drawerOpen = open
        backCallback.isEnabled = open
    }

    override fun onDrawerChanged(open: Boolean) {
        setDrawerOpen(open)
    }

    override fun onToggleDrawer() {
        if (!ui.drawerOpen) {
            manageSessions()
        } else {
            setDrawerOpen(false)
        }
    }

    override fun onDestroy() {
        val svc = service
        if (svc != null) {
            svc.setOnExit(null)
            svc.detachClient(SilentSessionClient())
        }
        if (bound) unbindService(connection)
        bound = false
        super.onDestroy()
    }

    private fun showInstall(text: String) {
        ui.installVisible = true
        ui.installStatus = text
        ui.installProgress = 0
    }

    private fun startTerminal() {
        ui.installVisible = false
        val intent = Intent(this, TerminalService::class.java)
        startForegroundService(intent)
        val svc = service
        if (!bound) {
            bound = bindService(intent, connection, Context.BIND_AUTO_CREATE)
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
            snacker.show(getString(R.string.terminal_start_failed, error.message), true)
            null
        } catch (error: RuntimeException) {
            Log.e(TAG, "session failed", error)
            snacker.show(getString(R.string.terminal_start_failed, error.message), true)
            null
        }

    private fun attach(session: TerminalSession) {
        terminalView.attachSession(session)
        terminalView.requestFocus()
        updateTitle()
        refreshSessions()
    }

    private fun updateTitle() {
        val session = terminalView.currentSession ?: return
        val name = sessionLabel(this, sessionNumber(session), session.mSessionName, session.title)
        val title = if (session.isRunning()) name else getString(R.string.terminal_title_exited, name)
        ui.title = title
        setTitle(title)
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

    // ---------------------------------------------------------------- 菜单动作

    override fun onOpenSettings() {
        settingsLauncher.launch(Intent(this, SettingsActivity::class.java))
    }

    override fun onShowKeyboard() {
        showKeyboard()
    }

    override fun onToggleWakeLock() {
        val svc = service ?: return
        svc.setWakeLock(!svc.isWakeLockHeld())
        ui.wakeLock = svc.isWakeLockHeld()
    }

    override fun onRestartEnvironment() {
        if (service != null) confirmRestart()
    }

    override fun onExit() {
        ui.dialog = AppExit.confirmState(this, ::dismissDialog, service)
    }

    /** 重启：结束全部会话并启动一个新会话（前台服务保持运行）。 */
    private fun confirmRestart() {
        ui.dialog =
            DialogState.Confirm(
                getString(R.string.terminal_restart_title),
                getString(R.string.terminal_restart_message),
                getString(R.string.terminal_restart),
                true,
                getString(R.string.dialog_cancel),
                ::dismissDialog,
            ) {
                dismissDialog()
                restartAll()
            }
    }

    /** 结束全部会话，再开一个新会话；前台服务不停止。 */
    private fun restartAll() {
        val svc = service ?: return
        for (s in svc.sessions().toList()) svc.removeSession(s)
        newSession()
        refreshSessions()
    }

    private fun handleSettingsResult(data: Intent) {
        if (data.getBooleanExtra(SettingsActivity.EXTRA_RESET, false)) {
            resetEnvironment()
            return
        }
        val name = data.getStringExtra(SettingsActivity.EXTRA_NAME)
        val command = data.getStringExtra(SettingsActivity.EXTRA_COMMAND)
        val svc = service
        if (svc == null || command == null) return
        try {
            attach(svc.createSession(sessionClient, name, command))
        } catch (error: IOException) {
            Log.e(TAG, "install session failed", error)
            snacker.show(getString(R.string.terminal_start_failed, error.message), true)
        } catch (error: RuntimeException) {
            Log.e(TAG, "install session failed", error)
            snacker.show(getString(R.string.terminal_start_failed, error.message), true)
        }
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
        ui.commands = commandStore.load()
    }

    /** 刷新抽屉会话快照与唤醒状态。 */
    private fun refreshSessions() {
        val items = ArrayList<SessionItem>()
        val svc = service
        if (svc != null) {
            val current = terminalView.currentSession
            for (session in svc.sessions().toList()) {
                val name = sessionLabel(this, sessionNumber(session), session.mSessionName, session.title)
                items.add(SessionItem(name, session.isRunning(), session == current))
            }
            ui.wakeLock = svc.isWakeLockHeld()
        }
        ui.sessions = items
    }

    override fun onRunCommand(index: Int) {
        if (service == null) return
        val commands = commandStore.load()
        if (index < 0 || index >= commands.size) return
        if (commandExecutor.execute(commands[index])) setDrawerOpen(false)
    }

    override fun onNewCommand() {
        promptCommand(getString(R.string.terminal_new_command), "") { command -> addCommand(command) }
    }

    override fun onEditCommand(index: Int) {
        val commands = commandStore.load()
        if (index < 0 || index >= commands.size) return
        promptCommand(getString(R.string.terminal_edit_command), commands[index]) { command ->
            updateCommand(index, command)
        }
    }

    override fun onDeleteCommand(index: Int) {
        val commands = commandStore.load()
        if (index < 0 || index >= commands.size) return
        val command = commands[index]
        ui.dialog =
            DialogState.Confirm(
                getString(R.string.terminal_delete_command_title),
                command,
                getString(R.string.terminal_delete),
                true,
                getString(R.string.dialog_cancel),
                ::dismissDialog,
            ) {
                dismissDialog()
                val next = commandStore.load().toMutableList()
                if (index < next.size) next.removeAt(index)
                commandStore.save(next)
                refreshCommands()
            }
    }

    /** 命令输入弹窗：新建预填为空，编辑预填原命令；空输入不保存。 */
    private fun promptCommand(
        title: String,
        initial: String,
        onOk: CommandCallback,
    ) {
        ui.dialog =
            DialogState.Input(
                title,
                getString(R.string.terminal_command_hint),
                initial,
                getString(R.string.terminal_ok),
                null,
                ::dismissDialog,
                Consumer { command ->
                    dismissDialog()
                    val trimmed = command.trim()
                    if (trimmed.isNotEmpty()) onOk(trimmed)
                },
                getString(R.string.terminal_command_label),
            )
    }

    private fun addCommand(command: String) {
        val commands = commandStore.load().toMutableList()
        commands.add(command)
        commandStore.save(commands)
        refreshCommands()
    }

    private fun updateCommand(
        index: Int,
        command: String,
    ) {
        val commands = commandStore.load().toMutableList()
        if (index < 0 || index >= commands.size) return
        commands[index] = command
        commandStore.save(commands)
        refreshCommands()
    }

    /** 命令输入回调，避免依赖 java.util.function（desugar 差异）。 */
    private typealias CommandCallback = (String) -> Unit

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

    /** 结束会话；运行中的会话先确认，避免误点终止正在执行的安装或编译。 */
    private fun deleteSession(session: TerminalSession) {
        if (service == null) return
        if (!session.isRunning()) {
            doDeleteSession(session)
            return
        }
        val sessionTitle = sessionLabel(this, sessionNumber(session), session.mSessionName, session.title)
        ui.dialog =
            DialogState.Confirm(
                getString(R.string.terminal_stop_running_title),
                getString(R.string.terminal_stop_running_message, sessionTitle),
                getString(R.string.terminal_stop),
                true,
                getString(R.string.dialog_cancel),
                ::dismissDialog,
            ) {
                dismissDialog()
                doDeleteSession(session)
            }
    }

    private fun doDeleteSession(session: TerminalSession) {
        val svc = service ?: return
        val current = session == terminalView.currentSession
        svc.removeSession(session)
        if (afterSessionRemoved(current)) setDrawerOpen(false)
        refreshSessions()
    }

    /** 设置页确认重置后回调：删除整个环境，再回启动页重新解压安装。 */
    private fun resetEnvironment() {
        val svc = service
        if (svc != null) {
            svc.setOnExit(null)
            for (s in svc.sessions().toList()) svc.removeSession(s)
        }
        showInstall(getString(R.string.terminal_deleting_old))
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { Rootfs(this@TerminalActivity).delete() }
                val connected = service
                if (connected != null) connected.setOnExit(this@TerminalActivity::finishAndRemoveTask)
                // 重装流程统一走启动页（源选择 + 下载 + 解压）
                startActivity(Intent(this@TerminalActivity, ProjectActivity::class.java))
                finish()
            } catch (error: Exception) {
                ui.installStatus = getString(R.string.terminal_delete_failed, error.message)
            }
        }
    }

    private fun showKeyboard() {
        terminalView.requestFocus()
        getSystemService(InputMethodManager::class.java).showSoftInput(terminalView, 0)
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
                val keyCode = extraKeyKeyCode(label)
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
        snacker.show(
            getString(messageRes),
            false,
            getString(R.string.terminal_confirm_action),
            action,
        )
    }

    private fun sendKey(keyCode: Int) {
        terminalView.onKeyDown(keyCode, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
    }

    private fun refreshModifiers() {
        ui.ctrlDown = ctrlDown
        ui.altDown = altDown
        ui.shiftDown = shiftDown
    }

    private fun dismissDialog() {
        ui.dialog = null
    }

    // ---------------------------------------------------------------- Termux 回调

    private val viewClient =
        object : TerminalViewClient {
            override fun onScale(scale: Float): Float {
                if (scale < 0.9f || scale > 1.1f) {
                    val step =
                        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1f, resources.displayMetrics).toInt()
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
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("terminal", text))
            }

            override fun onPasteTextFromClipboard(session: TerminalSession?) {
                val clip = getSystemService(ClipboardManager::class.java).primaryClip ?: return
                if (clip.itemCount == 0 || session == null) return
                val text = clip.getItemAt(0).coerceToText(this@TerminalActivity)
                if (text != null && session.emulator != null) {
                    session.emulator.paste(text.toString())
                }
            }

            override fun onColorsChanged(session: TerminalSession) {
                if (session == terminalView.currentSession) terminalView.invalidate()
            }
        }

    /** Activity 不在时使用的空回调。 */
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
}
