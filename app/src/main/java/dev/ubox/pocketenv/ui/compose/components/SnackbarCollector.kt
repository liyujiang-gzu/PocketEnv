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
package dev.ubox.pocketenv.ui.compose.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** 一条待展示的瞬时消息；可选携带 [actionLabel] 与 [onAction]，点击按钮时执行 [onAction]。 */
data class Snack
    @JvmOverloads
    constructor(
        val message: String,
        val long: Boolean = false,
        val actionLabel: String? = null,
        val onAction: Runnable? = null,
    )

/**
 * 应用级瞬时反馈：各 Activity 的 Compose 宿主调用 `SnackbarCollector`，
 * 把 [messages] 流接入 [SnackbarHostState]。非 Compose 代码通过共享的 `MutableSharedFlow`
 * 投递消息（见各 Activity 的 `snack(...)`），由此统一替代散落的 `Toast`。
 *
 * 倒计时状态通过 [remainingSeconds] 暴露，供自定义 SnackbarHost 显示剩余秒数。
 */
@Composable
fun SnackbarCollector(
    host: SnackbarHostState,
    messages: Flow<Snack>,
    remainingSeconds: MutableState<Int> = remember { mutableIntStateOf(0) },
) {
    LaunchedEffect(host, messages) {
        messages.collect { snack ->
            val durationMs = if (snack.long) SnackbarDurations.LONG_MS else SnackbarDurations.MEDIUM_MS
            remainingSeconds.value = (durationMs / 1000).toInt()

            // Material 3 没有 Medium 时长：用 Indefinite 显示，倒计时归零时主动关闭。
            val countdownJob =
                launch {
                    while (remainingSeconds.value > 0) {
                        delay(1000)
                        remainingSeconds.value -= 1
                    }
                    host.currentSnackbarData?.dismiss()
                }
            val result =
                host.showSnackbar(
                    message = snack.message,
                    actionLabel = snack.actionLabel,
                    duration = SnackbarDuration.Indefinite,
                )
            // 无论用户点击 action 还是自动/手动关闭，都停止倒计时，避免误关下一条消息。
            countdownJob.cancel()
            if (result == SnackbarResult.ActionPerformed) {
                snack.onAction?.run()
            }
            // Snackbar 消失后重置倒计时
            remainingSeconds.value = 0
        }
    }
}
