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

import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.git.GitDialogs
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.GitSearchState
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDir
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDirs
import cn.qqtheme.pocketenv.shared.state.ChangeSetMode
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.util.GitFailure
import cn.qqtheme.pocketenv.shared.util.LogTail
import cn.qqtheme.pocketenv.shared.util.mergeLogTail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.function.Consumer

// 终端页 Git：管理页签加载、拉取/推送/搜索、变更提交与回退、历史与撤销、命令执行。按域拆自 TerminalViewModel（扩展函数）。

/**
 * Git 管理页签：定位仓库根并加载全仓库文件树，完成后回调 [onReady]；
 * 加载期间立即置 loading，失败提示后回调 [onError] 供调用方回退页签。
 */
fun TerminalViewModel.openGitManagement(
    dir: String?,
    silent: Boolean = false,
    onError: (() -> Unit)? = null,
    onReady: () -> Unit,
) {
    val generation = ++gitOpenGeneration
    gitOpenJob?.cancel()
    gitOpenJob = null

    fun isCurrent() = generation == gitOpenGeneration

    fun failed() {
        if (!isCurrent()) return
        mutate { it.copy(repoLoading = false, repoBusy = false) }
        onError?.invoke()
    }
    if (dir.isNullOrBlank()) {
        // 无活跃会话则无 cwd 可定位，提示而非静默无响应。
        mutate { it.copy(repoLoading = false, repoBusy = false) }
        if (!silent) SnackbarManager.info(app.getString(R.string.terminal_no_sessions))
        onError?.invoke()
        return
    }
    val previousRoot = uiState.value.repoRoot
    // 打开 Git 分组即重新加载；已有文件树原地保留（仅显示细进度条），仓库变化时才清空旧树与提交信息，
    // 避免每次打开抽屉闪烁并丢失输入；搜索属临时状态，随加载重置
    mutate {
        it.copy(repoLoading = true, gitSearch = GitSearchState(), repoBusy = false)
    }
    gitOpenJob =
        viewModelScope.launch {
            if (!isCurrent()) return@launch
            if (!gitInstalled { isCurrent() && !silent }) {
                failed()
                return@launch
            }
            // 非仓库目录时 git rev-parse 退出码非 0，Proot.ensureSuccess 抛异常而非返回空串，
            // 故必须捕获，否则异常从协程逃逸导致未处理崩溃。
            val root =
                try {
                    withContext(Dispatchers.IO) { git.topLevel(dir) }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (!isCurrent()) return@launch
                    if (!silent) SnackbarManager.error(GitFailure.message(app, error))
                    failed()
                    return@launch
                }
            if (!isCurrent()) return@launch
            if (root.isEmpty()) {
                // 目录已不是仓库：清空 Git 分组，改为展示工作区一级目录
                val dirs = readWorkspaceDirs(dir)
                mutate {
                    it.copy(
                        repoRoot = null,
                        repoFiles = emptyList(),
                        repoChanges = null,
                        repoStatusKnown = false,
                        repoCommitMessage = "",
                        repoWorkspaceDirs = dirs,
                    )
                }
                if (!silent) SnackbarManager.warning(app.getString(R.string.terminal_git_not_repo))
                failed()
                return@launch
            }
            if (root != previousRoot) {
                // 仓库变化：清空旧树与提交信息，避免串仓库
                mutate {
                    it.copy(
                        repoRoot = root,
                        repoFiles = emptyList(),
                        repoChanges = null,
                        repoStatusKnown = false,
                        repoCommitMessage = "",
                        repoLoading = true,
                    )
                }
            } else {
                mutate { it.copy(repoRoot = root, repoLoading = true) }
            }
            val files = readGitFiles(root, silent = silent) { isCurrent() }
            if (!isCurrent()) return@launch
            if (files == null) {
                failed()
                return@launch
            }
            // 状态读取失败不阻断抽屉：文件树已可用，先展示再提示，与项目台一致
            val status = readGitStatus(root, silent = silent) { isCurrent() }
            if (!isCurrent()) return@launch
            val snapshot = git.snapshot(files, status)
            val dirs = if (snapshot.files.isEmpty()) readWorkspaceDirs(dir) else emptyList()
            mutate {
                it.copy(
                    repoFiles = snapshot.files,
                    repoChanges = snapshot.changes,
                    repoStatusKnown = snapshot.statusKnown,
                    repoWorkspaceDirs = dirs,
                    repoLoading = false,
                    repoBusy = false,
                )
            }
            onReady()
        }
}

