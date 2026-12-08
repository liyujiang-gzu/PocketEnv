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
package dev.ubox.pocketenv.ui.compose.terminal

import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import com.termux.view.TerminalView
import dev.ubox.pocketenv.activity.TerminalActivity
import dev.ubox.pocketenv.ui.compose.components.Snack
import dev.ubox.pocketenv.ui.compose.components.SnackbarCollector
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import kotlinx.coroutines.flow.Flow

/** 终端页的 Compose 入口；TerminalView 由 Activity 创建后交给 AndroidView 承载。 */
fun TerminalActivity.showTerminalCompose(
    state: TerminalUiState,
    callbacks: TerminalCallbacks,
    terminalView: TerminalView,
    snackbarHostState: SnackbarHostState,
    snackMessages: Flow<Snack>,
) {
    setContent {
        PocketEnvTheme {
            val snackbarRemainingSeconds = remember { mutableIntStateOf(0) }
            SnackbarCollector(
                host = snackbarHostState,
                messages = snackMessages,
                remainingSeconds = snackbarRemainingSeconds,
            )
            TerminalScreen(
                state = state,
                callbacks = callbacks,
                terminalView = terminalView,
                snackbarHostState = snackbarHostState,
                snackbarRemainingSeconds = snackbarRemainingSeconds,
            )
        }
    }
}
