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
package cn.qqtheme.pocketenv.shared.ui.components

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.state.OfficialSite
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketDarkTheme

/**
 * WebView 页面：
 *  - 内置资产（`file:///android_asset/`）作为文档阅读页，不显示浏览器导航；
 *  - 官网隐私/协议等带 `app=1` 且不带 `embed=1` 的 http(s) 文档页，按纯净阅读处理，不显示浏览器导航；
 *  - 带 `embed=1` 的页面与其余 http(s) 页面作为内置浏览器，标题栏为「← → 标题… ⋮」：
 *    返回键兼作浏览器后退，前进键紧挨其右；右上角菜单提供「刷新 / 用浏览器打开 / 复制 URL」
 *    （每项带前置图标）；标题优先取网页标题。
 *
 * <p>官网（[OfficialSite.HOST]）地址会按界面深浅补上 `theme=light|dark` 查询参数，
 * 由站点 `assets/js/theme.js` 切换配色；站内导航同样保持该参数。
 *
 * @param onOpenExternal 文档页点击 http(s) 链接时回调，由宿主切到内置浏览器；
 *   http 页面自身导航不回调。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebPageScreen(
    title: String,
    initialUrl: String,
    onBack: () -> Unit,
    onOpenExternal: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val openExternal by rememberUpdatedState(onOpenExternal)
    // WebView 生命周期只跟 initialUrl：主题变化只切换页面配色，不销毁实例，
    // 否则 AndroidView 不会重新执行 factory，页面会停在已销毁的实例上（白屏）。
    val darkTheme = LocalPocketDarkTheme.current
    val lang = currentLang(context)
    // 注入 theme + lang（app=1 由调用方 URL 自带，初始加载保持原样）
    val themedInitialUrl = remember(initialUrl) { siteUrl(initialUrl, darkTheme, lang) }
    // 文档阅读页（官网隐私/协议带 app=1 且不带 embed=1）按纯净阅读处理，不显示浏览器导航；
    // 带 embed=1 或其余 http(s) 页面作为内置浏览器（带导航与菜单）。
    val isWeb = isHttpUrl(themedInitialUrl)
    val browserMode = isWeb && !isAppDocUrl(themedInitialUrl)
    // 官网静态页（首页/隐私政策/协议）禁用缓存：正文更新后应用内必须立刻看到新版
    val officialPage = isOfficialSite(themedInitialUrl)
    val address = remember(initialUrl) { mutableStateOf(themedInitialUrl) }
    val loading = remember(initialUrl) { mutableStateOf(true) }
    val error = remember(initialUrl) { mutableStateOf<String?>(null) }
    val webView = remember(initialUrl) { mutableStateOf<WebView?>(null) }
    val pageTitle = remember(initialUrl) { mutableStateOf<String?>(null) }
    val menuExpanded = remember(initialUrl) { mutableStateOf(false) }
    val canGoForward = remember(initialUrl) { mutableStateOf(false) }
    // 导航回调在主题/语言切换后仍要读最新值，避免把旧参数写进站内链接
    val darkState = rememberUpdatedState(darkTheme)
    val langState = rememberUpdatedState(lang)
    val loadFailedMsg = stringResource(R.string.web_load_failed, "%s")
    val urlCopiedMsg = stringResource(R.string.web_url_copied)
    val menuLabel = stringResource(R.string.web_menu)
    val openExternalLabel = stringResource(R.string.web_open_external)
    val copyUrlLabel = stringResource(R.string.web_copy_url)
    val reloadLabel = stringResource(R.string.web_reload)
    val goForwardLabel = stringResource(R.string.web_go_forward)

    val client =
        remember(initialUrl) {
            object : WebViewClient() {
                override fun onPageStarted(
                    view: WebView,
                    url: String?,
                    favicon: android.graphics.Bitmap?,
                ) {
                    loading.value = true
                    error.value = null
                    // 缓存策略按页面开始时的 URL 决定：返回/前进/重定向同样生效
                    if (url != null) view.settings.cacheMode = cacheModeFor(url)
                    if (browserMode && url != null) address.value = url
                    refreshHistoryState(view, canGoForward)
                }

                override fun onPageFinished(
                    view: WebView,
                    url: String?,
                ) {
                    loading.value = false
                    if (browserMode && url != null) address.value = url
                    refreshHistoryState(view, canGoForward)
                    // 浏览器模式优先展示网页标题；文档页仍用调用方传入的标题
                    if (browserMode) pageTitle.value = view.title?.trim()?.takeIf { it.isNotEmpty() }
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest,
                ): Boolean {
                    // 子资源（CSS/JS/图片等）不参与导航拦截，否则会破坏页面样式
                    if (!request.isForMainFrame) return false
                    val url = request.url.toString()
                    return when {
                        isHttpUrl(url) ->
                            when {
                                browserMode -> {
                                    // 站内导航保留当前深浅与语言：WebView 不会沿用 URL 参数；
                                    // embed=1 页面内同域跳转继续走内置浏览器并隐藏站点顶栏，
                                    // 隐私政策/用户服务协议例外：去掉 embed=1，回到纯净阅读
                                    val embedMode = isEmbedBrowserUrl(view.url ?: "") || isEmbedBrowserUrl(url)
                                    val legalDoc = isLegalDocUrl(url)
                                    val themed =
                                        siteUrl(
                                            url = url,
                                            dark = darkState.value,
                                            lang = langState.value,
                                            embedded = embedMode,
                                            embed =
                                                when {
                                                    legalDoc -> false
                                                    embedMode -> true
                                                    else -> null
                                                },
                                        )
                                    if (themed != url) {
                                        view.loadUrl(themed, NO_CACHE_HEADERS)
                                        true
                                    } else {
                                        false
                                    }
                                }
                                // 应用内嵌页（app=1）内同域导航：本页加载并带上 app/theme/lang，
                                // 保证隐私政策/协议等子页参数齐全、顶部栏同样隐藏
                                isOfficialSite(url) -> {
                                    view.loadUrl(
                                        siteUrl(
                                            url = url,
                                            dark = darkState.value,
                                            lang = langState.value,
                                            embedded = true,
                                            embed = false,
                                        ),
                                        NO_CACHE_HEADERS,
                                    )
                                    true
                                }
                                // 外部链接：优先交调用方（切内置浏览器），否则系统浏览器
                                else -> {
                                    val handler = openExternal
                                    if (handler != null) handler(url) else openWithSystem(context, url)
                                    true
                                }
                            }
                        // 文档页允许加载同目录内置资产；其余 file:// 一律拦截
                        url.startsWith("file:///android_asset/") && !browserMode -> false
                        url.startsWith("file://") -> true
                        else -> {
                            openWithSystem(context, url)
                            true
                        }
                    }
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    webError: WebResourceError,
                ) {
                    if (request.isForMainFrame) {
                        loading.value = false
                        error.value = loadFailedMsg.replace("%s", webError.description.toString())
                    }
                }
            }
        }

    DisposableEffect(initialUrl) {
        onDispose {
            webView.value?.apply {
                stopLoading()
                destroy()
            }
        }
    }

    // 主题变化只改页面主题属性，不重载：保留滚动位置与页面内状态
    val currentView = webView.value
    LaunchedEffect(currentView, darkTheme) {
        val view = currentView ?: return@LaunchedEffect
        if (!isOfficialSite(view.url ?: "")) return@LaunchedEffect
        view.evaluateJavascript(themeScript(darkTheme), null)
        if (browserMode) address.value = siteUrl(address.value, darkTheme, lang)
    }

    val handleBack = {
        val view = webView.value
        // 按 WebView 历史返回，与 browserMode 解耦：应用内嵌页内导航（如首页→隐私）也能逐级回退，
        // 只有无历史时才退出整个页面。
        if (view?.canGoBack() == true) {
            view.goBack()
        } else {
            onBack()
        }
    }
    BackHandler { handleBack() }

    PageScaffold(
        title = if (browserMode) pageTitle.value ?: title else title,
        onBack = handleBack,
        // 布局：← 返回（兼后退）→ 前进　标题…　⋮ 菜单
        leadingActions = {
            if (browserMode) {
                IconButton(
                    onClick = { webView.value?.goForward() },
                    enabled = canGoForward.value,
                    modifier = Modifier.testTag(TestTags.WEB_FORWARD),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = goForwardLabel)
                }
            }
        },
        actions = {
            if (browserMode) {
                WebPageMenu(
                    expanded = menuExpanded.value,
                    onExpandedChange = { menuExpanded.value = it },
                    currentUrl = address.value,
                    menuLabel = menuLabel,
                    reloadLabel = reloadLabel,
                    openExternalLabel = openExternalLabel,
                    copyUrlLabel = copyUrlLabel,
                    onReload = {
                        menuExpanded.value = false
                        webView.value?.reload()
                    },
                    onOpenExternal = {
                        menuExpanded.value = false
                        openWithSystem(context, address.value)
                    },
                    onCopyUrl = {
                        menuExpanded.value = false
                        if (copyUrl(context, address.value)) {
                            // 轻量反馈统一走全局 Snackbar（非模态 Dialog 承载，层级高于弹窗）
                            SnackbarManager.success(urlCopiedMsg)
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .padding(padding)
                    .fillMaxSize(),
        ) {
            if (loading.value) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            error.value?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            AndroidView(
                factory = { viewContext ->
                    createWebView(
                        context = viewContext,
                        client = client,
                        initialUrl = themedInitialUrl,
                        javaScriptEnabled = isWeb,
                        noCache = officialPage,
                    ).also { webView.value = it }
                },
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag(TestTags.WEB_PAGE),
            )
        }
    }
}

/** 官网静态页的请求头：跳过缓存，隐私政策/协议更新后立即生效。 */
private val NO_CACHE_HEADERS = mapOf("Cache-Control" to "no-cache, no-store, max-age=0", "Pragma" to "no-cache")

