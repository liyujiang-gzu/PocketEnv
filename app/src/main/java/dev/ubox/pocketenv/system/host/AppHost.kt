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
package dev.ubox.pocketenv.system.host

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.res.Resources
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.result.ActivityResultLauncher
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import dev.ubox.pocketenv.onboarding.ui.OnboardingViewModel
import dev.ubox.pocketenv.project.ui.ProjectViewModel
import dev.ubox.pocketenv.settings.ui.SettingsViewModel
import dev.ubox.pocketenv.terminal.ui.TerminalViewModel
import dev.ubox.pocketenv.shared.util.SnackbarMixin

/**
 * 单 Activity 宿主能力边界。
 *
 * <p>`MainActivity` 承载 [androidx.activity.ComponentActivity] 的生命周期能力
 * （[androidx.activity.viewModels]、[androidx.activity.result.ActivityResultRegistry]、
 * 返回派发、服务绑定等）并实现本接口；`ProjectController`/`SettingsController` 面向
 * 本接口写业务，不再依赖具体 Activity。
 *
 * <p>`registerForActivityResult` 等必须由 Activity 持有，故本接口仅暴露其结果
 * （已注册好的 [ActivityResultLauncher]）与必要的能力委托，Controller 经此编排。
 */
interface AppHost : LifecycleOwner, ViewModelStoreOwner {
    /** 宿主 Activity：提供资源、系统服务、主线程上下文。 */
    val activity: Activity

    /** 应用级 Context。 */
    val context: Context

    /** 瞬时反馈宿主（Controller 投递 Snackbar）。 */
    val snacker: SnackbarMixin

    // ------------------------------------------------------------ ViewModel

    /** 项目台/安装向导 ViewModel。 */
    val projectViewModel: ProjectViewModel

    /** 首次安装/初始化流程 ViewModel。 */
    val onboardingViewModel: OnboardingViewModel

    /** 设置页 ViewModel。 */
    val settingsViewModel: SettingsViewModel

    /** 终端页 ViewModel。 */
    val terminalViewModel: TerminalViewModel

    // ------------------------------------------------------------ 结果启动器

    /** 系统文件选择器启动器（原 SettingsController.backupLauncher）。 */
    val backupLauncher: ActivityResultLauncher<Intent>

    // ------------------------------------------------------------ 服务绑定

    /** 绑定 TerminalService；返回是否绑定成功（bindService 语义）。 */
    fun bindTerminalService(
        connection: ServiceConnection,
        flags: Int = Context.BIND_AUTO_CREATE,
    ): Boolean

    /** 解绑 TerminalService。 */
    fun unbindTerminalService(connection: ServiceConnection)

    // ------------------------------------------------------------ 系统意图

    /** 启动 Activity（权限页/浏览器/文件选择器等）。 */
    fun startActivity(intent: Intent)

    /** 结束当前宿主（finish）。 */
    fun finish()

    /** 结束宿主并移除最近任务（退出/重启收尾用）。 */
    fun finishAndRemoveTask()

    /** 重建宿主 Activity（重置环境等场景，等同 Activity.recreate）。 */
    fun recreate()

    /** 宿主生命周期协程作用域；Controller 派发后台任务用。 */
    val lifecycleScope: LifecycleCoroutineScope
        get() = (activity as LifecycleOwner).lifecycleScope
}
