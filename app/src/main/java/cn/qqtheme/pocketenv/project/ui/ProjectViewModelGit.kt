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

import android.app.Application
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.git.GitDialogs
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitCommit
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.GitOpsDiff
import cn.qqtheme.pocketenv.shared.model.GitRenameError
import cn.qqtheme.pocketenv.shared.model.GitSearchState
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDirs
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.state.ChangeSetMode
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType
import cn.qqtheme.pocketenv.shared.util.GitFailure
import java.util.function.Consumer

// 项目台 Git：提交/历史/拉取/推送/搜索/初始化、管理抽屉与 release 签名检测、git 安装检测。按域拆自 ProjectViewModel（扩展函数）。

/** 弹窗展示提交历史列表；空仓库给「暂无提交」提示，点击某条拉取完整补丁。 */
fun ProjectViewModel.showGitLogDialog(
    output: String?,
    dir: String,
) {
    showGitLog("", GitOpsDiff.parseLog(output.orEmpty()), dir, "")
}

private fun ProjectViewModel.showGitLog(
    name: String,
    commits: List<GitCommit>,
    dir: String,
    undoableHead: String,
) {
    showDialog(GitDialogs.logList(app, commits, undoableHead)) { event ->
        when (event) {
            is DialogEvent.GitLogItemClicked -> showGitCommitDiff(dir, event.hash)
            is DialogEvent.GitLogUndoClicked -> showUndoHeadConfirm(name, dir, event.hash)
            else -> {}
        }
    }
}

/** 顶行未推送提交撤销确认（危险色）：确认后 mixed reset，成功后提示并原地刷新历史。 */
private fun ProjectViewModel.showUndoHeadConfirm(
    name: String,
    dir: String,
    hash: String,
) {
    showDialog(GitDialogs.undoHeadConfirm(app, hash)) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            undoHeadCommit(name, dir, hash)
        }
    }
}

private fun ProjectViewModel.undoHeadCommit(
    name: String,
    dir: String,
    hash: String,
) {
    runTask(
        "git-undo-$hash",
        { git.undoCommit(dir, hash) },
        onDone = {
            emitSnack(app.getString(R.string.project_git_undo_done), SnackbarType.SUCCESS)
            refreshGitLog(name, dir, loading = false, onlyIfNoDialog = true)
        },
        onError = { error ->
            emitSnack(app.getString(R.string.project_action_git_failed, "git reset", error.message), SnackbarType.ERROR)
        },
    )
}

/** 拉取单个提交的完整补丁，以等宽弹窗展示；失败提示且不替换当前列表。 */
private fun ProjectViewModel.showGitCommitDiff(
    dir: String,
    hash: String,
) {
    val empty = app.getString(R.string.project_log_detail_empty)
    val truncated = app.getString(R.string.terminal_git_diff_truncated)
    runTask(
        "git-show-$hash",
        { git.commitDiffBody(dir, hash, empty, truncated) },
        onDone = { body -> showDialog(GitDialogs.commitDiff(app, hash, body)) },
        onError = { error ->
            emitSnack(app.getString(R.string.project_action_git_failed, "git show", error.message), SnackbarType.ERROR)
        },
    )
}

/**
 * 生成发布包前检测 release 签名：已配置且 storeFile 文件存在则回调 [onReady] 继续构建，
 * 否则弹窗让用户放弃或先生成签名。检测失败/无法静态判断时不拦，交给构建脚本兜底。
 */
fun ProjectViewModel.checkReleaseSigning(
    project: Projects.Project,
    onReady: () -> Unit,
) {
    val dir = projectDir(project)
    runTask(
        "release-signing",
        { repository.releaseSigningCheck(dir) },
        onDone = { output ->
            val check = Projects.signingCheck(output)
            if (check.signed == false) {
                openSigningMenu(project, check.detail) { emitSnack(app.getString(R.string.project_coming_soon)) }
            } else {
                onReady()
            }
        },
        onError = { onReady() },
    )
}