/** 是否官网地址（含子路径与查询参数）；解析失败一律按非官网处理。 */
internal fun isOfficialSite(url: String): Boolean = runCatching { url.toUri().host?.equals(OfficialSite.HOST, ignoreCase = true) == true }.getOrDefault(false)

/** 官网静态页禁用缓存，其余页面沿用默认缓存策略。 */
internal fun cacheModeFor(url: String): Int = if (isOfficialSite(url)) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT

/** 主题切换脚本：只改文档主题属性，避免重载页面；站点按 `data-theme` 切浅色变量。 */
internal fun themeScript(dark: Boolean): String = "document.documentElement.setAttribute('data-theme', '${if (dark) "dark" else "light"}')"

/**
 * 给官网地址补上当前深浅的 `theme` 与界面语言 `lang` 参数（已有则替换），其余地址原样返回。
 *
 * <p>[embedded] 为真时额外补 `app=1`（应用内嵌页内同域导航，隐藏站点顶部栏）；
 * [embed] 为 `true` 时补 `embed=1`（内置浏览器模式，带导航与菜单），为 `false` 时移除已有
 * `embed=1`，为 `null` 时保留原有参数。
 * 查询串按 `&` 重组，避免 `appendQueryParameter` 在重复调用时堆出多个同名参数。
 */
