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

import android.content.Context
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.model.GitCommit
import cn.qqtheme.pocketenv.shared.model.GitOpsStatus
import cn.qqtheme.pocketenv.shared.state.ChangeSetMode
import cn.qqtheme.pocketenv.shared.state.DialogState

/** 项目台与终端页共用的 Git 弹窗构造：纯数据，事件处理由各 ViewModel 适配。 */
object GitDialogs {
    /** 未配置远端时的地址输入弹窗；确认后由调用方执行 `git remote add` 再推送。 */
    @JvmStatic
    fun remote(context: Context): DialogState.Form =
        DialogState.Form(
            context.getString(R.string.project_git_remote_title),
            context.getString(R.string.project_git_remote_message),
            listOf(DialogState.Field(context.getString(R.string.project_git_remote_label))),
            context.getString(R.string.project_git_remote_confirm),
        )

    /**
     * 变更情况弹窗：可勾选带状态文件树 + 提交/舍弃模式。
     *
     * <p>条目按路径去重（已暂存在前、未暂存次之、未跟踪最后），kind 取所属分组；
     * 已暂存默认勾选，未暂存/未跟踪默认不勾选；[draft] 预填上次未成功提交的信息；
     * 确认事件 [DialogEvent.ChangeSetConfirmed] 回传勾选 id、模式与信息文本。
     */
    @JvmStatic
    fun changeSet(
        context: Context,
        changes: GitChanges,
        draft: String,
    ): DialogState.ChangeSet {
        val entries = GitOpsStatus.commitOptions(changes)
        val stagedPaths = changes.staged.map { it.path }.toSet()
        return DialogState.ChangeSet(
            title = context.getString(R.string.terminal_git_changeset_title),
            entries =
                entries.map { entry ->
                    val kind =
                        when (entry) {
                            in changes.staged -> GitChangeKind.STAGED
                            in changes.unstaged -> GitChangeKind.UNSTAGED
                            else -> GitChangeKind.UNTRACKED
                        }
                    DialogState.ChangeEntry(entry.path, entry.status, kind)
                },
            initialSelected = entries.map { it.path }.filter { it in stagedPaths }.toSet(),
            initialMode = ChangeSetMode.COMMIT,
            textHint = context.getString(R.string.terminal_git_commit_hint),
            initialText = draft,
        )
    }

    /** 变更情况二次确认：提交为普通确认、舍弃为 danger 确认。 */
    @JvmStatic
    fun changeSetConfirm(
        context: Context,
        mode: ChangeSetMode,
        paths: List<String>,
    ): DialogState.Confirm =
        when (mode) {
            ChangeSetMode.COMMIT ->
                DialogState.Confirm(
                    title = context.getString(R.string.terminal_git_changeset_commit_title),
                    message = context.getString(R.string.terminal_git_changeset_commit_message, paths.size),
                    confirmLabel = context.getString(R.string.dialog_ok),
                    dismissLabel = context.getString(R.string.dialog_cancel),
                )
            ChangeSetMode.DISCARD ->
                DialogState.Confirm(
                    title = context.getString(R.string.terminal_git_changeset_discard_title),
                    message = context.getString(R.string.terminal_git_changeset_discard_message, paths.size),
                    confirmLabel = context.getString(R.string.terminal_git_discard),
                    dismissLabel = context.getString(R.string.dialog_cancel),
                    danger = true,
                )
        }

    /** 重命名表单：预填当前相对路径。 */
    @JvmStatic
    fun renameForm(
        context: Context,
        path: String,
    ): DialogState.Form =
        DialogState.Form(
            title = context.getString(R.string.terminal_git_rename_title),
            fields = listOf(DialogState.Field(context.getString(R.string.terminal_git_rename_label), path)),
            confirmLabel = context.getString(R.string.terminal_git_rename_confirm),
        )

    /** 删除条目二次确认（危险色）。 */
    @JvmStatic
    fun deleteConfirm(
        context: Context,
        path: String,
    ): DialogState.Confirm =
        DialogState.Confirm(
            context.getString(R.string.terminal_git_delete_title),
            context.getString(R.string.terminal_git_delete_message, path),
            context.getString(R.string.terminal_git_delete_confirm),
            danger = true,
            dismissLabel = context.getString(R.string.dialog_cancel),
        )

