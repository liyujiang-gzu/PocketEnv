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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect

/** 一条待展示的瞬时消息。 */
data class Snack(
    val message: String,
    val long: Boolean = false,
)

/**
 * 应用级瞬时反馈：各 Activity 的 Compose 宿主调用 `SnackbarCollector`，
 * 把 [messages] 流接入 [SnackbarHostState]。非 Compose 代码通过共享的 `MutableSharedFlow`
 * 投递消息（见各 Activity 的 `snack(...)`），由此统一替代散落的 `Toast`。
 */
@Composable
fun SnackbarCollector(
    host: SnackbarHostState,
    messages: Flow<Snack>,
) {
    LaunchedEffect(host, messages) {
        messages.collect { snack ->
            host.showSnackbar(
                message = snack.message,
                duration = if (snack.long) SnackbarDuration.Long else SnackbarDuration.Short,
            )
        }
    }
}