/** 拉取远端更新，弹窗展示输出，完成刷新列表与变动分组。 */
fun ProjectViewModel.gitPull(dir: String) {
    runCommandDialog(
        app.getString(R.string.project_action_pull_started),
        { onLine -> git.pull(dir, onLine) },
        { _ ->
            refreshProjects(workspace)
            refreshGitDrawer()
        },
    )
}

/** 推送本地提交；未配置 origin 远端时先弹窗输入地址，确认后添加远端再推送。 */
fun ProjectViewModel.gitPush(dir: String) {
    runTask(
        "git-remote-$dir",
        { git.remoteUrl(dir) },
        onDone = { remote ->
            if (remote.isEmpty()) {
                showGitRemoteDialog(dir)
            } else {
                runGitPush(dir) { onLine -> git.push(dir, onLine) }
            }
        },
        onError = { error -> emitSnack(GitFailure.message(app, error), SnackbarType.ERROR) },
    )
}

/** 远端地址输入弹窗：空地址保留弹窗并提示，确认后添加 origin 并首次推送。 */
private fun ProjectViewModel.showGitRemoteDialog(dir: String) {
    showDialog(GitDialogs.remote(app)) { event ->
        if (event !is DialogEvent.FormConfirmed) return@showDialog
        val url =
            event.values
                .firstOrNull()
                ?.trim()
                .orEmpty()
        if (url.isEmpty()) {
            emitSnack(app.getString(R.string.project_git_remote_need_url), SnackbarType.WARNING)
            return@showDialog
        }
        clearDialog()
        runGitPush(dir) { onLine -> git.pushToRemote(dir, url, onLine) }
    }
}

/** 执行推送并弹窗展示输出；完成后刷新项目列表、文件树与变动分组。 */
private fun ProjectViewModel.runGitPush(
    dir: String,
    task: (Consumer<String>) -> String,
) {
    runCommandDialog(
        app.getString(R.string.project_action_push_started),
        task,
        { _ ->
            refreshProjects(workspace)
            refreshGitDrawer()
        },
    )
}

/**
 * 内容搜索：在仓库根执行 git grep，结果写回抽屉状态。
 *
 * <p>搜索期间关键字被改动时丢弃结果，避免旧命中覆盖新输入。
 */
fun ProjectViewModel.searchGitContent(query: String) {
    val root = ui.gitDrawer.repoRoot ?: return
    if (query.isBlank()) return
    ui.gitDrawer =
        ui.gitDrawer.copy(
            search = ui.gitDrawer.search.copy(query = query, searched = query, searching = true, hits = emptyList()),
        )
    runTask(
        "git-grep",
        { git.search(root, query) },
        onDone = { hits ->
            if (ui.gitDrawer.search.query == query) {
                ui.gitDrawer =
                    ui.gitDrawer.copy(
                        search = ui.gitDrawer.search.copy(searching = false, hits = hits),
                    )
            }
        },
        onError = { error ->
            if (ui.gitDrawer.search.query == query) {
                ui.gitDrawer =
                    ui.gitDrawer.copy(search = ui.gitDrawer.search.copy(searched = null, searching = false))
                emitSnack(GitFailure.message(app, error), SnackbarType.ERROR)
            }
        },
    )
}

/** 变更情况弹窗：可勾选带状态文件树 + 提交/回退模式；确定后按模式二次确认再执行。 */
fun ProjectViewModel.showGitChanges(root: String) {
    if (ui.gitDrawer.repoRoot != root) return
    val changes = ui.gitDrawer.changes ?: return
    showDialog(GitDialogs.changeSet(app, changes, ui.gitDrawer.commitMessage)) { event ->
        when (event) {
            is DialogEvent.ChangeSetConfirmed -> confirmChangeSet(root, event)
            is DialogEvent.ChangeSetDiffRequested -> showChangeSetDiff(root, event)
            else -> {}
        }
    }
}

