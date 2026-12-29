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

import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.BuildConfig
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.UpdateMeta
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.UpdateDialog
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.util.UpdateSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 更新源枚举，决定有新版本时跳转哪个平台的发布页。 */
private enum class UpdateSource { GITEE, GITHUB }

// 设置页更新检查与平台选择：版本检查弹窗、发布平台选择、电池优化提醒。按域拆自 SettingsViewModel（扩展函数），状态与弹窗基础设施仍在该类。

/** 拉取版本元数据（后台）；成功后回调 JSON 文本，失败提示并清空忙态。 */
fun SettingsViewModel.checkUpdate(
    metaUrl: String,
    onFetched: (String) -> Unit,
) {
    viewModelScope.launch {
        try {
            val json =
                SnackbarManager.withLoading(context.getString(R.string.settings_checking_update)) {
                    withContext(Dispatchers.IO) { repository.fetchUpdateMetaText(metaUrl) }
                }
            onFetched(json)
        } catch (error: Exception) {
            SnackbarManager.error(context.getString(R.string.settings_check_update_failed, error.message))
        }
    }
}

/**
 * 关于页静默检查更新：后台拉取默认源元数据，有新版本只置红点标记，不弹窗、失败不提示。
 * 已标记有新版本时直接复用，避免每次进页重复请求。
 */
fun SettingsViewModel.silentCheckUpdate() {
    if (ui.updateAvailable) return
    viewModelScope.launch {
        val available =
            try {
                val json = withContext(Dispatchers.IO) { repository.fetchUpdateMetaText(UpdateSupport.META_URL_GITEE) }
                UpdateSupport.parse(json).isNewer(BuildConfig.VERSION_CODE)
            } catch (error: Exception) {
                // 静默检查失败不打扰用户，下次进入关于页再试
                return@launch
            }
        ui.updateAvailable = available
    }
}

/**
 * 平台二选一弹窗（反馈/源码/更新源）：非更新源走 [onOpenUrl]，更新源走 [checkUpdate] 链。
 * [onOpenUrl] 是 Activity 特意的 startActivity 注入（VM 无 Context 启动能力）。
 */
fun SettingsViewModel.showPlatformPicker(
    titleRes: Int,
    confirmRes: Int,
    gitee: String,
    github: String,
    onOpenUrl: (String) -> Unit,
) {
    showDialog(
        DialogState.Choose(
            context.getString(titleRes),
            platformLabels().toList(),
            0,
            context.getString(confirmRes),
        ),
    ) { event ->
        if (event is DialogEvent.Picked) {
            clearDialog()
            val which = event.index
            if (titleRes == R.string.settings_pick_update_source) {
                checkUpdate(if (which == 1) github else gitee) { json ->
                    handleUpdateChecked(
                        json,
                        if (which == 1) UpdateSource.GITHUB else UpdateSource.GITEE,
                        onOpenUrl,
                    )
                }
            } else {
                onOpenUrl(if (which == 1) github else gitee)
            }
        }
    }
}

/** 「Gitee（推荐）/ GitHub」二选一弹窗共用的候选标签。 */
private fun SettingsViewModel.platformLabels(): Array<String> = arrayOf(context.getString(R.string.platform_gitee), context.getString(R.string.platform_github))

/** 更新元数据回主线程处理：无新版本提示已是最新，有则弹窗。 */
private fun SettingsViewModel.handleUpdateChecked(
    json: String,
    source: UpdateSource,
    onOpenUrl: (String) -> Unit,
) {
    try {
        val meta = UpdateSupport.parse(json)
        if (!meta.isNewer(BuildConfig.VERSION_CODE)) {
            SnackbarManager.info(context.getString(R.string.settings_already_latest, BuildConfig.VERSION_NAME))
            return
        }
        showUpdateDialog(meta, source, onOpenUrl)
    } catch (error: Exception) {
        SnackbarManager.error(context.getString(R.string.settings_parse_update_failed, error.message))
    }
}

/** 弹窗展示新版本与更新说明，确认后经 [onOpenUrl] 跳转所选平台的发布页。 */
private fun SettingsViewModel.showUpdateDialog(
    meta: UpdateMeta,
    source: UpdateSource,
    onOpenUrl: (String) -> Unit,
) {
    val url = if (source == UpdateSource.GITHUB) meta.releaseUrlGitHub() else meta.releaseUrlGitee()
    showDialog(
        UpdateDialog.create(context, meta, BuildConfig.VERSION_NAME),
    ) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            onOpenUrl(url)
        }
    }
}

/** 锁屏/Doze 会挂起网络：未忽略电池优化时提示，返回是否已弹窗。 */
fun SettingsViewModel.maybeShowBatteryWarning(
    shouldShow: Boolean,
    onRequestBattery: () -> Unit,
): Boolean {
    if (!shouldShow) return false
    showDialog(
        DialogState.Confirm(
            context.getString(R.string.settings_battery_warn_title),
            context.getString(R.string.settings_battery_warn_message),
            context.getString(R.string.settings_battery_warn_go),
            false,
            context.getString(R.string.settings_battery_warn_later),
        ),
    ) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            onRequestBattery()
        }
    }
    return true
}