/**
 * 重新加载文件树与变动分组：提交/拉取/推送/行内操作后调用；抽屉已关闭或无仓库根时忽略。
 *
 * @param clearCommitMessage 提交成功后清空顶部提交信息
 */
internal fun TerminalViewModel.refreshGitDrawer(clearCommitMessage: Boolean = false) {
    val root = uiState.value.repoRoot ?: return
    uiState.value =
        uiState.value.copy(
            repoBusy = true,
            repoCommitMessage = if (clearCommitMessage) "" else uiState.value.repoCommitMessage,
        )
    viewModelScope.launch {
        val files = readGitFiles(root)
        if (files == null) {
            if (uiState.value.repoRoot == root) uiState.value = uiState.value.copy(repoBusy = false)
            return@launch
        }
        val status = readGitStatus(root)
        if (uiState.value.repoRoot != root) return@launch
        val snapshot = git.snapshot(files, status)
        // 提交后仓库可能已无跟踪文件：同步刷新工作区目录列表，保持空态一致
        val dirs = if (snapshot.files.isEmpty()) readWorkspaceDirs(root) else emptyList()
        uiState.value =
            uiState.value.copy(
                repoFiles = snapshot.files,
                repoChanges = snapshot.changes,
                repoStatusKnown = snapshot.statusKnown,
                repoWorkspaceDirs = dirs,
                repoBusy = false,
            )
    }
}

/** 工作区一级目录：根解析与路径拼接见 [GitWorkspaceDirs]；读取失败按空列表处理，不打断抽屉。 */
private suspend fun TerminalViewModel.readWorkspaceDirs(fallbackDir: String): List<GitWorkspaceDir> {
    val root = GitWorkspaceDirs.root(workspaceProvider(), fallbackDir)
    return try {
        val output = withContext(Dispatchers.IO) { repository.listWorkspaceDirs(root) }
        GitWorkspaceDirs.dirs(root, output)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        emptyList()
    }
}

/** 读取并构建受版本管理文件树；失败提示并返回 null；过期请求丢弃提示。 */
private suspend fun TerminalViewModel.readGitFiles(
    root: String,
    silent: Boolean = false,
    isCurrent: () -> Boolean = { true },
): List<GitFileNode>? =
    try {
        withContext(Dispatchers.IO) { git.tree(root) }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        // 静默（抽屉自动加载）时不弹提示，与项目台 loadGitFiles 的处理对齐
        if (isCurrent() && !silent) SnackbarManager.error(GitFailure.message(app, error))
        null
    }

/** 读取 porcelain 状态输出；失败提示并返回 null（不阻断文件树展示）；过期请求丢弃提示。 */
private suspend fun TerminalViewModel.readGitStatus(
    root: String,
    silent: Boolean = false,
    isCurrent: () -> Boolean = { true },
): String? =
    try {
        withContext(Dispatchers.IO) { git.status(root) }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        // 静默（抽屉自动加载）时不弹提示，与项目台 loadGitChanges 的处理对齐
        if (isCurrent() && !silent) SnackbarManager.error(GitFailure.message(app, error))
        null
    }

// --------------------------------------------------------------- git 操作

/** git 已装则拉取远端更新；未装则提示。 */
internal fun TerminalViewModel.gitPull(dir: String) {
    launchGit(app.getString(R.string.project_action_pull_started)) { git.pull(dir, it) }
}

/** git 已装则推送本地提交；未配置 origin 远端时先弹窗输入地址，确认后添加远端再推送。 */
internal fun TerminalViewModel.gitPush(dir: String) {
    viewModelScope.launch {
        if (!gitInstalled()) return@launch
        val remote =
            try {
                withContext(Dispatchers.IO) { git.remoteUrl(dir) }
            } catch (error: Exception) {
                SnackbarManager.error(GitFailure.message(app, error))
                return@launch
            }
        if (remote.isNotEmpty()) {
            runGitCommand(app.getString(R.string.project_action_push_started)) { git.push(dir, it) }
            return@launch
        }
        intent = DialogIntent.PushRemote(dir)
        uiState.value = uiState.value.copy(dialog = GitDialogs.remote(app))
    }
}

/**
 * 内容搜索：在仓库根执行 git grep，结果写回 [TerminalUiState.gitSearch]。
 *
 * <p>搜索期间关键字被改动时丢弃结果，避免旧命中覆盖新输入。
 */
