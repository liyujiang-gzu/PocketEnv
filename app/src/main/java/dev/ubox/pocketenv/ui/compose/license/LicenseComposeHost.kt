package dev.ubox.pocketenv.ui.compose.license

import androidx.activity.compose.setContent
import dev.ubox.pocketenv.LicenseDetailActivity
import dev.ubox.pocketenv.ThirdPartyActivity
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme

/** 第三方许可列表的 Compose 入口。 */
fun ThirdPartyActivity.showThirdPartyCompose(
    state: ThirdPartyUiState,
    callbacks: LicenseListCallbacks,
) {
  setContent {
    PocketEnvTheme {
      ThirdPartyScreen(state = state, callbacks = callbacks)
    }
  }
}

/** 许可详情页的 Compose 入口。 */
fun LicenseDetailActivity.showLicenseDetailCompose(
    title: String,
    body: String,
    callbacks: LicenseDetailCallbacks,
) {
  setContent {
    PocketEnvTheme {
      LicenseDetailScreen(title = title, body = body, callbacks = callbacks)
    }
  }
}
