package dev.ubox.pocketenv.ui.compose.project

import androidx.activity.compose.setContent
import dev.ubox.pocketenv.activity.ProjectActivity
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

/** 首次安装流程的 Compose 入口。 */
fun ProjectActivity.showInstallCompose(
    state: InstallUiState,
    callbacks: InstallCallbacks,
) {
  setContent {
    PocketEnvTheme {
      InstallScreen(state = state, callbacks = callbacks)
    }
  }
}