internal fun TerminalViewModel.searchGitContent(query: String) {
    val root = uiState.value.repoRoot ?: return
    if (query.isBlank()) return
    uiState.value =
        uiState.value.copy(
            gitSearch = uiState.value.gitSearch.copy(query = query, searched = query, searching = true, hits = emptyList()),
        )
    viewModelScope.launch {
        val hits =
            try {
                withContext(Dispatchers.IO) { git.search(root, query) }
            } catch (error: Exception) {
                if (uiState.value.gitSearch.query == query) {
                    uiState.value = uiState.value.copy(gitSearch = uiState.value.gitSearch.copy(searched = null, searching = false))
                    SnackbarManager.error(GitFailure.message(app, error))
                }
                return@launch
            }
        if (uiState.value.gitSearch.query != query) return@launch
        uiState.value = uiState.value.copy(gitSearch = uiState.value.gitSearch.copy(searching = false, hits = hits))
    }
}

/** 变更情况弹窗：可勾选带状态文件树 + 提交/回退模式；确定后二次确认再执行。 */
internal fun TerminalViewModel.showGitChanges(dir: String) {
    val changes = uiState.value.repoChanges ?: return
    intent = DialogIntent.ChangeSetOpen(dir)
    uiState.value = uiState.value.copy(dialog = GitDialogs.changeSet(app, changes, uiState.value.repoCommitMessage))
}

/** 变更弹窗确定：校验后进入二次确认；执行在确认后发生。 */
internal fun TerminalViewModel.confirmChangeSet(
    dir: String,
    event: DialogEvent.ChangeSetConfirmed,
) {
    if (event.selectedIds.isEmpty()) {
        SnackbarManager.info(app.getString(R.string.project_commit_empty))
        return
    }
    if (event.mode == ChangeSetMode.COMMIT && event.text.isBlank()) {
        SnackbarManager.warning(app.getString(R.string.project_commit_need_message))
        return
    }
    if (event.mode == ChangeSetMode.COMMIT) uiState.value = uiState.value.copy(repoCommitMessage = event.text)
    intent = DialogIntent.ChangeSetAction(dir, event.selectedIds, event.mode, event.text)
    uiState.value = uiState.value.copy(dialog = GitDialogs.changeSetConfirm(app, event.mode, event.selectedIds))
}

/** 按快照重建变更情况弹窗（diff 关闭后的回到勾选现场路径）。 */
internal fun TerminalViewModel.showGitChangesWith(snapshot: ChangeSetSnapshot) {
    val changes =
        uiState.value.repoChanges ?: run {
            clearDialog()
            return
        }
    val base = GitDialogs.changeSet(app, changes, snapshot.text)
    intent = DialogIntent.ChangeSetOpen(snapshot.dir)
    uiState.value =
        uiState.value.copy(
            dialog =
                base.copy(
                    initialSelected = snapshot.selected,
                    initialMode = snapshot.mode,
                    initialText = snapshot.text,
                ),
        )
}

/** 批量回退勾选文件：按分组执行后刷新变动与文件树。 */
internal fun TerminalViewModel.discardSelectionGit(
    dir: String,
    paths: List<String>,
) {
    val changes = uiState.value.repoChanges ?: return
    clearDialog()
    runGitMutation(dir) {
        git.discardSelection(dir, changes, paths.toSet())
    }
}

/** 按弹窗勾选提交：无勾选或消息空白时提示并保留弹窗；发起前先保存草稿，成功后清空。 */
internal fun TerminalViewModel.commitGit(
    dir: String,
    selectedPaths: Set<String>,
    message: String,
) {
    val changes = uiState.value.repoChanges
    if (changes == null || selectedPaths.isEmpty()) {
        SnackbarManager.info(app.getString(R.string.project_commit_empty))
        return
    }
    val text = message.trim()
    if (text.isEmpty()) {
        SnackbarManager.warning(app.getString(R.string.project_commit_need_message))
        return
    }
    uiState.value = uiState.value.copy(repoCommitMessage = text)
    clearDialog()
    launchGit(app.getString(R.string.project_commit_running), clearCommitMessage = true) { onLine ->
        git.commitSelection(dir, text, changes, selectedPaths, onLine)
    }
}

/** 暂存单个变动文件；成功后刷新变动分组与文件树。 */
internal fun TerminalViewModel.stageGit(
    dir: String,
    path: String,
) {
    runGitMutation(dir) { git.stage(dir, path) }
}

/** 暂存全部变动文件（「更改」分组标题的批量动作）。 */
internal fun TerminalViewModel.stageAllGit(dir: String) {
    runGitMutation(dir) { git.stageAll(dir) }
}

