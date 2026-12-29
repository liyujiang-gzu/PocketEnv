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

import android.annotation.SuppressLint
import android.content.Intent
import android.provider.Settings
import androidx.core.net.toUri
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.InstallFlowApi
import cn.qqtheme.pocketenv.host.AppHost
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.InstallCallbacks
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.util.AndroidCompat

/** 安装向导回调适配：把 [InstallCallbacks] 转发给安装流程与宿主，隔离权限/弹窗副作用。 */
class InstallHandlers(
    private val host: AppHost,
    private val installFlow: InstallFlowApi,
) : InstallCallbacks {
    override fun onStartInstall(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) = installFlow.onStartInstall(sourceIndex, customUrl, customSha256)

    override fun onCancelInstall() = installFlow.onCancelInstall()

    override fun showCancelConfirm() = installFlow.onCancelInstall()

    override fun onRetryInstall() = installFlow.onRetryInstall()

    override fun onAptSourceSelected(mirrorId: String) = installFlow.onAptSourceSelected(mirrorId)

    override fun onInstallTools() = installFlow.onInstallTools()

    override fun onSkipTools() = installFlow.onSkipTools()

    override fun onChangeAptSource() = installFlow.onChangeAptSource()

    override fun onRequestNotification() {
        if (AndroidCompat.requestNotificationPermission(host.activity, NOTIFICATION_REQUEST_CODE)) return
        installFlow.refreshPermissions()
    }

    @SuppressLint("BatteryLife")
    override fun onRequestBattery() {
        try {
            host.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    .setData("package:${host.activity.packageName}".toUri()),
            )
        } catch (error: Exception) {
            SnackbarManager.error(host.activity.getString(R.string.project_permissions_open_failed))
        }
    }

    override fun onGrantUbuntu() = installFlow.onGrantUbuntu()

    override fun onContinuePermissions() = installFlow.onContinuePermissions()

    override fun onPickAgent(agentId: String?) = installFlow.onPickAgent(agentId)

    override fun onToggleNode() = installFlow.onToggleNode()

    override fun onTogglePython() = installFlow.onTogglePython()

    override fun onInstallEnvBundle() = installFlow.onInstallEnvBundle()

    override fun onSkipEnvBundle() = installFlow.onSkipEnvBundle()

    override fun onDialogEvent(event: DialogEvent) = installFlow.onDialogEvent(event)

    private companion object {
        /** 通知权限请求码，沿用原项目台实现。 */
        private const val NOTIFICATION_REQUEST_CODE = 0xFF02
    }
}
