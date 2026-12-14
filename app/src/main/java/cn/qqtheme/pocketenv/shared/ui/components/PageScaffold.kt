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

import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.system.ui.theme.PocketDarkColors
import cn.qqtheme.pocketenv.system.ui.theme.PocketEnvTheme
import cn.qqtheme.pocketenv.system.ui.theme.PocketOnSurface
import cn.qqtheme.pocketenv.system.ui.theme.PocketOutlineHigh
import cn.qqtheme.pocketenv.system.ui.theme.PocketSnackbarSurface
import cn.qqtheme.pocketenv.system.ui.theme.pocketCyan
import kotlin.OptIn

/** 页面内容默认最大宽度：平板/折叠屏上避免列表与长文被拉得过宽，手机不受影响。 */
val DefaultMaxContentWidth: Dp = 720.dp

/**
 * 二级/一级页面统一骨架：TopAppBar（可选返回）+ 状态栏/导航栏 insets。
 *
 * 内容区在宽屏下居中并限制最大宽度（[maxContentWidth]），顶栏仍占满全宽；
 * Scaffold 的 [PaddingValues] 已由骨架自身消费，传给 [content] 的为空值，
 * 调用方无需（也不应）再应用一次。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    navActions: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    snackbarRemainingSeconds: MutableState<Int>? = null,
    maxContentWidth: Dp? = DefaultMaxContentWidth,
    content: @Composable (PaddingValues) -> Unit,
) {
    Box(modifier = modifier) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        // 标题只占一行：超长时先省略，再以跑马灯滚动展示全文。
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.basicMarquee(),
                        )
                    },
                    navigationIcon = {
                        if (onBack != null) {
                            IconButton(onClick = onBack, modifier = Modifier.testTag(TestTags.BACK)) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.action_back),
                                )
                            }
                            navActions()
                        }
                    },
                    actions = actions,
                )
            },
            bottomBar = bottomBar,
            content = { padding ->
                Box(
                    modifier =
                        Modifier
                            .padding(padding)
                            .consumeWindowInsets(padding)
                            .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .then(
                                    if (maxContentWidth != null) {
                                        Modifier.widthIn(max = maxContentWidth)
                                    } else {
                                        Modifier
                                    },
                                ).fillMaxSize()
                                .testTag(TestTags.PAGE_CONTENT),
                    ) {
                        content(PaddingValues())
                    }
                }
            },
        )
        snackbarHostState?.let { hostState ->
            // 仅在有 snackbar 数据时挂载覆盖层，避免空层存在
            if (hostState.currentSnackbarData != null) {
                GlobalSnackbarOverlay(
                    hostState = hostState,
                    remainingSeconds = snackbarRemainingSeconds,
                )
            }
        }
    }
}

/**
 * 全局瞬时反馈：Dialog 承载 Snackbar（独立窗口，层级高于任何 AlertDialog），
 * 设置 FLAG_NOT_TOUCH_MODAL 让点击穿透到下层页面、不锁定交互；
 * 内容锚定底部、全宽且两侧留空隙，由倒计时/关闭按钮收场。
 */
@Composable
private fun GlobalSnackbarOverlay(
    hostState: SnackbarHostState,
    remainingSeconds: MutableState<Int>? = null,
) {
    val view = LocalView.current
    // 使 Dialog 不拦截触摸：窗口内可点（关闭/操作按钮），点击窗口外穿透给下方页面。
    SideEffect {
        (view.rootView.layoutParams as? WindowManager.LayoutParams)?.let { lp ->
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
    }
    Dialog(
        onDismissRequest = { hostState.currentSnackbarData?.dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            // Snackbar 统一暗黑风格：品牌深色背景 + 浅色文字（不随系统浅/深色切换）。
            MaterialTheme(colorScheme = PocketDarkColors) {
                SnackbarHost(hostState) { data ->
                    androidx.compose.material3.Surface(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                        shape = androidx.compose.material3.SnackbarDefaults.shape,
                        color = PocketSnackbarSurface,
                        contentColor = PocketOnSurface,
                        border = BorderStroke(1.dp, PocketOutlineHigh.copy(alpha = 0.7f)),
                        shadowElevation = 12.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = data.visuals.message,
                                modifier = Modifier.weight(1f),
                            )
                            // 显示倒计时（如果提供）
                            if (remainingSeconds != null && remainingSeconds.value > 0) {
                                Spacer(modifier = Modifier.padding(horizontal = 8.dp))
                                Text(
                                    text = "${remainingSeconds.value}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PocketOnSurface.copy(alpha = 0.7f),
                                )
                            }
                            // 显示操作按钮（如果有）
                            data.visuals.actionLabel?.let { actionLabel ->
                                Spacer(modifier = Modifier.padding(horizontal = 8.dp))
                                androidx.compose.material3.TextButton(
                                    onClick = { data.performAction() },
                                    contentPadding =
                                        androidx.compose.foundation.layout
                                            .PaddingValues(0.dp),
                                ) {
                                    Text(
                                        text = actionLabel,
                                        color = pocketCyan,
                                    )
                                }
                            }
                            // 右侧关闭按钮：不等倒计时或 action，用户可主动收起消息
                            IconButton(
                                onClick = { data.dismiss() },
                                modifier = Modifier.testTag(TestTags.SNACKBAR_CLOSE),
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = stringResource(R.string.dialog_close),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "PageScaffold with back")
@Composable
private fun PageScaffoldPreview() {
    PocketEnvTheme(useDynamicColor = false) {
        PageScaffold(
            title = "Settings",
            onBack = {},
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                Text("Content", modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Preview(name = "PageScaffold no back")
@Composable
private fun PageScaffoldNoBackPreview() {
    PocketEnvTheme(useDynamicColor = false) {
        PageScaffold(title = "Projects") { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                Text("Content", modifier = Modifier.padding(16.dp))
            }
        }
    }
}
