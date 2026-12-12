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
package dev.ubox.pocketenv.ui.compose.settings

import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.savedstate.serialization.SavedStateConfiguration
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.activity.SettingsActivity
import dev.ubox.pocketenv.ui.ConsentSection
import dev.ubox.pocketenv.ui.LicenseSection
import dev.ubox.pocketenv.ui.compose.components.Snack
import dev.ubox.pocketenv.ui.compose.components.SnackbarCollector
import dev.ubox.pocketenv.ui.compose.components.WebPageScreen
import dev.ubox.pocketenv.ui.compose.license.LicenseDetailScreen
import dev.ubox.pocketenv.ui.compose.license.ThirdPartyScreen
import dev.ubox.pocketenv.ui.compose.license.ThirdPartyViewModel
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/** 设置页（Navigation 3 根路由）。 */
@Serializable
data object SettingsRoute : NavKey

/** 第三方开源许可列表。 */
@Serializable
data object ThirdPartyRoute : NavKey

/**
 * 许可详情：只带组件名，正文由 [LicenseSection] 组装，避免长文本进出 saved state。
 * [componentName] 为 null 表示 APP 自身许可。
 */
@Serializable
data class LicenseDetailRoute(
    val componentName: String? = null,
) : NavKey

/** 隐私政策 / 用户服务协议全文阅读页；key 为 privacy 或 agreement，正文由 WebView 加载内置 HTML。 */
@Serializable
data class DocRoute(
    val key: String,
) : NavKey

/**
 * 显式注册全部路由 key，供 Navigation 3 序列化回退栈用。
 *
 * 不用 Android 专用反射重载，避免 R8 混淆后按类名查 serializer 失败。
 */
private val SAVED_STATE_CONFIGURATION =
    SavedStateConfiguration {
        serializersModule =
            SerializersModule {
                polymorphic(NavKey::class) {
                    subclass(SettingsRoute::class, SettingsRoute.serializer())
                    subclass(ThirdPartyRoute::class, ThirdPartyRoute.serializer())
                    subclass(LicenseDetailRoute::class, LicenseDetailRoute.serializer())
                    subclass(DocRoute::class, DocRoute.serializer())
                }
            }
    }

/** 设置页的 Compose 入口：单 Activity 内承载设置与许可相关二级页。 */
fun SettingsActivity.showSettingsNav(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
    section: LicenseSection,
    snackbarHostState: SnackbarHostState,
    snackMessages: Flow<Snack>,
) {
    setContent {
        // AppCompat 1.7 的 setContentView 不会写入 NavigationEventDispatcherOwner 的 View 树标记，
        // Compose 1.11 的 HostDefault 解析取不到，NavDisplay 组合期会抛 IllegalStateException。
        // Activity 本身实现了该 owner，显式向下提供即可。
        CompositionLocalProvider(
            LocalNavigationEventDispatcherOwner provides this@showSettingsNav,
        ) {
            PocketEnvTheme {
                val snackbarRemainingSeconds = remember { androidx.compose.runtime.mutableIntStateOf(0) }
                SnackbarCollector(
                    host = snackbarHostState,
                    messages = snackMessages,
                    remainingSeconds = snackbarRemainingSeconds,
                )
                SettingsNavHost(
                    state = state,
                    callbacks = callbacks,
                    section = section,
                    snackbarHostState = snackbarHostState,
                    snackbarRemainingSeconds = snackbarRemainingSeconds,
                )
            }
        }
    }
}

/**
 * 设置页导航图：设置（根）→ 第三方许可列表 → 许可详情。
 *
 * 根页系统返回由 Activity 默认处理（finish），二级页由 [NavDisplay] 内部返回处理弹栈。
 */
@Composable
fun SettingsNavHost(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
    section: LicenseSection,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    snackbarRemainingSeconds: androidx.compose.runtime.MutableState<Int>? = null,
) {
    val backStack = rememberNavBackStack(SAVED_STATE_CONFIGURATION, SettingsRoute)
    NavDisplay(
        backStack = backStack,
        entryProvider =
            entryProvider {
                entry<SettingsRoute> {
                    SettingsScreen(
                        state = state,
                        callbacks = callbacks,
                        onLicense = { backStack.add(LicenseDetailRoute()) },
                        onThirdParty = { backStack.add(ThirdPartyRoute) },
                        onPrivacy = { backStack.add(DocRoute("privacy")) },
                        onAgreement = { backStack.add(DocRoute("agreement")) },
                        snackbarHostState = snackbarHostState,
                        snackbarRemainingSeconds = snackbarRemainingSeconds,
                    )
                }
                entry<ThirdPartyRoute> {
                    // Activity 作为 ViewModelStoreOwner：清单只加载一次，配置变更后复用
                    val viewModel: ThirdPartyViewModel = viewModel { ThirdPartyViewModel(section) }
                    val thirdPartyState by viewModel.uiState.collectAsStateWithLifecycle()
                    ThirdPartyScreen(
                        state = thirdPartyState,
                        onBack = { backStack.removeLastOrNull() },
                        onComponentClick = { component ->
                            backStack.add(LicenseDetailRoute(component.name))
                        },
                    )
                }
                entry<LicenseDetailRoute> { route ->
                    val componentName = route.componentName
                    // 正文含许可全文，按组件名缓存，避免动画/重组时重复读 assets
                    val title =
                        remember(componentName) {
                            componentName ?: section.appLicenseTitle()
                        }
                    val body =
                        remember(componentName) {
                            componentName?.let(section::componentBody) ?: section.appLicenseBody()
                        }
                    LicenseDetailScreen(
                        title = title,
                        body = body,
                        onBack = { backStack.removeLastOrNull() },
                    )
                }
                entry<DocRoute> { route ->
                    val title =
                        if (route.key == "privacy") {
                            stringResource(R.string.consent_item_privacy)
                        } else {
                            stringResource(R.string.consent_item_agreement)
                        }
                    val url =
                        if (route.key == "privacy") {
                            ConsentSection.PRIVACY_URL
                        } else {
                            ConsentSection.AGREEMENT_URL
                        }
                    // 文档内 http 外链切到带地址栏的内置浏览器，返回后回到文档
                    val browsing = remember(route) { mutableStateOf<String?>(null) }
                    val browserUrl = browsing.value
                    if (browserUrl != null) {
                        WebPageScreen(
                            title = stringResource(R.string.web_browser_title),
                            initialUrl = browserUrl,
                            onBack = { browsing.value = null },
                            snackbarHostState = snackbarHostState,
                        )
                    } else {
                        WebPageScreen(
                            title = title,
                            initialUrl = url,
                            onBack = { backStack.removeLastOrNull() },
                            onOpenExternal = { browsing.value = it },
                            snackbarHostState = snackbarHostState,
                        )
                    }
                }
            },
    )
}
