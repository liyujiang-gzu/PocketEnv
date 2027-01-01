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
package cn.qqtheme.pocketenv

import android.content.Context
import cn.qqtheme.pocketenv.project.repository.ProjectRepository
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.function.Consumer

/** 仓库侧结构化事件，按发生顺序记录，供断言调用顺序与参数。 */
internal sealed interface Call {
    data object GitInstalledStatus : Call

    data class GitRemoteUrl(
        val dir: String,
    ) : Call

    data class GitPull(
        val dir: String,
    ) : Call

    data class GitPush(
        val dir: String,
    ) : Call

    data class GitPushToRemote(
        val dir: String,
        val url: String,
    ) : Call

    data class GitTopLevel(
        val dir: String,
    ) : Call

    data class GitListFiles(
        val dir: String,
    ) : Call

    data class ListWorkspaceDirs(
        val dir: String,
    ) : Call

    data class GitStatus(
        val dir: String,
    ) : Call

    data class GitBranches(
        val dir: String,
    ) : Call

    data class GitCurrentBranch(
        val dir: String,
    ) : Call

    data class CreateDispatchWorktree(
        val projectDir: String,
        val baseBranch: String,
        val branch: String,
        val worktreeDir: String,
    ) : Call

    data class GitFileDiff(
        val dir: String,
        val path: String,
        val kind: GitChangeKind,
    ) : Call

    data class GitLog(
        val dir: String,
    ) : Call

    data class GitCommitDiff(
        val dir: String,
        val hash: String,
    ) : Call

    data class GitUnpushedHead(
        val dir: String,
    ) : Call

    data class UndoHeadCommit(
        val dir: String,
        val hash: String,
    ) : Call

    data class RenameFile(
        val dir: String,
        val path: String,
        val newPath: String,
    ) : Call

    data class DeleteFile(
        val dir: String,
        val path: String,
    ) : Call

    data class Stage(
        val dir: String,
        val path: String,
    ) : Call

    data class StageAll(
        val dir: String,
    ) : Call

    data class Unstage(
        val dir: String,
        val path: String,
        val originPath: String?,
    ) : Call

    data class UnstageAll(
        val dir: String,
    ) : Call

    data class Discard(
        val dir: String,
        val path: String,
        val kind: GitChangeKind,
        val originPath: String?,
    ) : Call

    data class DiscardSelection(
        val dir: String,
        val selectedPaths: Set<String>,
    ) : Call

    data class CommitSelection(
        val dir: String,
        val message: String,
        val selectedPaths: Set<String>,
    ) : Call

    data class GitInit(
        val dir: String,
    ) : Call

    data class Clone(
        val dir: String,
        val url: String,
    ) : Call

    data class DeleteProject(
        val dir: String,
    ) : Call

    data class RenameProject(
        val from: String,
        val to: String,
    ) : Call

    data class ScanProjects(
        val workspace: String?,
    ) : Call

    data object HyperframesStatus : Call

    data class CreateHyperframes(
        val workspace: String?,
        val name: String,
    ) : Call

    data object AgentsStatus : Call

    data class ReleaseSigningCheck(
        val dir: String,
    ) : Call

    data class BuildEnvStatus(
        val dir: String,
    ) : Call

    data class ExportProject(
        val dir: String,
        val zip: Boolean,
    ) : Call

    data class GitGrep(
        val dir: String,
        val keyword: String,
    ) : Call

    data class FetchUpdateMetaText(
        val url: String,
    ) : Call
}

internal data class Staged(
    val dir: String,
    val path: String,
)

internal data class Discarded(
    val dir: String,
    val path: String,
    val kind: GitChangeKind,
)

/**
 * 测试共享的 [ProjectRepository] 假实现：统一记录 [Call] 事件与可配置返回值。
 *
 * <p>各测试类只配置需要的字段或覆写差异部分，不再各自复制一份 git 假实现；
 * 未配置的方法返回空串/默认值，绝不触发真实 IO。
 */
