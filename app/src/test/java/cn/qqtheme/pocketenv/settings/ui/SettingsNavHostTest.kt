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
package cn.qqtheme.pocketenv.settings.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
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
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = RuntimeEnvironment.getApplication()
    private val section = LicenseSection(context)
    private val callbacks =
        object : SettingsCallbacks {
            override fun onBack() {}

            override fun onSelectTab(index: Int) {}

            override fun onInstallTool(tool: Toolbox.Tool) {}

            override fun onReinstallTool(tool: Toolbox.Tool) {}

            override fun onUninstallTool(
                tool: Toolbox.Tool,
                keepData: Boolean,
            ) {}

            override fun onConfigureTool(toolId: String) {}

            override fun onSkillInstall(
                packId: String,
                title: String,
            ) {}

            override fun onSkillUpdate(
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

            override fun onKeepAwakeToggle() {}

            override fun onBattery() {}

            override fun onUbuntu() {}

            override fun onBackup() {}

            override fun onRestore() {}

            override fun onReset() {}

            override fun onSourceRepo() {}

            override fun onFeedback() {}

            override fun onCheckUpdate() {}

            override fun onDialogEvent(event: cn.qqtheme.pocketenv.shared.state.DialogEvent) {}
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

        // 组件详情为半屏底部弹窗：在列表页上弹出（不导航），系统返回收起后仍在列表页
        val first = section.components()[0]
        compose.onNodeWithTag(TestTags.license(0)).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        // 列表卡片与弹窗标题同文，需限定在弹窗内容内断言
        compose
            .onNode(hasText(first.name) and hasAnyAncestor(hasTestTag(TestTags.BOTTOM_SHEET_CONTENT)))
            .assertIsDisplayed()

        // 下滑收起弹窗（M3 关闭路径），仍在列表页
        compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).performTouchInput {
            swipe(center, Offset(center.x, bottom + 800f))
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.title_licenses)).assertIsDisplayed()

        compose.onNodeWithTag(TestTags.BACK).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithTag(TestTags.settingsRow("third_party")).assertExists()
    }

    @Test
    fun APP许可详情为半屏弹窗可关闭() {
        render(SettingsUiState().apply { tab = 3 })

        compose.onNodeWithTag(TestTags.settingsRow("license")).performScrollTo().performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        // 设置根页的「源码许可协议」行与弹窗标题同文（title_app_license），需限定在弹窗内容内断言
        compose
            .onNode(hasText(context.getString(R.string.title_app_license)) and hasAnyAncestor(hasTestTag(TestTags.BOTTOM_SHEET_CONTENT)))
            .assertIsDisplayed()

        // 下滑收起弹窗（M3 关闭路径），仍在设置根页（无独立全页）
        compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).performTouchInput {
            swipe(center, Offset(center.x, bottom + 800f))
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).assertDoesNotExist()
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
