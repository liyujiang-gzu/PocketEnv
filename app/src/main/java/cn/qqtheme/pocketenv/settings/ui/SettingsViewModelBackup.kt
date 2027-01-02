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
package cn.qqtheme.pocketenv.settings.ui

import android.content.Context
import android.net.Uri
import android.text.format.Formatter
import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.runtime.storage.ExportedBackup
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.runtime.storage.StorageSpace
import cn.qqtheme.pocketenv.settings.repository.RestoreCopy
import cn.qqtheme.pocketenv.settings.repository.SettingsRepository
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 设置页备份/恢复/重置：备份归档导出、从系统选择器恢复、环境重置确认链。按域拆自 SettingsViewModel（扩展函数），状态与弹窗基础设施仍在该类。

/** 备份恢复：复制归档到 guest 可见目录并复制同名校验文件；委托 [SettingsRepository]，调用方在 IO 调度器内调用。 */
fun SettingsViewModel.copyRestoreArchive(
    uri: Uri,
    name: String,
    checksumUri: Uri? = null,
): java.io.File = repository.copyRestoreArchive(uri, name, checksumUri)

/** 恢复命令：仅恢复成功时清理宿主机副本与校验旁文件。 */
fun SettingsViewModel.restoreCommand(guestPath: String): String = repository.restoreCommand(guestPath)

/** 进入设置页时扫描待恢复副本；有副本则弹窗列出，无副本或读取失败不打断页面。 */
fun SettingsViewModel.checkPendingRestoreCopies(onRestore: (File) -> Unit) {
    viewModelScope.launch {
        val copies =
            withContext(Dispatchers.IO) {
                runCatching { repository.listRestoreCopies() }.getOrDefault(emptyList())
            }
        if (copies.isEmpty() || ui.dialog != null) return@launch
        showRestoreCopies(copies, onRestore)
    }
}

/** 展示待恢复副本列表；逐项提供重新恢复与删除，稍后处理即关闭弹窗。 */
private fun SettingsViewModel.showRestoreCopies(
    copies: List<RestoreCopy>,
    onRestore: (File) -> Unit,
) {
    val timeFormat = SimpleDateFormat(RESTORE_TIME_PATTERN, Locale.getDefault())
    val items =
        copies.map { copy ->
            DialogState.RestoreCopyItem(
                name = copy.name,
                sha256 = copy.sha256.orEmpty(),
                size = Formatter.formatFileSize(context, copy.size),
                modifiedAt = timeFormat.format(Date(copy.modifiedAt)),
            )
        }
    showDialog(
        DialogState.RestoreCopies(
            title = context.getString(R.string.settings_restore_copies_title),
            message = context.getString(R.string.settings_restore_copies_message),
            items = items,
            restoreLabel = context.getString(R.string.settings_restore_copies_restore),
            deleteLabel = context.getString(R.string.settings_restore_copies_delete),
            dismissLabel = context.getString(R.string.settings_restore_copies_later),
        ),
    ) { event ->
        when (event) {
            is DialogEvent.RestoreCopyRestoreClicked -> confirmRestoreCopy(event.name, onRestore)
            is DialogEvent.RestoreCopyDeleteClicked -> confirmDeleteRestoreCopy(event.name, onRestore)
            else -> Unit
        }
    }
}

/** 复用现有副本重新恢复：保留覆盖风险确认，确认后回调宿主停止 SSH 并进入终端执行恢复。 */
private fun SettingsViewModel.confirmRestoreCopy(
    name: String,
    onRestore: (File) -> Unit,
) {
    if (!SettingsRepository.isRestoreArchiveName(name)) return
    showDialog(
        DialogState.Confirm(
            context.getString(R.string.settings_restore_title),
            context.getString(R.string.settings_restore_message, name),
            context.getString(R.string.settings_restore_confirm),
            false,
            context.getString(R.string.dialog_cancel),
        ),
    ) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            onRestore(File(StorageBridge(context).restoreDir, name))
        }
    }
}

/** 删除副本需二次确认；成功后提示并刷新剩余列表，失败保留文件并提示错误。 */
private fun SettingsViewModel.confirmDeleteRestoreCopy(
    name: String,
    onRestore: (File) -> Unit,
) {
    if (!SettingsRepository.isRestoreArchiveName(name)) return
    showDialog(
        DialogState.Confirm(
            context.getString(R.string.settings_restore_copy_delete_title),
            context.getString(R.string.settings_restore_copy_delete_message, name),
            context.getString(R.string.settings_restore_copy_delete_confirm),
            danger = true,
            dismissLabel = context.getString(R.string.dialog_cancel),
        ),
    ) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            deleteRestoreCopy(name, onRestore)
        }
    }
}

