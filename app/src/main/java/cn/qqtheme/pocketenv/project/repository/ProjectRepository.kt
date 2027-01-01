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
package cn.qqtheme.pocketenv.project.repository

import android.content.Context
import cn.qqtheme.pocketenv.api.GitApi
import cn.qqtheme.pocketenv.api.GuestScriptApi
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.runtime.container.TemplateImport
import cn.qqtheme.pocketenv.runtime.container.UbuntuProcess
import cn.qqtheme.pocketenv.shared.model.DispatchWorktree
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.model.GitOpsDiff
import cn.qqtheme.pocketenv.shared.model.GitOpsStatus
import cn.qqtheme.pocketenv.shared.model.GitOpsTree
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Shell
import cn.qqtheme.pocketenv.shared.model.Templates
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.statusCheck
import cn.qqtheme.pocketenv.shared.util.UpdateSupport
import java.util.function.Consumer

/** 网络类 Git 操作超时：推送可能触发耗时约 1 分钟的 pre-push 钩子（如 lintDebug），另含慢网上传。 */
private const val GIT_NETWORK_TIMEOUT_SECONDS = 300

/**
 * 项目台数据源：封装对 guest（UbuntuProcess 脚本）的访问与项目动作脚本。
 *
 * <p>从 ProjectController 抽出的数据访问层，使 Controller/ViewModel 只依赖本接口，
 * 便于测试与后续迁协程。方法当前为同步调用，由调用方在后台线程执行。
 */