/** 取消暂存单个文件；重命名/复制同时带旧路径，成功后刷新变动分组与文件树。 */
internal fun TerminalViewModel.unstageGit(
    dir: String,
    path: String,
    originPath: String? = null,
) {
    runGitMutation(dir) { git.unstage(dir, path, originPath) }
}

/** 取消暂存全部文件（「已暂存」分组标题的批量动作）。 */
internal fun TerminalViewModel.unstageAllGit(dir: String) {
    runGitMutation(dir) { git.unstageAll(dir) }
}

/** 回退前二次确认；确认后按分组执行恢复/删除并刷新，重命名/复制同时带旧路径。 */
internal fun TerminalViewModel.discardGit(
    dir: String,
    path: String,
    kind: GitChangeKind,
    originPath: String? = null,
) {
    intent = DialogIntent.DiscardChange(dir, path, kind, originPath)
    uiState.value = uiState.value.copy(dialog = GitDialogs.discardConfirm(app, path))
}

/** 重命名弹窗：预填当前完整相对路径，确认后校验并执行 `git mv`。 */
internal fun TerminalViewModel.showGitRename(
    dir: String,
    path: String,
) {
    if (uiState.value.repoRoot != dir) return
    intent = DialogIntent.RenameFile(dir, path)
    uiState.value = uiState.value.copy(dialog = GitDialogs.renameForm(app, path))
}

/** 删除文件或目录前的二次确认；确认后删除条目并刷新。 */
internal fun TerminalViewModel.confirmGitDelete(
    dir: String,
    path: String,
) {
    if (uiState.value.repoRoot != dir) return
    intent = DialogIntent.DeleteFile(dir, path)
    uiState.value = uiState.value.copy(dialog = GitDialogs.deleteConfirm(app, path))
}

/** 执行单文件暂存类动作：期间禁用操作，完成后刷新，失败提示并恢复。 */
internal fun TerminalViewModel.runGitMutation(
    dir: String,
    task: () -> String,
) {
    if (uiState.value.repoRoot != dir) return
    uiState.value = uiState.value.copy(repoBusy = true)
    viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) { task() }
        } catch (error: Exception) {
            if (uiState.value.repoRoot == dir) uiState.value = uiState.value.copy(repoBusy = false)
            SnackbarManager.error(GitFailure.message(app, error))
            return@launch
        }
        refreshGitDrawer()
    }
}

/** Git 历史记录：拉取最近提交日志与未推送探测，弹窗展示可点击列表；顶行未推送提交可撤销，点击某条查看完整补丁。 */
internal fun TerminalViewModel.startGitLog(dir: String) {
    viewModelScope.launch {
        if (!gitInstalled()) return@launch
        loadGitLog(dir)
    }
}

/** 拉取日志与未推送探测并替换为历史列表弹窗；[withLoading] 为 true 时显示等待提示。 */
private suspend fun TerminalViewModel.loadGitLog(
    dir: String,
    withLoading: Boolean = true,
    onlyIfNoDialog: Boolean = false,
) {
    val (commits, undoableHead) =
        if (withLoading) {
            SnackbarManager.withLoading(app.getString(R.string.project_git_log_loading)) {
                withContext(Dispatchers.IO) { git.log(dir) to git.unpushedHead(dir) }
            }
        } else {
            withContext(Dispatchers.IO) { git.log(dir) to git.unpushedHead(dir) }
        }
    // 撤销后的迟到刷新：期间用户已打开其他弹窗则丢弃结果，避免顶掉新弹窗
    if (onlyIfNoDialog && uiState.value.dialog != null) return
    gitLogDir = dir
    uiState.value = uiState.value.copy(dialog = GitDialogs.logList(app, commits, undoableHead))
}

/** 顶行未推送提交撤销确认（危险色）：确认后 mixed reset，改动保留在工作区。 */
internal fun TerminalViewModel.showUndoHeadConfirm(hash: String) {
    val dir = gitLogDir ?: return
    intent = DialogIntent.UndoHeadCommit(dir, hash)
    uiState.value = uiState.value.copy(dialog = GitDialogs.undoHeadConfirm(app, hash))
}

/** 执行撤销：成功后提示并原地刷新历史（重新探测未推送状态）；失败提示且不替换弹窗。 */
internal fun TerminalViewModel.undoHeadCommit(
    dir: String,
    hash: String,
) {
    viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) { git.undoCommit(dir, hash) }
        } catch (error: Exception) {
            SnackbarManager.error(GitFailure.message(app, error))
            return@launch
        }
        SnackbarManager.success(app.getString(R.string.project_git_undo_done))
        loadGitLog(dir, withLoading = false, onlyIfNoDialog = true)
    }
}

