package dev.ubox.pocketenv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import dev.ubox.pocketenv.ui.compose.theme.PocketOrange
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemeTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `关闭动态色时使用品牌橙`() {
    var primary: Color? = null
    compose.setContent {
      PocketEnvTheme(useDynamicColor = false) {
        primary = MaterialTheme.colorScheme.primary
        Text("theme")
      }
    }
    compose.onNodeWithText("theme").assertExists()
    assertEquals(PocketOrange, primary)
  }
}
