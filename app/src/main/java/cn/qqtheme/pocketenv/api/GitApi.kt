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
package cn.qqtheme.pocketenv.api

import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import java.util.function.Consumer

/**
 * Git 操作接口（跨 feature 隔离）。
 *
 * <p>由 `project.repository.ProjectRepository` 实现；项目的 Git 面板与终端内的 Git 操作
 * 都依赖本接口，避免 terminal 反向依赖 project 的具体数据源。
 */
interface GitApi {
    /** git 安装状态检测的原始输出。 */
    fun gitInstalledStatus(): String

    /** git 变更文件清单（porcelain -z 原样输出）。 */
    fun gitStatus(dir: String): String

    /** 单个变动文件的差异内容（按分组选择 `git diff` 的基准）。 */
    fun gitFileDiff(
        dir: String,
        path: String,
        kind: GitChangeKind,
    ): String

    /** 最近提交流水。 */
    fun gitLog(dir: String): String

    /** 顶行提交是否未推送：HEAD 不在任何远程分支时返回其短 hash，否则空串。 */
    fun gitUnpushedHead(dir: String): String

    /** 撤销未推送提交（`git reset --mixed <hash>^`）：分支退回，改动保留为工作区未提交更改。 */
    fun gitUndoCommit(
        dir: String,
        hash: String,
    ): String

    /** 单个提交的完整补丁（提交信息 + 逐文件 diff）。 */
    fun gitCommitDiff(
        dir: String,
        hash: String,
    ): String

    /** 仓库根目录（guest 绝对路径，末行 trim）。 */
    fun gitTopLevel(dir: String): String

    /** 受版本管理文件清单（`git ls-files -z` 原样输出，相对仓库根）。 */
    fun gitListFiles(dir: String): String

    /** 目录下一级子目录名清单（每行一个，已排序）；用于无受版本管理文件时展示工作区目录。 */
    fun listWorkspaceDirs(dir: String): String

    /** 内容搜索（`git grep -n -F -z` 原样输出，最多 300 条）。 */
    fun gitGrep(
        dir: String,
        keyword: String,
    ): String

    /** 拉取远端更新（`git pull --progress`，输出被管道接管时仍打印进度）。 */
    fun gitPull(
        dir: String,
        onLine: Consumer<String>?,
    ): String

    /** 查询 origin 远端地址；未配置时为空串。 */
    fun gitRemoteUrl(dir: String): String

    /** 添加 origin 远端（`git remote add`）并首次推送当前分支（`git push --progress -u origin HEAD`）。 */
    fun gitPushToRemote(
        dir: String,
        url: String,
        onLine: Consumer<String>?,
    ): String

    /** 推送本地提交到远端（`git push --progress`，输出被管道接管时仍打印进度）。 */
    fun gitPush(
        dir: String,
        onLine: Consumer<String>?,
    ): String

    /** 暂存单个文件（`git add -- <path>`）。 */
    fun stage(
        dir: String,
        path: String,
    ): String

    /** 暂存全部变动（`git add -A`）。 */
    fun stageAll(dir: String): String

    /** 取消暂存单个文件（`git restore --staged`，空仓库回退 `git rm --cached`）；重命名/复制带旧路径。 */
    fun unstage(
        dir: String,
        path: String,
        originPath: String? = null,
    ): String

    /** 取消暂存全部文件（`git restore --staged -- .`，空仓库回退 `git rm --cached`）。 */
    fun unstageAll(dir: String): String

    /** 放弃单个文件的未提交改动（未跟踪删除文件，其余恢复工作区）；重命名/复制带旧路径。 */
    fun discard(
        dir: String,
        path: String,
        kind: GitChangeKind,
        originPath: String? = null,
    ): String

    /** 批量回退勾选文件的未提交更改（按变更分组执行）。 */
    fun discardSelection(
        dir: String,
        changes: GitChanges,
        selectedPaths: Set<String>,
    ): String

    /** 重命名/移动已跟踪文件到同一仓库内的新相对路径（`git mv`）。 */
    fun renameFile(
        dir: String,
        path: String,
        newPath: String,
    ): String

    /** 删除已跟踪文件并暂存删除（`git rm -f -- <path>`）。 */
    fun deleteFile(
        dir: String,
        path: String,
    ): String

    /** 按勾选范围提交：先同步暂存区（add 勾选的未暂存/未跟踪、unstage 未勾选的已暂存）再提交。 */
    fun commitSelection(
        dir: String,
        message: String,
        changes: GitChanges,
        selectedPaths: Set<String>,
        onLine: Consumer<String>?,
    ): String

    /** 在项目目录初始化 Git 仓库（git init）。 */
    fun gitInit(
        dir: String,
        onLine: Consumer<String>?,
    ): String

    /** 克隆仓库到工作区。 */
    fun clone(
        dir: String,
        url: String,
        onLine: Consumer<String>?,
    ): String
}
