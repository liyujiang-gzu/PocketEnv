package dev.ubox.pocketenv.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 验证 Compose + Robolectric 测试链路可用；后续所有 Screen 测试都依赖它。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ComposeSmokeTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun 渲染一段文本() {
    compose.setContent { Text("compose-ok") }
    compose.onNodeWithText("compose-ok").assertIsDisplayed()
  }
}