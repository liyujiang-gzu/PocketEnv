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
package dev.ubox.pocketenv.util

import dev.ubox.pocketenv.ui.compose.components.Snack
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * 瞬时反馈中枢：每个 Activity 持有一个实例，Compose 宿主用 [flow] 收集并展示，
 * 业务代码调 [show] 系列投递，统一替代 `Toast`。投递不会阻塞调用线程。
 */
class SnackbarMixin {
    private val flow: MutableSharedFlow<Snack>

    /** 最近一次投递的消息，供单测断言（生产运行只读不依赖）。 */
    @Volatile
    private var last: Snack? = null

    init {
        // replay=0 + 单槽 buffer + DROP_OLDEST：UI 未就绪时也不阻塞后台线程
        flow = MutableSharedFlow(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    }

    /** 供 Compose 宿主收集。 */
    fun flow(): SharedFlow<Snack> = flow

    /** 最近一次投递的消息文本；尚未投递时为 null。 */
    fun lastSnack(): Snack? = last

    fun show(message: CharSequence) {
        show(message, false)
    }

    fun show(
        message: CharSequence,
        longDuration: Boolean,
    ) {
        val snack = Snack(message.toString(), longDuration)
        last = snack
        flow.tryEmit(snack)
    }

    /**
     * 带确认按钮的投递：展示 [actionLabel]，用户点击时执行 [onAction]；自动消失不触发。
     * 用于需要二次确认的高危操作。
     */
    fun show(
        message: CharSequence,
        longDuration: Boolean,
        actionLabel: String,
        onAction: Runnable,
    ) {
        val snack = Snack(message.toString(), longDuration, actionLabel, onAction)
        last = snack
        flow.tryEmit(snack)
    }
}
