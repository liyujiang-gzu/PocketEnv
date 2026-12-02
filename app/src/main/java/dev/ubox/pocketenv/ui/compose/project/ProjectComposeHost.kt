package dev.ubox.pocketenv.ui.compose.project

import androidx.activity.compose.setContent
import dev.ubox.pocketenv.ProjectActivity
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme

/** Java Activity 的 Compose 入口：统一挂载主题与项目台。 */
fun ProjectActivity.showProjectHubCompose(
    state: ProjectUiState,
    callbacks: ProjectHubCallbacks,
) {
  setContent {
    PocketEnvTheme {
      ProjectHubScreen(state = state, callbacks = callbacks)
    }
  }
}