/** 查看单个提交的完整补丁：目录取最近一次打开历史时的仓库根，失败提示且保留列表。 */
internal fun TerminalViewModel.showGitCommitDiff(hash: String) {
    val dir = gitLogDir ?: return
    viewModelScope.launch {
        val body =
            try {
                withContext(Dispatchers.IO) {
                    git.commitDiffBody(
                        dir,
                        hash,
                        app.getString(R.string.project_log_detail_empty),
                        app.getString(R.string.terminal_git_diff_truncated),
                    )
                }
            } catch (error: Exception) {
                SnackbarManager.error(GitFailure.message(app, error))
                return@launch
            }
        uiState.value = uiState.value.copy(dialog = GitDialogs.commitDiff(app, hash, body))
    }
}

/** 查看变动文件差异：按分组执行 git diff，结果以等宽弹窗展示。 */
internal fun TerminalViewModel.showGitDiff(
    root: String,
    path: String,
    kind: GitChangeKind,
    /** 仅当变更情况弹窗仍在时写回：取数期间用户取消则丢弃迟到结果，不复活弹窗。 */
    onlyIfChangeSet: Boolean = false,
) {
    viewModelScope.launch {
        val body =
            try {
                withContext(Dispatchers.IO) {
                    git.fileDiffBody(
                        root,
                        path,
                        kind,
                        app.getString(R.string.terminal_git_diff_empty),
                        app.getString(R.string.terminal_git_diff_truncated),
                    )
                }
            } catch (error: Exception) {
                SnackbarManager.error(GitFailure.message(app, error))
                return@launch
            }
        if (onlyIfChangeSet && uiState.value.dialog !is DialogState.ChangeSet) {
            pendingChangeSet = null
            return@launch
        }
        uiState.value = uiState.value.copy(dialog = GitDialogs.fileDiff(path, body))
    }
}

/** git 已装则继续；未装或检测失败则仅对当前请求投递提示。返回 true 表示 git 已装。 */
private suspend fun TerminalViewModel.gitInstalled(canNotify: () -> Boolean = { true }): Boolean {
    val installed = withContext(Dispatchers.IO) { git.installedStatus() }
    if (installed.isBlank()) {
        if (canNotify()) SnackbarManager.error(app.getString(R.string.project_action_git_failed, "git", "not installed"))
        return false
    }
    return true
}

/** 在 git 已装前提下异步执行 git 命令，并弹窗逐行展示输出。 */
private fun TerminalViewModel.launchGit(
    title: String,
    clearCommitMessage: Boolean = false,
    task: (Consumer<String>) -> String,
) {
    viewModelScope.launch {
        if (!gitInstalled()) return@launch
        runGitCommand(title, clearCommitMessage) { onLine -> task(onLine) }
    }
}

/** 运行 git 命令并弹窗逐行展示输出；执行中实时刷新，失败保留错误与日志尾巴。 */
internal fun TerminalViewModel.runGitCommand(
    title: String,
    clearCommitMessage: Boolean = false,
    task: (Consumer<String>) -> String,
) {
    val tail = LogTail()
    // 回调来自 IO 线程：只累积日志，按 100ms 节流后切主线程刷新弹窗，避免每行都触发重组
    val onLine =
        Consumer<String> { line ->
            val snapshot = tail.append(line)
            if (snapshot != null) {
                viewModelScope.launch {
                    val current = uiState.value.dialog
                    // 任务已结束（busy=false）或弹窗被替换时，丢弃迟到的刷新
                    if (current is DialogState.Output && current.busy) {
                        uiState.value = uiState.value.copy(dialog = current.copy(text = snapshot))
                    }
                }
            }
        }
    uiState.value =
        uiState.value.copy(
            dialog = DialogState.Output(title, app.getString(R.string.project_running), true, true),
        )
    viewModelScope.launch {
        var failed = false
        val result =
            try {
                withContext(Dispatchers.IO) { task(onLine) }
            } catch (error: Exception) {
                failed = true
                val message = app.getString(R.string.project_run_failed, error.message ?: error.toString())
                mergeLogTail(message, tail.text())
            }
        uiState.value =
            uiState.value.copy(
                dialog =
                    DialogState.Output(
                        title,
                        if (result.isBlank()) app.getString(R.string.project_done) else result,
                        true,
                        false,
                    ),
            )
        // 提交/拉取/推送改变工作区：抽屉开着时同步刷新文件树与「变动」分组；提交失败保留草稿
        refreshGitDrawer(clearCommitMessage && !failed)
    }
}