private fun SettingsViewModel.deleteRestoreCopy(
    name: String,
    onRestore: (File) -> Unit,
) {
    viewModelScope.launch {
        val (deleted, remaining) =
            withContext(Dispatchers.IO) {
                val removed = runCatching { repository.deleteRestoreCopy(name) }.getOrDefault(false)
                val left = runCatching { repository.listRestoreCopies() }.getOrDefault(emptyList())
                removed to left
            }
        if (deleted) {
            SnackbarManager.success(context.getString(R.string.settings_restore_copy_deleted))
        } else {
            SnackbarManager.error(context.getString(R.string.settings_restore_copy_delete_failed))
        }
        if (remaining.isEmpty()) {
            clearDialog()
        } else {
            showRestoreCopies(remaining, onRestore)
        }
    }
}

private const val RESTORE_TIME_PATTERN = "yyyy-MM-dd HH:mm"

/** 公共备份目录里的恢复列表弹窗：按时间降序展示文件名、hash、时间、大小，单选要恢复的文件；首项可走系统文件选择器。 */
fun SettingsViewModel.showRestoreList(
    backups: List<ExportedBackup>,
    onPick: (ExportedBackup) -> Unit,
    onPickSystem: () -> Unit = {},
) {
    val timeFormat = SimpleDateFormat(RESTORE_TIME_PATTERN, Locale.getDefault())
    val missing = context.getString(R.string.settings_restore_copy_sha_missing)
    val items =
        backups.map { backup ->
            DialogState.RestoreBackupItem(
                name = backup.name,
                hash =
                    context.getString(
                        R.string.settings_restore_copy_sha256,
                        if (backup.hash == StorageBridge.HASH_MISSING) missing else backup.hash,
                    ),
                time = context.getString(R.string.settings_restore_copy_time, timeFormat.format(Date(backup.timestamp))),
                size = context.getString(R.string.settings_restore_copy_size, Formatter.formatFileSize(context, backup.size)),
            )
        }
    showDialog(
        DialogState.RestoreBackups(
            title = context.getString(R.string.settings_restore_choose_title),
            items = items,
            confirmLabel = context.getString(R.string.settings_restore_confirm),
            pickerLabel = context.getString(R.string.settings_restore_pick_system),
        ),
    ) { event ->
        if (event is DialogEvent.RestoreBackupPicked) {
            clearDialog()
            if (event.index == 0) {
                onPickSystem()
            } else {
                backups.getOrNull(event.index - 1)?.let(onPick)
            }
        }
    }
}

/** 备份确认：弹窗先显示，再异步补上宿主外置存储可用/总空间，确认后把备份命令交给宿主终端执行。 */
fun SettingsViewModel.showBackupConfirm(onRunInTerminal: (String, String) -> Unit) {
    val message = context.getString(R.string.settings_backup_confirm_message)
    showDialog(
        DialogState.Confirm(
            context.getString(R.string.settings_backup_title),
            message,
            context.getString(R.string.settings_backup_confirm_label),
            false,
            context.getString(R.string.dialog_cancel),
        ),
    ) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            onRunInTerminal(context.getString(R.string.settings_backup_action), "ubox-backup")
        }
    }
    // 外置存储空间读取涉及 statfs/binder 同步调用：弹窗显示后再到 IO 线程补全，不阻塞弹窗
    viewModelScope.launch {
        val space =
            withContext(Dispatchers.IO) {
                StorageBridge.externalSpace(context, context.getExternalFilesDir(null))
            }
        appendConfirmMessage(message, "\n\n" + backupStorageMessage(context, space))
    }
}

/** 备份确认弹窗中的外置存储可用/总空间文案；[space] 由调用方在 IO 线程取得，此处纯字符串拼接便于测试。 */
internal fun backupStorageMessage(
    context: Context,
    space: StorageSpace,
): String =
    if (space.available) {
        context.getString(
            R.string.settings_backup_confirm_storage,
            Formatter.formatFileSize(context, space.free),
            Formatter.formatFileSize(context, space.total),
        )
    } else {
        context.getString(R.string.settings_backup_storage_unavailable)
    }

/** 恢复确认；确认后复制归档，成功后回调宿主停止 SSH 并进入恢复终端。 */
fun SettingsViewModel.confirmRestore(
    uri: Uri,
    name: String,
    checksumUri: Uri? = null,
    onRestore: (File) -> Unit,
) {
    showDialog(
        DialogState.Confirm(
            context.getString(R.string.settings_restore_title),
            context.getString(R.string.settings_restore_message, name),
            context.getString(R.string.settings_restore_confirm),
            false,
            context.getString(R.string.dialog_cancel),
        ),
    ) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            copyAndRestore(uri, name, checksumUri, onRestore)
        }
    }
}

/** 兼容旧调用：无独立校验文件 Uri。 */
fun SettingsViewModel.confirmRestore(
    uri: Uri,
    name: String,
    onRestore: (File) -> Unit,
) = confirmRestore(uri, name, null, onRestore)

