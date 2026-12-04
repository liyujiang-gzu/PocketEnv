package dev.ubox.pocketenv.ui.compose.crash

import androidx.activity.compose.setContent
import dev.ubox.pocketenv.activity.CrashActivity
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme

/** Java Activity 的 Compose 入口：崩溃页。 */
fun CrashActivity.showCrashCompose(log: String, onRestart: Runnable, onExit: Runnable) {
  setContent {
    PocketEnvTheme {
      CrashScreen(
          log = log,
          onRestart = { onRestart.run() },
          onExit = { onExit.run() },
      )
    }
  }
}
