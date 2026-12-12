/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */
package dev.ubox.pocketenv.ui.compose.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.model.Toolbox
import dev.ubox.pocketenv.ui.LicenseSection
import dev.ubox.pocketenv.ui.compose.components.TestTags
import dev.ubox.pocketenv.ui.compose.settings.SettingsCallbacks
import dev.ubox.pocketenv.ui.compose.settings.SettingsNavHost
import dev.ubox.pocketenv.ui.compose.settings.SettingsUiState
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Navigation 3 导航图：设置 → 第三方许可列表 → 许可详情 → 逐级返回。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class SettingsNavHostTest {
    @get:Rule val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val section = LicenseSection(context)
    private val callbacks =
        object : SettingsCallbacks {
            override fun onBack() {}

            override fun onSelectTab(index: Int) {}

            override fun onChooseMirror() {}

            override fun onInstallTool(tool: Toolbox.Tool) {}

            override fun onReinstallTool(tool: Toolbox.Tool) {}

            override fun onUninstallTool(tool: Toolbox.Tool) {}

            override fun onConfigureTool(toolId: String) {}

            override fun onSkillInstall(
                packId: String,
                title: String,
            ) {}

            override fun onSkillUninstall(
                packId: String,
                title: String,
            ) {}

            override fun onSshToggle() {}

            override fun onSshCopy() {}

            override fun onSshAddKey() {}

            override fun onSshSetPassword() {}

            override fun onSshLog() {}

            override fun onNotification() {}

            override fun onBattery() {}

            override fun onStorage() {}

            override fun onUbuntu() {}

            override fun onBackup() {}

            override fun onRestore() {}

            override fun onReset() {}

            override fun onSourceRepo() {}

            override fun onFeedback() {}

            override fun onCheckUpdate() {}

            override fun onContact() {}
        }

    private fun render(state: SettingsUiState) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SettingsNavHost(state = state, callbacks = callbacks, section = section)
            }
        }
    }

    @Test
    fun 根页展示设置分区() {
        render(SettingsUiState())

        compose.onNodeWithText(context.getString(R.string.title_settings)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("apt")).assertExists()
    }

    @Test
    fun 许可列表与详情可逐级返回() {
        render(SettingsUiState().apply { tab = 3 })

        compose.onNodeWithTag(TestTags.settingsRow("third_party")).performScrollTo().performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText(context.getString(R.string.title_settings)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.title_licenses)).assertIsDisplayed()

        val first = section.components()[0]
        compose.onNodeWithTag(TestTags.license(0)).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText(first.name).assertIsDisplayed()

        compose.onNodeWithTag(TestTags.BACK).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText(context.getString(R.string.title_licenses)).assertIsDisplayed()

        compose.onNodeWithTag(TestTags.BACK).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithTag(TestTags.settingsRow("third_party")).assertExists()
    }

    @Test
    fun APP许可详情可返回() {
        render(SettingsUiState().apply { tab = 3 })

        compose.onNodeWithTag(TestTags.settingsRow("license")).performScrollTo().performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText(context.getString(R.string.title_app_license)).assertIsDisplayed()

        compose.onNodeWithTag(TestTags.BACK).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithTag(TestTags.settingsRow("license")).assertExists()
    }

    @Test
    fun 隐私政策详情可返回() {
        render(SettingsUiState().apply { tab = 3 })

        compose.onNodeWithTag(TestTags.settingsRow("privacy")).performScrollTo().performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText(context.getString(R.string.consent_item_privacy)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.WEB_PAGE).assertExists()

        compose.onNodeWithTag(TestTags.BACK).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithTag(TestTags.settingsRow("privacy")).assertExists()
    }

    @Test
    fun 用户服务协议详情可返回() {
        render(SettingsUiState().apply { tab = 3 })

        compose.onNodeWithTag(TestTags.settingsRow("agreement")).performScrollTo().performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText(context.getString(R.string.consent_item_agreement)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.WEB_PAGE).assertExists()

        compose.onNodeWithTag(TestTags.BACK).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithTag(TestTags.settingsRow("agreement")).assertExists()
    }
}
