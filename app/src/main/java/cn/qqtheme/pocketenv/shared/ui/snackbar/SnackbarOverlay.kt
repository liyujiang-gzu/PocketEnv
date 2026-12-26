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
package cn.qqtheme.pocketenv.shared.ui.snackbar

import android.content.ClipData
import android.content.ClipboardManager
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Snackbar 模态遮罩透明度：与 M3 对话框 scrim 同级视觉。 */
private const val SNACKBAR_SCRIM_ALPHA = 0.32f

/**
 * 全局瞬时反馈覆盖层：挂在应用根节点一次，独占消费 [SnackbarManager] 的投递。
 *
 * <p>用 Dialog 承载（独立窗口，层级高于任何 AlertDialog 与页面），与全部对话框一致：
 * 模态遮罩期间下层不可交互，点遮罩或返回键即收起。
 * 停留时长由 [SnackbarDuration] 决定，倒计时归零或用户关闭/点击操作后收起。
 * 等待模式（[SnackbarManager.loading]）例外：不可手动关闭，只能由代码收起。
 */
@Composable
fun SnackbarOverlay() {
    val host = SnackbarManager.snackbarHostState
    val current = remember { mutableStateOf<SnackbarMessage?>(null) }
    val remainingSeconds = remember { mutableIntStateOf(0) }
    // 展示端销毁（Activity 重建、换测试用例）时丢弃排队中的消息：没有展示端时攒下的提示已过期，
    // 否则它们会在下一个不相关时刻冒出来。正在展示的那条随窗口一起消失。
    DisposableEffect(Unit) {
        onDispose { SnackbarManager.clearQueue() }
    }
    // 收集器先于展示层挂载：提示在展示端存活期间只排队、不丢失。
    LaunchedEffect(host) {
        while (true) {
            val snack = SnackbarManager.next()
            // 等待模式期间暂缓展示普通消息：先等它收起，避免提示在遮罩下倒计时消失。
            if (SnackbarManager.loadingState.value != null) {
                snapshotFlow { SnackbarManager.loadingState.value }.first { it == null }
            }
            current.value = snack
            remainingSeconds.intValue = (snack.duration.millis / 1_000).toInt()
            // Material 3 没有 Medium 时长：统一用 Indefinite 展示，倒计时归零时主动关闭。
            val countdown =
                launch {
                    while (remainingSeconds.intValue > 0) {
                        delay(1_000)
                        remainingSeconds.intValue -= 1
                    }
                    host.currentSnackbarData?.dismiss()
                }
            val result =
                host.showSnackbar(
                    message = snack.message,
                    actionLabel = snack.actionLabel,
                    duration = androidx.compose.material3.SnackbarDuration.Indefinite,
                )
            // 无论自动/手动关闭还是点了操作，都停止倒计时，避免误关下一条消息。
            countdown.cancel()
            remainingSeconds.intValue = 0
            if (result == SnackbarResult.ActionPerformed) snack.onAction?.run()
        }
    }
    val loading = SnackbarManager.loadingState.value
    val snack = current.value
    when {
        loading != null -> LoadingDialog(loading)
        snack != null && host.currentSnackbarData != null -> SnackbarDialog(host, snack, remainingSeconds)
    }
}

/**
 * 等待模式浮层：与普通提示同一视觉，但用转圈代替图标，且不可手动关闭
 * （无倒计时、无操作/关闭按钮，遮罩与返回键均不响应），只能由 [SnackbarManager.hideLoading] 收起。
 */
@Composable
private fun LoadingDialog(snack: SnackbarMessage) {
    SnackbarDialogShell(
        dismissOnBackPress = false,
        dismissOnClickOutside = false,
        onDismissRequest = {},
    ) {
        val visible = remember { MutableTransitionState(false) }
        visible.targetState = true
        AnimatedVisibility(
            visibleState = visible,
            enter = slideInVertically(animationSpec = tween(250)) { it } + fadeIn(tween(250)),
        ) {
            LoadingRow(snack)
        }
    }
}

@Composable
private fun SnackbarDialog(
    host: SnackbarHostState,
    snack: SnackbarMessage,
    remainingSeconds: MutableIntState,
) {
    SnackbarDialogShell(
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        onDismissRequest = { host.currentSnackbarData?.dismiss() },
    ) {
        // 遮罩点击层：点空白处即收起（按钮自身消费点击，不会误触）
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .testTag(TestTags.SNACKBAR_SCRIM)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { host.currentSnackbarData?.dismiss() },
        )
        // 每次新消息都是一次新建（Dialog 随消息挂载），故从 false 起播即入场动画。
        val visible = remember { MutableTransitionState(false) }
        visible.targetState = true
        AnimatedVisibility(
            visibleState = visible,
            enter = slideInVertically(animationSpec = tween(250)) { it } + fadeIn(tween(250)),
        ) {
            SnackbarHost(hostState = host) { data ->
                SnackbarRow(snack, data, remainingSeconds.intValue)
            }
        }
    }
}

