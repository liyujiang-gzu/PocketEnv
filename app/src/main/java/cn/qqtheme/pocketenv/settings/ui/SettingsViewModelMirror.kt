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

import android.util.Log
import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.MirrorOption
import cn.qqtheme.pocketenv.shared.model.Mirrors
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.describe
import cn.qqtheme.pocketenv.shared.ui.label
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 设置页镜像源：apt/npm/pypi/go 源切换、源选择弹窗与当前源描述。按域拆自 SettingsViewModel（扩展函数），状态与弹窗基础设施仍在该类。

/** 切换软件源：后台执行切换脚本，完成后刷新状态。 */
fun SettingsViewModel.switchMirror(option: MirrorOption) {
    viewModelScope.launch {
        try {
            SnackbarManager.withLoading(context.getString(R.string.settings_switching)) {
                withContext(Dispatchers.IO) { repository.switchMirror(option) }
            }
            SnackbarManager.success(context.getString(R.string.settings_mirror_switched, option.label(context)))
        } catch (error: Exception) {
            Log.e("Settings", "mirror switch failed", error)
            SnackbarManager.error(context.getString(R.string.settings_mirror_switch_failed, error.message))
        }
        refreshStatus()
    }
}

internal fun SettingsViewModel.describeMirror(uri: String): String = Mirrors.APT.describe(context, uri)

/** 升级 LTS 发行版确认：危险样式弹窗，确认后把跨 LTS 升级命令交给终端执行。 */
fun SettingsViewModel.showDistroCrossUpgradeConfirm(onRunInTerminal: (String, String) -> Unit) {
    showDialog(
        DialogState.Confirm(
            context.getString(R.string.settings_distro_cross_upgrade_title),
            context.getString(R.string.settings_distro_cross_upgrade_message),
            context.getString(R.string.settings_distro_cross_upgrade_confirm),
            danger = true,
            dismissLabel = context.getString(R.string.dialog_cancel),
            warning = true,
        ),
    ) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            onRunInTerminal(context.getString(R.string.settings_distro_cross_upgrade), DistroActions.CROSS_VERSION_UPGRADE_COMMAND)
        }
    }
}
