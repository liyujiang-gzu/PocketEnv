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
package cn.qqtheme.pocketenv.system.nav

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.savedstate.serialization.SavedStateConfiguration
import cn.qqtheme.pocketenv.editor.ui.EditorRoute
import cn.qqtheme.pocketenv.editor.ui.EditorScreen
import cn.qqtheme.pocketenv.onboarding.ui.InstallScreen
import cn.qqtheme.pocketenv.project.ui.ProjectController
import cn.qqtheme.pocketenv.project.ui.ProjectHubScreen
import cn.qqtheme.pocketenv.settings.ui.LicenseSection
import cn.qqtheme.pocketenv.settings.ui.SettingsController
import cn.qqtheme.pocketenv.settings.ui.SettingsNavHost
import cn.qqtheme.pocketenv.settings.ui.SettingsRoute
import cn.qqtheme.pocketenv.terminal.ui.TerminalController
import cn.qqtheme.pocketenv.terminal.ui.TerminalRoute
import cn.qqtheme.pocketenv.terminal.ui.TerminalScreen
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/** 顶层导航图的路由显式注册，供 Navigation 3 序列化回退栈用。 */
private val SAVED_STATE_CONFIGURATION =
    SavedStateConfiguration {
        serializersModule =
            SerializersModule {
                polymorphic(NavKey::class) {
                    subclass(ProjectRoute::class, ProjectRoute.serializer())
                    subclass(SettingsRoute::class, SettingsRoute.serializer())
                    subclass(TerminalRoute::class, TerminalRoute.serializer())
                    subclass(EditorRoute::class, EditorRoute.serializer())
                }
            }
    }

/**
 * 顶层导航图：Project（根）→ Settings / Terminal。
 *
 * <p>Project 根依据 [ProjectController.hubVisible] 在安装向导与项目台间切换；
 * Settings 目的地在内嵌 [SettingsNavHost] 内管理许可/隐私二级页；Terminal 目的地承载
 * 终端会话与 TerminalView。跨页导航经 [AppNavigator] 在当前返回栈内完成。
 */
@Composable
fun MainNavHost(
    context: Context,
    initialTab: Int?,
    navigationEventOwner: NavigationEventDispatcherOwner,
    navigator: AppNavigator,
    projectController: ProjectController,
    settingsController: SettingsController,
    terminalController: TerminalController,
    terminalRequests: Int,
    snackbarHostState: SnackbarHostState,
    snackbarRemainingSeconds: MutableState<Int>,
) {
    val backStack = rememberNavBackStack(SAVED_STATE_CONFIGURATION, ProjectRoute)
    val licenseSection = remember { LicenseSection(context) }

    navigator.backStack = backStack

    // 返回键拦截门控：仅当栈顶是项目台（而非设置/终端页、且非安装向导）时拦截物理返回键弹退出。
    LaunchedEffect(backStack.lastOrNull(), projectController.hubVisible) {
        val onProject = backStack.lastOrNull() is ProjectRoute && projectController.hubVisible
        projectController.setBackInterceptEnabled(onProject)
        // 从终端页返回项目台时同步会话列表（终端会话在服务内持续运行）
        if (onProject) projectController.refreshSessions()
    }

    // 根目的地初始化：判断 rootfs 状态，走安装向导或项目台。
    LaunchedEffect(Unit) { projectController.onCreate() }

    // 从 Terminal 拉起进设置页：launch intent 携带 tab 时导航到设置目的地。
    LaunchedEffect(Unit) {
        if (initialTab != null) backStack.add(SettingsRoute(initialTab))
    }

    // 点击会话通知进入终端：请求计数变化时切到终端目的地（单例，已在终端则不重复入栈）。
    LaunchedEffect(terminalRequests) {
        if (terminalRequests > 0 && backStack.lastOrNull() !is TerminalRoute) {
            backStack.removeAll { it is TerminalRoute }
            backStack.add(TerminalRoute())
        }
    }

    val projectState = projectController.installUi
    val projectCallbacks = projectController

    CompositionLocalProvider(
        LocalNavigationEventDispatcherOwner provides navigationEventOwner,
    ) {
        NavDisplay(
            backStack = backStack,
            entryProvider =
                entryProvider {
                    entry<ProjectRoute> {
                        if (projectController.hubVisible) {
                            ProjectHubScreen(
                                state = projectController.ui,
                                callbacks = projectController,
                                snackbarHostState = snackbarHostState,
                                snackbarRemainingSeconds = snackbarRemainingSeconds,
                            )
                        } else {
                            InstallScreen(
                                state = projectState,
                                callbacks = projectCallbacks,
                                snackbarHostState = snackbarHostState,
                                snackbarRemainingSeconds = snackbarRemainingSeconds,
                            )
                        }
                    }
                    entry<SettingsRoute> { route ->
                        // 进入设置目的地：绑定服务并定位分区 tab；离开时解绑。
                        LaunchedEffect(route) {
                            settingsController.onAttach()
                            settingsController.onResume()
                            settingsController.onSelectTab(route.tab)
                        }
                        DisposableEffect(Unit) {
                            onDispose { settingsController.onDetach() }
                        }
                        SettingsNavHost(
                            state = settingsController.ui,
                            callbacks = settingsController,
                            section = licenseSection,
                            snackbarHostState = snackbarHostState,
                            snackbarRemainingSeconds = snackbarRemainingSeconds,
                        )
                    }
                    entry<TerminalRoute> { route ->
                        // 进入终端目的地：绑定服务、消费启动命令并附加会话；离开时解绑并切空回调。
                        LaunchedEffect(route) {
                            terminalController.onAttach(route)
                        }
                        DisposableEffect(Unit) {
                            onDispose { terminalController.onDetach() }
                        }
                        val terminalState by terminalController.uiState.collectAsStateWithLifecycle()
                        TerminalScreen(
                            state = terminalState,
                            callbacks = terminalController,
                            terminalView = terminalController.terminalView,
                            snackbarHostState = snackbarHostState,
                            snackbarRemainingSeconds = snackbarRemainingSeconds,
                        )
                    }
                    entry<EditorRoute> { route ->
                        EditorScreen(
                            route = route,
                            context = context,
                            snackbarHostState = snackbarHostState,
                            snackbarRemainingSeconds = snackbarRemainingSeconds,
                            onBack = navigator::back,
                        )
                    }
                },
        )
    }
}
