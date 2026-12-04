package dev.ubox.pocketenv

import android.app.Application
import dev.ubox.pocketenv.activity.TerminalActivity
import android.content.ComponentName
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dev.ubox.pocketenv.runtime.TerminalService
import dev.ubox.pocketenv.ui.compose.components.TestTags
import dev.ubox.pocketenv.util.CommandStore
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

/** 快捷命令端到端流程：抽屉入口 → 输入弹窗 → 确认后立即显示并持久化。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TerminalQuickCommandTest {
  @get:Rule val compose = createAndroidComposeRule<TerminalActivity>()

  init {
    val context = RuntimeEnvironment.getApplication()
    val rootfs = File(context.filesDir, "ubox/rootfs")
    val bin = File(rootfs, "bin")
    bin.mkdirs()
    File(rootfs, ".ubox-installed").createNewFile()
    File(rootfs, "bin/bash").createNewFile()
    val service = Intent(context, TerminalService::class.java)
    Shadows.shadowOf(context as Application).setComponentNameAndServiceForBindServiceForIntent(
        service,
        ComponentName(context, TerminalService::class.java),
        TerminalService().LocalBinder(),
    )
  }

  @Test
  fun 新建快捷命令后立即显示并保存() {
    compose.runOnUiThread { compose.activity.ui.drawerOpen = true }
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(1000)
    compose.waitForIdle()

    compose.onNodeWithText(compose.activity.getString(R.string.terminal_action_new_command))
        .performClick()
    compose.waitForIdle()
    compose.onNodeWithTag(TestTags.DIALOG_INPUT).performTextInput("echo hi")
    compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
    compose.waitForIdle()

    assertTrue(compose.activity.ui.commands.contains("echo hi"))
    assertTrue(CommandStore(RuntimeEnvironment.getApplication()).load().contains("echo hi"))
    compose.onNodeWithText("echo hi").assertIsDisplayed()
  }
}
