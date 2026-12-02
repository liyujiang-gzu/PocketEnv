package dev.ubox.pocketenv.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.ubox.pocketenv.ui.compose.components.TestTags
import dev.ubox.pocketenv.ui.compose.license.LicenseComponent
import dev.ubox.pocketenv.ui.compose.license.LicenseListCallbacks
import dev.ubox.pocketenv.ui.compose.license.ThirdPartyScreen
import dev.ubox.pocketenv.ui.compose.license.ThirdPartyUiState
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThirdPartyScreenTest {
  @get:Rule val compose = createComposeRule()

  private class RecordingCallbacks : LicenseListCallbacks {
    var back = false
    var clicked: LicenseComponent? = null

    override fun onBack() { back = true }
    override fun onComponentClick(component: LicenseComponent) { clicked = component }
  }

  private fun render(state: ThirdPartyUiState, callbacks: LicenseListCallbacks) {
    compose.setContent {
      PocketEnvTheme(useDynamicColor = false) {
        ThirdPartyScreen(state = state, callbacks = callbacks)
      }
    }
  }

  private val sample = listOf(
      LicenseComponent("Retrofit", "2.11.0", "Apache-2.0", null, null),
      LicenseComponent("proot", null, "GPL-2.0", "https://proot.me", "licenses/proot-COPYING.txt"),
  )

  @Test
  fun 列表展示组件名与许可版本() {
    val state = ThirdPartyUiState().apply { components = sample }
    render(state, RecordingCallbacks())

    compose.onNodeWithText("Retrofit").assertIsDisplayed()
    compose.onNodeWithText("Apache-2.0 · 2.11.0").assertIsDisplayed()
    compose.onNodeWithText("proot").assertIsDisplayed()
    compose.onNodeWithText("GPL-2.0").assertIsDisplayed()
  }

  @Test
  fun 点击条目回调对应组件() {
    val callbacks = RecordingCallbacks()
    val state = ThirdPartyUiState().apply { components = sample }
    render(state, callbacks)

    compose.onNodeWithTag(TestTags.license(1)).performClick()
    assertEquals(sample[1], callbacks.clicked)
  }

  @Test
  fun 无数据时展示空态() {
    val state = ThirdPartyUiState().apply { loadError = "清单损坏" }
    render(state, RecordingCallbacks())

    compose.onNodeWithTag(TestTags.LICENSE_EMPTY).assertIsDisplayed()
    compose.onNodeWithText("清单损坏").assertIsDisplayed()
  }

  @Test
  fun 返回箭头触发回调() {
    val callbacks = RecordingCallbacks()
    render(ThirdPartyUiState(), callbacks)

    compose.onNodeWithTag(TestTags.BACK).performClick()
    assertTrue(callbacks.back)
  }
}
