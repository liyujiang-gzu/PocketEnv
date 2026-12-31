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

import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitRenameError
import cn.qqtheme.pocketenv.shared.state.ChangeSetMode
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager

// 终端页弹窗：事件路由（onDialogEvent）、按事件类型的 handler 与 clearDialog。按域拆自 TerminalViewModel（扩展函数）。

/** 变更情况 diff 快照：diff 请求时记下，diff 关闭后重建弹窗（勾选/模式/草稿不丢）。 */
internal data class ChangeSetSnapshot(
    val dir: String,
    val selected: Set<String>,
    val mode: ChangeSetMode,
    val text: String,
)

/** 弹窗事件入口：只做路由，具体处理按事件类型拆到对应 handler。 */
fun TerminalViewModel.onDialogEvent(event: DialogEvent) {
    when (event) {
        DialogEvent.Dismiss -> handleDismiss()
        is DialogEvent.ConfirmPressed -> handleConfirmPressed(intent)
        is DialogEvent.GitLogItemClicked -> showGitCommitDiff(event.hash)
        is DialogEvent.GitLogUndoClicked -> showUndoHeadConfirm(event.hash)
        is DialogEvent.ChangeSetConfirmed -> handleChangeSetConfirmed(intent, event)
        is DialogEvent.ChangeSetDiffRequested -> handleChangeSetDiffRequested(event)
        is DialogEvent.FormConfirmed -> handleFormConfirmed(intent, event)
        is DialogEvent.Picked -> handlePicked(intent, event)
        // 终端页不使用 MultiSelect/Consent 变体；防御性关闭
        else -> clearDialog()
    }
}

/** 关闭事件：diff 弹窗关闭按快照重建变更弹窗；二次确认取消回到变更弹窗；其余直接关闭。 */
private fun TerminalViewModel.handleDismiss() {
    val snapshot = pendingChangeSet
    val action = intent
    pendingChangeSet = null
    when {
        // diff 弹窗关闭：按快照重建变更情况弹窗（回到勾选现场）
        snapshot != null && uiState.value.dialog is DialogState.Output -> showGitChangesWith(snapshot)
        // 二次确认取消：回到变更情况弹窗，勾选与消息草稿不丢
        action is DialogIntent.ChangeSetAction ->
            showGitChangesWith(ChangeSetSnapshot(action.dir, action.ids.toSet(), action.mode, action.text))
        else -> clearDialog()
    }
}

/** 确认按钮：按当前 [DialogIntent] 执行宿主事件或变更操作；未识别的 intent 直接关闭弹窗。 */
private fun TerminalViewModel.handleConfirmPressed(pending: DialogIntent?) {
    when (pending) {
        is DialogIntent.StopSession -> closeWith(TerminalHostEvent.StopSession(pending.index))

        DialogIntent.Exit -> closeWith(TerminalHostEvent.ExitRequested)

        DialogIntent.Restart -> closeWith(TerminalHostEvent.RestartRequested)

        is DialogIntent.InstallApk -> closeWith(TerminalHostEvent.InstallApk(pending.path))

        is DialogIntent.OpenLink -> closeWith(TerminalHostEvent.OpenLink(pending.url))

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
}

/** 关闭弹窗并通知宿主执行对应动作。 */
private fun TerminalViewModel.closeWith(event: TerminalHostEvent) {
    clearDialog()
    emitHostEvent(event)
}

/** 变更弹窗确认：按当前 intent 的目录执行提交或回退；无对应 intent 时关闭。 */
private fun TerminalViewModel.handleChangeSetConfirmed(
    pending: DialogIntent?,
    event: DialogEvent.ChangeSetConfirmed,
) {
    when (pending) {
        is DialogIntent.ChangeSetOpen -> confirmChangeSet(pending.dir, event)

        else -> clearDialog()
    }
}

/** 变更弹窗内点击文件看差异：记录快照，diff 关闭后据此重建变更弹窗。 */
private fun TerminalViewModel.handleChangeSetDiffRequested(event: DialogEvent.ChangeSetDiffRequested) {
    val pending = intent
    if (pending is DialogIntent.ChangeSetOpen) {
        pendingChangeSet =
            ChangeSetSnapshot(pending.dir, event.selected.toSet(), event.mode, event.text)
        showGitDiff(pending.dir, event.id, event.kind, onlyIfChangeSet = true)
    }
}

/** 表单确认：推送远端校验地址后执行推送；重命名校验目标名后执行 `git mv`；失败保留弹窗只提示。 */
private fun TerminalViewModel.handleFormConfirmed(
    pending: DialogIntent?,
    event: DialogEvent.FormConfirmed,
) {
    when (pending) {
        is DialogIntent.PushRemote -> handlePushRemoteConfirmed(pending, event)

        is DialogIntent.RenameFile -> handleRenameConfirmed(pending, event)

        else -> clearDialog()
    }
}

/** 推送远端表单确认：地址为空时提示并保留弹窗；否则关闭弹窗执行推送。 */
private fun TerminalViewModel.handlePushRemoteConfirmed(
    pending: DialogIntent.PushRemote,
    event: DialogEvent.FormConfirmed,
) {
    val url =
        event.values
            .firstOrNull()
            ?.trim()
            .orEmpty()
    if (url.isEmpty()) {
        // 校验失败保留弹窗（与原生一致），只投递提示
        SnackbarManager.warning(app.getString(R.string.project_git_remote_need_url))
        return
    }
    clearDialog()
    runGitCommand(app.getString(R.string.project_action_push_started)) { onLine ->
        git.pushToRemote(pending.dir, url, onLine)
    }
}

/** 重命名表单确认：目标名非法或未变化时提示并保留弹窗；合法时关闭弹窗执行 `git mv`。 */
private fun TerminalViewModel.handleRenameConfirmed(
    pending: DialogIntent.RenameFile,
    event: DialogEvent.FormConfirmed,
) {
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

/** 选择类事件：导出格式选择后通知宿主打包；未识别的 intent 直接关闭。 */
private fun TerminalViewModel.handlePicked(
    pending: DialogIntent?,
    event: DialogEvent.Picked,
) {
    when (pending) {
        is DialogIntent.PickDistFormat -> closeWith(TerminalHostEvent.ExportDist(pending.dir, zip = event.index == 1))

        else -> clearDialog()
    }
}

/** 关闭当前弹窗并清空动作上下文。 */
internal fun TerminalViewModel.clearDialog() {
    intent = null
    uiState.value = uiState.value.copy(dialog = null)
}
