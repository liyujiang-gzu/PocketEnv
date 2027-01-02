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

import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.runtime.storage.LocalBackup
import cn.qqtheme.pocketenv.runtime.storage.LocalBackupKind
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType
import cn.qqtheme.pocketenv.shared.util.ByteSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 项目工作台未持久化备份提示：进入工作台扫描应用专属备份目录，逐文件持久保存或确认删除。

private const val BACKUP_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss"

/**
 * 进入工作台时检查应用专属备份目录中尚未持久化的备份，存在则弹窗列出。
 *
 * <p>扫描在 IO 线程执行；若期间已有其他弹窗（如首次同意弹窗）打开则跳过，避免覆盖。
 */
fun ProjectViewModel.checkUnpersistedBackups() {
    if (backupCheckRunning || ui.dialog != null) return
    backupCheckRunning = true
    viewModelScope.launch {
        val backups =
            withContext(Dispatchers.IO) {
                runCatching { storage.listLocalBackups() }.getOrDefault(emptyList())
            }
        backupCheckRunning = false
        if (backups.isEmpty() || ui.dialog != null) return@launch
        showLocalBackupsDialog(backups)
    }
}

/** 展示未持久化备份列表：按时间降序，逐文件提供持久保存与删除。 */
private fun ProjectViewModel.showLocalBackupsDialog(backups: List<LocalBackup>) {
    if (backups.isEmpty()) {
        clearDialog()
        return
    }
    val timeFormat = SimpleDateFormat(BACKUP_TIME_PATTERN, Locale.getDefault())
    val items =
        backups.map { backup ->
            DialogState.LocalBackupItem(
                id = backup.name,
                name = backup.name,
                category = app.getString(kindLabelRes(backup.kind)),
                hash = app.getString(R.string.project_local_backup_hash, backup.hash),
                time = app.getString(R.string.project_local_backup_time, timeFormat.format(Date(backup.timestamp))),
                size = app.getString(R.string.project_local_backup_size, ByteSize.format(backup.size)),
            )
        }
    showDialog(
        DialogState.LocalBackups(
            title = app.getString(R.string.project_local_backups_title),
            message = app.getString(R.string.project_local_backups_message),
            items = items,
            saveLabel = app.getString(R.string.project_local_backup_save),
            deleteLabel = app.getString(R.string.project_local_backup_delete),
            dismissLabel = app.getString(R.string.project_local_backup_later),
        ),
    ) { event ->
        when (event) {
            is DialogEvent.LocalBackupSaveClicked -> persistLocalBackup(event.name, backups)
            is DialogEvent.LocalBackupDeleteClicked -> confirmDeleteLocalBackup(event.name, backups)
            else -> {}
        }
    }
}

private fun kindLabelRes(kind: LocalBackupKind): Int =
    when (kind) {
        LocalBackupKind.UBUNTU_ENV -> R.string.project_local_backup_kind_ubuntu
        LocalBackupKind.ROOTFS -> R.string.project_local_backup_kind_rootfs
        LocalBackupKind.PROJECT -> R.string.project_local_backup_kind_project
    }

/** 持久保存：导出归档与同名校验文件到公共 Download/backups，成功后删除应用内副本并刷新列表。 */
private fun ProjectViewModel.persistLocalBackup(
    name: String,
    backups: List<LocalBackup>,
) {
    if (backupActionRunning) return
    backupActionRunning = true
    viewModelScope.launch {
        val ok =
            withContext(Dispatchers.IO) {
                runCatching { storage.persistLocalBackup(name) }.getOrDefault(false)
            }
        backupActionRunning = false
        if (ok) {
            emitSnack(app.getString(R.string.project_local_backup_saved, name), SnackbarType.SUCCESS)
            if (ui.dialog is DialogState.LocalBackups) refreshLocalBackupsDialog()
        } else {
            emitSnack(app.getString(R.string.project_local_backup_save_failed, name), SnackbarType.ERROR)
            if (ui.dialog is DialogState.LocalBackups) showLocalBackupsDialog(backups)
        }
    }
}

/** 删除前二次确认；取消时回到备份列表，确认后删除并刷新。 */
private fun ProjectViewModel.confirmDeleteLocalBackup(
    name: String,
    backups: List<LocalBackup>,
) {
    showDialog(
        DialogState.Confirm(
            title = app.getString(R.string.project_local_backup_delete_title),
            message = app.getString(R.string.project_local_backup_delete_message, name),
            confirmLabel = app.getString(R.string.project_local_backup_delete_confirm),
            danger = true,
            dismissLabel = app.getString(R.string.dialog_cancel),
        ),
    ) { event ->
        when (event) {
            is DialogEvent.ConfirmPressed -> {
                clearDialog()
                deleteLocalBackup(name)
            }
            is DialogEvent.Dismiss -> showLocalBackupsDialog(backups)
            else -> {}
        }
    }
}

private fun ProjectViewModel.deleteLocalBackup(name: String) {
    if (backupActionRunning) return
    backupActionRunning = true
    viewModelScope.launch {
        val ok =
            withContext(Dispatchers.IO) {
                runCatching { storage.deleteLocalBackup(name) }.getOrDefault(false)
            }
        backupActionRunning = false
        if (ok) {
            emitSnack(app.getString(R.string.project_local_backup_deleted, name), SnackbarType.SUCCESS)
        } else {
            emitSnack(app.getString(R.string.project_local_backup_delete_failed, name), SnackbarType.ERROR)
        }
        refreshLocalBackupsDialog()
    }
}

/** 操作后重新扫描应用内备份并刷新弹窗；全部处理完则关闭弹窗。 */
private fun ProjectViewModel.refreshLocalBackupsDialog() {
    viewModelScope.launch {
        val remaining =
            withContext(Dispatchers.IO) {
                runCatching { storage.listLocalBackups() }.getOrDefault(emptyList())
            }
        if (remaining.isEmpty()) clearDialog() else showLocalBackupsDialog(remaining)
    }
}
