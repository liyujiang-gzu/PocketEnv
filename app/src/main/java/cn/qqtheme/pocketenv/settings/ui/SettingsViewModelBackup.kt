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

import android.net.Uri
import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.settings.repository.SettingsRepository
import cn.qqtheme.pocketenv.shared.snackbar.Snack
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// 设置页备份/恢复/重置：备份归档导出、从系统选择器恢复、环境重置确认链。按域拆自 SettingsViewModel（扩展函数），状态与弹窗基础设施仍在该类。

/** 备份恢复：复制归档到 guest 可见目录并复制同名校验文件；委托 [SettingsRepository]，调用方在 IO 调度器内调用。 */
fun SettingsViewModel.copyRestoreArchive(
    uri: Uri,
    name: String,
): java.io.File = repository.copyRestoreArchive(uri, name)

/** 备份确认；确认后把备份命令交给宿主终端执行。 */
fun SettingsViewModel.showBackupConfirm(onRunInTerminal: (String, String) -> Unit) {
    showDialog(
        DialogState.Confirm(
            context.getString(R.string.settings_backup_title),
            context.getString(R.string.settings_backup_confirm_message),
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
}

/** 恢复确认；确认后复制归档，成功后回调宿主停止 SSH 并进入恢复终端。 */
fun SettingsViewModel.confirmRestore(
    uri: Uri,
    name: String,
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
            copyAndRestore(uri, name, onRestore)
        }
    }
}

/** 把归档复制到 guest 可见目录：忙态 → 复制 → 成功回调 / 失败提示。 */
internal fun SettingsViewModel.copyAndRestore(
    uri: Uri,
    name: String,
    onRestore: (File) -> Unit,
) {
    val external = context.getExternalFilesDir(null)
    if (external == null) {
        snackStream.emit(Snack(context.getString(R.string.settings_restore_no_storage), true))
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
            val archive = withContext(Dispatchers.IO) { copyRestoreArchive(uri, name) }
            clearDialog()
            onRestore(archive)
        } catch (error: Exception) {
            clearDialog()
            snackStream.emit(Snack(context.getString(R.string.settings_restore_copy_failed, error.message), true))
        }
    }
}

/** 重置不可恢复：先普通确认，再风险确认，第二次确认后才回调宿主结束页面。 */
fun SettingsViewModel.confirmReset(onReset: () -> Unit) {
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
