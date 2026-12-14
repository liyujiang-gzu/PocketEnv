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

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.GitApi
import cn.qqtheme.pocketenv.project.repository.ProjectRepository
import cn.qqtheme.pocketenv.shared.model.GitOps
import cn.qqtheme.pocketenv.shared.snackbar.SnackStream
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.system.host.AppExit
import cn.qqtheme.pocketenv.system.host.AppRestart
import cn.qqtheme.pocketenv.terminal.repository.CommandStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.function.Consumer

/**
 * 终端页 ViewModel：承载可观察状态与快捷命令持久化。
 *
 * <p>单向数据流：[ui] 是不可变 [TerminalUiState] 快照的 [StateFlow]，全部状态变更在
 * ViewModel 内以 copy 完成；用户弹窗动作经 [onDialogEvent] 回传，由 [intent] 路由
 * 副作用（改状态、发 [hostEvents] 宿主事件、投递 [snackStream] 提示）。
 *
 * <p>快捷命令经 DataStore 异步读写；[TerminalUiState.commands] 缓存当前列表供同步
 * 查询，mutation 先更新缓存再异步落盘。
 */
class TerminalViewModel(
    application: Application,
) : AndroidViewModel(application) {
    /** 快捷命令数据源；由宿主以自身 Context 注入（Robolectric 沙箱下保持一致）。 */
    private lateinit var commandStore: CommandStore

    /** 终端页可观察状态：不可变快照经 StateFlow 单向流出，宿主 Compose 收集渲染。 */
    private val _ui = MutableStateFlow(TerminalUiState())
    val ui: StateFlow<TerminalUiState> = _ui.asStateFlow()

    /** Application Context，用于取文案资源。 */
    private val app = getApplication<Application>()

    /** git 命令执行源：经 [GitApi] 接口复用项目页的 guest 脚本执行。 */
    private val repository: GitApi = ProjectRepository(app)

    /** 瞬时反馈流（git 未装 / 提交校验等），宿主收集后经 Snackbar 展示。 */
    val snackStream = SnackStream()

    val snacks get() = snackStream.snacks

    /** 宿主侧事件流：ViewModel 无法直接操作的副作用（进程/服务/会话）交由宿主执行。 */
    private val _hostEvents = MutableSharedFlow<TerminalHostEvent>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val hostEvents: SharedFlow<TerminalHostEvent> = _hostEvents

    /** 当前弹窗对应的动作上下文；关闭弹窗时清空。 */
    private var intent: DialogIntent? = null

    // --------------------------------------------------------------- 状态写入

    /**
     * 宿主 Controller 的状态变更入口：抽屉/会话/修饰键/安装覆盖层/标题等宿主编排字段，
     * 一律经此以 copy 写入，保持状态单向流动。
     */
    fun mutate(transform: (TerminalUiState) -> TerminalUiState) {
        _ui.value = transform(_ui.value)
    }

    /** 绑定数据源并异步载入已有命令。 */
    fun bind(store: CommandStore) {
        commandStore = store
        refreshCommands()
    }

    /** 从 DataStore 读取快捷命令并同步到 [TerminalUiState.commands]。 */
    fun refreshCommands() {
        viewModelScope.launch {
            val loaded = commandStore.load()
            _ui.value = _ui.value.copy(commands = loaded)
        }
    }

    /** 当前快捷命令列表（取自缓存 [TerminalUiState.commands]，mutation 已即时更新）。 */
    fun commands(): List<String> = _ui.value.commands

    /** 追加一条快捷命令并异步持久化。 */
    fun addCommand(command: String) {
        val commands = _ui.value.commands.toMutableList()
        commands.add(command)
        _ui.value = _ui.value.copy(commands = commands)
        viewModelScope.launch { commandStore.save(commands) }
    }

    /** 替换指定快捷命令并异步持久化；越界忽略。 */
    fun updateCommand(
        index: Int,
        command: String,
    ) {
        val commands = _ui.value.commands.toMutableList()
        if (index !in commands.indices) return
        commands[index] = command
        _ui.value = _ui.value.copy(commands = commands)
        viewModelScope.launch { commandStore.save(commands) }
    }

    /** 删除指定快捷命令并异步持久化；越界忽略。 */
    fun deleteCommand(index: Int) {
        val commands = _ui.value.commands.toMutableList()
        if (index !in commands.indices) return
        commands.removeAt(index)
        _ui.value = _ui.value.copy(commands = commands)
        viewModelScope.launch { commandStore.save(commands) }
    }

    // --------------------------------------------------------------- 弹窗（纯数据）

    /** 新建快捷命令输入弹窗：预填为空，确认时保存修剪后的命令。 */
    fun promptNewCommand() {
        intent = DialogIntent.CommandInput(app.getString(R.string.terminal_new_command), "", null)
        _ui.value = _ui.value.copy(dialog = commandInputDialog())
    }

    /** 编辑快捷命令输入弹窗：预填原命令；越界不弹窗。 */
    fun promptEditCommand(index: Int) {
        val command = commands().getOrNull(index) ?: return
        intent = DialogIntent.CommandInput(app.getString(R.string.terminal_edit_command), command, index)
        _ui.value = _ui.value.copy(dialog = commandInputDialog())
    }

    private fun commandInputDialog(): DialogState.Input {
        val pending = intent as DialogIntent.CommandInput
        return DialogState.Input(
            pending.title,
            app.getString(R.string.terminal_command_hint),
            pending.initial,
            app.getString(R.string.terminal_ok),
            null,
            app.getString(R.string.terminal_command_label),
        )
    }

    /** 删除快捷命令确认；确认后删除该命令。 */
    fun confirmDeleteCommand(index: Int) {
        val commands = commands()
        if (index !in commands.indices) return
        intent = DialogIntent.CommandDelete(index)
        _ui.value =
            _ui.value.copy(
                dialog =
                    DialogState.Confirm(
                        app.getString(R.string.terminal_delete_command_title),
                        commands[index],
                        app.getString(R.string.terminal_delete),
                        true,
                        app.getString(R.string.dialog_cancel),
                    ),
            )
    }

    /** Git 管理抽屉：定位仓库根并加载全仓库文件树，完成后回调 [onReady] 打开抽屉。 */
    fun openGitManagement(
        dir: String?,
        onReady: () -> Unit,
    ) {
        if (dir.isNullOrBlank()) {
            // 无活跃会话则无 cwd 可定位，提示而非静默无响应。
            snackStream.emit(app.getString(R.string.terminal_no_sessions), true)
            return
        }
        viewModelScope.launch {
            if (!gitInstalled()) return@launch
            // 非仓库目录时 git rev-parse 退出码非 0，Proot.ensureSuccess 抛异常而非返回空串，
            // 故必须捕获，否则异常从协程逃逸导致未处理崩溃。
            val root =
                try {
                    withContext(Dispatchers.IO) { repository.gitTopLevel(dir) }.trim()
                } catch (error: Exception) {
                    snackStream.emit(gitFailureMessage(error), true)
                    return@launch
                }
            if (root.isEmpty()) {
                snackStream.emit(app.getString(R.string.terminal_git_not_repo), true)
                return@launch
            }
            mutate { it.copy(repoRoot = root, repoLoading = true) }
            try {
                val files = withContext(Dispatchers.IO) { GitOps.listFiles(repository.gitListFiles(root)) }
                mutate { it.copy(repoFiles = GitOps.buildTree(files), repoLoading = false) }
            } catch (error: Exception) {
                mutate { it.copy(repoRoot = null, repoLoading = false) }
                snackStream.emit(gitFailureMessage(error), true)
                return@launch
            }
            onReady()
        }
    }

    /** git 命令失败提示：非仓库目录给出友好文案，其余透出原因（空则回退通用失败文案）。 */
    private fun gitFailureMessage(error: Exception): String {
        val detail = error.message.orEmpty().trim()
        return when {
            detail.isEmpty() -> app.getString(R.string.project_run_failed, error.javaClass.simpleName)
            detail.contains("not a git repository", ignoreCase = true) ->
                app.getString(R.string.terminal_git_not_repo)
            else -> app.getString(R.string.project_run_failed, detail)
        }
    }

    /** 结束运行中会话的确认弹窗；确认后经宿主事件让宿主真正移除会话。 */
    fun confirmStopSession(
        index: Int,
        sessionLabel: String,
    ) {
        intent = DialogIntent.StopSession(index)
        _ui.value =
            _ui.value.copy(
                dialog =
                    DialogState.Confirm(
                        app.getString(R.string.terminal_stop_running_title),
                        app.getString(R.string.terminal_stop_running_message, sessionLabel),
                        app.getString(R.string.terminal_stop),
                        danger = false,
                        dismissLabel = app.getString(R.string.dialog_cancel),
                        warning = true,
                    ),
            )
    }

    /** 退出应用确认弹窗（纯数据）；确认后宿主执行 [AppExit.exit]。 */
    fun showExitConfirm() {
        intent = DialogIntent.Exit
        _ui.value = _ui.value.copy(dialog = AppExit.confirmDialog(app))
    }

    /** 重启环境确认弹窗（纯数据）；确认后宿主执行 [AppRestart.restart]。 */
    fun showRestartConfirm() {
        intent = DialogIntent.Restart
        _ui.value = _ui.value.copy(dialog = AppRestart.confirmDialog(app))
    }

    /** 弹窗事件入口：按「当前弹窗变体 + 事件」路由副作用并关闭弹窗。 */
    fun onDialogEvent(event: DialogEvent) {
        when (event) {
            DialogEvent.Dismiss -> clearDialog()

            is DialogEvent.ConfirmPressed ->
                when (val pending = intent) {
                    is DialogIntent.CommandDelete -> {
                        clearDialog()
                        deleteCommand(pending.index)
                    }

                    is DialogIntent.StopSession -> {
                        clearDialog()
                        _hostEvents.tryEmit(TerminalHostEvent.StopSession(pending.index))
                    }

                    DialogIntent.Exit -> {
                        clearDialog()
                        _hostEvents.tryEmit(TerminalHostEvent.ExitRequested)
                    }

                    DialogIntent.Restart -> {
                        clearDialog()
                        _hostEvents.tryEmit(TerminalHostEvent.RestartRequested)
                    }

                    else -> clearDialog()
                }

            is DialogEvent.InputSubmitted -> {
                val input = intent as? DialogIntent.CommandInput ?: return
                clearDialog()
                val trimmed = event.value.trim()
                // 空输入忽略不保存（复刻原行为：先关弹窗再校验）
                if (trimmed.isEmpty()) return
                if (input.editIndex == null) {
                    addCommand(trimmed)
                } else {
                    updateCommand(input.editIndex, trimmed)
                }
            }

            is DialogEvent.ChecklistConfirmed -> {
                val commit = intent as? DialogIntent.ChecklistCommit ?: return
                // 校验失败保留弹窗（与原生一致），只投递提示
                if (event.selected.isEmpty()) {
                    snackStream.emit(app.getString(R.string.project_commit_need_file))
                    return
                }
                if (event.text.trim().isEmpty()) {
                    snackStream.emit(app.getString(R.string.project_commit_need_message))
                    return
                }
                clearDialog()
                runGitCommit(commit.dir, event.selected, event.text.trim())
            }

            // 终端页不使用 Choose/MultiSelect/Form/Consent 变体；防御性关闭
            else -> clearDialog()
        }
    }

    /** 关闭当前弹窗并清空动作上下文。 */
    private fun clearDialog() {
        intent = null
        _ui.value = _ui.value.copy(dialog = null)
    }

    // --------------------------------------------------------------- git 操作

    /** git 已装则拉取远端更新；未装则提示。 */
    internal fun gitPull(dir: String) {
        launchGit { repository.gitPull(dir, it) }
    }

    /** git 已装则推送本地提交；未装则提示。 */
    internal fun gitPush(dir: String) {
        launchGit { repository.gitPush(dir, it) }
    }

    /** Git 提交：先查变更，有变更则弹「勾选文件 + 提交信息」共用一个弹窗。 */
    internal fun startGitCommit(dir: String) {
        viewModelScope.launch {
            if (!gitInstalled()) return@launch
            val files = withContext(Dispatchers.IO) { GitOps.changedFiles(repository.gitStatus(dir)) }
            if (files.isEmpty()) {
                snackStream.emit(app.getString(R.string.project_commit_empty))
                return@launch
            }
            val selected = LinkedHashSet<Int>()
            for (i in files.indices) selected.add(i)
            intent = DialogIntent.ChecklistCommit(dir)
            _ui.value =
                _ui.value.copy(
                    dialog =
                        DialogState.Checklist(
                            app.getString(R.string.project_action_commit),
                            files,
                            selected,
                            app.getString(R.string.project_commit_message_hint),
                            "",
                            app.getString(R.string.project_commit_confirm),
                        ),
                )
        }
    }

    /** 执行 git 提交：弹窗逐行展示输出。 */
    private fun runGitCommit(
        dir: String,
        chosen: List<String>,
        message: String,
    ) {
        runGitCommand(app.getString(R.string.project_commit_running)) { onLine ->
            repository.commit(dir, chosen, message, onLine)
        }
    }

    /** Git 历史记录：拉取最近提交日志，弹窗逐行展示。 */
    internal fun startGitLog(dir: String) {
        viewModelScope.launch {
            if (!gitInstalled()) return@launch
            val output = withContext(Dispatchers.IO) { repository.gitLog(dir) }.trim()
            _ui.value =
                _ui.value.copy(
                    dialog =
                        DialogState.Output(
                            app.getString(R.string.project_action_log),
                            if (output.isEmpty()) app.getString(R.string.project_log_empty) else output,
                            true,
                        ),
                )
        }
    }

    /** git 已装则继续；未装则投递提示。返回 true 表示 git 已装。 */
    private suspend fun gitInstalled(): Boolean {
        val installed = withContext(Dispatchers.IO) { repository.gitInstalledStatus() }
        if (installed.isBlank()) {
            snackStream.emit(app.getString(R.string.project_action_git_failed, "git", "not installed"), true)
            return false
        }
        return true
    }

    /** 在 git 已装前提下异步执行拉取/推送，并弹窗逐行展示输出。 */
    private fun launchGit(task: (Consumer<String>) -> String) {
        viewModelScope.launch {
            if (!gitInstalled()) return@launch
            runGitCommand(app.getString(R.string.project_action_pull_started)) { onLine ->
                task(onLine)
            }
        }
    }

    /** 运行 git 命令并弹窗逐行展示输出；异步执行避免阻塞主线程。 */
    private fun runGitCommand(
        title: String,
        task: (Consumer<String>) -> String,
    ) {
        val tail = StringBuilder()
        _ui.value =
            _ui.value.copy(
                dialog = DialogState.Output(title, app.getString(R.string.project_running), true, true),
            )
        viewModelScope.launch {
            val result =
                try {
                    withContext(Dispatchers.IO) { task(Consumer { tail.append(it).append('\n') }) }
                } catch (error: Exception) {
                    app.getString(R.string.project_run_failed, error.message)
                }
            _ui.value =
                _ui.value.copy(
                    dialog =
                        DialogState.Output(
                            title,
                            if (result.isBlank()) app.getString(R.string.project_done) else result,
                            true,
                            false,
                        ),
                )
        }
    }
}

