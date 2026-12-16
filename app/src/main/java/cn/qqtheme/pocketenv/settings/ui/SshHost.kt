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

import android.app.Activity
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType

/**
 * [SshSection] 依赖的宿主能力。
 *
 * <p>由 SettingsController 经 AppHost 使用，使 UI 层不再反向依赖具体 Activity。SSH 启停/密钥/密码
 * 等数据逻辑后续可继续下沉到 ViewModel，这里先收敛宿主能力边界。
 */
interface SshHost {
    /** 宿主 Activity：提供资源、系统服务、主线程与 guest 脚本上下文。 */
    val activity: Activity

    /** 瞬时反馈（Snackbar）；[type] 决定配色与默认停留时长。 */
    fun showSnack(
        message: CharSequence,
        type: SnackbarType = SnackbarType.INFO,
    )

    /** 交给终端页在新会话中执行命令。 */
    fun runInTerminal(
        name: String,
        command: String,
    )

    /** 重新检测并刷新设置页状态。 */
    fun refreshStatus()

    /** 需要时提示关闭电池优化；返回是否已提示。 */
    fun maybeWarnBatteryOptimization(): Boolean
}
