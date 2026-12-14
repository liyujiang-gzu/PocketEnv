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
import android.os.Build
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import cn.qqtheme.pocketenv.R
import kotlinx.coroutines.launch

private val SCHEME_PREFIX = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):")

/**
 * 地址栏输入规范化为可加载的 http(s) URL。
 *
 * 无协议时补 `https://`；显式写了其他协议（`javascript:`、`file:`、`mailto:` 等）一律拒绝，
 * 避免把不安全协议交给 WebView。仅放行「主机:端口」这种不带协议的本机地址。
 */
fun normalizeHttpUrl(input: String): String? {
    val text = input.trim()
    if (text.isEmpty() || text.any { it.isWhitespace() }) return null
    if (isHttpUrl(text)) {
        val host = text.substringAfter("://").takeWhile { it != '/' && it != '?' && it != '#' }
        return text.takeIf { host.isNotBlank() }
    }
    val scheme = SCHEME_PREFIX.find(text)
    if (scheme != null) {
        val port = text.substring(scheme.range.last + 1).takeWhile { it != '/' }
        return if (port.isNotEmpty() && port.all { it.isDigit() }) "https://$text" else null
    }
    return "https://$text"
}

/**
 * WebView 页面：内置资产（`file:///android_asset/`）作为文档阅读页，不显示地址栏；
 * http/https 页面作为内置浏览器，显示地址栏，右上角提供「用浏览器打开 / 复制 URL」菜单。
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
    snackbarHostState: SnackbarHostState? = null,
) {
    val context = LocalContext.current
    val openExternal by rememberUpdatedState(onOpenExternal)
    val showAddressBar = isHttpUrl(initialUrl)
    val address = remember(initialUrl) { mutableStateOf(initialUrl) }
    val loading = remember(initialUrl) { mutableStateOf(true) }
    val error = remember(initialUrl) { mutableStateOf<String?>(null) }
    val webView = remember(initialUrl) { mutableStateOf<WebView?>(null) }
    val menuExpanded = remember(initialUrl) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val loadFailedMsg = stringResource(R.string.web_load_failed, "%s")
    val invalidUrlMsg = stringResource(R.string.web_invalid_url)
    val urlCopiedMsg = stringResource(R.string.web_url_copied)
    val menuLabel = stringResource(R.string.web_menu)
    val openExternalLabel = stringResource(R.string.web_open_external)
    val copyUrlLabel = stringResource(R.string.web_copy_url)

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
                    if (showAddressBar && url != null) address.value = url
                }

                override fun onPageFinished(
                    view: WebView,
                    url: String?,
                ) {
                    loading.value = false
                    if (showAddressBar && url != null) address.value = url
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest,
                ): Boolean {
                    val url = request.url.toString()
                    return when {
                        isHttpUrl(url) ->
                            if (showAddressBar) {
                                false
                            } else {
                                openExternal?.invoke(url)
                                true
                            }
                        // 文档页允许加载同目录内置资产；其余 file:// 一律拦截
                        url.startsWith("file:///android_asset/") && !showAddressBar -> false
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

    val handleBack = {
        val view = webView.value
        if (showAddressBar && view?.canGoBack() == true) {
            view.goBack()
        } else {
            onBack()
        }
    }
    BackHandler { handleBack() }

    PageScaffold(
        title = title,
        onBack = handleBack,
        snackbarHostState = snackbarHostState,
        actions = {
            if (showAddressBar) {
                WebPageMenu(
                    expanded = menuExpanded.value,
                    onExpandedChange = { menuExpanded.value = it },
                    currentUrl = address.value,
                    menuLabel = menuLabel,
                    openExternalLabel = openExternalLabel,
                    copyUrlLabel = copyUrlLabel,
                    onOpenExternal = {
                        menuExpanded.value = false
                        openWithSystem(context, address.value)
                    },
                    onCopyUrl = {
                        menuExpanded.value = false
                        if (copyUrl(context, address.value)) {
                            // 轻量反馈统一走全局 Snackbar（非模态 Dialog 承载，层级高于弹窗）
                            snackbarHostState?.let { host ->
                                scope.launch {
                                    host.showSnackbar(urlCopiedMsg, duration = SnackbarDuration.Short)
                                }
                            }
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
            if (showAddressBar) {
                AddressBar(
                    address = address,
                    onGo = { input ->
                        val url = normalizeHttpUrl(input)
                        if (url == null) {
                            error.value = invalidUrlMsg
                        } else {
                            address.value = url
                            webView.value?.loadUrl(url)
                        }
                    },
                    onReload = { webView.value?.reload() },
                )
            }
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
                        initialUrl = initialUrl,
                        javaScriptEnabled = showAddressBar,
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

@Composable
private fun AddressBar(
    address: MutableState<String>,
    onGo: (String) -> Unit,
    onReload: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = address.value,
            onValueChange = { address.value = it },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.web_address_hint)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onGo(address.value) }),
            modifier =
                Modifier
                    .weight(1f)
                    .testTag(TestTags.WEB_ADDRESS),
        )
        IconButton(onClick = { onGo(address.value) }, modifier = Modifier.testTag(TestTags.WEB_GO)) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = stringResource(R.string.web_go))
        }
        IconButton(onClick = onReload) {
            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.web_reload))
        }
    }
}

/** 内置浏览器右上角菜单：用浏览器打开 / 复制 URL。 */
@Composable
private fun WebPageMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    currentUrl: String,
    menuLabel: String,
    openExternalLabel: String,
    copyUrlLabel: String,
    onOpenExternal: () -> Unit,
    onCopyUrl: () -> Unit,
) {
    Box {
        IconButton(onClick = { onExpandedChange(true) }, modifier = Modifier.testTag(TestTags.WEB_MENU)) {
            Icon(Icons.Default.MoreVert, contentDescription = menuLabel)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            DropdownMenuItem(
                text = { Text(openExternalLabel) },
                enabled = currentUrl.isNotBlank(),
                onClick = onOpenExternal,
            )
            DropdownMenuItem(
                text = { Text(copyUrlLabel) },
                enabled = currentUrl.isNotBlank(),
                onClick = onCopyUrl,
            )
        }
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
): WebView =
    WebView(context).apply {
        settings.javaScriptEnabled = javaScriptEnabled
        settings.domStorageEnabled = javaScriptEnabled
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            isForceDarkAllowed = false
        }
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        webViewClient = client
        loadUrl(initialUrl)
    }

private fun isHttpUrl(url: String): Boolean = url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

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