internal fun siteUrl(
    url: String,
    dark: Boolean,
    lang: String,
    embedded: Boolean = false,
    embed: Boolean? = null,
): String {
    val uri = runCatching { url.toUri() }.getOrNull() ?: return url
    if (!isOfficialSite(url)) return url
    val query =
        (uri.query ?: "")
            .split('&')
            .filter {
                it.isNotEmpty() &&
                    !it.startsWith("theme=") &&
                    !it.startsWith("lang=") &&
                    !(embedded && it.startsWith("app=")) &&
                    !(embed != null && it.startsWith("embed="))
            }.plus("theme=" + if (dark) "dark" else "light")
            .plus("lang=" + lang)
            .let { if (embedded) it.plus("app=1") else it }
            .let { if (embed == true) it.plus("embed=1") else it }
            .joinToString("&")
    val builder = uri.buildUpon().encodedQuery(query)
    // 官网首页地址没有路径，补上根路径，避免生成 `https://host?theme=...` 这类写法
    if (uri.path.isNullOrEmpty()) builder.path("/")
    return builder.build().toString()
}

/** 当前界面语言：`en`/`zh`（跟随 App 语言覆盖后的资源配置）。 */
internal fun currentLang(context: Context): String =
    if (context.resources.configuration.locales[0]
            .language == "en"
    ) {
        "en"
    } else {
        "zh"
    }