/** 两类浮层共用的 Dialog 壳：独立窗口 + 模态遮罩 + 底部对齐。 */
@Composable
private fun SnackbarDialogShell(
    dismissOnBackPress: Boolean,
    dismissOnClickOutside: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = dismissOnBackPress,
                dismissOnClickOutside = dismissOnClickOutside,
                decorFitsSystemWindows = false,
            ),
    ) {
        // 窗口样式只能在拿到 Dialog 的 Window 之后调整（内容视图的父容器即窗口根）。
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.apply {
                // 模态遮罩：与全部对话框一致，遮罩期间下层不可交互
                setDimAmount(SNACKBAR_SCRIM_ALPHA)
                addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
        }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(16.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            content()
        }
    }
}

@Composable
private fun SnackbarRow(
    snack: SnackbarMessage,
    data: SnackbarData,
    remainingSeconds: Int,
) {
    val colors = snackbarColors(snack.type)
    SnackbarSurface(snack) {
        Icon(
            imageVector = iconFor(snack.type),
            contentDescription = null,
            tint = colors.content,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = data.visuals.message,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .weight(1f)
                    .testTag(TestTags.SNACKBAR_MESSAGE)
                    .copyOnLongPress(snack.message)
                    // 瞬时提示必须播报：错误打断当前朗读，其余排队
                    .semantics {
                        liveRegion =
                            if (snack.type == SnackbarType.ERROR) LiveRegionMode.Assertive else LiveRegionMode.Polite
                    },
        )
        if (remainingSeconds > 0) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${remainingSeconds}s",
                style = MaterialTheme.typography.labelSmall,
                color = colors.content.copy(alpha = 0.7f),
            )
        }
        data.visuals.actionLabel?.let { actionLabel ->
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = { data.performAction() },
                contentPadding = PaddingValues(0.dp),
            ) {
                Text(text = actionLabel, color = colors.action)
            }
        }
        // 右侧关闭按钮：不等倒计时或 action，用户可主动收起消息。
        IconButton(
            onClick = { data.dismiss() },
            modifier = Modifier.testTag(TestTags.SNACKBAR_CLOSE),
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.dialog_close),
                tint = colors.content.copy(alpha = 0.7f),
            )
        }
    }
}

/** 等待模式行：转圈 + 文案，没有倒计时、操作与关闭按钮。 */
@Composable
private fun LoadingRow(snack: SnackbarMessage) {
    val colors = snackbarColors(snack.type)
    SnackbarSurface(snack) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp).testTag(TestTags.SNACKBAR_LOADING),
            strokeWidth = 2.dp,
            color = colors.action,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = snack.message,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .weight(1f)
                    .testTag(TestTags.SNACKBAR_MESSAGE)
                    .copyOnLongPress(snack.message)
                    // 等待态同样播报，让读屏用户知道任务已开始
                    .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/**
 * 长按复制全文到剪贴板：只接管长按手势，单击行为不变（仍穿透遮罩关闭）。
 * 触觉反馈确认操作；Android 13+ 系统自带「已复制」提示，此处不再额外弹出。
 * 复制 [text] 为完整消息，而非 maxLines 截断后的显示文本。
 */
private fun Modifier.copyOnLongPress(
    text: String,
): Modifier =
    composed {
        val haptic = LocalHapticFeedback.current
        val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
        pointerInput(text) {
            detectTapGestures(
                onLongPress = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("message", text))
                },
            )
        }
    }

@Composable
private fun SnackbarSurface(
    snack: SnackbarMessage,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = snackbarColors(snack.type)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SnackbarDefaults.shape,
        color = colors.container,
        contentColor = colors.content,
        border = BorderStroke(1.dp, colors.content.copy(alpha = 0.18f)),
        shadowElevation = 12.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

private fun iconFor(type: SnackbarType): ImageVector =
    when (type) {
        SnackbarType.SUCCESS -> Icons.Filled.CheckCircle
        SnackbarType.WARNING -> Icons.Filled.Warning
        SnackbarType.ERROR -> Icons.Filled.Error
        // 等待模式用转圈代替图标，此分支不会被 [SnackbarRow] 取用
        SnackbarType.INFO, SnackbarType.LOADING -> Icons.Filled.Info
    }
