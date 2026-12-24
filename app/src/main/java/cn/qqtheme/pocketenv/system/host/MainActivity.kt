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
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.host.AppHost
import cn.qqtheme.pocketenv.onboarding.ui.OnboardingViewModel
import cn.qqtheme.pocketenv.project.ui.ProjectController
import cn.qqtheme.pocketenv.project.ui.ProjectViewModel
import cn.qqtheme.pocketenv.runtime.service.TerminalService
import cn.qqtheme.pocketenv.settings.ui.SettingsController
import cn.qqtheme.pocketenv.settings.ui.SettingsViewModel
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarOverlay
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import cn.qqtheme.pocketenv.shared.ui.theme.enablePocketEdgeToEdge
import cn.qqtheme.pocketenv.shared.ui.theme.resolveDarkTheme
import cn.qqtheme.pocketenv.system.nav.AppNavigator
import cn.qqtheme.pocketenv.system.nav.MainNavHost
import cn.qqtheme.pocketenv.terminal.ui.TerminalController
import cn.qqtheme.pocketenv.terminal.ui.TerminalViewModel

/**
 * 单 Activity 宿主（唯一 launch 入口）。
 *
 * <p>承载 [androidx.activity.ComponentActivity] 的生命周期能力（ViewModel、结果启动器、
 * 返回派发、服务绑定）并实现 [AppHost]；业务逻辑全部下沉到 `ProjectController`/
 * `SettingsController`。splash 只在首载安装一次，同意弹窗/安装向导由根目的地控制器编排。
 */
