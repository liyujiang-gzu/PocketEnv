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
import cn.qqtheme.pocketenv.host.AppExit
import cn.qqtheme.pocketenv.host.AppRestart
import cn.qqtheme.pocketenv.shared.git.GitCoordinator
import cn.qqtheme.pocketenv.shared.git.GitDialogs
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.GitRenameError
import cn.qqtheme.pocketenv.shared.model.GitSearchState
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDir
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDirs
import cn.qqtheme.pocketenv.shared.state.ChangeSetMode
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.TerminalSupport
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.util.GitFailure
import cn.qqtheme.pocketenv.shared.util.LogTail
import cn.qqtheme.pocketenv.shared.util.mergeLogTail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
 * 终端页 ViewModel：承载可观察状态与 git 操作。
 *
 * <p>单向数据流：[ui] 是不可变 [TerminalUiState] 快照的 [StateFlow]，全部状态变更在
 * ViewModel 内以 copy 完成；用户弹窗动作经 [onDialogEvent] 回传，由 [intent] 路由
 * 副作用（改状态、发 [hostEvents] 宿主事件、投递 [SnackbarManager] 提示）。
 */
class TerminalViewModel(
    application: Application,
) : AndroidViewModel(application) {
    /** 终端页可观察状态：不可变快照经 StateFlow 单向流出，宿主 Compose 收集渲染。 */
    private val _ui = MutableStateFlow(TerminalUiState())
    val ui: StateFlow<TerminalUiState> = _ui.asStateFlow()

    /** Application Context，用于取文案资源。 */
    private val app = getApplication<Application>()

    /** 工作区路径提供者（由控制器注入）：无受版本管理文件时列出一级目录。 */
    internal var workspaceProvider: () -> String? = { null }

    /** git 命令执行源：经 [GitApi] 接口注入，不直接依赖项目 feature 的数据源实现。 */
    internal lateinit var repository: GitApi

    /** 宿主注入 Git 数据源；已由测试显式注入时不覆盖。 */
    internal fun bindGitRepository(source: GitApi) {
        if (!::repository.isInitialized) repository = source
    }

    /** 项目台与终端共用的 Git 协调器：经 provider 读取当前仓库，测试替换 [repository] 即生效。 */
    private val git: GitCoordinator by lazy { GitCoordinator { repository } }

    /** 宿主侧事件流：ViewModel 无法直接操作的副作用（进程/服务/会话）交由宿主执行。 */
    private val _hostEvents = MutableSharedFlow<TerminalHostEvent>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val hostEvents: SharedFlow<TerminalHostEvent> = _hostEvents

    /** 当前弹窗对应的动作上下文；关闭弹窗时清空。 */
    private var intent: DialogIntent? = null

    /** 最近一次打开提交历史时的仓库根，供点击某条提交拉取补丁。 */
    private var gitLogDir: String? = null

    /** 当前 Git 页签加载任务与代次：重复点击时取消旧任务并丢弃过期结果/回调。 */
    internal var gitOpenJob: Job? = null
    private var gitOpenGeneration = 0L

    // --------------------------------------------------------------- 状态写入

    /**
     * 宿主 Controller 的状态变更入口：抽屉/会话/修饰键/安装覆盖层/标题等宿主编排字段，
     * 一律经此以 copy 写入，保持状态单向流动。
     */
    fun mutate(transform: (TerminalUiState) -> TerminalUiState) {
        _ui.value = transform(_ui.value)
    }

    // --------------------------------------------------------------- 弹窗（纯数据）

    /**
     * Git 管理页签：定位仓库根并加载全仓库文件树，完成后回调 [onReady]；
     * 加载期间立即置 loading，失败提示后回调 [onError] 供调用方回退页签。
     */
    fun openGitManagement(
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
        val previousRoot = _ui.value.repoRoot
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
    internal fun refreshGitDrawer(clearCommitMessage: Boolean = false) {
        val root = _ui.value.repoRoot ?: return
        _ui.value =
            _ui.value.copy(
                repoBusy = true,
                repoCommitMessage = if (clearCommitMessage) "" else _ui.value.repoCommitMessage,
            )
        viewModelScope.launch {
            val files = readGitFiles(root)
            if (files == null) {
                if (_ui.value.repoRoot == root) _ui.value = _ui.value.copy(repoBusy = false)
                return@launch
            }
            val status = readGitStatus(root)
            if (_ui.value.repoRoot != root) return@launch
            val snapshot = git.snapshot(files, status)
            // 提交后仓库可能已无跟踪文件：同步刷新工作区目录列表，保持空态一致
            val dirs = if (snapshot.files.isEmpty()) readWorkspaceDirs(root) else emptyList()
            _ui.value =
                _ui.value.copy(
                    repoFiles = snapshot.files,
                    repoChanges = snapshot.changes,
                    repoStatusKnown = snapshot.statusKnown,
                    repoWorkspaceDirs = dirs,
                    repoBusy = false,
                )
        }
    }

    /** 工作区一级目录：根解析与路径拼接见 [GitWorkspaceDirs]；读取失败按空列表处理，不打断抽屉。 */
    private suspend fun readWorkspaceDirs(fallbackDir: String): List<GitWorkspaceDir> {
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
    private suspend fun readGitFiles(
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
    private suspend fun readGitStatus(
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

    /** 结束运行中会话的确认弹窗；确认后经宿主事件让宿主真正移除会话。 */
    fun confirmStopSession(
        index: Int,
        sessionLabel: String,
    ) {
        intent = DialogIntent.StopSession(index)
        _ui.value = _ui.value.copy(dialog = TerminalSupport.stopSessionConfirmDialog(app, sessionLabel))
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

    /** APK 安装确认弹窗（纯数据）：展示路径与大小，确认后由宿主拉起安装器。 */
    fun confirmInstallApk(
        path: String,
        size: String,
    ) {
        intent = DialogIntent.InstallApk(path)
        _ui.value = _ui.value.copy(dialog = TerminalSupport.apkInstallConfirmDialog(app, path, size))
    }

    /** 链接访问确认弹窗（纯数据）：确认后由宿主用内置浏览器打开链接。 */
    fun confirmOpenLink(url: String) {
        intent = DialogIntent.OpenLink(url)
        _ui.value = _ui.value.copy(dialog = TerminalSupport.linkConfirmDialog(app, url))
    }

    /** Vite 发布构建生成 dist 后的确认弹窗：确认后进入导出格式选择。 */
    fun confirmExportDist(dir: String) {
        intent = DialogIntent.ExportDist(dir)
        _ui.value = _ui.value.copy(dialog = TerminalSupport.distExportConfirmDialog(app))
    }

    /** Vite dist 导出格式选择弹窗：确认后按选中的 tar.gz / zip 由宿主执行打包导出。 */
    fun chooseDistExportFormat(dir: String) {
        intent = DialogIntent.PickDistFormat(dir)
        _ui.value = _ui.value.copy(dialog = TerminalSupport.distExportFormatDialog(app))
    }

    /** 变更情况 diff 快照：diff 请求时记下，diff 关闭后重建弹窗（勾选/模式/草稿不丢）。 */
    private data class ChangeSetSnapshot(
        val dir: String,
        val selected: Set<String>,
        val mode: ChangeSetMode,
        val text: String,
    )

    private var pendingChangeSet: ChangeSetSnapshot? = null

    /** 弹窗事件入口：按「当前弹窗变体 + 事件」路由副作用并关闭弹窗。 */
    fun onDialogEvent(event: DialogEvent) {
        when (event) {
            DialogEvent.Dismiss -> {
                val snapshot = pendingChangeSet
                val action = intent
                pendingChangeSet = null
                when {
                    // diff 弹窗关闭：按快照重建变更情况弹窗（回到勾选现场）
                    snapshot != null && _ui.value.dialog is DialogState.Output -> showGitChangesWith(snapshot)
                    // 二次确认取消：回到变更情况弹窗，勾选与消息草稿不丢
                    action is DialogIntent.ChangeSetAction ->
                        showGitChangesWith(ChangeSetSnapshot(action.dir, action.ids.toSet(), action.mode, action.text))
                    else -> clearDialog()
                }
            }

            is DialogEvent.ConfirmPressed ->
                when (val pending = intent) {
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

                    is DialogIntent.InstallApk -> {
                        clearDialog()
                        _hostEvents.tryEmit(TerminalHostEvent.InstallApk(pending.path))
                    }

                    is DialogIntent.OpenLink -> {
                        clearDialog()
                        _hostEvents.tryEmit(TerminalHostEvent.OpenLink(pending.url))
                    }

                    is DialogIntent.ExportDist -> chooseDistExportFormat(pending.dir)

                    is DialogIntent.DiscardChange -> {
                        clearDialog()
                        runGitMutation(pending.dir) {
                            git.discard(pending.dir, pending.path, pending.kind, pending.originPath)
                        }
                    }

                    is DialogIntent.DeleteFile -> {
                        clearDialog()
                        runGitMutation(pending.dir) { git.deleteFile(pending.dir, pending.path) }
                    }

                    is DialogIntent.UndoHeadCommit -> {
                        clearDialog()
                        undoHeadCommit(pending.dir, pending.hash)
                    }

                    is DialogIntent.ChangeSetAction -> {
                        when (pending.mode) {
                            ChangeSetMode.COMMIT -> commitGit(pending.dir, pending.ids.toSet(), pending.text)
                            ChangeSetMode.DISCARD -> discardSelectionGit(pending.dir, pending.ids)
                        }
                    }

                    else -> clearDialog()
                }

            is DialogEvent.GitLogItemClicked -> showGitCommitDiff(event.hash)

            is DialogEvent.GitLogUndoClicked -> showUndoHeadConfirm(event.hash)

            is DialogEvent.ChangeSetConfirmed ->
                when (val pending = intent) {
                    is DialogIntent.ChangeSetOpen -> confirmChangeSet(pending.dir, event)

                    else -> clearDialog()
                }

            is DialogEvent.ChangeSetDiffRequested -> {
                val pending = intent
                if (pending is DialogIntent.ChangeSetOpen) {
                    pendingChangeSet =
                        ChangeSetSnapshot(pending.dir, event.selected.toSet(), event.mode, event.text)
                    showGitDiff(pending.dir, event.id, event.kind, onlyIfChangeSet = true)
                }
            }

            is DialogEvent.FormConfirmed ->
                when (val pending = intent) {
                    is DialogIntent.PushRemote -> {
                        // 校验失败保留弹窗（与原生一致），只投递提示
                        val url =
                            event.values
                                .firstOrNull()
                                ?.trim()
                                .orEmpty()
                        if (url.isEmpty()) {
                            SnackbarManager.warning(app.getString(R.string.project_git_remote_need_url))
                            return
                        }
                        clearDialog()
                        runGitCommand(app.getString(R.string.project_action_push_started)) { onLine ->
                            git.pushToRemote(pending.dir, url, onLine)
                        }
                    }

                    is DialogIntent.RenameFile -> {
                        val target =
                            event.values
                                .firstOrNull()
                                .orEmpty()
                                .trim()
                        when (git.renameError(pending.path, target)) {
                            GitRenameError.BLANK, GitRenameError.INVALID -> {
                                // 校验失败保留弹窗，只投递提示
                                SnackbarManager.warning(app.getString(R.string.terminal_git_rename_invalid))
                            }

                            GitRenameError.UNCHANGED -> {
                                SnackbarManager.warning(app.getString(R.string.terminal_git_rename_unchanged))
                            }

                            null -> {
                                clearDialog()
                                runGitMutation(pending.dir) {
                                    git.renameFile(pending.dir, pending.path, target)
                                }
                            }
                        }
                    }

                    else -> clearDialog()
                }

            is DialogEvent.Picked ->
                when (val pending = intent) {
                    is DialogIntent.PickDistFormat -> {
                        clearDialog()
                        _hostEvents.tryEmit(TerminalHostEvent.ExportDist(pending.dir, zip = event.index == 1))
                    }

                    else -> clearDialog()
                }

            // 终端页不使用 MultiSelect/Consent 变体；防御性关闭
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
        launchGit(app.getString(R.string.project_action_pull_started)) { git.pull(dir, it) }
    }

    /** git 已装则推送本地提交；未配置 origin 远端时先弹窗输入地址，确认后添加远端再推送。 */
    internal fun gitPush(dir: String) {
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
            _ui.value = _ui.value.copy(dialog = GitDialogs.remote(app))
        }
    }

    /**
     * 内容搜索：在仓库根执行 git grep，结果写回 [TerminalUiState.gitSearch]。
     *
     * <p>搜索期间关键字被改动时丢弃结果，避免旧命中覆盖新输入。
     */
    internal fun searchGitContent(query: String) {
        val root = _ui.value.repoRoot ?: return
        if (query.isBlank()) return
        _ui.value =
            _ui.value.copy(
                gitSearch = _ui.value.gitSearch.copy(query = query, searched = query, searching = true, hits = emptyList()),
            )
        viewModelScope.launch {
            val hits =
                try {
                    withContext(Dispatchers.IO) { git.search(root, query) }
                } catch (error: Exception) {
                    if (_ui.value.gitSearch.query == query) {
                        _ui.value = _ui.value.copy(gitSearch = _ui.value.gitSearch.copy(searched = null, searching = false))
                        SnackbarManager.error(GitFailure.message(app, error))
                    }
                    return@launch
                }
            if (_ui.value.gitSearch.query != query) return@launch
            _ui.value = _ui.value.copy(gitSearch = _ui.value.gitSearch.copy(searching = false, hits = hits))
        }
    }

    /** 变更情况弹窗：可勾选带状态文件树 + 提交/回退模式；确定后二次确认再执行。 */
    internal fun showGitChanges(dir: String) {
        val changes = _ui.value.repoChanges ?: return
        intent = DialogIntent.ChangeSetOpen(dir)
        _ui.value = _ui.value.copy(dialog = GitDialogs.changeSet(app, changes, _ui.value.repoCommitMessage))
    }

    /** 变更弹窗确定：校验后进入二次确认；执行在确认后发生。 */
    private fun confirmChangeSet(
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
        if (event.mode == ChangeSetMode.COMMIT) _ui.value = _ui.value.copy(repoCommitMessage = event.text)
        intent = DialogIntent.ChangeSetAction(dir, event.selectedIds, event.mode, event.text)
        _ui.value = _ui.value.copy(dialog = GitDialogs.changeSetConfirm(app, event.mode, event.selectedIds))
    }

    /** 按快照重建变更情况弹窗（diff 关闭后的回到勾选现场路径）。 */
    private fun showGitChangesWith(snapshot: ChangeSetSnapshot) {
        val changes =
            _ui.value.repoChanges ?: run {
                clearDialog()
                return
            }
        val base = GitDialogs.changeSet(app, changes, snapshot.text)
        intent = DialogIntent.ChangeSetOpen(snapshot.dir)
        _ui.value =
            _ui.value.copy(
                dialog =
                    base.copy(
                        initialSelected = snapshot.selected,
                        initialMode = snapshot.mode,
                        initialText = snapshot.text,
                    ),
            )
    }

    /** 批量回退勾选文件：按分组执行后刷新变动与文件树。 */
    private fun discardSelectionGit(
        dir: String,
        paths: List<String>,
    ) {
        val changes = _ui.value.repoChanges ?: return
        clearDialog()
        runGitMutation(dir) {
            git.discardSelection(dir, changes, paths.toSet())
        }
    }

    /** 按弹窗勾选提交：无勾选或消息空白时提示并保留弹窗；发起前先保存草稿，成功后清空。 */
    private fun commitGit(
        dir: String,
        selectedPaths: Set<String>,
        message: String,
    ) {
        val changes = _ui.value.repoChanges
        if (changes == null || selectedPaths.isEmpty()) {
            SnackbarManager.info(app.getString(R.string.project_commit_empty))
            return
        }
        val text = message.trim()
        if (text.isEmpty()) {
            SnackbarManager.warning(app.getString(R.string.project_commit_need_message))
            return
        }
        _ui.value = _ui.value.copy(repoCommitMessage = text)
        clearDialog()
        launchGit(app.getString(R.string.project_commit_running), clearCommitMessage = true) { onLine ->
            git.commitSelection(dir, text, changes, selectedPaths, onLine)
        }
    }

    /** 暂存单个变动文件；成功后刷新变动分组与文件树。 */
    internal fun stageGit(
        dir: String,
        path: String,
    ) {
        runGitMutation(dir) { git.stage(dir, path) }
    }

    /** 暂存全部变动文件（「更改」分组标题的批量动作）。 */
    internal fun stageAllGit(dir: String) {
        runGitMutation(dir) { git.stageAll(dir) }
    }

    /** 取消暂存单个文件；重命名/复制同时带旧路径，成功后刷新变动分组与文件树。 */
    internal fun unstageGit(
        dir: String,
        path: String,
        originPath: String? = null,
    ) {
        runGitMutation(dir) { git.unstage(dir, path, originPath) }
    }

    /** 取消暂存全部文件（「已暂存」分组标题的批量动作）。 */
    internal fun unstageAllGit(dir: String) {
        runGitMutation(dir) { git.unstageAll(dir) }
    }

    /** 回退前二次确认；确认后按分组执行恢复/删除并刷新，重命名/复制同时带旧路径。 */
    internal fun discardGit(
        dir: String,
        path: String,
        kind: GitChangeKind,
        originPath: String? = null,
    ) {
        intent = DialogIntent.DiscardChange(dir, path, kind, originPath)
        _ui.value = _ui.value.copy(dialog = GitDialogs.discardConfirm(app, path))
    }

    /** 重命名弹窗：预填当前完整相对路径，确认后校验并执行 `git mv`。 */
    internal fun showGitRename(
        dir: String,
        path: String,
    ) {
        if (_ui.value.repoRoot != dir) return
        intent = DialogIntent.RenameFile(dir, path)
        _ui.value = _ui.value.copy(dialog = GitDialogs.renameForm(app, path))
    }

    /** 删除文件或目录前的二次确认；确认后删除条目并刷新。 */
    internal fun confirmGitDelete(
        dir: String,
        path: String,
    ) {
        if (_ui.value.repoRoot != dir) return
        intent = DialogIntent.DeleteFile(dir, path)
        _ui.value = _ui.value.copy(dialog = GitDialogs.deleteConfirm(app, path))
    }

    /** 执行单文件暂存类动作：期间禁用操作，完成后刷新，失败提示并恢复。 */
    private fun runGitMutation(
        dir: String,
        task: () -> String,
    ) {
        if (_ui.value.repoRoot != dir) return
        _ui.value = _ui.value.copy(repoBusy = true)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { task() }
            } catch (error: Exception) {
                if (_ui.value.repoRoot == dir) _ui.value = _ui.value.copy(repoBusy = false)
                SnackbarManager.error(GitFailure.message(app, error))
                return@launch
            }
            refreshGitDrawer()
        }
    }

    /** Git 历史记录：拉取最近提交日志与未推送探测，弹窗展示可点击列表；顶行未推送提交可撤销，点击某条查看完整补丁。 */
    internal fun startGitLog(dir: String) {
        viewModelScope.launch {
            if (!gitInstalled()) return@launch
            loadGitLog(dir)
        }
    }

    /** 拉取日志与未推送探测并替换为历史列表弹窗；[withLoading] 为 true 时显示等待提示。 */
    private suspend fun loadGitLog(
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
        if (onlyIfNoDialog && _ui.value.dialog != null) return
        gitLogDir = dir
        _ui.value = _ui.value.copy(dialog = GitDialogs.logList(app, commits, undoableHead))
    }

    /** 顶行未推送提交撤销确认（危险色）：确认后 mixed reset，改动保留在工作区。 */
    private fun showUndoHeadConfirm(hash: String) {
        val dir = gitLogDir ?: return
        intent = DialogIntent.UndoHeadCommit(dir, hash)
        _ui.value = _ui.value.copy(dialog = GitDialogs.undoHeadConfirm(app, hash))
    }

    /** 执行撤销：成功后提示并原地刷新历史（重新探测未推送状态）；失败提示且不替换弹窗。 */
    private fun undoHeadCommit(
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
    private fun showGitCommitDiff(hash: String) {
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
            _ui.value = _ui.value.copy(dialog = GitDialogs.commitDiff(app, hash, body))
        }
    }

    /** 查看变动文件差异：按分组执行 git diff，结果以等宽弹窗展示。 */
    internal fun showGitDiff(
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
            if (onlyIfChangeSet && _ui.value.dialog !is DialogState.ChangeSet) {
                pendingChangeSet = null
                return@launch
            }
            _ui.value = _ui.value.copy(dialog = GitDialogs.fileDiff(path, body))
        }
    }

    /** git 已装则继续；未装或检测失败则仅对当前请求投递提示。返回 true 表示 git 已装。 */
    private suspend fun gitInstalled(canNotify: () -> Boolean = { true }): Boolean {
        val installed = withContext(Dispatchers.IO) { git.installedStatus() }
        if (installed.isBlank()) {
            if (canNotify()) SnackbarManager.error(app.getString(R.string.project_action_git_failed, "git", "not installed"))
            return false
        }
        return true
    }

    /** 在 git 已装前提下异步执行 git 命令，并弹窗逐行展示输出。 */
    private fun launchGit(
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
    private fun runGitCommand(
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
                        val current = _ui.value.dialog
                        // 任务已结束（busy=false）或弹窗被替换时，丢弃迟到的刷新
                        if (current is DialogState.Output && current.busy) {
                            _ui.value = _ui.value.copy(dialog = current.copy(text = snapshot))
                        }
                    }
                }
            }
        _ui.value =
            _ui.value.copy(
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
            // 提交/拉取/推送改变工作区：抽屉开着时同步刷新文件树与「变动」分组；提交失败保留草稿
            refreshGitDrawer(clearCommitMessage && !failed)
        }
    }
}

