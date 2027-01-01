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
package cn.qqtheme.pocketenv.api

import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.InstallUiState

/**
 * 首次安装/初始化流程接口（跨 feature 隔离）。
 *
 * <p>由 `onboarding.ui.OnboardingViewModel` 实现；项目台经本接口共享安装状态与向导动作，
 * 不直接依赖 onboarding 的具体 ViewModel。
 */
interface InstallFlowApi {
    val installUi: InstallUiState

    var onSetupDone: (() -> Unit)?
    var onStartRootfsInstall: ((Int, String, String) -> Unit)?
    var onExitApp: (() -> Unit)?
    var onCancelExit: (() -> Unit)?

    fun onStartInstall(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    )

    fun onCancelInstall()

    fun onRetryInstall()

    /** 首启快捷开始：用户点击“开始”后自动测速并开始下载 rootfs（本地归档优先，无需联网）。 */
    fun onAutoStartInstall()

    fun onAptSourceSelected(mirrorId: String)

    fun onInstallTools()

    fun onSkipTools()

    fun onChangeAptSource()

    fun refreshPermissions()

    fun onGrantUbuntu()

    fun onContinuePermissions()

    fun onPickAgent(agentId: String?)

    fun onToggleNode()

    fun onTogglePython()

    fun onInstallEnvBundle()

    fun onSkipEnvBundle()

    fun onDialogEvent(event: DialogEvent)
}