    /** 舍弃二次确认（危险色）。 */
    @JvmStatic
    fun discardConfirm(
        context: Context,
        path: String,
    ): DialogState.Confirm =
        DialogState.Confirm(
            context.getString(R.string.terminal_git_discard_title),
            context.getString(R.string.terminal_git_discard_message, path),
            context.getString(R.string.terminal_git_discard_confirm),
            danger = true,
            dismissLabel = context.getString(R.string.dialog_cancel),
        )

    /** 提交历史列表弹窗：时间用相对格式，图线前缀随条目带出供等宽渲染；顶行未推送提交带撤销入口。 */
    @JvmStatic
    fun logList(
        context: Context,
        commits: List<GitCommit>,
        undoableHash: String = "",
    ): DialogState.GitLogList =
        DialogState.GitLogList(
            title = context.getString(R.string.project_action_log),
            items =
                commits.map { commit ->
                    DialogState.GitLogItem(
                        hash = commit.shortHash,
                        subject = commit.subject,
                        meta =
                            if (commit.shortHash.isEmpty()) {
                                ""
                            } else {
                                commit.shortHash + " · " + relativeTime(context, commit.timestamp) + " · " + commit.author
                            },
                        graph = commit.graph,
                        refs = commit.refs,
                        undoable = undoableHash.isNotEmpty() && commit.shortHash == undoableHash,
                    )
                },
            emptyLabel = context.getString(R.string.project_log_empty),
            undoLabel = context.getString(R.string.project_git_undo),
        )

    /** 撤销顶行未推送提交的二次确认（危险色）：分支退回该提交之前，改动保留为工作区未提交更改。 */
    @JvmStatic
    fun undoHeadConfirm(
        context: Context,
        hash: String,
    ): DialogState.Confirm =
        DialogState.Confirm(
            title = context.getString(R.string.project_git_undo_title),
            message = context.getString(R.string.project_git_undo_message, hash),
            confirmLabel = context.getString(R.string.project_git_undo),
            danger = true,
            dismissLabel = context.getString(R.string.dialog_cancel),
        )

    /** 提交时间相对当下的展示（N秒/分钟/小时/天/年前）；按 App 内语言取资源，[now] 便于测试注入。 */
    @JvmStatic
    fun relativeTime(
        context: Context,
        epochSeconds: Long,
        now: Long = System.currentTimeMillis() / 1000,
    ): String {
        val diff = (now - epochSeconds).coerceAtLeast(0)
        val res = context.resources
        return when {
            diff < SECONDS_PER_MINUTE ->
                res.getQuantityString(R.plurals.git_time_seconds_ago, diff.toInt(), diff)
            diff < SECONDS_PER_HOUR ->
                res.getQuantityString(R.plurals.git_time_minutes_ago, (diff / SECONDS_PER_MINUTE).toInt(), diff / SECONDS_PER_MINUTE)
            diff < SECONDS_PER_DAY ->
                res.getQuantityString(R.plurals.git_time_hours_ago, (diff / SECONDS_PER_HOUR).toInt(), diff / SECONDS_PER_HOUR)
            diff < SECONDS_PER_YEAR ->
                res.getQuantityString(R.plurals.git_time_days_ago, (diff / SECONDS_PER_DAY).toInt(), diff / SECONDS_PER_DAY)
            else ->
                res.getQuantityString(R.plurals.git_time_years_ago, (diff / SECONDS_PER_YEAR).toInt(), diff / SECONDS_PER_YEAR)
        }
    }

    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3_600L
    private const val SECONDS_PER_DAY = 86_400L
    private const val SECONDS_PER_YEAR = 31_536_000L

    /** 提交补丁展示弹窗。 */
    @JvmStatic
    fun commitDiff(
        context: Context,
        hash: String,
        body: String,
    ): DialogState.Output =
        DialogState.Output(
            context.getString(R.string.project_log_detail_title, hash),
            body,
            true,
            diff = true,
        )

    /** 变动文件差异展示弹窗。 */
    @JvmStatic
    fun fileDiff(
        path: String,
        body: String,
    ): DialogState.Output = DialogState.Output(path, body, true, diff = true)
}
