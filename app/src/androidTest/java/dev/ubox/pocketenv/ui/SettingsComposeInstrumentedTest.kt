package dev.ubox.pocketenv.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.SettingsActivity
import dev.ubox.pocketenv.ui.compose.components.TestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 真机验证设置页 Compose 渲染：Tab、系统分区与关键入口在设备资源下可正常组合。 */
@RunWith(AndroidJUnit4::class)
class SettingsComposeInstrumentedTest {
  @get:Rule val compose = createAndroidComposeRule<SettingsActivity>()

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun 设置页展示系统分区与关键入口() {
    compose.onNodeWithText(context.getString(R.string.settings_tab_system)).assertIsDisplayed()
    compose.onNodeWithTag(TestTags.settingsRow("apt")).assertExists()
    compose.onNodeWithTag(TestTags.settingsRow("ssh")).assertExists()
    compose.onNodeWithTag(TestTags.settingsRow("backup")).assertExists()
  }
}