/** 当前弹窗对应的动作上下文；与 [TerminalUiState.dialog] 变体一一对应。 */
private sealed interface DialogIntent {
    /** 变更情况弹窗：确认事件按 dir 路由校验。 */
    data class ChangeSetOpen(
        val dir: String,
    ) : DialogIntent

    /** 变更情况二次确认：按模式与勾选范围执行提交或批量回退。 */
    data class ChangeSetAction(
        val dir: String,
        val ids: List<String>,
        val mode: ChangeSetMode,
        val text: String,
    ) : DialogIntent

    /** 放弃单个文件更改确认：确认后按分组恢复/删除。 */
    data class DiscardChange(
        val dir: String,
        val path: String,
        val kind: GitChangeKind,
        val originPath: String? = null,
    ) : DialogIntent

    /** 重命名表单：确认后校验并执行 `git mv`。 */
    data class RenameFile(
        val dir: String,
        val path: String,
    ) : DialogIntent

    /** 删除确认：确认后执行 `git rm -f`。 */
    data class DeleteFile(
        val dir: String,
        val path: String,
    ) : DialogIntent

    /** 撤销顶行未推送提交确认：确认后 mixed reset 到父提交，改动保留在工作区。 */
    data class UndoHeadCommit(
        val dir: String,
        val hash: String,
    ) : DialogIntent

    /** 推送前输入远端地址：确认后 `git remote add` 再推送。 */
    data class PushRemote(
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

    /** APK 安装确认：确认后按 guest 路径拉起安装器。 */
    data class InstallApk(
        val path: String,
    ) : DialogIntent

    /** 链接访问确认：确认后在内置浏览器打开该链接。 */
    data class OpenLink(
        val url: String,
    ) : DialogIntent

    /** Vite 发布构建确认：确认后选择导出格式。 */
    data class ExportDist(
        val dir: String,
    ) : DialogIntent

    /** Vite dist 导出格式选择：确认后由宿主执行打包导出。 */
    data class PickDistFormat(
        val dir: String,
    ) : DialogIntent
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

    /** 用户确认安装 APK：宿主按 guest 路径拉起安装器。 */
    data class InstallApk(
        val path: String,
    ) : TerminalHostEvent

    /** 用户确认访问链接：宿主用内置浏览器打开该地址。 */
    data class OpenLink(
        val url: String,
    ) : TerminalHostEvent

    /** 用户确认打包导出 Vite dist：宿主运行导出脚本并发布到公共 Download。 */
    data class ExportDist(
        val dir: String,
        val zip: Boolean,
    ) : TerminalHostEvent
}