/** 同步浏览器前进可用状态。 */
private fun refreshHistoryState(
    webView: WebView,
    canGoForward: MutableState<Boolean>,
) {
    canGoForward.value = webView.canGoForward()
}

/** 内置浏览器右上角菜单：刷新 / 用浏览器打开 / 复制 URL。 */
@Composable
private fun WebPageMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    currentUrl: String,
    menuLabel: String,
    reloadLabel: String,
    openExternalLabel: String,
    copyUrlLabel: String,
    onReload: () -> Unit,
    onOpenExternal: () -> Unit,
    onCopyUrl: () -> Unit,
) {
    AnchoredDropdownMenu(
        expanded = expanded,
        onDismissRequest = { onExpandedChange(false) },
        anchor = {
            IconButton(onClick = { onExpandedChange(true) }, modifier = Modifier.testTag(TestTags.WEB_MENU)) {
                Icon(Icons.Default.MoreHoriz, contentDescription = menuLabel)
            }
        },
    ) {
        DropdownMenuItem(
            text = { Text(reloadLabel) },
            leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
            onClick = onReload,
        )
        DropdownMenuItem(
            text = { Text(openExternalLabel) },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
            enabled = currentUrl.isNotBlank(),
            onClick = onOpenExternal,
        )
        DropdownMenuItem(
            text = { Text(copyUrlLabel) },
            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
            enabled = currentUrl.isNotBlank(),
            onClick = onCopyUrl,
        )
    }
}

/** 复制 URL 到剪贴板；成功返回 true，供宿主给出轻量反馈。 */
private fun copyUrl(
    context: Context,
    url: String,
): Boolean {
    if (url.isBlank()) return false
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
    clipboard.setPrimaryClip(ClipData.newPlainText("web_url", url))
    return true
}

/** 创建 WebView：脚本与文件访问仅按页面类型开放，减少本地文档被外部内容利用的面。 */
@SuppressLint("SetJavaScriptEnabled")
private fun createWebView(
    context: Context,
    client: WebViewClient,
    initialUrl: String,
    javaScriptEnabled: Boolean,
    noCache: Boolean,
): WebView =
    WebView(context).apply {
        settings.javaScriptEnabled = javaScriptEnabled
        settings.domStorageEnabled = javaScriptEnabled
        if (noCache) settings.cacheMode = WebSettings.LOAD_NO_CACHE
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        isForceDarkAllowed = false
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        webViewClient = client
        loadUrl(initialUrl, if (noCache) NO_CACHE_HEADERS else emptyMap())
    }

private fun isHttpUrl(url: String): Boolean = url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

/**
 * 是否为官网纯净阅读文档页：URL 查询参数带 `app=1` 且不带 `embed=1`。
 *
 * 与站点 `privacy.html` / `agreement.html` 内「隐藏顶部导航」脚本的约定保持一致
 * （站点按查询参数判定，而非整串子串），避免把外部地址误判为文档页。
 */
internal fun isAppDocUrl(url: String): Boolean =
    runCatching {
        val uri = url.toUri()
        uri.getQueryParameter("app") == "1" && uri.getQueryParameter("embed") != "1"
    }.getOrDefault(false)

/** 是否为「内置浏览器」打开的页面：URL 查询参数带 `embed=1`（带导航与菜单）。 */
internal fun isEmbedBrowserUrl(url: String): Boolean = runCatching { url.toUri().getQueryParameter("embed") == "1" }.getOrDefault(false)

/** 是否为官网隐私政策/用户服务协议等法律文档页（这些页面不使用 `embed=1`）。 */
internal fun isLegalDocUrl(url: String): Boolean =
    isOfficialSite(url) &&
        runCatching {
            url.toUri().path?.substringAfterLast('/') in setOf("privacy.html", "agreement.html")
        }.getOrDefault(false)

/** mailto:/tel: 等非网页链接交给系统；没有匹配应用时保持当前页。 */
private fun openWithSystem(
    context: Context,
    url: String,
) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        // 无匹配应用，忽略
    }
}
