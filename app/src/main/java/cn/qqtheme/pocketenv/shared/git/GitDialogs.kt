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
import cn.qqtheme.pocketenv.shared.state.toLogItem
import cn.qqtheme.pocketenv.shared.ui.components.gitRemoteDialog

/** 项目台与终端页共用的 Git 弹窗构造：纯数据，事件处理由各 ViewModel 适配。 */
object GitDialogs {
    /** 未配置远端时的地址输入弹窗。 */
    @JvmStatic
    fun remote(context: Context): DialogState.Form = gitRemoteDialog(context)

    /**
     * 变更情况弹窗：可勾选带状态文件树 + 提交/回退模式。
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

    /** 变更情况二次确认：提交为普通确认、回退为 danger 确认。 */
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

    /** 回退二次确认（危险色）。 */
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

    /** 提交历史列表弹窗。 */
    @JvmStatic
    fun logList(
        context: Context,
        commits: List<GitCommit>,
    ): DialogState.GitLogList =
        DialogState.GitLogList(
            title = context.getString(R.string.project_action_log),
            items = commits.map { it.toLogItem() },
            emptyLabel = context.getString(R.string.project_log_empty),
        )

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