/** 点击可看差异的文件条目：后台取数后展示差异，diff 关闭后按快照重建（勾选/模式/草稿不丢）。
 *  取数必须在后台线程（proot 启动 + git diff 不能阻塞 UI），失败只提示不崩溃。 */
private fun ProjectViewModel.showChangeSetDiff(
    root: String,
    event: DialogEvent.ChangeSetDiffRequested,
) {
    val empty = app.getString(R.string.terminal_git_diff_empty)
    val truncated = app.getString(R.string.terminal_git_diff_truncated)
    runTask(
        "git-file-diff-$root",
        { git.fileDiffBody(root, event.id, event.kind, empty, truncated) },
        onDone = { body ->
            showDialog(GitDialogs.fileDiff(event.id, body)) { dialogEvent ->
                if (dialogEvent is DialogEvent.Dismiss) showGitChangesWith(root, event.selected, event.mode, event.text)
            }
        },
        onError = { error -> emitSnack(GitFailure.message(app, error), SnackbarType.ERROR) },
    )
}

/** 按快照重建变更情况弹窗（diff 关闭后的回到勾选现场路径）。 */
private fun ProjectViewModel.showGitChangesWith(
    root: String,
    selected: Set<String>,
    mode: ChangeSetMode,
    text: String,
) {
    if (ui.gitDrawer.repoRoot != root) return
    val changes = ui.gitDrawer.changes ?: return
    val base = GitDialogs.changeSet(app, changes, text)
    showDialog(base.copy(initialSelected = selected, initialMode = mode)) { event ->
        when (event) {
            is DialogEvent.ChangeSetConfirmed -> confirmChangeSet(root, event)
            is DialogEvent.ChangeSetDiffRequested -> showChangeSetDiff(root, event)
            else -> {}
        }
    }
}

/** 变更弹窗确定：校验后进入二次确认；执行在确认后发生。 */
private fun ProjectViewModel.confirmChangeSet(
    root: String,
    event: DialogEvent.ChangeSetConfirmed,
) {
    if (event.selectedIds.isEmpty()) {
        emitSnack(app.getString(R.string.project_commit_empty))
        return
    }
    if (event.mode == ChangeSetMode.COMMIT && event.text.isBlank()) {
        emitSnack(app.getString(R.string.project_commit_need_message), SnackbarType.WARNING)
        return
    }
    if (event.mode == ChangeSetMode.COMMIT) ui.gitDrawer = ui.gitDrawer.copy(commitMessage = event.text)
    showDialog(GitDialogs.changeSetConfirm(app, event.mode, event.selectedIds)) { dialogEvent ->
        when (dialogEvent) {
            is DialogEvent.ConfirmPressed ->
                when (event.mode) {
                    ChangeSetMode.COMMIT -> commitGit(root, event.selectedIds.toSet(), event.text)
                    ChangeSetMode.DISCARD -> discardSelection(root, event.selectedIds)
                }
            // 取消确认：回到变更情况弹窗，勾选与消息草稿不丢
            is DialogEvent.Dismiss -> showGitChangesWith(root, event.selectedIds.toSet(), event.mode, event.text)
            else -> {}
        }
    }
}

/** 批量回退勾选文件：按分组执行后刷新抽屉。 */
private fun ProjectViewModel.discardSelection(
    root: String,
    paths: List<String>,
) {
    val changes = ui.gitDrawer.changes ?: return
    clearDialog()
    runGitMutation(root) {
        git.discardSelection(root, changes, paths.toSet())
    }
}

