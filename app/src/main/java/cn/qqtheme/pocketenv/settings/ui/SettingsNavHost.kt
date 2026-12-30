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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.settings.ui.license.LicenseComponent
import cn.qqtheme.pocketenv.settings.ui.license.LicenseSheet
import cn.qqtheme.pocketenv.settings.ui.license.ThirdPartyScreen
import cn.qqtheme.pocketenv.settings.ui.license.ThirdPartyViewModel
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.OfficialSite
import cn.qqtheme.pocketenv.shared.ui.components.WebPageScreen
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/** 设置页（Navigation 3 路由）；tab 为 null 表示沿用上次分区，非 null 时定位到该分区（0 系统 / 1 环境 / 2 智能 / 3 关于）。显式分区经 AppNavigator 一次性待办传递，不随路由持久携带。 */
@Serializable
data class SettingsRoute(
    val tab: Int? = null,
) : NavKey

/** 第三方开源许可列表。 */
@Serializable
data object ThirdPartyRoute : NavKey

/** 隐私政策 / 用户服务协议全文阅读页；key 为 privacy 或 agreement，正文由 WebView 加载内置 HTML。 */
@Serializable
data class DocRoute(
    val key: String,
) : NavKey

/** 官方站点：用内置网页浏览页加载。 */
@Serializable
data object OfficialSiteRoute : NavKey

/** 官方站点地址（应用内嵌「应用主页」）：带 app=1 隐藏站点顶部栏。 */
private const val OFFICIAL_URL = OfficialSite.HOME_URL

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
                    subclass(DocRoute::class, DocRoute.serializer())
                    subclass(OfficialSiteRoute::class, OfficialSiteRoute.serializer())
                }
            }
    }

/**
 * 设置页导航图：设置（根）→ 第三方许可列表；许可详情（APP 自身与第三方组件）为半屏底部弹窗，
 * 在所在页之上弹出（不再作为独立导航目的地）。
 *
 * <p>根页系统返回由 Activity 默认处理（finish），二级页由 [NavDisplay] 内部返回处理弹栈。
 */
@Composable
fun SettingsNavHost(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
    section: LicenseSection,
) {
    val backStack = rememberNavBackStack(SAVED_STATE_CONFIGURATION, SettingsRoute())

    // 二级页返回只弹出栈顶，保留设置根页，避免连点返回把内部栈弹空
    fun popBackStack() {
        if (backStack.size > 1) backStack.removeLastOrNull()
    }
    NavDisplay(
        backStack = backStack,
        entryProvider =
            entryProvider {
                entry<SettingsRoute> {
                    // 许可详情为半屏底部弹窗（纯内容展示），不再导航到独立全页；「源码许可协议」行在根页上弹
                    var showAppLicense by remember { mutableStateOf(false) }
                    SettingsScreen(
                        state = state,
                        callbacks = callbacks,
                        onLicense = { showAppLicense = true },
                        onThirdParty = { backStack.add(ThirdPartyRoute) },
                        onPrivacy = { backStack.add(DocRoute("privacy")) },
                        onAgreement = { backStack.add(DocRoute("agreement")) },
                        onOfficialSite = { backStack.add(OfficialSiteRoute) },
                    )
                    if (showAppLicense) {
                        val title = remember { section.appLicenseTitle() }
                        val body = remember { section.appLicenseBody() }
                        LicenseSheet(title = title, body = body, onDismiss = { showAppLicense = false })
                    }
                }
                entry<ThirdPartyRoute> {
                    // Activity 作为 ViewModelStoreOwner：清单只加载一次，配置变更后复用
                    val viewModel: ThirdPartyViewModel = viewModel { ThirdPartyViewModel(section) }
                    val thirdPartyState by viewModel.uiState.collectAsStateWithLifecycle()
                    // 组件详情为半屏底部弹窗（纯内容展示），在列表页上弹出，不再导航到独立全页
                    var selected by remember { mutableStateOf<LicenseComponent?>(null) }
                    ThirdPartyScreen(
                        state = thirdPartyState,
                        onBack = ::popBackStack,
                        onComponentClick = { selected = it },
                    )
                    val component = selected
                    if (component != null) {
                        val body = remember(component) { section.componentBody(component.name) }
                        LicenseSheet(title = component.name, body = body, onDismiss = { selected = null })
                    }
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
                        )
                    } else {
                        WebPageScreen(
                            title = title,
                            initialUrl = url,
                            onBack = ::popBackStack,
                            onOpenExternal = { browsing.value = it },
                        )
                    }
                }
                entry<OfficialSiteRoute> {
                    WebPageScreen(
                        title = stringResource(R.string.settings_row_official),
                        initialUrl = OFFICIAL_URL,
                        onBack = ::popBackStack,
                    )
                }
            },
    )
}
