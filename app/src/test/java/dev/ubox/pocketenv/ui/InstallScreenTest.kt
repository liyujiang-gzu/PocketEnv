package dev.ubox.pocketenv.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dev.ubox.pocketenv.runtime.RootfsDownloader
import dev.ubox.pocketenv.ui.compose.components.TestTags
import dev.ubox.pocketenv.ui.compose.project.InstallCallbacks
import dev.ubox.pocketenv.ui.compose.project.InstallPhase
import dev.ubox.pocketenv.ui.compose.project.InstallScreen
import dev.ubox.pocketenv.ui.compose.project.InstallUiState
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class InstallScreenTest {
  @get:Rule val compose = createComposeRule()

  private class RecordingCallbacks : InstallCallbacks {
    var started = -1
    var customUrl = ""
    var cancelled = false
    var retried = false

    override fun onStartInstall(sourceIndex: Int, customUrl: String) {
      started = sourceIndex
      this.customUrl = customUrl
    }

    override fun onCancelInstall() { cancelled = true }
    override fun onRetryInstall() { retried = true }
  }

  private fun render(
      callbacks: InstallCallbacks,
      state: InstallUiState = InstallUiState(),
  ) {
    compose.setContent {
      PocketEnvTheme(useDynamicColor = false) {
        InstallScreen(state = state, callbacks = callbacks)
      }
    }
  }

  @Test
  fun 内置源之后多一个自定义选项() {
    render(RecordingCallbacks())
    RootfsDownloader.SOURCES.indices.forEach {
      compose.onNodeWithTag(TestTags.source(it)).assertIsDisplayed()
    }
    compose.onNodeWithTag(TestTags.source(RootfsDownloader.SOURCES.size)).assertIsDisplayed()
  }

  @Test
  fun 自定义输入框仅在选中自定义时显示() {
    render(RecordingCallbacks())
    val customIndex = RootfsDownloader.SOURCES.size
    compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_URL).assertDoesNotExist()

    compose.onNodeWithTag(TestTags.source(customIndex)).performClick()
    compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_URL).assertIsDisplayed()

    compose.onNodeWithTag(TestTags.source(0)).performClick()
    compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_URL).assertDoesNotExist()
  }

  @Test
  fun 默认下载第一个内置源() {
    val callbacks = RecordingCallbacks()
    render(callbacks)
    compose.onNodeWithTag(TestTags.INSTALL_NEXT).performClick()
    assertEquals(0, callbacks.started)
    assertEquals("", callbacks.customUrl)
  }

  @Test
  fun 自定义地址为空时不开始并提示() {
    val callbacks = RecordingCallbacks()
    render(callbacks)
    compose.onNodeWithTag(TestTags.source(RootfsDownloader.SOURCES.size)).performClick()
    compose.onNodeWithTag(TestTags.INSTALL_NEXT).performClick()
    compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_ERROR).assertIsDisplayed()
    assertEquals(-1, callbacks.started)
  }

  @Test
  fun 自定义地址会原样回传() {
    val callbacks = RecordingCallbacks()
    render(callbacks)
    compose.onNodeWithTag(TestTags.source(RootfsDownloader.SOURCES.size)).performClick()
    compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_URL)
        .performTextInput("https://example.com/rootfs.tar.gz")
    compose.onNodeWithTag(TestTags.INSTALL_NEXT).performClick()
    assertEquals(RootfsDownloader.SOURCES.size, callbacks.started)
    assertEquals("https://example.com/rootfs.tar.gz", callbacks.customUrl)
  }

  @Test
  fun 取消按钮回调() {
    val callbacks = RecordingCallbacks()
    render(callbacks)
    compose.onNodeWithTag(TestTags.INSTALL_CANCEL).performClick()
    assertTrue(callbacks.cancelled)
  }

  @Test
  fun 下载阶段展示状态与进度() {
    val state = InstallUiState().apply {
      phase = InstallPhase.RUNNING
      status = "正在下载"
      progress = 0.5f
    }
    render(RecordingCallbacks(), state)
    compose.onNodeWithTag(TestTags.INSTALL_PROGRESS).assertIsDisplayed()
  }

  @Test
  fun 失败阶段可重试() {
    val callbacks = RecordingCallbacks()
    val state = InstallUiState().apply {
      phase = InstallPhase.FAILED
      status = "安装失败：boom"
    }
    render(callbacks, state)
    compose.onNodeWithTag(TestTags.INSTALL_RETRY).performClick()
    assertTrue(callbacks.retried)
  }
}
