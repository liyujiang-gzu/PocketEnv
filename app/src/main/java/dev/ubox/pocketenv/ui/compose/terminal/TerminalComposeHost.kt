package dev.ubox.pocketenv.ui.compose.terminal

import androidx.activity.compose.setContent
import com.termux.view.TerminalView
import dev.ubox.pocketenv.activity.TerminalActivity
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme

/** 终端页的 Compose 入口；TerminalView 由 Activity 创建后交给 AndroidView 承载。 */
fun TerminalActivity.showTerminalCompose(
    state: TerminalUiState,
    callbacks: TerminalCallbacks,
    terminalView: TerminalView,
) {
  setContent {
    PocketEnvTheme {
      TerminalScreen(state = state, callbacks = callbacks, terminalView = terminalView)
    }
  }
}
