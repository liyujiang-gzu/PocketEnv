package dev.ubox.pocketenv.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dev.ubox.pocketenv.ui.compose.components.DialogState
import dev.ubox.pocketenv.ui.compose.components.ListRow
import dev.ubox.pocketenv.ui.compose.components.PocketDialog
import dev.ubox.pocketenv.ui.compose.components.SectionCard
import dev.ubox.pocketenv.ui.compose.components.TestTags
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
class ComponentsTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun 列表行点击回调() {
    var clicks = 0
    compose.setContent {
      PocketEnvTheme(useDynamicColor = false) {
        ListRow(title = "web", subtitle = "Vue 3", onClick = { clicks++ })
      }
    }
    compose.onNodeWithText("web").performClick()
    assertEquals(1, clicks)
  }

  @Test
  fun 分区卡片显示标题与内容() {
    compose.setContent {
      PocketEnvTheme(useDynamicColor = false) {
        SectionCard(title = "项目") { Text("内容") }
      }
    }
    compose.onNodeWithText("项目").assertIsDisplayed()
    compose.onNodeWithText("内容").assertIsDisplayed()
  }

  @Test
  fun 确认弹窗点击确认后回调() {
    var confirmed = false
    compose.setContent {
      PocketEnvTheme(useDynamicColor = false) {
        PocketDialog(
            DialogState.Confirm(
                title = "删除项目",
                message = "不可撤销",
                confirmLabel = "删除",
                danger = true,
                onDismiss = { },
                onConfirm = { confirmed = true },
            ))
      }
    }
    compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
    assertTrue(confirmed)
  }

  @Test
  fun 输入弹窗返回输入文本() {
    var value: String? = null
    compose.setContent {
      PocketEnvTheme(useDynamicColor = false) {
        PocketDialog(
            DialogState.Input(
                title = "克隆项目",
                hint = "git URL",
                initial = "",
                confirmLabel = "克隆",
                error = null,
                onDismiss = {},
                onConfirm = { value = it },
            ))
      }
    }
    compose.onNodeWithTag(TestTags.DIALOG_INPUT).performTextInput("https://example.com/a.git")
    compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
    assertEquals("https://example.com/a.git", value)
  }
}