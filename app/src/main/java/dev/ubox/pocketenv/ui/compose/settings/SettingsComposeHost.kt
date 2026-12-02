package dev.ubox.pocketenv.ui.compose.settings

import androidx.activity.compose.setContent
import dev.ubox.pocketenv.SettingsActivity
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme

/** 设置页的 Compose 入口。 */
fun SettingsActivity.showSettingsCompose(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
  setContent {
    PocketEnvTheme {
      SettingsScreen(state = state, callbacks = callbacks)
    }
  }
}
