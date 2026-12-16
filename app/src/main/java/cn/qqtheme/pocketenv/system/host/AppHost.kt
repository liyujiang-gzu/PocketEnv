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
package cn.qqtheme.pocketenv.system.host

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import androidx.activity.result.ActivityResultLauncher
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.lifecycleScope
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.onboarding.ui.OnboardingViewModel
import cn.qqtheme.pocketenv.project.ui.ProjectViewModel
import cn.qqtheme.pocketenv.settings.ui.SettingsViewModel
import cn.qqtheme.pocketenv.shared.snackbar.SnackStream
import cn.qqtheme.pocketenv.terminal.ui.TerminalViewModel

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
interface AppHost :
    LifecycleOwner,
    ViewModelStoreOwner {
    /** 宿主 Activity：提供资源、系统服务、主线程上下文。 */
    val activity: Activity

    /** 应用级 Context。 */
    val context: Context

    /** 重启应用后落回的目标 Activity（[AppRestart] 用，业务层不直接依赖具体宿主类）。 */
    val restartTarget: Class<out Activity>

    /** 瞬时反馈宿主（Controller 投递 Snackbar）。 */
    val snacker: SnackStream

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

    /**
     * 当前进程内终端会话接口（服务尚未创建时为 null）。
     *
     * <p>功能层经此读取会话列表/移除会话，不直接依赖服务实现类或单例。
     */
    val terminalSessionApi: TerminalSessionApi?

    /**
     * 创建终端服务连接：宿主解包 `LocalBinder`，向功能层只交付 [SshApi] 与 [TerminalSessionApi]。
     * 配合 [bindTerminalService]/[unbindTerminalService] 使用。
     */
    fun terminalServiceConnection(
        onConnected: (SshApi, TerminalSessionApi) -> Unit,
        onDisconnected: () -> Unit,
    ): ServiceConnection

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