/** 按弹窗勾选提交：无勾选或消息空白时提示并保留弹窗；发起前先保存草稿，成功后清空。 */
private fun ProjectViewModel.commitGit(
    root: String,
    selectedPaths: Set<String>,
    message: String,
) {
    val changes = ui.gitDrawer.changes
    if (changes == null || selectedPaths.isEmpty()) {
        emitSnack(app.getString(R.string.project_commit_empty))
        return
    }
    val text = message.trim()
    if (text.isEmpty()) {
        emitSnack(app.getString(R.string.project_commit_need_message), SnackbarType.WARNING)
        return
    }
    ui.gitDrawer = ui.gitDrawer.copy(commitMessage = text)
    clearDialog()
    runCommandDialog(
        app.getString(R.string.project_commit_running),
        { onLine -> git.commitSelection(root, text, changes, selectedPaths, onLine) },
        { succeeded ->
            refreshProjects(workspace)
            // 提交失败保留草稿，避免用户重新输入提交信息
            refreshGitDrawer(clearCommitMessage = succeeded)
        },
    )
}

/** 重命名弹窗：输入完整相对路径（预填当前路径），确认后校验并执行 `git mv`。 */
fun ProjectViewModel.showGitRename(
    root: String,
    path: String,
) {
    if (ui.gitDrawer.repoRoot != root) return
    showDialog(GitDialogs.renameForm(app, path)) { event ->
        if (event !is DialogEvent.FormConfirmed) return@showDialog
        val target =
            event.values
                .firstOrNull()
                .orEmpty()
                .trim()
        when (git.renameError(path, target)) {
            GitRenameError.BLANK, GitRenameError.INVALID -> {
                // 校验失败保留弹窗，只投递提示
                emitSnack(app.getString(R.string.terminal_git_rename_invalid), SnackbarType.WARNING)
            }

            GitRenameError.UNCHANGED -> {
                emitSnack(app.getString(R.string.terminal_git_rename_unchanged), SnackbarType.WARNING)
            }

            null -> {
                clearDialog()
                runGitMutation(root) { git.renameFile(root, path, target) }
            }
        }
    }
}

/** 删除文件或目录前的二次确认；确认后删除条目并刷新。 */
fun ProjectViewModel.confirmGitDelete(
    root: String,
    path: String,
) {
    if (ui.gitDrawer.repoRoot != root) return
    showDialog(GitDialogs.deleteConfirm(app, path)) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            runGitMutation(root) { git.deleteFile(root, path) }
        }
    }
}

/** 暂存单个变动文件；成功后刷新文件树与状态。 */
fun ProjectViewModel.stageGit(
    root: String,
    path: String,
) {
    runGitMutation(root) { git.stage(root, path) }
}

/** 暂存全部变动文件（「更改」分组标题的批量动作）。 */
fun ProjectViewModel.stageAllGit(root: String) {
    runGitMutation(root) { git.stageAll(root) }
}

/** 取消暂存单个文件；重命名/复制同时带旧路径，成功后刷新变动分组与文件树。 */
fun ProjectViewModel.unstageGit(
    root: String,
    path: String,
    originPath: String? = null,
) {
    runGitMutation(root) { git.unstage(root, path, originPath) }
}

/** 取消暂存全部文件（「已暂存」分组标题的批量动作）。 */
fun ProjectViewModel.unstageAllGit(root: String) {
    runGitMutation(root) { git.unstageAll(root) }
}

/** 回退前二次确认；确认后按分组执行恢复/删除并刷新，重命名/复制同时带旧路径。 */
fun ProjectViewModel.discardGit(
    root: String,
    path: String,
    kind: GitChangeKind,
    originPath: String? = null,
) {
    showDialog(GitDialogs.discardConfirm(app, path)) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            runGitMutation(root) { git.discard(root, path, kind, originPath) }
        }
    }
}

/** 执行单文件暂存类动作：期间禁用行内按钮，完成后刷新，失败提示并恢复。 */
private fun ProjectViewModel.runGitMutation(
    root: String,
    task: () -> String,
) {
    if (ui.gitDrawer.repoRoot != root) return
    ui.gitDrawer = ui.gitDrawer.copy(busy = true)
    runTask(
        "git-change-$root",
        task,
        onDone = { refreshGitDrawer() },
        onError = { error ->
            if (ui.gitDrawer.repoRoot == root) ui.gitDrawer = ui.gitDrawer.copy(busy = false)
            emitSnack(GitFailure.message(app, error), SnackbarType.ERROR)
        },
    )
}

