package dev.ubox.pocketenv.ui.compose.terminal

import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarHostState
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
      SnackbarCollector(host = snackbarHostState, messages = snackMessages)
      TerminalScreen(
          state = state,
          callbacks = callbacks,
          terminalView = terminalView,
          snackbarHostState = snackbarHostState,
      )
    }
  }
}