open class ProjectRepository(
    private val context: Context,
    private val scriptApi: GuestScriptApi = UbuntuProcess,
) : GitApi {
    // ---------------- 查询 ----------------

    /** 扫描工作区下的项目目录。 */
    open fun scanProjects(workspace: String?): String = runScript(Projects.listingScript(Projects.resolveWorkspace(workspace)), 20)

    /** 检测 HyperFrames 命令可用性：输出 `hyperframes=1/0`。 */
    open fun hyperframesStatus(): String =
        runScript(
            "command -v " +
                Templates.HYPERFRAMES_BIN +
                " >/dev/null 2>&1 && echo " +
                Templates.HYPERFRAMES_BIN +
                "=1 || echo " +
                Templates.HYPERFRAMES_BIN +
                "=0",
            15,
        )

    /** 汇总全部 AI 智能体（智能体基底 + 编程智能体 + 业务智能体）的检测输出。 */
    open fun agentsStatus(): String {
        val script = StringBuilder()
        for (tool in Toolbox.aiAgents()) script.append(tool.statusCheck()).append('\n')
        return runScript(script.toString(), 30)
    }

    /** 检测 release 签名配置的输出（`SIGNING=1/0/?`），见 [Projects.signingCheckScript]。 */
    open fun releaseSigningCheck(dir: String): String = runScript(Projects.signingCheckScript(dir), 15)

    /** 构建环境预检输出（JDK 与 mvnw/gradlew、mvn/gradle 是否就绪），见 [Projects.buildEnvCheckScript]。 */
    open fun buildEnvStatus(dir: String): String = runScript(Projects.buildEnvCheckScript(dir), 15)

    /** 导出项目为归档（zip 或 tar.gz），归档落 [Projects.EXPORT_DIR]；大项目给足超时。 */
    open fun exportProject(
        dir: String,
        zip: Boolean,
        onLine: Consumer<String>?,
    ): String = runScript(Projects.exportScript(dir, zip), 600_000, onLine)

    /** 拉取版本元数据 JSON 文本（复用 [UpdateSupport] 共用实现，open 便于测试注入）。 */
    open fun fetchUpdateMetaText(url: String): String = UpdateSupport.fetch(url)

    /** 检测 git 安装状态的输出。 */
    override fun gitInstalledStatus(): String {
        val git = Toolbox.require(Toolbox.GIT_ID)
        return runScript(git.statusCheck(), 15)
    }

    /** git 变更文件清单（porcelain -z）。 */
    override fun gitStatus(dir: String): String = runScript(GitOpsStatus.statusScript(dir), 30)

    /** 单个变动文件的差异内容。 */
    override fun gitFileDiff(
        dir: String,
        path: String,
        kind: GitChangeKind,
    ): String = runScript(GitOpsDiff.fileDiffScript(dir, path, kind), 30)

    /** 最近提交流水。 */
    override fun gitLog(dir: String): String = runScript(GitOpsDiff.logScript(dir), 30)

    override fun gitUnpushedHead(dir: String): String = runScript(GitOpsDiff.unpushedHeadScript(dir), 30)

    override fun gitUndoCommit(
        dir: String,
        hash: String,
    ): String = runScript(GitOpsStatus.undoCommitScript(dir, hash), 30)

    /** 单个提交的完整补丁。 */
    override fun gitCommitDiff(
        dir: String,
        hash: String,
    ): String = runScript(GitOpsDiff.commitDiffScript(dir, hash), 30)

    /** 仓库根目录（guest 绝对路径）。 */
    override fun gitTopLevel(dir: String): String = runScript(GitOpsStatus.topLevelScript(dir), 15)

    /** 受版本管理文件清单（`git ls-files -z` 原样输出）。 */
    override fun gitListFiles(dir: String): String = runScript(GitOpsTree.listFilesScript(dir), 30)

    /** 一级子目录名清单：无受版本管理文件时用工作区目录填补 Git 分组空态。 */
    override fun listWorkspaceDirs(dir: String): String =
        runScript(
            "cd " + Shell.quote(dir) + " && find . -mindepth 1 -maxdepth 1 -type d -printf '%f\\n' 2>/dev/null | sort",
            20,
        )

    /** 内容搜索（`git grep -n -F -z` 原样输出）。 */
    override fun gitGrep(
        dir: String,
        keyword: String,
    ): String = runScript(GitOpsTree.grepScript(dir, keyword), 30)

    /** 项目本地分支列表（每行一个短名）。 */
    open fun gitBranches(dir: String): String = runScript(DispatchWorktree.branchesScript(dir), 15)

    /** 项目当前分支名。 */
    open fun gitCurrentBranch(dir: String): String = runScript(DispatchWorktree.currentBranchScript(dir), 15)

    /** 按基线分支创建派活 worktree；失败时脚本非零退出并抛出带输出信息的异常。 */
    open fun createDispatchWorktree(
        projectDir: String,
        baseBranch: String,
        branch: String,
        worktreeDir: String,
    ): String = runScript(DispatchWorktree.createScript(projectDir, baseBranch, branch, worktreeDir), 120)

    // ---------------- 动作 ----------------

    /** 拉取远端更新到当前分支。 */
    override fun gitPull(
        dir: String,
        onLine: Consumer<String>?,
    ): String = runScript("cd " + Shell.quote(dir) + " && git pull --progress", GIT_NETWORK_TIMEOUT_SECONDS, onLine)

    /** 查询 origin 远端地址；未配置时为空串。 */
    override fun gitRemoteUrl(dir: String): String = runScript(GitOpsStatus.remoteUrlScript(dir), 30)

    /** 添加 origin 远端并首次推送当前分支。 */
    override fun gitPushToRemote(
        dir: String,
        url: String,
        onLine: Consumer<String>?,
    ): String = runScript(GitOpsStatus.remoteAddPushScript(dir, url), GIT_NETWORK_TIMEOUT_SECONDS, onLine)

    /** 推送本地提交到远端。 */
    override fun gitPush(
        dir: String,
        onLine: Consumer<String>?,
    ): String = runScript("cd " + Shell.quote(dir) + " && git push --progress", GIT_NETWORK_TIMEOUT_SECONDS, onLine)

    /** 暂存单个文件。 */
    override fun stage(
        dir: String,
        path: String,
    ): String = runScript(GitOpsStatus.stageScript(dir, path), 30)

    /** 暂存全部变动。 */
    override fun stageAll(dir: String): String = runScript(GitOpsStatus.stageAllScript(dir), 30)

    /** 取消暂存单个文件。 */
    override fun unstage(
        dir: String,
        path: String,
        originPath: String?,
    ): String = runScript(GitOpsStatus.unstageScript(dir, path, originPath), 30)

    /** 取消暂存全部文件。 */
    override fun unstageAll(dir: String): String = runScript(GitOpsStatus.unstageAllScript(dir), 30)

    /** 放弃单个文件的未提交改动。 */
    override fun discard(
        dir: String,
        path: String,
        kind: GitChangeKind,
        originPath: String?,
    ): String = runScript(GitOpsStatus.discardScript(dir, path, kind, originPath), 30)

    /** 批量回退勾选文件的未提交更改（按变更分组执行）。 */
    override fun discardSelection(
        dir: String,
        changes: GitChanges,
        selectedPaths: Set<String>,
    ): String = runScript(GitOpsStatus.discardSelectionScript(dir, changes, selectedPaths), 30)

    /** 重命名/移动已跟踪文件。 */
    override fun renameFile(
        dir: String,
        path: String,
        newPath: String,
    ): String = runScript(GitOpsStatus.renameScript(dir, path, newPath), 30)

    /** 删除已跟踪文件并暂存删除。 */
    override fun deleteFile(
        dir: String,
        path: String,
    ): String = runScript(GitOpsStatus.deleteScript(dir, path), 30)

    /** 按勾选范围提交：先同步暂存区再提交。 */
    override fun commitSelection(
        dir: String,
        message: String,
        changes: GitChanges,
        selectedPaths: Set<String>,
        onLine: Consumer<String>?,
    ): String = runScript(GitOpsStatus.commitSelectionScript(dir, message, changes, selectedPaths), 120, onLine)

    /** 在项目目录初始化 Git 仓库。 */
    override fun gitInit(
        dir: String,
        onLine: Consumer<String>?,
    ): String = runScript("cd " + Shell.quote(dir) + " && git init", 30, onLine)

    /** 克隆仓库到工作区；`--progress` 让输出被管道接管时仍打印进度。 */
    override fun clone(
        dir: String,
        url: String,
        onLine: Consumer<String>?,
    ): String = runScript("cd " + Shell.quote(dir) + " && git clone --progress " + Shell.quote(url), GIT_NETWORK_TIMEOUT_SECONDS, onLine)

    /** 删除项目目录。 */
    open fun deleteProject(
        dir: String,
        onLine: Consumer<String>? = null,
    ): String = runScript("rm -rf " + Shell.quote(dir), 120, onLine)

    /** 重命名项目目录；目标已存在时脚本报错退出。 */
    open fun renameProject(
        from: String,
        to: String,
        onLine: Consumer<String>? = null,
    ): String = runScript(Projects.renameScript(from, to), 120, onLine)

    /** 解压 Vue 3 模板到 guest 暂存区，再搬进工作区并 git init。 */
    open fun createVue3(
        rootfs: Rootfs,
        workspace: String?,
        name: String,
        onLine: Consumer<String>? = null,
    ): String = createFromTemplate(Templates.VUE3_ASSET, rootfs, workspace, name, onLine)

    /** 解压 Android 模板到 guest 暂存区，再搬进工作区并 git init。 */
    open fun createAndroid(
        rootfs: Rootfs,
        workspace: String?,
        name: String,
        onLine: Consumer<String>? = null,
    ): String = createFromTemplate(Templates.ANDROID_ASSET, rootfs, workspace, name, onLine)

    /** 在工作区执行 `hyperframes init <name>` 创建项目；初始化可能安装依赖，给足超时。 */
    open fun createHyperframes(
        workspace: String?,
        name: String,
        onLine: Consumer<String>? = null,
    ): String = runScript(Templates.hyperframesInitScript(Projects.resolveWorkspace(workspace), name), 300, onLine)

    /** 模板创建共用流程：宿主解压改名 → 脚本搬进工作区并 git init。 */
    private fun createFromTemplate(
        asset: String,
        rootfs: Rootfs,
        workspace: String?,
        name: String,
        onLine: Consumer<String>?,
    ): String {
        val workspaceDir = Projects.resolveWorkspace(workspace)
        val token = "t" + System.nanoTime()
        val staging = TemplateImport.extract(context, rootfs, asset, token, name)
        return runScript(Templates.createScript(workspaceDir, name, staging), 60, onLine)
    }

    /** 在 guest 中执行脚本并返回输出；[onLine] 非空时改为流式执行并逐行回调。 */
    open fun runScript(
        command: String,
        timeoutMs: Int,
        onLine: Consumer<String>? = null,
    ): String {
        val timeout = UbuntuProcess.timeoutMs(timeoutMs.toLong())
        return if (onLine == null) {
            scriptApi.runScript(context, command, timeout)
        } else {
            scriptApi.runScriptStreaming(context, command, timeout, onLine)
        }
    }
}