/** Git 历史记录：拉取最近提交日志与未推送探测，弹窗逐行展示；顶行未推送提交可撤销。 */
fun ProjectViewModel.startGitLog(
    name: String,
    dir: String,
) {
    refreshGitLog(name, dir, loading = true)
}

/** 拉取日志与未推送探测并替换为历史列表弹窗；[loading] 为 true 时显示等待提示。 */
private fun ProjectViewModel.refreshGitLog(
    name: String,
    dir: String,
    loading: Boolean,
    onlyIfNoDialog: Boolean = false,
) {
    runTask(
        "git-log-$name",
        { git.log(dir) to git.unpushedHead(dir) },
        onDone = { result ->
            // 撤销后的迟到刷新：期间用户已打开其他弹窗则丢弃结果，避免顶掉新弹窗
            if (onlyIfNoDialog && ui.dialog != null) return@runTask
            showGitLog(name, result.first, dir, result.second)
        },
        onError = { error ->
            emitSnack(app.getString(R.string.project_action_git_failed, "git log", error.message), SnackbarType.ERROR)
        },
        loadingMessage = if (loading) app.getString(R.string.project_git_log_loading) else null,
    )
}

/** 「Git 初始化」确认弹窗；确认后由调用方执行 git init。 */
fun ProjectViewModel.showGitInitConfirm(
    name: String,
    onConfirmed: () -> Unit,
) {
    showDialog(
        DialogState.Confirm(
            app.getString(R.string.project_git_init_title),
            app.getString(R.string.project_git_init_message, name),
            app.getString(R.string.project_git_init),
            danger = false,
            dismissLabel = app.getString(R.string.dialog_cancel),
        ),
    ) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            onConfirmed()
        }
    }
}

/** 在项目目录初始化 Git 仓库，完成后刷新列表（类型变为 Git 仓库）。 */
fun ProjectViewModel.gitInit(dir: String) {
    runCommandDialog(
        app.getString(R.string.project_git_init_started),
        { onLine -> git.gitInit(dir, onLine) },
        { refreshProjects(workspace) },
    )
}

/**
 * 打开 Git 管理抽屉：定位仓库根并加载全仓库文件树。
 *
 * <p>失败时清空 Git 分组但保持抽屉打开；[silent] 为 true（抽屉自动加载）时不弹提示，
 * 避免非仓库工作区每次打开抽屉都刷警告。
 */
fun ProjectViewModel.openGitManagement(
    dir: String,
    silent: Boolean = false,
) {
    val previousRoot = ui.gitDrawer.repoRoot
    // 记住跟踪目录：抽屉物理打开后会再次刷新，必须刷这里而不是工作区，否则项目文件树会被覆盖
    ui.gitDir = dir
    // 打开 Git 分组即重新加载；已有文件树原地保留，仓库变化时才清空旧树与提交信息，避免打开抽屉闪烁并丢失输入
    ui.gitDrawer = ui.gitDrawer.copy(loading = true, busy = false, search = GitSearchState())
    ui.drawerOpen = true
    runTask(
        "git-root-$dir",
        { git.topLevel(dir) },
        onDone = { root ->
            if (root.isEmpty()) {
                clearGitDrawer()
                // 非仓库目录：用工作区一级目录填补空态，点击可切换/初始化
                loadWorkspaceDirs(dir)
                if (!silent) emitSnack(app.getString(R.string.terminal_git_not_repo), SnackbarType.WARNING)
                return@runTask
            }
            if (root != previousRoot) {
                ui.gitDrawer = GitDrawerState(repoRoot = root, loading = true)
            } else {
                ui.gitDrawer = ui.gitDrawer.copy(repoRoot = root, loading = true)
            }
            loadGitFiles(root, silent = silent)
        },
        onError = { error ->
            clearGitDrawer()
            if (!silent) emitSnack(GitFailure.message(app, error), SnackbarType.ERROR)
        },
    )
}

