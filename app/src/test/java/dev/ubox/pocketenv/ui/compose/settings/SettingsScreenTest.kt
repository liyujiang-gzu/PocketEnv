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
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.model.SkillPacks
import dev.ubox.pocketenv.model.Toolbox
import dev.ubox.pocketenv.ui.compose.components.TestTags
import dev.ubox.pocketenv.ui.compose.settings.SettingsCallbacks
import dev.ubox.pocketenv.ui.compose.settings.SettingsScreen
import dev.ubox.pocketenv.ui.compose.settings.SettingsUiState
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class SettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private class RecordingCallbacks : SettingsCallbacks {
        var back = false
        var tool: Toolbox.Tool? = null
        var configuredTool: String? = null
        var skillId: String? = null
        var skillTitle: String? = null
        var sshToggle = false

        override fun onBack() {
            back = true
        }

        override fun onSelectTab(index: Int) {}

        override fun onChooseMirror() {}

        override fun onToolClick(tool: Toolbox.Tool) {
            this.tool = tool
        }

        override fun onConfigureTool(toolId: String) {
            configuredTool = toolId
        }

        override fun onSkillInstall(
            packId: String,
            title: String,
        ) {
            skillId = packId
            skillTitle = title
        }

        override fun onSshToggle() {
            sshToggle = true
        }

        override fun onSshCopy() {}

        override fun onSshAddKey() {}

        override fun onSshSetPassword() {}

        override fun onSshLog() {}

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

    private fun render(
        state: SettingsUiState,
        callbacks: SettingsCallbacks = RecordingCallbacks(),
        onLicense: () -> Unit = {},
        onThirdParty: () -> Unit = {},
    ) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SettingsScreen(
                    state = state,
                    callbacks = callbacks,
                    onLicense = onLicense,
                    onThirdParty = onThirdParty,
                )
            }
        }
    }

    @Test
    fun 系统页展示内核与软件源() {
        val state =
            SettingsUiState().apply {
                kernel = "Linux 6.8"
                distro = "Ubuntu 24.04.5 LTS"
                mirror = "清华大学 mirrors.tuna.tsinghua.edu.cn"
            }
        render(state)

        compose.onNodeWithText("Linux 6.8").assertIsDisplayed()
        compose.onNodeWithText("Ubuntu 24.04.5 LTS").assertIsDisplayed()
        compose.onNodeWithText("清华大学 mirrors.tuna.tsinghua.edu.cn").assertIsDisplayed()
    }

    @Test
    fun 环境页点击工具回调对应工具() {
        val callbacks = RecordingCallbacks()
        render(SettingsUiState().apply { tab = 1 }, callbacks)

        compose.onNodeWithTag(TestTags.tool("git")).performClick()
        assertEquals("git", callbacks.tool?.id())
    }

    @Test
    @Config(sdk = [35], qualifiers = "zh-rCN-w411dp-h891dp")
    fun 智能页展示智能体技能包与连接器分区() {
        val callbacks = RecordingCallbacks()
        val context = RuntimeEnvironment.getApplication()
        render(
            SettingsUiState().apply {
                tab = 2
                installed = mapOf("opencode" to true)
                skillPacks = SkillPacks.forLocale("zh")
                skillInstalled = mapOf("brooks" to true)
            },
            callbacks,
        )

        // 智能体工具按 ToolCard 渲染，已装的可点
        compose.onNodeWithTag(TestTags.tool("opencode")).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.tool("opencode")).performClick()
        assertEquals("opencode", callbacks.tool?.id())
        // 三个分区标题存在（页面可滚动，可能不在可视区内）
        compose.onNodeWithText(context.getString(R.string.settings_section_ai_agents)).assertExists()
        compose.onNodeWithText(context.getString(R.string.settings_section_agent_skills)).assertExists()
        compose.onNodeWithText(context.getString(R.string.settings_section_mcp)).assertExists()
        // 技能包：已安装的按钮禁用，未安装的可点击安装
        compose.onNodeWithTag(TestTags.skill("brooks")).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.skill("jscpd")).performScrollTo().performClick()
        assertEquals("jscpd", callbacks.skillId)
        assertEquals(context.getString(R.string.settings_skill_jscpd_title), callbacks.skillTitle)
        // MCP 分区展示 Forma 3D 连接器
        compose.onNodeWithTag(TestTags.tool("forma-3d")).assertExists()
        compose.onNodeWithTag(TestTags.tool("forma-3d")).performScrollTo().performClick()
        assertEquals("forma-3d", callbacks.tool?.id())
    }

    @Test
    fun 智能页已安装连接器可点配置() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 2
                installed = mapOf("forma-3d" to true)
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.toolConfig("forma-3d")).performScrollTo().performClick()
        assertEquals("forma-3d", callbacks.configuredTool)
    }

    @Test
    fun SSH开关触发回调() {
        val callbacks = RecordingCallbacks()
        render(SettingsUiState().apply { sshInstalled = true }, callbacks)

        compose.onNodeWithTag(TestTags.SSH_TOGGLE).performClick()
        assertTrue(callbacks.sshToggle)
    }

    @Test
    fun 关于页许可入口触发回调() {
        val callbacks = RecordingCallbacks()
        var license = false
        var thirdParty = false
        render(
            SettingsUiState().apply {
                tab = 3
                appVersion = "1.0 (1)"
                copyright = "© 2026 PocketEnv"
                contactEmail = "dev@example.com"
            },
            callbacks,
            onLicense = { license = true },
            onThirdParty = { thirdParty = true },
        )

        compose.onNodeWithText("© 2026 PocketEnv").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("license")).performClick()
        assertTrue(license)
        compose.onNodeWithTag(TestTags.settingsRow("third_party")).performClick()
        assertTrue(thirdParty)
    }

    @Test
    fun 返回箭头触发回调() {
        val callbacks = RecordingCallbacks()
        render(SettingsUiState(), callbacks)

        compose.onNodeWithTag(TestTags.BACK).performClick()
        assertTrue(callbacks.back)
    }
}