/** 把归档复制到 guest 可见目录：忙态 → 复制 → 成功回调 / 失败提示。 */
internal fun SettingsViewModel.copyAndRestore(
    uri: Uri,
    name: String,
    checksumUri: Uri? = null,
    onRestore: (File) -> Unit,
) {
    val external = context.getExternalFilesDir(null)
    if (external == null) {
        SnackbarManager.warning(context.getString(R.string.settings_restore_no_storage))
        return
    }
    showDialog(
        DialogState.Output(
            context.getString(R.string.settings_restore_preparing),
            context.getString(R.string.settings_restore_copying) + "\n\n" + context.getString(R.string.settings_restore_copy_hint),
            false,
            true,
        ),
    )
    viewModelScope.launch {
        try {
            val archive = withContext(Dispatchers.IO) { copyRestoreArchive(uri, name, checksumUri) }
            clearDialog()
            onRestore(archive)
        } catch (error: Exception) {
            clearDialog()
            SnackbarManager.error(context.getString(R.string.settings_restore_copy_failed, error.message))
        }
    }
}

/** 重置链：备份检查 → rootfs 归档检查/下载 → 两次确认。 */
fun SettingsViewModel.confirmReset(onReset: () -> Unit) {
    viewModelScope.launch {
        val hasBackup = withContext(Dispatchers.IO) { runCatching { repository.hasIncrementalBackup() }.getOrDefault(false) }
        if (hasBackup) {
            checkRootfsArchive(onReset)
            return@launch
        }
        showDialog(
            DialogState.Confirm(
                context.getString(R.string.settings_reset_no_backup_title),
                context.getString(R.string.settings_reset_no_backup_message),
                context.getString(R.string.settings_reset_no_backup_confirm),
                true,
                context.getString(R.string.dialog_cancel),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                checkRootfsArchive(onReset)
            }
        }
    }
}

/** rootfs 归档缺失时先提示下载；下载成功后重新检查。 */
private fun SettingsViewModel.checkRootfsArchive(onReset: () -> Unit) {
    viewModelScope.launch {
        val exists = withContext(Dispatchers.IO) { runCatching { repository.rootfsArchiveExists() }.getOrDefault(false) }
        if (exists) {
            confirmResetEnvironment(onReset)
            return@launch
        }
        showDialog(
            DialogState.Confirm(
                context.getString(R.string.settings_reset_no_rootfs_title),
                context.getString(R.string.settings_reset_no_rootfs_message),
                context.getString(R.string.settings_reset_no_rootfs_download),
                false,
                context.getString(R.string.dialog_cancel),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                downloadRootfsArchive(onReset)
            }
        }
    }
}

/** 复用首次安装的下载器；成功后导出到 Download/backups 并回到确认链。 */
private fun SettingsViewModel.downloadRootfsArchive(onReset: () -> Unit) {
    showDialog(
        DialogState.Output(
            context.getString(R.string.settings_reset_no_rootfs_title),
            context.getString(R.string.settings_reset_downloading),
            false,
            true,
        ),
    )
    viewModelScope.launch {
        try {
            val result =
                withContext(Dispatchers.IO) {
                    repository.downloadRootfsArchive(
                        cn.qqtheme.pocketenv.runtime.container.RootfsDownloader.Progress { done, total ->
                            postDownloadProgress(done, total)
                        },
                    )
                }
            clearDialog()
            if (result.exported) {
                SnackbarManager.success(context.getString(R.string.settings_reset_download_done))
            } else {
                SnackbarManager.warning(context.getString(R.string.settings_reset_download_warn))
            }
            checkRootfsArchive(onReset)
        } catch (error: Exception) {
            clearDialog()
            SnackbarManager.error(context.getString(R.string.settings_reset_download_failed, error.message ?: error.toString()))
        }
    }
}

/** 重置不可恢复：先普通确认，再风险确认，第二次确认后才回调宿主结束页面。 */
private fun SettingsViewModel.confirmResetEnvironment(onReset: () -> Unit) {
    showDialog(
        DialogState.Confirm(
            context.getString(R.string.settings_row_reset),
            context.getString(R.string.settings_reset_message),
            context.getString(R.string.settings_reset_positive),
            true,
            context.getString(R.string.dialog_cancel),
        ),
    ) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            confirmResetAgain(onReset)
        }
    }
}

private fun SettingsViewModel.confirmResetAgain(onReset: () -> Unit) {
    showDialog(
        DialogState.Confirm(
            context.getString(R.string.settings_reset_risk_title),
            context.getString(R.string.settings_reset_risk_message),
            context.getString(R.string.settings_reset_confirm),
            true,
            context.getString(R.string.dialog_cancel),
        ),
    ) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            onReset()
        }
    }
}
