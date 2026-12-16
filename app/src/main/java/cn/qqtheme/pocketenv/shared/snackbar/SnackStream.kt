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
package cn.qqtheme.pocketenv.shared.snackbar

import cn.qqtheme.pocketenv.shared.state.Snack
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * 瞬时反馈中枢：ViewModel 与宿主 Controller 共用的 Snackbar 投递端。
 *
 * <p>抽成共享单元，消除各 ViewModel/Activity 完全一致的流配置与 lastSnack 字段。
 * replay=0 + 单槽 buffer + DROP_OLDEST：UI 未就绪时不阻塞调用线程。
 */
class SnackStream {
    private val flow =
        MutableSharedFlow<Snack>(
            extraBufferCapacity = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

    /** 瞬时反馈流，供 Compose 宿主收集。 */
    val snacks: SharedFlow<Snack> = flow

    /** 最近一次投递的提示，供单测断言（生产运行只读不依赖）。 */
    @Volatile
    var lastSnack: Snack? = null

    /** 投递一条提示。 */
    fun emit(
        message: CharSequence,
        long: Boolean = false,
    ) {
        emit(Snack(message.toString(), long))
    }

    /**
     * 带确认按钮的投递：展示 [actionLabel]，用户点击时执行 [onAction]；自动消失不触发。
     * 用于需要二次确认的高危操作。
     */
    fun emit(
        message: CharSequence,
        long: Boolean,
        actionLabel: String,
        onAction: Runnable,
    ) {
        emit(Snack(message.toString(), long, actionLabel, onAction))
    }

    /** 投递已组装好的提示（供需要自定义 action 的调用方）。 */
    fun emit(snack: Snack) {
        lastSnack = snack
        flow.tryEmit(snack)
    }
}
