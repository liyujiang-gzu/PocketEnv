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
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.model.GitCommit
import cn.qqtheme.pocketenv.shared.model.GitOpsStatus
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.state.toLogItem
import cn.qqtheme.pocketenv.shared.ui.components.gitRemoteDialog

/** 项目台与终端页共用的 Git 弹窗构造：纯数据，事件处理由各 ViewModel 适配。 */
object GitDialogs {
    /** 未配置远端时的地址输入弹窗。 */
    @JvmStatic
    fun remote(context: Context): DialogState.Form = gitRemoteDialog(context)

    /**
     * 提交弹窗：勾选变更文件 + 提交信息。
     *
     * <p>文件按路径去重展示（已暂存在前、未暂存次之、未跟踪最后）；已暂存默认勾选，
     * 未暂存/未跟踪默认不勾选；[draft] 预填上次未成功提交的信息。选项 id 即文件路径
     * （展示文本可独立演化），确认事件
     * [cn.qqtheme.pocketenv.shared.state.DialogEvent.ChecklistConfirmed] 回传勾选 id 与信息文本。
     */
    @JvmStatic
    fun commitSelection(
        context: Context,
        changes: GitChanges,
        draft: String,
    ): DialogState.Checklist {
        val entries = GitOpsStatus.commitOptions(changes)
        val stagedPaths = changes.staged.map { it.path }.toSet()
        return DialogState.Checklist(
            title = context.getString(R.string.terminal_git_commit_title),
            options = entries.map { DialogState.Choice(it.path, it.path) },
            initialSelected =
                entries
                    .withIndex()
                    .filter { it.value.path in stagedPaths }
                    .map { it.index }
                    .toSet(),
            textHint = context.getString(R.string.terminal_git_commit_hint),
            initialText = draft,
            confirmLabel = context.getString(R.string.terminal_git_commit_confirm),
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

    /** 放弃更改二次确认（危险色）。 */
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
