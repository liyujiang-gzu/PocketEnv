package dev.ubox.pocketenv.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.ubox.pocketenv.ui.compose.components.TestTags
import dev.ubox.pocketenv.ui.compose.license.LicenseDetailCallbacks
import dev.ubox.pocketenv.ui.compose.license.LicenseDetailScreen
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LicenseDetailScreenTest {
  @get:Rule val compose = createComposeRule()

  private class RecordingCallbacks : LicenseDetailCallbacks {
    var back = false
    override fun onBack() { back = true }
  }

  @Test
  fun 展示标题与正文() {
    compose.setContent {
      PocketEnvTheme(useDynamicColor = false) {
        LicenseDetailScreen("Retrofit", "许可：Apache-2.0\n版本：2.11.0", RecordingCallbacks())
      }
    }

    compose.onNodeWithText("Retrofit").assertIsDisplayed()
    compose.onNodeWithText("许可：Apache-2.0\n版本：2.11.0").assertIsDisplayed()
  }

  @Test
  fun 返回箭头触发回调() {
    val callbacks = RecordingCallbacks()
    compose.setContent {
      PocketEnvTheme(useDynamicColor = false) {
        LicenseDetailScreen("标题", "正文", callbacks)
      }
    }

    compose.onNodeWithTag(TestTags.BACK).performClick()
    assertTrue(callbacks.back)
  }
}
