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
package cn.qqtheme.pocketenv.onboarding.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import cn.qqtheme.pocketenv.runtime.container.RootfsDownloader
import cn.qqtheme.pocketenv.shared.state.InstallCallbacks
import cn.qqtheme.pocketenv.shared.state.InstallUiState
import cn.qqtheme.pocketenv.shared.state.SpeedTestResult
import cn.qqtheme.pocketenv.shared.state.SpeedTestStatus
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 首启快捷开始：展示文案 + 开始按钮，点击触发自动测速，手动选源可展开。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class InstallQuickStartTest {
    @get:Rule val compose = createComposeRule()

    private class RecordingCallbacks : InstallCallbacks {
        var autoStarted = false

        override fun onAutoStartInstall() {
            autoStarted = true
        }

        override fun onStartInstall(
            sourceIndex: Int,
            customUrl: String,
            customSha256: String,
        ) {}

        override fun onCancelInstall() {}

        override fun showCancelConfirm() {}

        override fun onRetryInstall() {}

        override fun onAptSourceSelected(mirrorId: String) {}

        override fun onInstallTools() {}

        override fun onSkipTools() {}

        override fun onChangeAptSource() {}

        override fun onPickAgent(agentId: String?) {}

        override fun onToggleNode() {}

        override fun onTogglePython() {}

        override fun onInstallEnvBundle() {}

        override fun onSkipEnvBundle() {}

        override fun onRequestBattery() {}

        override fun onRequestNotification() {}

        override fun onGrantUbuntu() {}

        override fun onContinuePermissions() {}

        override fun onDialogEvent(event: cn.qqtheme.pocketenv.shared.state.DialogEvent) {}
    }

    @Test
    fun `Given 快捷开始可用 When 展示并点击开始 Then 触发自动安装且默认收起选源列表`() {
        val callbacks = RecordingCallbacks()
        val state = InstallUiState().apply { speedTestState.quickStart = true }
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                InstallScreen(state = state, callbacks = callbacks)
            }
        }

        compose.onNodeWithTag(TestTags.INSTALL_START).assertIsDisplayed().performClick()
        assertTrue("点击开始按钮应触发自动安装", callbacks.autoStarted)
        compose.onNodeWithTag(TestTags.source(0)).assertDoesNotExist()
    }

    @Test
    fun `Given 快捷开始可用 When 点击手动选源 Then 展开完整选源列表`() {
        val callbacks = RecordingCallbacks()
        val state = InstallUiState().apply { speedTestState.quickStart = true }
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                InstallScreen(state = state, callbacks = callbacks)
            }
        }

        compose.onNodeWithTag(TestTags.INSTALL_MANUAL_SOURCE).performClick()
        compose.onNodeWithTag(TestTags.source(0)).assertExists()
        compose.onNodeWithTag(TestTags.source(RootfsDownloader.SOURCES.size)).assertExists()
    }

    @Test
    fun `Given 正在测速 When 展示测速面板 Then 仅展示已写入的国内源状态`() {
        val callbacks = RecordingCallbacks()
        val state =
            InstallUiState().apply {
                speedTestState.quickStart = true
                speedTestState.speedTesting = true
                status = "正在测速"
                speedTestState.speedTestResults =
                    mapOf(
                        0 to SpeedTestResult(SpeedTestStatus.DONE, 2048L),
                        1 to SpeedTestResult(SpeedTestStatus.TESTING),
                        2 to SpeedTestResult(SpeedTestStatus.WAITING),
                        3 to SpeedTestResult(SpeedTestStatus.FAILED),
                    )
            }
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                InstallScreen(state = state, callbacks = callbacks)
            }
        }

        compose.onNodeWithTag(TestTags.INSTALL_SPEED_TEST).assertExists()
        compose.onNodeWithTag(TestTags.speedTest(0)).assertExists()
        compose.onNodeWithTag(TestTags.speedTest(3)).assertExists()
        // 未测速的官方源不显示
        compose.onNodeWithTag(TestTags.speedTest(RootfsDownloader.SOURCES.size - 1)).assertDoesNotExist()
    }
}
