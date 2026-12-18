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

import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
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
        var installTool: Toolbox.Tool? = null
        var reinstallTool: Toolbox.Tool? = null
        var uninstallTool: Toolbox.Tool? = null
        var configuredTool: String? = null
        var skillId: String? = null
        var skillTitle: String? = null
        var skillUninstallId: String? = null
        var skillUninstallTitle: String? = null
        var sshToggle = false
        var notificationClicked = false

        override fun onBack() {
            back = true
        }

        override fun onSelectTab(index: Int) {}

        override fun onChooseMirror() {}

        override fun onInstallTool(tool: Toolbox.Tool) {
            installTool = tool
        }

        override fun onReinstallTool(tool: Toolbox.Tool) {
            reinstallTool = tool
        }

        override fun onUninstallTool(tool: Toolbox.Tool) {
            uninstallTool = tool
        }

        override fun onConfigureTool(toolId: String) {
            configuredTool = toolId
        }

        var gitConfigMenuAction: String? = null
        var gitConfigMenuDismissed = false

        override fun onGitConfigMenuDismiss() {
            gitConfigMenuDismissed = true
        }

        override fun onGitConfigMenuAction(key: String) {
            gitConfigMenuAction = key
        }

        override fun onSkillInstall(
            packId: String,
            title: String,
        ) {
            skillId = packId
            skillTitle = title
        }

        override fun onSkillUninstall(
            packId: String,
            title: String,
        ) {
            skillUninstallId = packId
            skillUninstallTitle = title
        }

        override fun onSshToggle() {
            sshToggle = true
        }

        override fun onSshCopy() {}

        override fun onSshAddKey() {}

        override fun onSshSetPassword() {}

        override fun onSshLog() {}

        override fun onNotification() {
            notificationClicked = true
        }

        override fun onBattery() {}

        override fun onStorage() {}

        override fun onUbuntu() {}

        override fun onBackup() {}

        override fun onRestore() {}

        override fun onReset() {}

        override fun onSourceRepo() {}

        override fun onFeedback() {}

        override fun onCheckUpdate() {}

        override fun onDialogEvent(event: cn.qqtheme.pocketenv.shared.state.DialogEvent) {}
    }

    private fun render(
        state: SettingsUiState,
        callbacks: SettingsCallbacks = RecordingCallbacks(),
        onLicense: () -> Unit = {},
        onThirdParty: () -> Unit = {},
        onPrivacy: () -> Unit = {},
        onAgreement: () -> Unit = {},
        onOfficialSite: () -> Unit = {},
    ) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SettingsScreen(
                    state = state,
                    callbacks = callbacks,
                    onLicense = onLicense,
                    onThirdParty = onThirdParty,
                    onPrivacy = onPrivacy,
                    onAgreement = onAgreement,
                    onOfficialSite = onOfficialSite,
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
    fun 未安装工具卡片不可点_由安装按钮触发安装() {
        val callbacks = RecordingCallbacks()
        render(SettingsUiState().apply { tab = 1 }, callbacks)

        compose.onNodeWithTag(TestTags.tool("git")).assertHasNoClickAction()
        compose.onNodeWithTag(TestTags.toolInstall("git")).performClick()
        assertEquals("git", callbacks.installTool?.id())
    }

    @Test
    @Config(sdk = [35], qualifiers = "zh-rCN-w411dp-h891dp")
    fun 已安装工具操作横排位于描述下方且右对齐() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 1
                installed = mapOf("git" to true)
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.tool("git")).assertHasNoClickAction()
        compose.onNodeWithTag(TestTags.toolInstall("git")).assertDoesNotExist()
        // 已安装不再显示状态标记，直接以「重装/更新」等操作呈现
        compose.onNodeWithText("已安装").assertDoesNotExist()

        val card = compose.onNodeWithTag(TestTags.tool("git")).getBoundsInRoot()
        val title = compose.onNodeWithText("Git").getBoundsInRoot()
        val summary = compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(R.string.tool_git_summary)).getBoundsInRoot()
        val reinstall = compose.onNodeWithTag(TestTags.toolReinstall("git")).getBoundsInRoot()
        val uninstall = compose.onNodeWithTag(TestTags.toolUninstall("git")).getBoundsInRoot()
        val config = compose.onNodeWithTag(TestTags.toolConfig("git")).getBoundsInRoot()

        // 横排：三个操作同一行，从左到右依次排列
        assertEquals(reinstall.top.value, uninstall.top.value, 1f)
        assertEquals(uninstall.top.value, config.top.value, 1f)
        assertTrue(reinstall.left < uninstall.left)
        assertTrue(uninstall.left < config.left)
        // 位于文字描述下方
        assertTrue(reinstall.top >= summary.bottom)
        // 靠右对齐：操作区右留白与标题左留白一致（不绑定具体内边距数值）
        assertEquals(card.right.value - config.right.value, title.left.value - card.left.value, 1f)

        compose.onNodeWithTag(TestTags.toolReinstall("git")).performClick()
        compose.onNodeWithTag(TestTags.toolUninstall("git")).performClick()
        compose.onNodeWithTag(TestTags.toolConfig("git")).performClick()
        assertEquals("git", callbacks.reinstallTool?.id())
        assertEquals("git", callbacks.uninstallTool?.id())
        assertEquals("git", callbacks.configuredTool)
    }

    @Test
    fun Git配置菜单随状态锚定展示三项并分发选择() {
        val callbacks = RecordingCallbacks()
        val state =
            SettingsUiState().apply {
                tab = 1
                installed = mapOf("git" to true)
            }
        render(state, callbacks)
        val context = RuntimeEnvironment.getApplication()

        compose.onNodeWithTag(TestTags.gitConfigMenuItem(GitConfigMenuKeys.AUTHOR)).assertDoesNotExist()
        compose.runOnIdle { state.gitConfigMenuOpen = true }
        compose.waitForIdle()

        compose.onNodeWithText(context.getString(R.string.settings_git_config_author)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_git_config_branch)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_git_config_credentials)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.DIALOG_CANCEL).assertDoesNotExist()

        compose.onNodeWithTag(TestTags.gitConfigMenuItem(GitConfigMenuKeys.AUTHOR)).performClick()
        assertEquals(GitConfigMenuKeys.AUTHOR, callbacks.gitConfigMenuAction)

        compose.runOnIdle { state.gitConfigMenuOpen = false }
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.gitConfigMenuItem(GitConfigMenuKeys.AUTHOR)).assertDoesNotExist()
    }

    @Test
    fun 点击Git配置按钮经路由展开锚定菜单() {
        // 用忠实复刻 SettingsController 布线的回调，验证「点击配置 → 菜单展开」端到端链路
        val state =
            SettingsUiState().apply {
                tab = 1
                installed = mapOf("git" to true)
            }
        val callbacks =
            object : SettingsCallbacks by RecordingCallbacks() {
                override fun onConfigureTool(toolId: String) {
                    if (toolId == "git") state.gitConfigMenuOpen = true
                }
            }

        render(state, callbacks)
        val context = RuntimeEnvironment.getApplication()

        compose.onNodeWithTag(TestTags.gitConfigMenuItem(GitConfigMenuKeys.AUTHOR)).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.toolConfig("git")).performClick()
        compose.waitForIdle()

        assertTrue("点击配置应展开菜单", state.gitConfigMenuOpen)
        compose.onNodeWithText(context.getString(R.string.settings_git_config_author)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_git_config_branch)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_git_config_credentials)).assertIsDisplayed()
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

        // 智能体工具按 ToolCard 渲染：卡片不可点，重装走按钮
        compose.onNodeWithTag(TestTags.tool("opencode")).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.tool("opencode")).assertHasNoClickAction()
        compose.onNodeWithTag(TestTags.toolReinstall("opencode")).performClick()
        assertEquals("opencode", callbacks.reinstallTool?.id())
        // 三个分区标题存在（页面可滚动，可能不在可视区内）
        compose.onNodeWithText(context.getString(R.string.settings_section_ai_agents)).assertExists()
        compose.onNodeWithText(context.getString(R.string.settings_section_agent_skills)).assertExists()
        compose.onNodeWithText(context.getString(R.string.settings_section_mcp)).assertExists()
        // 技能包：已安装显示卸载，未安装显示安装
        compose.onNodeWithTag(TestTags.skill("brooks")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.skillUninstall("brooks")).performScrollTo().performClick()
        assertEquals("brooks", callbacks.skillUninstallId)
        assertEquals(
            context.getString(R.string.settings_skill_brooks_title),
            callbacks.skillUninstallTitle,
        )
        compose.onNodeWithTag(TestTags.skill("jscpd")).performScrollTo().performClick()
        assertEquals("jscpd", callbacks.skillId)
        assertEquals(context.getString(R.string.settings_skill_jscpd_title), callbacks.skillTitle)
        // MCP 分区展示 Sculta 3D 连接器，未安装时由安装按钮触发
        compose.onNodeWithTag(TestTags.tool("sculta-3d")).assertExists()
        compose.onNodeWithTag(TestTags.toolInstall("sculta-3d")).performScrollTo().performClick()
        assertEquals("sculta-3d", callbacks.installTool?.id())
    }

    @Test
    fun 智能页已安装连接器可点配置() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 2
                installed = mapOf("sculta-3d" to true)
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.toolConfig("sculta-3d")).performScrollTo().performClick()
        assertEquals("sculta-3d", callbacks.configuredTool)
    }

    @Test
    fun 智能页gen_image仅展示配置按钮() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 2
                installed = emptyMap()
            },
            callbacks,
        )

        // 内置脚本连接器无需安装/重装/卸载，未安装状态下也直接配置
        compose.onNodeWithTag(TestTags.toolInstall("gen-image")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.toolReinstall("gen-image")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.toolUninstall("gen-image")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.toolConfig("gen-image")).performScrollTo().performClick()
        assertEquals("gen-image", callbacks.configuredTool)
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
            },
            callbacks,
            onLicense = { license = true },
            onThirdParty = { thirdParty = true },
        )

        compose.onNodeWithText("© 2026 PocketEnv").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("license")).performScrollTo().performClick()
        assertTrue(license)
        compose.onNodeWithTag(TestTags.settingsRow("third_party")).performScrollTo().performClick()
        assertTrue(thirdParty)
    }

    @Test
    fun 关于页官方站点入口触发回调() {
        var official = false
        render(
            SettingsUiState().apply { tab = 3 },
            onOfficialSite = { official = true },
        )

        compose.onNodeWithTag(TestTags.settingsRow("official")).performScrollTo().performClick()
        assertTrue(official)
    }

    @Test
    fun 关于页隐私协议入口触发回调() {
        var privacy = false
        var agreement = false
        render(
            SettingsUiState().apply { tab = 3 },
            onPrivacy = { privacy = true },
            onAgreement = { agreement = true },
        )

        compose.onNodeWithTag(TestTags.settingsRow("privacy")).performScrollTo().performClick()
        assertTrue(privacy)
        compose.onNodeWithTag(TestTags.settingsRow("agreement")).performScrollTo().performClick()
        assertTrue(agreement)
    }

    @Test
    fun 返回箭头触发回调() {
        val callbacks = RecordingCallbacks()
        render(SettingsUiState(), callbacks)

        compose.onNodeWithTag(TestTags.BACK).performClick()
        assertTrue(callbacks.back)
    }

    @Test
    fun 系统页通知权限行点击触发onNotification回调() {
        val callbacks = RecordingCallbacks()
        render(SettingsUiState().apply { tab = 0 }, callbacks)

        compose.onNodeWithTag(TestTags.settingsRow("notification")).performScrollTo().performClick()

        // 用户行为：点击通知栏权限行应触发权限请求回调
        assertTrue("点击系统通知栏权限行应触发 onNotification，实际未触发", callbacks.notificationClicked)
    }
}