/** 当前弹窗对应的动作上下文；与 [TerminalUiState.dialog] 变体一一对应。 */
private sealed interface DialogIntent {
    /** 快捷命令输入：editIndex 为 null 表示新建，非 null 表示编辑该下标的命令。 */
    data class CommandInput(
        val title: String,
        val initial: String,
        val editIndex: Int?,
    ) : DialogIntent

    /** 快捷命令删除确认。 */
    data class CommandDelete(
        val index: Int,
    ) : DialogIntent

    /** 源码管理下的提交弹窗：勾选文件 + 提交说明。 */
    data class ChecklistCommit(
        val dir: String,
    ) : DialogIntent

    /** 结束运行中会话确认：服务会话列表下标。 */
    data class StopSession(
        val index: Int,
    ) : DialogIntent

    /** 退出应用确认。 */
    data object Exit : DialogIntent

    /** 重启环境确认。 */
    data object Restart : DialogIntent
}

/** 宿主侧副作用事件：ViewModel 无法直接操作的进程/服务/会话动作，由宿主 Controller 收集执行。 */
sealed interface TerminalHostEvent {
    /** 用户确认退出：宿主执行 [AppExit.exit]。 */
    data object ExitRequested : TerminalHostEvent

    /** 用户确认重启：宿主执行 [AppRestart.restart]。 */
    data object RestartRequested : TerminalHostEvent

    /** 用户确认结束会话：宿主移除 [index] 下标对应的会话。 */
    data class StopSession(
        val index: Int,
    ) : TerminalHostEvent
}