class MainActivity :
    ComponentActivity(),
    AppHost {
    companion object {
        /** 打开设置页时定位到的分区 tab（通知/跨页经此拉起 MainActivity 进设置）。 */
        const val EXTRA_TAB = "extra_tab"
    }

    /** 通知跳转终端的请求计数；递增即触发导航图切到终端目的地。 */
    private val terminalRequests = mutableIntStateOf(0)

    /** 启动 intent 携带的设置页分区 tab；无则 null。 */
    val launchTab: Int?
        get() = intent?.getIntExtra(EXTRA_TAB, -1)?.takeIf { it >= 0 }

    /** 项目台/安装向导/设置/终端 ViewModel：构造控制器时注入；公开供测试替换仓库 seam。 */
    val projectVm: ProjectViewModel by viewModels()
    val onboardingVm: OnboardingViewModel by viewModels()
    val settingsVm: SettingsViewModel by viewModels()
    val terminalVm: TerminalViewModel by viewModels()

    override val activity: Activity
        get() = this

    override val context: Context
        get() = this

    override val restartTarget: Class<out Activity>
        get() = MainActivity::class.java

    /** 系统文件选择器启动器（设置页备份恢复用）。 */
    private val backupResultLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val data = result.data ?: return@registerForActivityResult
            val uri = data.data ?: return@registerForActivityResult
            settingsController?.handleBackupPicked(uri)
        }

    override val backupLauncher: ActivityResultLauncher<Intent>
        get() = backupResultLauncher

    private val treeResultLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val uri = result.data?.data ?: return@registerForActivityResult
            settingsController?.handleTreePicked(uri)
        }

    override val treeLauncher: ActivityResultLauncher<Intent>
        get() = treeResultLauncher

    private val importResultLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val uri = result.data?.data ?: return@registerForActivityResult
            projectController.handleImportTreePicked(uri)
        }

    override val importLauncher: ActivityResultLauncher<Intent>
        get() = importResultLauncher

    override fun startTerminalService() {
        startForegroundService(Intent(this, TerminalService::class.java))
    }

    override fun bindTerminalService(
        connection: ServiceConnection,
        flags: Int,
    ): Boolean = bindService(Intent(this, TerminalService::class.java), connection, flags)

    override fun unbindTerminalService(connection: ServiceConnection) {
        runCatching { unbindService(connection) }
    }

    /** 测试注入口：仅 Robolectric 测试使用；生产恒为 null，运行时回落到服务实例。 */
    @VisibleForTesting
    internal var sessionApiOverride: TerminalSessionApi? = null

    override val terminalSessionApi: TerminalSessionApi?
        get() = sessionApiOverride ?: TerminalService.instance()

    override fun terminalServiceConnection(
        onConnected: (SshApi, TerminalSessionApi) -> Unit,
        onDisconnected: () -> Unit,
    ): ServiceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName,
                binder: IBinder,
            ) {
                val service = (binder as TerminalService.LocalBinder).service()
                onConnected(service, service)
            }

            override fun onServiceDisconnected(name: ComponentName) {
                onDisconnected()
            }
        }

    override fun startActivity(intent: Intent) {
        super.startActivity(intent)
    }

    override fun finish() {
        super.finish()
    }

    override fun finishAndRemoveTask() {
        super.finishAndRemoveTask()
    }

    override fun recreate() {
        super.recreate()
    }

    /** 全局导航（跨页/拉起 Terminal 用）。 */
    val navigator: AppNavigator by lazy { AppNavigator() }

    /** 项目台/安装向导控制器（根目的地业务）。 */
    val projectController: ProjectController by lazy { ProjectController(this, navigator, projectVm, onboardingVm) }

    /** 设置页控制器（设置目的地业务）；重置确认后回根目的地并删除 rootfs 走重装。 */
    val settingsController: SettingsController by lazy {
        SettingsController(this, navigator, settingsVm).also {
            it.onResetEnvironment = {
                navigator.navigateToProjectReset()
                projectController.resetEnvironment()
            }
        }
    }

    /** 终端页控制器（终端目的地业务）。 */
    val terminalController: TerminalController by lazy {
        TerminalController(this, navigator, terminalVm) { projectVm.workspace }
    }

    override fun attachBaseContext(newBase: Context) {
        // 闪屏主题偏好：镜像 SP 同步可读，attach 时覆盖 uiMode，让 night 资源按应用内选择解析
        super.attachBaseContext(ThemeOverride.newBaseContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // splash 钳制：主题持久化加载完成前不放行首帧，避免已选主题与系统相反的用户冷启动闪变。
        installSplashScreen().setKeepOnScreenCondition { settingsVm.ui.themeLoaded }
        enablePocketEdgeToEdge()
        super.onCreate(savedInstanceState)

        consumeTerminalIntent(intent)
        addOnNewIntentListener { consumeTerminalIntent(it) }
        // 终端页经跨 feature 接口使用 Git 能力，具体数据源由宿主注入
        terminalVm.bindGitRepository(projectVm.repository)

        setContent {
            // 主题模式经 SettingsUiState 可观察字段下发：设置页选择后重组即时换肤，无需重建页面。
            val themeMode = settingsVm.ui.themeMode
            val darkTheme = resolveDarkTheme(themeMode, isSystemInDarkTheme())
            LaunchedEffect(darkTheme) { enablePocketEdgeToEdge(darkTheme) }
            PocketEnvTheme(themeMode = themeMode) {
                Box {
                    MainNavHost(
                        // 导航层里的 LicenseSection/EditorRepository 无生命周期，只给应用级 Context
                        context = applicationContext,
                        initialTab = launchTab,
                        navigationEventOwner = this@MainActivity,
                        navigator = navigator,
                        projectController = projectController,
                        settingsController = settingsController,
                        terminalController = terminalController,
                        terminalRequests = terminalRequests.intValue,
                    )
                    // 瞬时反馈挂在根节点：各层直接经 SnackbarManager 投递，无需注入。
                    SnackbarOverlay()
                }
            }
        }
    }

    /** 会话通知点击（冷/温启动）携带终端标记时，递增请求计数触发导航。 */
    private fun consumeTerminalIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(TerminalService.EXTRA_TERMINAL, false) != true) return
        intent.removeExtra(TerminalService.EXTRA_TERMINAL)
        terminalRequests.intValue++
    }

    /**
     * 从系统页返回时刷新权限开关与状态（替代旧版各 Activity 的 onResume）：
     * 忽略电池优化/通知权限/文件访问等开关在用户跳系统设置页返回后同步真实状态。
     * 各 controller 的 onResume 幂等，非当前可见目的地重复刷新亦无害。
     */
    override fun onResume() {
        super.onResume()
        projectController.onResume()
        settingsController.onResume()
        // 终端页在后台被切走再回来时不会重新 attach，抽屉可见则补一次 Git 刷新
        terminalController.onVisible()
    }
}
