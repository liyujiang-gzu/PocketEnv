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

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.project.repository.ProjectRepository
import dev.ubox.pocketenv.api.GitService
import dev.ubox.pocketenv.shared.model.GitOps
import dev.ubox.pocketenv.shared.state.DialogState
import dev.ubox.pocketenv.terminal.repository.CommandStore
import dev.ubox.pocketenv.shared.util.SnackbarMixin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.function.BiConsumer
import java.util.function.Consumer

/**
 * 终端页 ViewModel：承载可观察状态与快捷命令持久化。
 *
 * <p>MAD 重构（阶段二）：从 TerminalActivity 拆出。终端会话/服务与
 * TerminalView 仍由 Activity 编排（生命周期强相关），快捷命令的增删改查
 * 与持久化下沉到 ViewModel。
 *
 * <p>快捷命令经 DataStore 异步读写；[ui.commands] 缓存当前列表供同步
 * 查询，mutation 先更新缓存再异步落盘。
 */
class TerminalViewModel(
    application: Application,
) : AndroidViewModel(application) {
    /** 快捷命令数据源；由 Activity 以自身 Context 注入（Robolectric 沙箱下保持一致）。 */
    private lateinit var commandStore: CommandStore

    /** 终端页可观察状态（会话快照/命令列表/弹窗等）。 */
    val ui = TerminalUiState()

    /** Application Context，用于取文案资源。 */
    private val app = getApplication<Application>()

    /** git 命令执行源：经 [GitService] 接口复用项目页的 guest 脚本执行。 */
    private val repository: GitService = ProjectRepository(app)

    /** 绑定数据源并异步载入已有命令。 */
    fun bind(store: CommandStore) {
        commandStore = store
        refreshCommands()
    }

    /** 从 DataStore 读取快捷命令并同步到 [ui.commands]。 */
    fun refreshCommands() {
        viewModelScope.launch { ui.commands = commandStore.load() }
    }

    /** 当前快捷命令列表（取自缓存 [ui.commands]，mutation 已即时更新）。 */
    fun commands(): List<String> = ui.commands

    /** 追加一条快捷命令并异步持久化。 */
    fun addCommand(command: String) {
        val commands = ui.commands.toMutableList()
        commands.add(command)
        ui.commands = commands
        viewModelScope.launch { commandStore.save(commands) }
    }

    /** 替换指定快捷命令并异步持久化；越界忽略。 */
    fun updateCommand(
        index: Int,
        command: String,
    ) {
        val commands = ui.commands.toMutableList()
        if (index !in commands.indices) return
        commands[index] = command
        ui.commands = commands
        viewModelScope.launch { commandStore.save(commands) }
    }

    /** 删除指定快捷命令并异步持久化；越界忽略。 */
    fun deleteCommand(index: Int) {
        val commands = ui.commands.toMutableList()
        if (index !in commands.indices) return
        commands.removeAt(index)
        ui.commands = commands
        viewModelScope.launch { commandStore.save(commands) }
    }

    /** 命令输入弹窗：新建预填为空，编辑预填原命令；空输入忽略不保存（先关弹窗）。 */
    internal fun promptCommand(
        title: String,
        initial: String,
        onOk: (String) -> Unit,
    ) {
        ui.dialog =
            DialogState.Input(
                title,
                app.getString(R.string.terminal_command_hint),
                initial,
                app.getString(R.string.terminal_ok),
                null,
                Runnable { ui.dialog = null },
                Consumer { command ->
                    ui.dialog = null
                    val trimmed = command.trim()
                    if (trimmed.isNotEmpty()) onOk(trimmed)
                },
                app.getString(R.string.terminal_command_label),
            )
    }

    /** 删除快捷命令确认；确认后删除该命令。 */
    fun confirmDeleteCommand(index: Int) {
        val commands = commands()
        if (index !in commands.indices) return
        ui.dialog =
            DialogState.Confirm(
                app.getString(R.string.terminal_delete_command_title),
                commands[index],
                app.getString(R.string.terminal_delete),
                true,
                app.getString(R.string.dialog_cancel),
                Runnable { ui.dialog = null },
            ) {
                ui.dialog = null
                deleteCommand(index)
            }
    }

    /** 源码管理子菜单：拉取/提交/推送/历史记录，动作在会话当前目录执行。 */
    fun showSourceManagement(
        dir: String?,
        snackbar: SnackbarMixin,
    ) {
        if (dir.isNullOrBlank()) return
        val items =
            listOf(
                DialogState.MenuItem("git-pull", app.getString(R.string.project_action_pull)),
                DialogState.MenuItem("git-commit", app.getString(R.string.project_action_commit)),
                DialogState.MenuItem("git-push", app.getString(R.string.project_action_push)),
                DialogState.MenuItem("git-log", app.getString(R.string.project_action_log)),
            )
        ui.dialog =
            DialogState.Menu(
                app.getString(R.string.terminal_menu_source),
                items,
                Runnable { ui.dialog = null },
                Consumer { key ->
                    ui.dialog = null
                    when (key) {
                        "git-pull" -> gitPull(dir, snackbar)
                        "git-commit" -> startGitCommit(dir, snackbar)
                        "git-push" -> gitPush(dir, snackbar)
                        "git-log" -> startGitLog(dir, snackbar)
                    }
                },
            )
    }

    /** git 已装则拉取远端更新；未装则提示。 */
    private fun gitPull(
        dir: String,
        snackbar: SnackbarMixin,
    ) {
        launchGit(snackbar) { repository.gitPull(dir, it) }
    }

    /** git 已装则推送本地提交；未装则提示。 */
    private fun gitPush(
        dir: String,
        snackbar: SnackbarMixin,
    ) {
        launchGit(snackbar) { repository.gitPush(dir, it) }
    }

    /** Git 提交：先查变更，有变更则弹「勾选文件 + 提交信息」共用一个弹窗。 */
    private fun startGitCommit(
        dir: String,
        snackbar: SnackbarMixin,
    ) {
        viewModelScope.launch {
            if (!gitInstalled(snackbar)) return@launch
            val files = withContext(Dispatchers.IO) { GitOps.changedFiles(repository.gitStatus(dir)) }
            if (files.isEmpty()) {
                snackbar.show(app.getString(R.string.project_commit_empty), false)
                return@launch
            }
            val selected = LinkedHashSet<Int>()
            for (i in files.indices) selected.add(i)
            ui.dialog =
                DialogState.Checklist(
                    app.getString(R.string.project_action_commit),
                    files,
                    selected,
                    app.getString(R.string.project_commit_message_hint),
                    "",
                    app.getString(R.string.project_commit_confirm),
                    null,
                    Runnable { ui.dialog = null },
                    BiConsumer { chosen: List<String>, text: String ->
                        if (chosen.isEmpty()) {
                            snackbar.show(app.getString(R.string.project_commit_need_file), false)
                            return@BiConsumer
                        }
                        if (text.trim().isEmpty()) {
                            snackbar.show(app.getString(R.string.project_commit_need_message), false)
                            return@BiConsumer
                        }
                        ui.dialog = null
                        runGitCommand(snackbar, app.getString(R.string.project_commit_running)) { onLine ->
                            repository.commit(dir, chosen, text.trim(), onLine)
                        }
                    },
                )
        }
    }

    /** Git 历史记录：拉取最近提交日志，弹窗逐行展示。 */
    private fun startGitLog(
        dir: String,
        snackbar: SnackbarMixin,
    ) {
        viewModelScope.launch {
            if (!gitInstalled(snackbar)) return@launch
            val output = withContext(Dispatchers.IO) { repository.gitLog(dir) }.trim()
            ui.dialog =
                DialogState.Output(
                    app.getString(R.string.project_action_log),
                    if (output.isEmpty()) app.getString(R.string.project_log_empty) else output,
                    true,
                    false,
                    Runnable { ui.dialog = null },
                )
        }
    }

    /** git 已装则执行命令；未装则提示。返回 true 表示 git 已装。 */
    private suspend fun gitInstalled(snackbar: SnackbarMixin): Boolean {
        val installed = withContext(Dispatchers.IO) { repository.gitInstalledStatus() }
        if (installed.isBlank()) {
            snackbar.show(app.getString(R.string.project_action_git_failed, "git", "not installed"), true)
            return false
        }
        return true
    }

    /** 在 git 已装前提下异步执行命令，并弹窗逐行展示输出。 */
    private fun launchGit(
        snackbar: SnackbarMixin,
        task: (Consumer<String>) -> String,
    ) {
        viewModelScope.launch {
            if (!gitInstalled(snackbar)) return@launch
            runGitCommand(snackbar, app.getString(R.string.project_action_pull_started)) { onLine ->
                task(onLine)
            }
        }
    }

    /** 运行 git 命令并弹窗逐行展示输出；异步执行避免阻塞主线程。 */
    private fun runGitCommand(
        snackbar: SnackbarMixin,
        title: String,
        task: (Consumer<String>) -> String,
    ) {
        val tail = StringBuilder()
        ui.dialog =
            DialogState.Output(title, app.getString(R.string.project_running), true, true, Runnable { ui.dialog = null })
        viewModelScope.launch {
            val result =
                try {
                    withContext(Dispatchers.IO) { task(Consumer { tail.append(it).append('\n') }) }
                } catch (error: Exception) {
                    app.getString(R.string.project_run_failed, error.message)
                }
            ui.dialog =
                DialogState.Output(
                    title,
                    if (result.isBlank()) app.getString(R.string.project_done) else result,
                    true,
                    false,
                    Runnable { ui.dialog = null },
                )
        }
    }
}
