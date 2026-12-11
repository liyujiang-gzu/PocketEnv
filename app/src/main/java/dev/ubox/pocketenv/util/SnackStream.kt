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

/**
 * ViewModel 的瞬时反馈流（各业务成功/失败时发射 [Snack]，宿主 Compose 收集展示）。
 *
 * <p>抽成共享单元，消除 ProjectViewModel/SettingsViewModel 完全一致的流配置与 lastSnack 字段。
 * replay=0 + 单槽 buffer + DROP_OLDEST：UI 未就绪时不阻塞后台线程。
 */
class SnackStream {
    /** 瞬时反馈流。 */
    val snacks =
        MutableSharedFlow<Snack>(
            extraBufferCapacity = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

    /** 最近一次投递的提示，供单测断言（生产运行只读不依赖）。 */
    @Volatile
    var lastSnack: Snack? = null

    /** 投递一条提示：记录到 [lastSnack] 并发射到 [snacks]。 */
    fun emit(
        message: String,
        long: Boolean = false,
    ) {
        val snack = Snack(message, long)
        lastSnack = snack
        snacks.tryEmit(snack)
    }
}