internal open class FakeProjectRepository(
    context: Context,
) : ProjectRepository(context) {
    private val recorded = ConcurrentLinkedQueue<Call>()

    /** 严格模式：交互式方法（pull/push）未配置 handler 时抛错而非静默返回空串；默认关闭。 */
    var strict: Boolean = false
    var gitInstalledStatusResult: String = ""
    var gitRemoteUrlResult: String = ""
    var gitTopLevelResult: String = ""

    /** 按目录区分的仓库根（优先于 [gitTopLevelResult]），用于「项目目录是仓库、工作区不是」类用例。 */
    var gitTopLevels: Map<String, String> = emptyMap()
    var gitTopLevelHandler: ((String) -> String)? = null
    var gitListFilesResult: String = ""
    var listWorkspaceDirsResult: String = ""
    var gitListFilesError: Exception? = null
    var gitStatusResult: String = ""
    var gitStatusError: Exception? = null
    var gitBranchesResult: String = ""
    var gitBranchesError: Exception? = null
    var gitCurrentBranchResult: String = ""
    var gitCurrentBranchError: Exception? = null
    var createWorktreeResult: String = ""
    var createWorktreeError: Exception? = null
    var gitFileDiffResult: String = ""
    var gitFileDiffError: Exception? = null
    var gitLogResult: String = ""
    var gitLogGate: CountDownLatch? = null
    var gitUnpushedHeadResult: String = ""
    var gitUndoCommitError: Exception? = null
    var gitCommitDiffResult: String = ""
    var gitCommitDiffError: Exception? = null
    var commitError: Exception? = null
    var mutationError: Exception? = null
    var renameError: Exception? = null
    var gitPullHandler: ((Consumer<String>) -> String)? = null
    var gitPushHandler: ((Consumer<String>) -> String)? = null
    var gitGrepResult: String = ""
    var releaseSigningResult: String = "SIGNING=1"
    var buildEnvStatusResult: String = "DIR=1\nJDK=1\nMVNW=1\nMVN=1\nGRADLEW=1\ngradle9=1"
    var buildEnvError: Exception? = null
    var exportResult: String = ""
    var exportError: Exception? = null
    var hyperframesStatusResult: String = "hyperframes=1"
    var hyperframesStatusError: Exception? = null
    var scanOutput: String = ""
    var scanGate: CountDownLatch? = null
    var agentsStatusResult: String = ""
    var fetchUpdateMetaTextResult: String = ""
    var fetchUpdateMetaTextHandler: ((String) -> String)? = null
    val commitMessages = ArrayList<String>()
    val commitSelections = ArrayList<Set<String>>()
    val staged = ArrayList<Staged>()
    val unstaged = ArrayList<Staged>()
    val discarded = ArrayList<Discarded>()
    val unstageOrigins = ArrayList<String?>()
    val discardOrigins = ArrayList<String?>()
    val hyperframesNames = ArrayList<String>()

    /** 按发生顺序返回结构化事件。 */
    fun events(): List<Call> = ArrayList(recorded)

    /** 清空事件与可变状态，保留各用例配置的结果字段。 */
    fun reset() {
        recorded.clear()
        gitStatusError = null
        gitBranchesError = null
        gitCurrentBranchError = null
        createWorktreeError = null
        buildEnvError = null
        exportError = null
        staged.clear()
        unstaged.clear()
        discarded.clear()
        unstageOrigins.clear()
        discardOrigins.clear()
        commitMessages.clear()
        commitSelections.clear()
        commitError = null
        renameError = null
        gitFileDiffResult = ""
        hyperframesStatusResult = "hyperframes=1"
        hyperframesStatusError = null
        hyperframesNames.clear()
    }

    private fun record(
        event: Call,
        result: String = "",
    ): String {
        recorded.add(event)
        return result
    }

    override fun gitInstalledStatus(): String = record(Call.GitInstalledStatus, gitInstalledStatusResult)

    override fun gitRemoteUrl(dir: String): String = record(Call.GitRemoteUrl(dir), gitRemoteUrlResult)

    override fun gitPull(
        dir: String,
        onLine: Consumer<String>?,
    ): String {
        recorded.add(Call.GitPull(dir))
        val handler = gitPullHandler
        if (handler == null && strict) error("FakeProjectRepository.gitPull 未配置 gitPullHandler")
        return handler?.invoke(onLine!!) ?: ""
    }

    override fun gitPush(
        dir: String,
        onLine: Consumer<String>?,
    ): String {
        recorded.add(Call.GitPush(dir))
        val handler = gitPushHandler
        if (handler == null && strict) error("FakeProjectRepository.gitPush 未配置 gitPushHandler")
        return handler?.invoke(onLine!!) ?: ""
    }

    override fun gitPushToRemote(
        dir: String,
        url: String,
        onLine: Consumer<String>?,
    ): String = record(Call.GitPushToRemote(dir, url))

    override fun gitTopLevel(dir: String): String =
        record(
            Call.GitTopLevel(dir),
            gitTopLevelHandler?.invoke(dir) ?: gitTopLevels[dir] ?: gitTopLevelResult,
        )

    override fun gitListFiles(dir: String): String {
        gitListFilesError?.let { throw it }
        return record(Call.GitListFiles(dir), gitListFilesResult)
    }

    override fun listWorkspaceDirs(dir: String): String = record(Call.ListWorkspaceDirs(dir), listWorkspaceDirsResult)

    override fun gitStatus(dir: String): String {
        recorded.add(Call.GitStatus(dir))
        gitStatusError?.let { throw it }
        return gitStatusResult
    }

    override fun gitBranches(dir: String): String {
        recorded.add(Call.GitBranches(dir))
        gitBranchesError?.let { throw it }
        return gitBranchesResult
    }

    override fun gitCurrentBranch(dir: String): String {
        recorded.add(Call.GitCurrentBranch(dir))
        gitCurrentBranchError?.let { throw it }
        return gitCurrentBranchResult
    }

    override fun createDispatchWorktree(
        projectDir: String,
        baseBranch: String,
        branch: String,
        worktreeDir: String,
    ): String {
        recorded.add(Call.CreateDispatchWorktree(projectDir, baseBranch, branch, worktreeDir))
        createWorktreeError?.let { throw it }
        return createWorktreeResult
    }

    override fun renameFile(
        dir: String,
        path: String,
        newPath: String,
    ): String {
        recorded.add(Call.RenameFile(dir, path, newPath))
        mutationError?.let { throw it }
        return ""
    }

    override fun deleteFile(
        dir: String,
        path: String,
    ): String {
        recorded.add(Call.DeleteFile(dir, path))
        mutationError?.let { throw it }
        return ""
    }

    override fun gitFileDiff(
        dir: String,
        path: String,
        kind: GitChangeKind,
    ): String {
        gitFileDiffError?.let { throw it }
        return record(Call.GitFileDiff(dir, path, kind), gitFileDiffResult)
    }

    override fun gitLog(dir: String): String {
        recorded.add(Call.GitLog(dir))
        gitLogGate?.await(5, TimeUnit.SECONDS)
        return gitLogResult
    }

    override fun gitUnpushedHead(dir: String): String = record(Call.GitUnpushedHead(dir), gitUnpushedHeadResult)

    override fun gitUndoCommit(
        dir: String,
        hash: String,
    ): String {
        recorded.add(Call.UndoHeadCommit(dir, hash))
        gitUndoCommitError?.let { throw it }
        return ""
    }

    override fun gitCommitDiff(
        dir: String,
        hash: String,
    ): String {
        recorded.add(Call.GitCommitDiff(dir, hash))
        gitCommitDiffError?.let { throw it }
        return gitCommitDiffResult
    }

    override fun gitGrep(
        dir: String,
        keyword: String,
    ): String = record(Call.GitGrep(dir, keyword), gitGrepResult)

    override fun stage(
        dir: String,
        path: String,
    ): String {
        recorded.add(Call.Stage(dir, path))
        mutationError?.let { throw it }
        staged.add(Staged(dir, path))
        return ""
    }

    override fun stageAll(dir: String): String = record(Call.StageAll(dir))

    override fun unstage(
        dir: String,
        path: String,
        originPath: String?,
    ): String {
        recorded.add(Call.Unstage(dir, path, originPath))
        mutationError?.let { throw it }
        unstaged.add(Staged(dir, path))
        unstageOrigins.add(originPath)
        return ""
    }

    override fun unstageAll(dir: String): String = record(Call.UnstageAll(dir))

    override fun discard(
        dir: String,
        path: String,
        kind: GitChangeKind,
        originPath: String?,
    ): String {
        recorded.add(Call.Discard(dir, path, kind, originPath))
        mutationError?.let { throw it }
        discarded.add(Discarded(dir, path, kind))
        discardOrigins.add(originPath)
        return ""
    }

    override fun discardSelection(
        dir: String,
        changes: GitChanges,
        selectedPaths: Set<String>,
    ): String = record(Call.DiscardSelection(dir, selectedPaths))

    override fun commitSelection(
        dir: String,
        message: String,
        changes: GitChanges,
        selectedPaths: Set<String>,
        onLine: Consumer<String>?,
    ): String {
        commitMessages.add(message)
        commitSelections.add(selectedPaths)
        recorded.add(Call.CommitSelection(dir, message, selectedPaths))
        commitError?.let { throw it }
        return "committed"
    }

    override fun gitInit(
        dir: String,
        onLine: Consumer<String>?,
    ): String = record(Call.GitInit(dir))

    override fun clone(
        dir: String,
        url: String,
        onLine: Consumer<String>?,
    ): String = record(Call.Clone(dir, url))

    override fun deleteProject(
        dir: String,
        onLine: Consumer<String>?,
    ): String = record(Call.DeleteProject(dir))

    override fun renameProject(
        from: String,
        to: String,
        onLine: Consumer<String>?,
    ): String {
        recorded.add(Call.RenameProject(from, to))
        renameError?.let { throw it }
        return ""
    }

    override fun scanProjects(workspace: String?): String {
        recorded.add(Call.ScanProjects(workspace))
        scanGate?.await()
        return scanOutput
    }

    override fun hyperframesStatus(): String {
        recorded.add(Call.HyperframesStatus)
        hyperframesStatusError?.let { throw it }
        return hyperframesStatusResult
    }

    override fun createHyperframes(
        workspace: String?,
        name: String,
        onLine: Consumer<String>?,
    ): String {
        hyperframesNames.add(name)
        return record(Call.CreateHyperframes(workspace, name))
    }

    override fun agentsStatus(): String = record(Call.AgentsStatus, agentsStatusResult)

    override fun releaseSigningCheck(dir: String): String = record(Call.ReleaseSigningCheck(dir), releaseSigningResult)

    override fun buildEnvStatus(dir: String): String {
        recorded.add(Call.BuildEnvStatus(dir))
        buildEnvError?.let { throw it }
        return buildEnvStatusResult
    }

    override fun exportProject(
        dir: String,
        zip: Boolean,
        onLine: Consumer<String>?,
    ): String {
        exportError?.let { throw it }
        return record(Call.ExportProject(dir, zip), exportResult)
    }

    override fun fetchUpdateMetaText(url: String): String {
        recorded.add(Call.FetchUpdateMetaText(url))
        return fetchUpdateMetaTextHandler?.invoke(url) ?: fetchUpdateMetaTextResult
    }
}
