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
package cn.qqtheme.pocketenv.shared.git

import cn.qqtheme.pocketenv.api.GitApi
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.model.GitCommit
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.GitOpsDiff
import cn.qqtheme.pocketenv.shared.model.GitOpsStatus
import cn.qqtheme.pocketenv.shared.model.GitOpsTree
import cn.qqtheme.pocketenv.shared.model.GitRenameError
import cn.qqtheme.pocketenv.shared.model.GitSearchHit
import java.util.function.Consumer

/** 一次完整加载后的 Git 文件树与变动快照。 */
data class GitSnapshot(
    val files: List<GitFileNode>,
    val changes: GitChanges?,
    val statusKnown: Boolean,
)

/**
 * 项目台与终端页共用的 Git 管理协调器：集中全部 Git 读取、校验与变更决策。
 *
 * <p>只依赖 [GitApi] 与共享模型，不持有 UI 状态；各 feature 的 ViewModel 仅负责把结果
 * 适配到自身状态、弹窗与异步执行方式。数据源经 provider 读取，便于测试替换仓库实现。
 */
class GitCoordinator(
    private val api: () -> GitApi,
) {
    private val repository: GitApi get() = api()

    /** 定位仓库根，去掉末尾换行。 */
    fun topLevel(dir: String): String = repository.gitTopLevel(dir).trim()

    /** 加载受版本管理的文件树。 */
    fun tree(root: String): List<GitFileNode> = GitOpsTree.buildTree(GitOpsTree.listFiles(repository.gitListFiles(root)))

    /** 读取 porcelain 状态原始输出。 */
    fun status(root: String): String = repository.gitStatus(root)

    /** 合并文件树与状态输出；[status] 为 null 表示状态读取失败。 */
    fun snapshot(
        files: List<GitFileNode>,
        status: String?,
    ): GitSnapshot {
        val statuses = status?.let { GitOpsStatus.parseFileStatuses(it) }
        return GitSnapshot(
            files = if (statuses == null) files else GitOpsTree.withFileStatuses(files, statuses),
            changes = status?.let { GitOpsStatus.parseChanges(it) },
            statusKnown = status != null,
        )
    }

    /** 搜索仓库内容并解析命中。 */
    fun search(
        root: String,
        query: String,
    ): List<GitSearchHit> = GitOpsTree.parseGrep(repository.gitGrep(root, query))

    /** 最近提交流水。 */
    fun log(dir: String): List<GitCommit> = GitOpsDiff.parseLog(repository.gitLog(dir))

    /** 顶行提交是否未推送：返回可撤销的顶行短 hash；空串表示顶行已推送。 */
    fun unpushedHead(dir: String): String =
        repository
            .gitUnpushedHead(dir)
            .trim()
            .lineSequence()
            .firstOrNull()
            .orEmpty()

    /** 撤销未推送提交（mixed reset 到父提交），改动保留为工作区未提交更改。 */
    fun undoCommit(
        dir: String,
        hash: String,
    ): String = repository.gitUndoCommit(dir, hash)

    /** 单个提交补丁正文：空输出用 [emptyLabel]，超长按 [truncatedLabel] 截断。 */
    fun commitDiffBody(
        dir: String,
        hash: String,
        emptyLabel: String,
        truncatedLabel: String,
    ): String =
        GitOpsDiff.commitDiffBody(
            repository.gitCommitDiff(dir, hash),
            emptyLabel,
            truncatedLabel,
        )

    /** 单个变动文件差异正文：空输出用 [emptyLabel]，超长按 [truncatedLabel] 截断。 */
    fun fileDiffBody(
        dir: String,
        path: String,
        kind: GitChangeKind,
        emptyLabel: String,
        truncatedLabel: String,
    ): String {
        val text = repository.gitFileDiff(dir, path, kind).trim()
        return if (text.isEmpty()) emptyLabel else GitOpsDiff.clipDiff(text, truncatedLabel)
    }

    /** 查询 origin 远端地址；未配置时返回空串。 */
    fun remoteUrl(dir: String): String = repository.gitRemoteUrl(dir).trim()

    fun pull(
        dir: String,
        onLine: Consumer<String>?,
    ): String = repository.gitPull(dir, onLine)

    fun push(
        dir: String,
        onLine: Consumer<String>?,
    ): String = repository.gitPush(dir, onLine)

    fun pushToRemote(
        dir: String,
        url: String,
        onLine: Consumer<String>?,
    ): String = repository.gitPushToRemote(dir, url, onLine)

    /** 按弹窗勾选范围提交：先同步暂存区（add 勾选的未暂存/未跟踪、unstage 未勾选的已暂存）再提交。 */
    fun commitSelection(
        dir: String,
        message: String,
        changes: GitChanges,
        selectedPaths: Set<String>,
        onLine: Consumer<String>?,
    ): String = repository.commitSelection(dir, message, changes, selectedPaths, onLine)

    fun stage(
        root: String,
        path: String,
    ): String = repository.stage(root, path)

    fun stageAll(root: String): String = repository.stageAll(root)

    fun unstage(
        root: String,
        path: String,
        originPath: String?,
    ): String = repository.unstage(root, path, originPath)

    fun unstageAll(root: String): String = repository.unstageAll(root)

    fun discard(
        root: String,
        path: String,
        kind: GitChangeKind,
        originPath: String?,
    ): String = repository.discard(root, path, kind, originPath)

    /** 批量回退勾选文件的未提交更改（按变更分组执行）。 */
    fun discardSelection(
        root: String,
        changes: GitChanges,
        selectedPaths: Set<String>,
    ): String = repository.discardSelection(root, changes, selectedPaths)

    fun renameFile(
        root: String,
        path: String,
        target: String,
    ): String = repository.renameFile(root, path, target)

    fun deleteFile(
        root: String,
        path: String,
    ): String = repository.deleteFile(root, path)

    fun gitInit(
        dir: String,
        onLine: Consumer<String>?,
    ): String = repository.gitInit(dir, onLine)

    /** git 安装状态检测原始输出。 */
    fun installedStatus(): String = repository.gitInstalledStatus()

    /** 重命名目标路径校验。 */
    fun renameError(
        from: String,
        to: String,
    ): GitRenameError? = GitOpsStatus.renamePathError(from, to)
}
