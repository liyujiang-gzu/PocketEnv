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
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.onboarding.ui.OnboardingViewModel
import cn.qqtheme.pocketenv.project.ui.ProjectController
import cn.qqtheme.pocketenv.project.ui.ProjectViewModel
import cn.qqtheme.pocketenv.runtime.service.TerminalService
import cn.qqtheme.pocketenv.settings.ui.SettingsController
import cn.qqtheme.pocketenv.settings.ui.SettingsViewModel
import cn.qqtheme.pocketenv.shared.snackbar.SnackStream
import cn.qqtheme.pocketenv.shared.state.Snack
import cn.qqtheme.pocketenv.shared.ui.components.SnackbarCollector
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import cn.qqtheme.pocketenv.system.nav.AppNavigator
import cn.qqtheme.pocketenv.system.nav.MainNavHost
import cn.qqtheme.pocketenv.terminal.ui.TerminalController
import cn.qqtheme.pocketenv.terminal.ui.TerminalViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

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

        /** 会话通知点击进入终端页的标记。 */
        const val EXTRA_TERMINAL = "extra_terminal"
    }

    @JvmField val snackbarHost = SnackbarHostState()

    /** 通知跳转终端的请求计数；递增即触发导航图切到终端目的地。 */
    private val terminalRequests = mutableIntStateOf(0)

    override val snacker: SnackStream = SnackStream()

    /** 启动 intent 携带的设置页分区 tab；无则 null。 */
    val launchTab: Int?
        get() = intent?.getIntExtra(EXTRA_TAB, -1)?.takeIf { it >= 0 }

    private val projectVm: ProjectViewModel by viewModels()
    private val onboardingVm: OnboardingViewModel by viewModels()
    private val settingsVm: SettingsViewModel by viewModels()
    private val terminalVm: TerminalViewModel by viewModels()

    override val activity: Activity
        get() = this

    override val context: Context
        get() = this

    override val restartTarget: Class<out Activity>
        get() = MainActivity::class.java

    override val projectViewModel: ProjectViewModel
        get() = projectVm

    override val onboardingViewModel: OnboardingViewModel
        get() = onboardingVm

    override val settingsViewModel: SettingsViewModel
        get() = settingsVm

    override val terminalViewModel: TerminalViewModel
        get() = terminalVm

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

    override fun bindTerminalService(
        connection: ServiceConnection,
        flags: Int,
    ): Boolean = bindService(Intent(this, TerminalService::class.java), connection, flags)

    override fun unbindTerminalService(connection: ServiceConnection) {
        runCatching { unbindService(connection) }
    }

    override val terminalSessionApi: TerminalSessionApi?
        get() = TerminalService.instance()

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
    val projectController: ProjectController by lazy { ProjectController(this, navigator) }

    /** 设置页控制器（设置目的地业务）。 */
    val settingsController: SettingsController by lazy { SettingsController(this, navigator) }

    /** 终端页控制器（终端目的地业务）。 */
    val terminalController: TerminalController by lazy { TerminalController(this, navigator) }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enablePocketEdgeToEdge()
        super.onCreate(savedInstanceState)

        consumeTerminalIntent(intent)
        addOnNewIntentListener { consumeTerminalIntent(it) }

        setContent {
            PocketEnvTheme {
                val remainingSeconds = remember { mutableIntStateOf(0) }
                SnackbarCollector(
                    host = snackbarHost,
                    messages = mergedSnacks(),
                    remainingSeconds = remainingSeconds,
                )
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
                    snackbarHostState = snackbarHost,
                    snackbarRemainingSeconds = remainingSeconds,
                )
            }
        }
    }

    /** 会话通知点击（冷/温启动）携带终端标记时，递增请求计数触发导航。 */
    private fun consumeTerminalIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_TERMINAL, false) != true) return
        intent.removeExtra(EXTRA_TERMINAL)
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
    }

    /** 合并各业务源（Project/Settings/Terminal）与宿主直投的 Snackbar 消息。 */
    private fun mergedSnacks(): Flow<Snack> =
        channelFlow {
            coroutineScope {
                val jobs =
                    listOf(
                        launch { snacker.snacks.collect { send(it) } },
                        launch { projectVm.snacks.collect { send(it) } },
                        launch { settingsVm.snacks.collect { send(it) } },
                        launch { terminalVm.snacks.collect { send(it) } },
                    )
                joinAll(*jobs.toTypedArray())
            }
        }
}