/**
 * 加载仓库根下的受版本管理文件树，成功后再加载变动分组。
 *
 * @param closeOnError 初次打开失败收起抽屉；提交/拉取后刷新失败只提示，不打断已打开的抽屉
 */
private fun ProjectViewModel.loadGitFiles(
    root: String,
    closeOnError: Boolean = true,
    silent: Boolean = false,
) {
    runTask(
        "git-files-$root",
        { git.tree(root) },
        onDone = { files ->
            if (ui.gitDrawer.repoRoot != root) return@runTask
            // 与状态一起原子更新，避免刷新期间先清空状态造成闪烁；初次打开保持 loading 直到状态返回
            loadGitChanges(root, files, silent)
        },
        onError = { error ->
            if (ui.gitDrawer.repoRoot != root) return@runTask
            if (closeOnError) clearGitDrawer() else ui.gitDrawer = ui.gitDrawer.copy(loading = false, busy = false)
            if (!silent) emitSnack(GitFailure.message(app, error), SnackbarType.ERROR)
        },
    )
}

/**
 * 无受版本管理文件时列出工作区一级目录。
 *
 * <p>失败保持空列表：这只是空态的辅助入口，读不到目录时仍显示原有空态提示，不额外弹错误。
 */
private fun ProjectViewModel.loadWorkspaceDirs(fallbackDir: String) {
    runTask(
        "git-workspace-dirs",
        {
            val root = GitWorkspaceDirs.root(workspace, fallbackDir)
            GitWorkspaceDirs.dirs(root, repository.listWorkspaceDirs(root))
        },
        onDone = { dirs ->
            // 期间已切到有文件的仓库：丢弃过期结果，避免污染文件树
            if (ui.gitDrawer.files.isNotEmpty()) return@runTask
            ui.gitDrawer = ui.gitDrawer.copy(workspaceDirs = dirs)
        },
        onError = {},
    )
}

/** 加载 porcelain 状态，合并到文件树并刷新变动清单；抽屉已关闭或切到其他仓库时丢弃结果。 */
private fun ProjectViewModel.loadGitChanges(
    root: String,
    files: List<GitFileNode>,
    silent: Boolean = false,
) {
    runTask(
        "git-changes-$root",
        { git.status(root) },
        onDone = { output ->
            if (ui.gitDrawer.repoRoot != root) return@runTask
            val snapshot = git.snapshot(files, output)
            ui.gitDrawer =
                ui.gitDrawer.copy(
                    files = snapshot.files,
                    changes = snapshot.changes,
                    statusKnown = snapshot.statusKnown,
                    workspaceDirs = emptyList(),
                    loading = false,
                    busy = false,
                )
            // 仓库内无受版本管理文件（如刚 git init）：列出工作区一级目录供切换/初始化
            if (snapshot.files.isEmpty()) loadWorkspaceDirs(root)
        },
        onError = { error ->
            if (ui.gitDrawer.repoRoot != root) return@runTask
            // 状态未知时保留无状态文件清单并清空变动，避免把未跟踪/忽略文件误当干净已跟踪文件
            val snapshot = git.snapshot(files, null)
            ui.gitDrawer =
                ui.gitDrawer.copy(
                    files = snapshot.files,
                    changes = snapshot.changes,
                    statusKnown = snapshot.statusKnown,
                    loading = false,
                    busy = false,
                )
            if (!silent) emitSnack(GitFailure.message(app, error), SnackbarType.ERROR)
        },
    )
}

/**
 * 重新加载文件树与变动分组：提交/拉取/推送/行内操作后调用；抽屉已关闭时忽略，失败只提示。
 *
 * @param clearCommitMessage 提交成功后清空顶部提交信息
 */
fun ProjectViewModel.refreshGitDrawer(clearCommitMessage: Boolean = false) {
    val root = ui.gitDrawer.repoRoot ?: return
    ui.gitDrawer =
        ui.gitDrawer.copy(
            busy = true,
            commitMessage = if (clearCommitMessage) "" else ui.gitDrawer.commitMessage,
        )
    loadGitFiles(root, closeOnError = false)
}

/** 查看变动文件差异：只展示 diff 输出，不展示执行命令。 */
fun ProjectViewModel.showGitDiff(
    root: String,
    path: String,
    kind: GitChangeKind,
) {
    val empty = app.getString(R.string.terminal_git_diff_empty)
    val truncated = app.getString(R.string.terminal_git_diff_truncated)
    runTask(
        "git-file-diff-$root",
        { git.fileDiffBody(root, path, kind, empty, truncated) },
        onDone = { body -> showDialog(GitDialogs.fileDiff(path, body)) },
        onError = { error -> emitSnack(GitFailure.message(app, error), SnackbarType.ERROR) },
    )
}

/** 清空 Git 分组内容；抽屉保持打开，Git 分组回落到空态而非收起整个抽屉。 */
private fun ProjectViewModel.clearGitDrawer() {
    ui.gitDrawer = GitDrawerState()
}

/** 检测 git 安装状态：已装则关闭引导弹窗；确认未装且允许提示时弹出该弹窗。 */
fun ProjectViewModel.refreshGit(
    promptIfMissing: Boolean,
    consentPending: Boolean,
) {
    checkGitInstalled { state ->
        if (state == GitState.INSTALLED) {
            dismissGitMissingDialog()
        } else if (state == GitState.MISSING && promptIfMissing) {
            showGitMissingDialog(consentPending)
        }
    }
}

/** git 已装则执行 onReady；未装或检测失败均弹窗引导去设置页安装。 */
fun ProjectViewModel.ensureGit(
    consentPending: Boolean,
    onReady: Runnable,
) {
    checkGitInstalled { state ->
        if (state == GitState.INSTALLED) onReady.run() else showGitMissingDialog(consentPending)
    }
}

/** 检测 git 是否已安装，结果回调在主线程。 */
fun ProjectViewModel.checkGitInstalled(callback: (GitState) -> Unit) {
    runTask(
        "git-check",
        { git.installedStatus() },
        onDone = { output -> callback(parseGitState(output)) },
        onError = { callback(GitState.UNKNOWN) },
    )
}

/** 弹出「git 未安装」引导弹窗；首次同意未决时不得覆盖同意弹窗。 */
fun ProjectViewModel.showGitMissingDialog(consentPending: Boolean) {
    if (consentPending) return
    val current = gitMissingDialog
    if (current != null && ui.dialog == current) return
    val app = getApplication<Application>()
    val dialog =
        DialogState.Confirm(
            app.getString(R.string.git_missing_title),
            app.getString(R.string.git_missing_message),
            app.getString(R.string.git_missing_install),
            false,
            app.getString(R.string.dialog_cancel),
        )
    gitMissingDialog = dialog
    showDialog(dialog) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            onOpenGitInstall?.invoke()
        }
    }
}

/** 关闭引导安装弹窗（仅在仍显示该弹窗时清空）。 */
fun ProjectViewModel.dismissGitMissingDialog() {
    val current = gitMissingDialog
    if (current != null && ui.dialog == current) clearDialog()
    gitMissingDialog = null
}

/** 解析状态脚本输出为三态：git=1 已装，git=0 未装，其余视为检测失败。 */
private fun ProjectViewModel.parseGitState(output: String): GitState {
    val installed = Toolbox.parseInstalled(output)["git"]
    return when {
        installed == null -> GitState.UNKNOWN
        installed -> GitState.INSTALLED
        else -> GitState.MISSING
    }
}
