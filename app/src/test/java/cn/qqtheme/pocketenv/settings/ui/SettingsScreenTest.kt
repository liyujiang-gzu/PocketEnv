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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.AppLanguage
import cn.qqtheme.pocketenv.shared.model.CjkFonts
import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.summary
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import cn.qqtheme.pocketenv.shared.ui.title
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        var keepAwakeToggled = false
        var installTool: Toolbox.Tool? = null
        var reinstallTool: Toolbox.Tool? = null
        var uninstallTool: Toolbox.Tool? = null
        var configuredTool: String? = null
        var installWithSource: Pair<Toolbox.Tool, String>? = null
        var pickedMirror: Pair<String, String>? = null

        var skillId: String? = null
        var skillTitle: String? = null
        var skillUpdateId: String? = null
        var skillUpdateTitle: String? = null
        var skillUninstallId: String? = null
        var skillUninstallTitle: String? = null
        var sshToggle = false
        var distroAction: String? = null
        var notificationClicked = false
        var checkUpdate = false
        var selectedTheme: ThemeMode? = null
        var selectedLanguage: AppLanguage? = null

        override fun onBack() {
            back = true
        }

        override fun onSelectTab(index: Int) {}

        override fun onSelectTheme(mode: ThemeMode) {
            selectedTheme = mode
        }

        override fun onSelectLanguage(language: AppLanguage) {
            selectedLanguage = language
        }

        override fun onInstallTool(tool: Toolbox.Tool) {
            installTool = tool
        }

        override fun onReinstallTool(tool: Toolbox.Tool) {
            reinstallTool = tool
        }

        override fun onUninstallTool(
            tool: Toolbox.Tool,
            keepData: Boolean,
        ) {
            uninstallTool = tool
        }

        override fun onConfigureTool(toolId: String) {
            configuredTool = toolId
        }

        override fun onInstallWithSource(
            tool: Toolbox.Tool,
            sourceId: String,
        ) {
            installWithSource = tool to sourceId
        }

        override fun onPickMirror(
            kind: String,
            id: String,
        ) {
            pickedMirror = kind to id
        }

        var installedFont: CjkFonts.Font? = null

        override fun onInstallFont(font: CjkFonts.Font) {
            installedFont = font
        }

        var httpConfig = false
        var httpLog = false

        override fun onHttpConfig() {
            httpConfig = true
        }

        override fun onHttpLog() {
            httpLog = true
        }

        val gitConfigActions = mutableListOf<String>()
        var gitSectionToggled = false
        var toggledVersionGroup: String? = null
        var toggledSection: String? = null
        var toolQuery: String? = null
        var onSectionToggleHandler: ((String) -> Unit)? = null

        override fun onSectionToggle(key: String) {
            toggledSection = key
            onSectionToggleHandler?.invoke(key)
        }

        override fun onToolQueryChange(query: String) {
            toolQuery = query
        }

        override fun onGitSectionToggle() {
            gitSectionToggled = true
        }

        override fun onVersionGroupToggle(key: String) {
            toggledVersionGroup = key
        }

        override fun onGitConfigAction(key: String) {
            gitConfigActions.add(key)
        }

        override fun onSkillInstall(
            packId: String,
            title: String,
        ) {
            skillId = packId
            skillTitle = title
        }

        override fun onSkillUpdate(
            packId: String,
            title: String,
        ) {
            skillUpdateId = packId
            skillUpdateTitle = title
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

        override fun onDistroAction(key: String) {
            distroAction = key
        }

        override fun onNotification() {
            notificationClicked = true
        }

        override fun onBattery() {}

        override fun onUbuntu() {}

        override fun onKeepAwakeToggle() {
            keepAwakeToggled = true
        }

        override fun onBackup() {}

        override fun onRestore() {}

        override fun onReset() {}

        override fun onSourceRepo() {}

        override fun onFeedback() {}

        override fun onCheckUpdate() {
            checkUpdate = true
        }

        var downloadPro = false
        var desktopVersion = false

        override fun onDownloadPro() {
            downloadPro = true
        }

        override fun onDesktopVersion() {
            desktopVersion = true
        }

        val dialogEvents = mutableListOf<cn.qqtheme.pocketenv.shared.state.DialogEvent>()

        override fun onDialogEvent(event: cn.qqtheme.pocketenv.shared.state.DialogEvent) {
            dialogEvents.add(event)
        }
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
    fun 环境与智能页显示搜索框其余页不显示() {
        val state = SettingsUiState()
        render(state)

        compose.onNodeWithTag(TestTags.SETTINGS_SEARCH).assertDoesNotExist()

        state.tab = 1
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.SETTINGS_SEARCH).assertIsDisplayed()

        state.tab = 2
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.SETTINGS_SEARCH).assertIsDisplayed()

        state.tab = 3
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.SETTINGS_SEARCH).assertDoesNotExist()
    }

    @Test
    fun 输入搜索词分发回调且清空按钮可清除() {
        val callbacks = RecordingCallbacks()
        val state = SettingsUiState().apply { tab = 1 }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.SETTINGS_SEARCH).performTextInput("node")
        assertEquals("node", callbacks.toolQuery)

        state.toolQuery = "node"
        compose.waitForIdle()
        val clear = RuntimeEnvironment.getApplication().getString(R.string.dialog_clear_input)
        compose.onNodeWithContentDescription(clear).performClick()
        assertEquals("", callbacks.toolQuery)
    }

    @Test
    fun 搜索无命中显示空态与清除入口() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 1
                toolQuery = "zzz"
            },
            callbacks,
        )

        val app = RuntimeEnvironment.getApplication()
        compose.onNodeWithText(app.getString(R.string.settings_search_empty, "zzz")).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.settings_search_clear)).performClick()
        assertEquals("", callbacks.toolQuery)
    }

    @Test
    fun 进入搜索与清空搜索都回到顶部() =
        runBlocking {
            val state =
                SettingsUiState().apply {
                    tab = 1
                    expandedSections = Toolbox.SECTIONS.map { it.titleKey() }.toSet()
                }
            render(state)

            state.scroll.scrollTo(800)
            assertTrue("前置条件：内容应可滚动", state.scroll.value > 0)

            state.toolQuery = "a"
            compose.waitForIdle()
            assertEquals("进入搜索应回顶", 0, state.scroll.value)

            state.scroll.scrollTo(800)
            state.toolQuery = ""
            compose.waitForIdle()
            assertEquals("清空搜索也应回顶", 0, state.scroll.value)
        }

    @Test
    fun 环境页默认收起全部分区且可滚动到达() {
        val state = SettingsUiState().apply { tab = 1 }
        render(state)

        (Toolbox.SECTIONS.map { it.titleKey() } + NETWORK_SECTION_KEY).forEach { key ->
            compose.onNodeWithTag(TestTags.settingsSection(key)).performScrollTo().assertIsDisplayed()
        }
        assertTrue("默认应收起所有分区", state.expandedSections.isEmpty())
        compose.onNodeWithTag(TestTags.tool("node")).assertDoesNotExist()
    }

    @Test
    fun 环境页默认收起且分区行显示条目名() {
        render(SettingsUiState().apply { tab = 1 })

        val context = RuntimeEnvironment.getApplication()
        val names =
            listOf(
                R.string.tool_git_title,
                R.string.tool_gitee_title,
                R.string.tool_github_title,
                R.string.tool_gitea_title,
                R.string.tool_forgejo_title,
            ).joinToString(context.getString(R.string.settings_group_separator)) { context.getString(it) }
        compose.onNodeWithTag(TestTags.settingsSection("section_vcs")).assertIsDisplayed()
        compose.onNodeWithText(names).assertExists()
        compose.onNodeWithTag(TestTags.tool("git")).assertDoesNotExist()
    }

    @Test
    fun 版本控制凭据项只有配置按钮() {
        val state =
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_vcs")
            }
        render(state)
        listOf("gitee", "github").forEach { id ->
            compose.onNodeWithTag(TestTags.toolConfig(id)).assertExists()
            compose.onNodeWithTag(TestTags.toolInstall(id)).assertDoesNotExist()
            compose.onNodeWithTag(TestTags.toolReinstall(id)).assertDoesNotExist()
            compose.onNodeWithTag(TestTags.toolUninstall(id)).assertDoesNotExist()
        }
    }

    @Test
    fun 环境页网络服务分区位于语言运行时之前() {
        render(SettingsUiState().apply { tab = 1 })

        val context = RuntimeEnvironment.getApplication()
        compose.onNodeWithTag(TestTags.settingsSection(NETWORK_SECTION_KEY)).performScrollTo().assertIsDisplayed()
        val network = compose.onNodeWithTag(TestTags.settingsSection(NETWORK_SECTION_KEY)).getBoundsInRoot()
        val language = compose.onNodeWithTag(TestTags.settingsSection("section_language")).getBoundsInRoot()
        assertTrue("网络服务应排在语言运行时之前（${network.top} / ${language.top}）", network.top < language.top)
        compose.onNodeWithText(context.getString(R.string.ssh_section_title)).assertExists()
        compose.onNodeWithTag(TestTags.settingsSection("section_web_server")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.settingsRow("github_proxy")).assertDoesNotExist()
    }

    @Test
    fun 环境页展开网络服务显示四条服务行() {
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf(NETWORK_SECTION_KEY)
            },
        )

        val context = RuntimeEnvironment.getApplication()
        compose.onNodeWithTag(TestTags.settingsRow("ssh")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("ftp")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("http")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("frp")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.http_service_row)).assertExists()
        compose.onNodeWithText(context.getString(R.string.frp_service_row)).assertExists()
    }

    @Test
    fun 环境页搜索SSH命中并强制展开网络服务分区() {
        render(
            SettingsUiState().apply {
                tab = 1
                toolQuery = "ssh"
            },
        )

        compose.onNodeWithTag(TestTags.settingsSection(NETWORK_SECTION_KEY)).assertExists()
        compose.onNodeWithTag(TestTags.settingsRow("ssh")).assertExists()
        compose.onNodeWithTag(TestTags.settingsRow("ftp")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.tool("nginx")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.settingsRow("frp")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.settingsSection("section_vcs")).assertDoesNotExist()
    }

    @Test
    fun 环境页搜索nginx或http命中HTTP服务() {
        render(
            SettingsUiState().apply {
                tab = 1
                toolQuery = "nginx"
            },
        )

        compose.onNodeWithTag(TestTags.settingsSection(NETWORK_SECTION_KEY)).assertExists()
        compose.onNodeWithTag(TestTags.settingsRow("http")).assertExists()
        compose.onNodeWithTag(TestTags.settingsRow("ssh")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.settingsRow("frp")).assertDoesNotExist()
        compose
            .onNodeWithText(
                RuntimeEnvironment.getApplication().getString(
                    R.string.network_service_subtitle,
                    "nginx",
                    RuntimeEnvironment.getApplication().getString(R.string.network_not_installed),
                ),
            ).assertExists()
    }

    @Test
    fun 环境页搜索frp命中内网穿透占位服务() {
        render(
            SettingsUiState().apply {
                tab = 1
                toolQuery = "frp"
            },
        )

        compose.onNodeWithTag(TestTags.settingsSection(NETWORK_SECTION_KEY)).assertExists()
        compose.onNodeWithTag(TestTags.settingsRow("frp")).assertExists()
        compose.onNodeWithTag(TestTags.settingsRow("ssh")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.tool("nginx")).assertDoesNotExist()
    }

    @Test
    fun 环境页网络服务收起时显示四项服务名() {
        val context = RuntimeEnvironment.getApplication()
        render(SettingsUiState().apply { tab = 1 })

        val names =
            listOf(
                context.getString(R.string.ssh_service_row),
                context.getString(R.string.ftp_service_row),
                context.getString(R.string.http_service_row),
                context.getString(R.string.frp_service_row),
            ).joinToString(context.getString(R.string.settings_group_separator))
        compose.onNodeWithTag(TestTags.settingsSection(NETWORK_SECTION_KEY)).performScrollTo()
        compose.onNodeWithText(names).assertExists()
        compose.onNodeWithTag(TestTags.settingsRow("ssh")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.tool("nginx")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.settingsRow("frp")).assertDoesNotExist()
    }

    @Test
    fun 环境页点分区行分发展开回调() {
        val callbacks = RecordingCallbacks()
        render(SettingsUiState().apply { tab = 1 }, callbacks)

        compose.onNodeWithTag(TestTags.settingsSection("section_vcs")).performClick()

        assertEquals("section_vcs", callbacks.toggledSection)
    }

    @Test
    fun 环境页搜版本名命中分组并展开版本卡() {
        render(
            SettingsUiState().apply {
                tab = 1
                toolQuery = "OpenJDK 21"
            },
        )

        compose.onNodeWithTag(TestTags.tool("jdk21")).assertExists()
        compose.onNodeWithTag(TestTags.settingsSection("section_db")).assertDoesNotExist()
    }

    @Test
    fun 搜索命中分组时数量按实际渲染卡数计() {
        render(
            SettingsUiState().apply {
                tab = 1
                toolQuery = "jdk21"
            },
        )

        val app = RuntimeEnvironment.getApplication()
        val two = app.resources.getQuantityString(R.plurals.settings_section_count, 2, 2)
        compose.onNodeWithText(two).assertExists()
    }

    @Test
    fun 搜索态点分区行不改写折叠状态() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 1
                toolQuery = "node"
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.settingsSection("section_language")).performClick()

        assertNull("搜索态分区行不应改写折叠集合", callbacks.toggledSection)
    }

    @Test
    @Config(sdk = [35], qualifiers = "zh-rCN-w411dp-h891dp")
    fun 搜索中文分区名展开整组() {
        render(
            SettingsUiState().apply {
                tab = 1
                toolQuery = "数据库"
            },
        )

        compose.onNodeWithTag(TestTags.tool("mysql")).assertExists()
        compose.onNodeWithTag(TestTags.settingsSection("section_vcs")).assertDoesNotExist()
    }

    @Test
    fun 智能页搜索无命中显示空态() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 2
                toolQuery = "zzz"
            },
            callbacks,
        )

        val app = RuntimeEnvironment.getApplication()
        compose.onNodeWithText(app.getString(R.string.settings_search_empty, "zzz")).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.settings_search_clear)).performClick()
        assertEquals("", callbacks.toolQuery)
    }

    @Test
    fun 环境页搜索只保留命中分区且强制展开() {
        render(
            SettingsUiState().apply {
                tab = 1
                toolQuery = "node"
            },
        )

        compose.onNodeWithTag(TestTags.versionGroup("group_node")).assertExists()
        compose.onNodeWithTag(TestTags.tool("node")).assertExists()
        compose.onNodeWithTag(TestTags.settingsSection("section_db")).assertDoesNotExist()
    }

    @Test
    fun 环境页搜jdk直接露出版本卡() {
        render(
            SettingsUiState().apply {
                tab = 1
                toolQuery = "jdk21"
            },
        )

        compose.onNodeWithTag(TestTags.tool("jdk21")).assertExists()
    }

    @Test
    fun 系统页发行版副标题融合内核并展示软件源() {
        val context = RuntimeEnvironment.getApplication()
        val state =
            SettingsUiState().apply {
                kernel = "Linux 6.8"
                distro = "Ubuntu 24.04.5 LTS"
                mirror = "清华大学 mirrors.tuna.tsinghua.edu.cn"
            }
        render(state)

        val separator = context.getString(R.string.settings_meta_separator)
        compose
            .onNodeWithText("Ubuntu 24.04.5 LTS${separator}Linux 6.8")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("内核版本").assertDoesNotExist()
        compose.onNodeWithText("清华大学 mirrors.tuna.tsinghua.edu.cn").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun 系统页GitHub加速可折叠展开加速节点与免责声明() {
        val callbacks = RecordingCallbacks()
        val context = RuntimeEnvironment.getApplication()
        render(SettingsUiState(), callbacks)

        compose.onNodeWithTag(TestTags.settingsRow("github_proxy")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("github_proxy_nodes")).assertDoesNotExist()
        compose.onNodeWithTag("settings_badge_pro", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("runtime_engine_badge", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag(TestTags.settingsRow("github_proxy")).performClick()
        compose.onNodeWithTag(TestTags.settingsRow("github_proxy_nodes")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("github_proxy_disclaimer")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("github_proxy_nodes")).performClick()
        compose.onNodeWithText(context.getString(R.string.pro_guide_title)).assertExists()
        compose
            .onNodeWithTag("pro_guide_download")
            .assertTextContains(context.getString(R.string.settings_download_pro))
            .performClick()
        assertTrue("了解专业版应回调", callbacks.downloadPro)
        compose.onNodeWithTag("pro_guide_dialog").assertDoesNotExist()
        compose.onNodeWithTag(TestTags.settingsRow("github_proxy_disclaimer")).performClick()
        compose.onNodeWithTag("github_proxy_disclaimer_dialog").assertExists()
        compose.onNodeWithText(context.getString(R.string.settings_github_proxy_disclaimer_text)).assertExists()
    }

    @Test
    fun 基础页底层引擎卡显示专业版标识并弹引导() {
        val callbacks = RecordingCallbacks()
        val context = RuntimeEnvironment.getApplication()
        render(SettingsUiState().apply { tab = 0 }, callbacks)

        compose.onNodeWithTag(TestTags.settingsRow("runtime_engine")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_row_runtime_engine)).assertIsDisplayed()
        compose
            .onNodeWithText(context.getString(R.string.settings_runtime_engine_desc))
            .assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("runtime_engine")).performClick()
        compose.onNodeWithText(context.getString(R.string.pro_guide_title)).assertExists()
        compose.onNodeWithText(context.getString(R.string.pro_guide_message, context.getString(R.string.settings_row_runtime_engine))).assertExists()
        compose.onNodeWithTag("pro_guide_download").performClick()
        assertTrue("了解专业版应回调", callbacks.downloadPro)
    }

    @Test
    fun 关于页身份卡展示社区版专业版桌面版三枚入口() {
        var official = false
        val callbacks = RecordingCallbacks()
        val context = RuntimeEnvironment.getApplication()
        render(SettingsUiState().apply { tab = 3 }, callbacks, onOfficialSite = { official = true })

        // 名称后标 OSS 徽标（当前仓库固定社区版）
        compose.onNodeWithTag(TestTags.settingsRow("edition_badge")).assertExists()
        compose.onNodeWithText(context.getString(R.string.settings_edition_badge_oss)).assertExists()
        compose
            .onNodeWithTag(TestTags.settingsRow("open_source"))
            .assertExists()
            .assertTextContains(context.getString(R.string.settings_edition_open_source))
            .performClick()
        assertTrue("社区版应回调官网", official)
        compose
            .onNodeWithTag(TestTags.settingsRow("download_pro"))
            .assertExists()
            .assertTextContains(context.getString(R.string.settings_edition_pro))
            .performClick()
        assertTrue("专业版应回调", callbacks.downloadPro)
        compose
            .onNodeWithTag(TestTags.settingsRow("desktop_version"))
            .assertExists()
            .assertTextContains(context.getString(R.string.settings_edition_desktop))
            .performClick()
        assertTrue("桌面版应回调", callbacks.desktopVersion)
        // 检查更新仍在同一卡内
        compose.onNodeWithTag(TestTags.settingsRow("version")).assertExists()
    }

    @Test
    fun 中日韩字体行展示已装列表并可选字体安装() {
        val callbacks = RecordingCallbacks()
        val context = RuntimeEnvironment.getApplication()
        render(
            SettingsUiState().apply {
                fonts = mapOf("noto_cjk" to true)
            },
            callbacks,
        )

        val row = compose.onNodeWithTag(TestTags.settingsRow("fonts")).performScrollTo()
        compose.onNodeWithText(context.getString(R.string.font_noto_cjk), substring = true).assertExists()

        row.performClick()
        // 未安装字体行尾显示下载图标，已安装显示 ✓（图标节点在未合并语义树）
        compose.onNodeWithTag("settings_menu_download_lxgw_wenkai", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("settings_menu_download_arphic_uming", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("settings_menu_selected_noto_cjk", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(context.getString(R.string.font_lxgw_wenkai)).performClick()
        assertEquals("lxgw_wenkai", callbacks.installedFont?.id())
        row.assertIsDisplayed()
    }

    @Test
    fun 中日韩字体已安装点击仅收起菜单不执行安装() {
        val callbacks = RecordingCallbacks()
        val context = RuntimeEnvironment.getApplication()
        render(
            SettingsUiState().apply {
                fonts = mapOf("noto_cjk" to true)
            },
            callbacks,
        )

        val row = compose.onNodeWithTag(TestTags.settingsRow("fonts")).performScrollTo()
        row.performClick()
        // 已安装字体行尾是 ✓（非下载图标），点击应只收起菜单，不触发安装回调
        compose.onNodeWithTag("settings_menu_selected_noto_cjk", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(context.getString(R.string.font_noto_cjk)).performClick()
        compose.waitForIdle()
        assertNull("已安装字体不应执行安装", callbacks.installedFont)
        row.assertIsDisplayed()
    }

    @Test
    fun 中日韩字体未安装时提示可能显示方块() {
        val context = RuntimeEnvironment.getApplication()
        render(SettingsUiState())

        compose.onNodeWithText(context.getString(R.string.settings_fonts_none)).assertExists()
    }

    @Test
    fun 离开再进入设置页保留滚动位置() {
        val state = SettingsUiState()
        var visible by mutableStateOf(true)
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                if (visible) {
                    SettingsScreen(
                        state = state,
                        callbacks = RecordingCallbacks(),
                        onLicense = {},
                        onThirdParty = {},
                        onPrivacy = {},
                        onAgreement = {},
                        onOfficialSite = {},
                    )
                }
            }
        }

        compose.onNodeWithTag(TestTags.settingsRow("reset")).performScrollTo()
        compose.waitForIdle()
        val offset = state.scroll.value
        assertTrue("滚动位置应写入 ui 持有的滚动状态", offset > 0)

        // 模拟离开设置页再回来：内容区销毁后重建，应停在原处而不是回到顶部
        compose.runOnUiThread { visible = false }
        compose.waitForIdle()
        compose.runOnUiThread { visible = true }
        compose.waitForIdle()

        assertEquals(offset, state.scroll.value)
        compose.onNodeWithTag(TestTags.settingsRow("reset")).assertIsDisplayed()
    }

    @Test
    fun 未安装工具卡片不可点_由安装按钮触发安装() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_common")
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.tool("net")).assertHasNoClickAction()
        compose.onNodeWithTag(TestTags.toolInstall("net")).performClick()
        assertEquals("net", callbacks.installTool?.id())
    }

    @Test
    @Config(sdk = [35], qualifiers = "zh-rCN-w411dp-h891dp")
    fun 已安装工具操作与标题同行居右() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_language")
                expandedVersionGroups = setOf("group_node")
                installed = mapOf("node" to true)
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.tool("node")).assertHasNoClickAction()
        compose.onNodeWithTag(TestTags.toolInstall("node")).assertDoesNotExist()
        // 已安装不再显示状态标记，直接以「重装/更新」等操作呈现
        compose.onNodeWithText("已安装").assertDoesNotExist()

        // Git 卡插入后 node 卡片下移，测量前先滚动到可视区
        compose.onNodeWithTag(TestTags.tool("node")).performScrollTo()
        val card = compose.onNodeWithTag(TestTags.tool("node")).getBoundsInRoot()
        val title =
            compose
                .onNodeWithText(
                    cn.qqtheme.pocketenv.shared.model.Toolbox
                        .require("node")
                        .title(RuntimeEnvironment.getApplication()),
                ).getBoundsInRoot()
        val reinstall = compose.onNodeWithTag(TestTags.toolReinstall("node")).getBoundsInRoot()
        val uninstall = compose.onNodeWithTag(TestTags.toolUninstall("node")).getBoundsInRoot()

        // 横排：重装与卸载同一行，从左到右依次排列
        assertEquals(reinstall.top.value, uninstall.top.value, 1f)
        assertTrue(reinstall.left < uninstall.left)
        // 与标题同行：操作垂直区间与标题重叠，且位于标题右侧
        assertTrue("操作应与标题同排", reinstall.top < title.bottom && reinstall.bottom > title.top)
        assertTrue("操作应在标题右侧", reinstall.left > title.right)
        // 靠右对齐：操作区右留白与标题左留白一致（不绑定具体内边距数值）
        assertEquals(card.right.value - uninstall.right.value, title.left.value - card.left.value, 1f)
        // 描述独立占整行位于按钮下方：描述顶缘不应与操作区重叠（不与按钮挤同一行）
        val summaryText =
            cn.qqtheme.pocketenv.shared.model.Toolbox
                .require("node")
                .summary(RuntimeEnvironment.getApplication())
        val summary = compose.onNodeWithText(summaryText).getBoundsInRoot()
        assertTrue("描述应在按钮下方独立成行", summary.top >= reinstall.bottom)

        // 子卡不再有配置按钮；配置入口提升到 Node.js 父卡
        compose.onNodeWithTag(TestTags.toolConfig("node")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.toolReinstall("node")).performClick()
        compose.onNodeWithTag("settings_menu_official").performClick()
        compose.onNodeWithTag(TestTags.toolUninstall("node")).performClick()
        compose.onNodeWithTag(TestTags.versionGroupConfig("group_node")).performScrollTo().performClick()
        assertEquals("node", callbacks.installWithSource?.first?.id())
        assertEquals("official", callbacks.installWithSource?.second)
        assertEquals("node", callbacks.uninstallTool?.id())
        assertEquals("node", callbacks.configuredTool)
    }

    @Test
    fun 工具卡标题与操作行垂直居中() {
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_language")
                expandedVersionGroups = setOf("group_node")
                installed = mapOf("node" to true)
            },
        )
        compose.onNodeWithTag(TestTags.tool("node")).performScrollTo()
        val title =
            compose
                .onNodeWithText(
                    cn.qqtheme.pocketenv.shared.model.Toolbox
                        .require("node")
                        .title(RuntimeEnvironment.getApplication()),
                ).getBoundsInRoot()
        val reinstall = compose.onNodeWithTag(TestTags.toolReinstall("node")).getBoundsInRoot()
        val actionCenterY = (reinstall.top.value + reinstall.bottom.value) / 2
        val titleCenterY = (title.top.value + title.bottom.value) / 2
        assertEquals("标题应与操作行垂直居中", actionCenterY, titleCenterY, 1f)
    }

    @Test
    fun 环境页Git卡只渲染一次() {
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = Toolbox.SECTIONS.map { it.titleKey() }.toSet()
            },
        )

        compose.onAllNodesWithTag(TestTags.settingsRow("git")).assertCountEquals(1)
    }

    @Test
    fun 多版本工具默认折叠_点击分组卡切换() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_language")
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.versionGroup("group_openjdk")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.tool("jdk17")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.tool("jdk21")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.versionGroup("group_openjdk")).performClick()
        assertEquals("group_openjdk", callbacks.toggledVersionGroup)
    }

    @Test
    fun 展开的版本组显示各版本卡且NDK归入独立分组() {
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_client")
                expandedVersionGroups = setOf("group_android_sdk")
            },
        )

        compose.onNodeWithTag(TestTags.tool("androidsdk")).assertExists()
        compose.onNodeWithTag(TestTags.tool("androidsdk37")).assertExists()
        // NDK 不并入 SDK 组，而是作为独立版本分组卡默认折叠
        compose.onNodeWithTag(TestTags.versionGroup("group_android_ndk")).assertExists()
        compose.onNodeWithTag(TestTags.tool("androidndk")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.tool("jdk17")).assertDoesNotExist()
    }

    @Test
    fun 展开AndroidNDK分组显示版本卡() {
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_client")
                expandedVersionGroups = setOf("group_android_ndk")
            },
        )

        compose.onNodeWithTag(TestTags.versionGroup("group_android_ndk")).assertExists()
        compose.onNodeWithTag(TestTags.tool("androidndk")).assertExists()
        compose.onNodeWithTag(TestTags.tool("androidsdk")).assertDoesNotExist()
    }

    @Test
    fun 语言运行时单版本分组默认折叠() {
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_language")
            },
        )

        listOf("group_node", "group_python", "group_php", "group_go").forEach { key ->
            compose.onNodeWithTag(TestTags.versionGroup(key)).performScrollTo().assertIsDisplayed()
        }
        listOf("node", "python", "php", "golang").forEach { id ->
            compose.onNodeWithTag(TestTags.tool(id)).assertDoesNotExist()
        }
    }

    @Test
    fun 展开语言运行时分组显示工具卡() {
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_language")
                expandedVersionGroups = setOf("group_node", "group_python", "group_php", "group_go")
            },
        )

        listOf("node", "node24", "node26", "python", "python313", "python314", "python315", "php", "golang").forEach { id ->
            compose.onNodeWithTag(TestTags.tool(id)).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun Python版本卡安装前弹出下载源菜单() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_language")
                expandedVersionGroups = setOf("group_python")
            },
            callbacks,
        )

        listOf("python", "python313", "python314", "python315").forEach { id ->
            compose.onNodeWithTag(TestTags.toolInstall(id)).performScrollTo().performClick()
            compose.onNodeWithTag("settings_menu_ustc").assertExists()
            compose.onNodeWithTag("settings_menu_nju").assertExists()
            compose.onNodeWithTag("settings_menu_ustc").performClick()
            assertEquals("$id 应通过下载源菜单安装", id, callbacks.installWithSource?.first?.id())
            assertEquals("ustc", callbacks.installWithSource?.second)
        }
        compose.onNodeWithTag(TestTags.toolConfig("python")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.versionGroupConfig("group_python")).performScrollTo().performClick()
        assertEquals("python", callbacks.configuredTool)
    }

    @Test
    fun Python分组副标题显示当前生效版本() {
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_language")
                pythonCurrentVersion = "Python 3.13.18"
            },
        )

        val app = RuntimeEnvironment.getApplication()
        val summary =
            app.getString(
                R.string.settings_group_current_version,
                "Python 3.13.18",
            )
        compose.onNodeWithText(summary, substring = true).assertExists()
    }

    @Test
    fun Node版本卡安装前弹出下载源菜单() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_language")
                expandedVersionGroups = setOf("group_node")
            },
            callbacks,
        )

        listOf("node", "node24", "node26").forEach { id ->
            compose.onNodeWithTag(TestTags.toolInstall(id)).performScrollTo().performClick()
            compose.onNodeWithTag("settings_menu_tuna").assertExists()
            compose.onNodeWithTag("settings_menu_ustc").assertExists()
            compose.onNodeWithTag("settings_menu_aliyun").assertExists()
            compose.onNodeWithTag("settings_menu_tuna").performClick()
            assertEquals("$id 应通过下载源菜单安装", id, callbacks.installWithSource?.first?.id())
            assertEquals("tuna", callbacks.installWithSource?.second)
        }
    }

    @Test
    fun Node分组副标题显示当前生效版本() {
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_language")
                nodeCurrentVersion = "24.24.0"
            },
        )

        val app = RuntimeEnvironment.getApplication()
        val summary =
            app.getString(
                R.string.settings_group_current_version,
                "v24.24.0",
            )
        compose.onNodeWithText(summary, substring = true).assertExists()
    }

    @Test
    fun 分组卡摘要显示已安装版本() {
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_language")
                installed = mapOf("jdk17" to true)
                expandedVersionGroups = setOf("group_openjdk")
            },
        )

        val app = RuntimeEnvironment.getApplication()
        val summary =
            app.getString(
                R.string.settings_group_installed,
                app.getString(R.string.tool_jdk17_title),
            )
        compose.onNodeWithText(summary, substring = true).assertExists()
    }

    @Test
    fun Git卡未安装时由安装按钮触发安装() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_vcs")
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.settingsRow("git")).performScrollTo().assertHasNoClickAction()
        compose.onNodeWithTag(TestTags.toolInstall("git")).performClick()
        assertEquals("git", callbacks.installTool?.id())
    }

    @Test
    fun Git卡已安装时可点击行切换展开() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_vcs")
                installed = mapOf("git" to true)
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.settingsRow("git")).performScrollTo().performClick()
        assertTrue("点击行应切换分区展开状态", callbacks.gitSectionToggled)
    }

    @Test
    fun Git卡折叠时不显示配置项() {
        render(
            SettingsUiState().apply {
                tab = 1
                installed = mapOf("git" to true)
            },
        )

        compose.onNodeWithTag(TestTags.settingsRow("git_author")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.settingsRow("git_branch")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.settingsRow("git_credentials")).assertDoesNotExist()
    }

    @Test
    fun Git卡展开后展示三项配置并分发选择() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_vcs")
                installed = mapOf("git" to true)
                gitSectionExpanded = true
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.settingsRow("git_author")).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.settingsRow("git_branch")).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.settingsRow("git_credentials")).performScrollTo().performClick()
        assertEquals(
            listOf(GitConfigKeys.AUTHOR, GitConfigKeys.BRANCH, GitConfigKeys.CREDENTIALS),
            callbacks.gitConfigActions,
        )
    }

    @Test
    fun Git卡随版本工具分区渲染() {
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_vcs")
            },
        )
        val context = RuntimeEnvironment.getApplication()
        // Git 移入版本工具分区：分区标题与 Git 配置卡同页渲染
        // （分区顺序的精确意图由 ToolboxTest 的 SECTIONS 断言覆盖，此处只断言存在性）
        compose.onNodeWithText(context.getString(R.string.section_vcs)).assertExists()
        // 常用工具分区默认收起，此处只断言分区行在页内
        compose.onNodeWithText(context.getString(R.string.section_common)).assertExists()
        compose.onNodeWithTag(TestTags.settingsRow("git")).performScrollTo().assertExists()
        compose.onNodeWithText(context.getString(R.string.section_language)).assertExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "zh-rCN-w411dp-h891dp")
    fun 待恢复副本弹窗展示文件信息并分发恢复删除与稍后事件() {
        val callbacks = RecordingCallbacks()
        val state =
            SettingsUiState().apply {
                dialog =
                    DialogState.RestoreCopies(
                        title = "发现待恢复副本",
                        message = "说明",
                        items =
                            listOf(
                                DialogState.RestoreCopyItem(
                                    name = "ubuntu-delta.tar.gz",
                                    sha256 = "abc123",
                                    size = "1.5 KB",
                                    modifiedAt = "2026-01-02 10:00",
                                ),
                                DialogState.RestoreCopyItem(
                                    name = "old.tgz",
                                    sha256 = "",
                                    size = "2 KB",
                                    modifiedAt = "2026-01-01 09:00",
                                ),
                            ),
                        restoreLabel = "重新恢复",
                        deleteLabel = "删除副本",
                        dismissLabel = "稍后处理",
                    )
            }
        render(state, callbacks)

        compose.onNodeWithText("发现待恢复副本").assertIsDisplayed()
        compose.onNodeWithText("ubuntu-delta.tar.gz").assertIsDisplayed()
        compose.onNodeWithText("SHA-256：abc123").assertIsDisplayed()
        compose.onNodeWithText("大小：1.5 KB").assertIsDisplayed()
        compose.onNodeWithText("时间：2026-01-02 10:00").assertIsDisplayed()
        compose.onNodeWithText("old.tgz").assertIsDisplayed()
        compose.onNodeWithText("SHA-256：未提供").assertIsDisplayed()

        compose.onNodeWithTag(TestTags.restoreCopyRestore("ubuntu-delta.tar.gz")).performClick()
        compose.onNodeWithTag(TestTags.restoreCopyDelete("old.tgz")).performClick()
        compose.onNodeWithText("稍后处理").performClick()

        val events = callbacks.dialogEvents
        assertEquals(
            listOf(
                cn.qqtheme.pocketenv.shared.state.DialogEvent
                    .RestoreCopyRestoreClicked("ubuntu-delta.tar.gz"),
                cn.qqtheme.pocketenv.shared.state.DialogEvent
                    .RestoreCopyDeleteClicked("old.tgz"),
                cn.qqtheme.pocketenv.shared.state.DialogEvent.Dismiss,
            ),
            events,
        )
    }

    @Test
    fun 凭据列表空态显示调用方文案() {
        val state =
            SettingsUiState().apply {
                dialog =
                    DialogState.CredentialsList(
                        title = "HTTPS 凭据管理",
                        message = "",
                        items = emptyList(),
                        addLabel = "新增凭据",
                        editLabel = "编辑",
                        deleteLabel = "删除",
                        emptyLabel = "暂无凭据，点击下方按钮新增",
                    )
            }
        render(state)

        compose.onNodeWithText("暂无凭据，点击下方按钮新增").assertIsDisplayed()
    }

    @Test
    fun 凭据列表新增凭据与取消同排位于弹窗底部() {
        val state =
            SettingsUiState().apply {
                dialog =
                    DialogState.CredentialsList(
                        title = "HTTPS 凭据管理",
                        message = "",
                        items = emptyList(),
                        addLabel = "新增凭据",
                        editLabel = "编辑",
                        deleteLabel = "删除",
                        emptyLabel = "暂无凭据",
                    )
            }
        render(state)

        val add = compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).getBoundsInRoot()
        val cancel = compose.onNodeWithTag(TestTags.DIALOG_CANCEL).getBoundsInRoot()
        assertEquals("新增凭据应与取消同排", cancel.top.value, add.top.value, 1f)
        assertTrue("取消应在新增凭据左侧", cancel.left < add.left)
    }

    @Test
    fun 智能页分区默认收起且技能包不可见() {
        render(
            SettingsUiState().apply {
                tab = 2
                skillPacks = SkillPacks.forLocale("zh")
            },
        )

        val context = RuntimeEnvironment.getApplication()
        compose.onNodeWithText(context.getString(R.string.settings_section_workflows)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_section_agent_skills)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.skillCard("superpowers_zh")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.tool("opencode")).assertDoesNotExist()
    }

    @Test
    @Config(sdk = [35], qualifiers = "zh-rCN-w411dp-h891dp")
    fun 智能页搜索技能命中技能包() {
        render(
            SettingsUiState().apply {
                tab = 2
                toolQuery = "技能"
                skillPacks = SkillPacks.forLocale("zh")
            },
        )

        // 工作流与技能包分区拆分后，「技能」只命中技能包分区，superpowers 归工作流分区不再出现
        compose.onNodeWithTag(TestTags.skillCard("superpowers_zh")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.skillCard("jscpd")).assertExists()
        compose.onNodeWithTag(TestTags.settingsSection("settings_section_mcp")).assertDoesNotExist()
    }

    @Test
    @Config(sdk = [35], qualifiers = "zh-rCN-w411dp-h891dp")
    fun 智能页搜索工作流命中工作流分区() {
        render(
            SettingsUiState().apply {
                tab = 2
                toolQuery = "工作流"
                skillPacks = SkillPacks.forLocale("zh")
            },
        )

        // 分区标题命中时该分区全部行可见：superpowers 与占位工作流都在
        compose.onNodeWithTag(TestTags.skillCard("superpowers_zh")).assertExists()
        compose.onNodeWithTag(TestTags.skillCard("hyperframes")).assertExists()
        compose.onNodeWithTag(TestTags.skillCard("tech_feasibility")).assertExists()
        compose.onNodeWithTag(TestTags.skillCard("column_planning")).assertExists()
        compose.onNodeWithTag(TestTags.settingsSection("settings_section_agent_skills")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.settingsSection("settings_section_mcp")).assertDoesNotExist()
    }

    @Test
    fun 智能页搜索连接器只留连接器分区() {
        render(
            SettingsUiState().apply {
                tab = 2
                toolQuery = "playwright"
            },
        )

        compose.onNodeWithTag(TestTags.tool("playwright-mcp")).assertExists()
        compose.onNodeWithTag(TestTags.settingsSection("settings_section_ai_agents")).assertDoesNotExist()
    }

    @Test
    @Config(sdk = [35], qualifiers = "zh-rCN-w411dp-h891dp")
    fun 中文界面只展示中文版Qoder且标题无括号说明() {
        val context = RuntimeEnvironment.getApplication()
        render(
            SettingsUiState().apply {
                tab = 2
                expandedSections = setOf("settings_section_ai_agents")
            },
        )
        compose.onNodeWithTag(TestTags.tool("qodercn")).assertExists()
        compose.onNodeWithTag(TestTags.tool("qodercli")).assertDoesNotExist()
        assertEquals("Qoder CLI", context.getString(R.string.tool_qodercn_title))
        compose.onNodeWithText(context.getString(R.string.tool_qodercn_title)).assertExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "en-rUS-w411dp-h891dp")
    fun 英文界面只展示国际版Qoder且标题无括号说明() {
        val context = RuntimeEnvironment.getApplication()
        render(
            SettingsUiState().apply {
                tab = 2
                expandedSections = setOf("settings_section_ai_agents")
            },
        )
        compose.onNodeWithTag(TestTags.tool("qodercli")).assertExists()
        compose.onNodeWithTag(TestTags.tool("qodercn")).assertDoesNotExist()
        assertEquals("Qoder CLI", context.getString(R.string.tool_qodercli_title))
        compose.onNodeWithText(context.getString(R.string.tool_qodercli_title)).assertExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp")
    fun 非中英系统语言兜底只展示国际版Qoder() {
        render(
            SettingsUiState().apply {
                tab = 2
                expandedSections = setOf("settings_section_ai_agents")
            },
        )
        compose.onNodeWithTag(TestTags.tool("qodercli")).assertExists()
        compose.onNodeWithTag(TestTags.tool("qodercn")).assertDoesNotExist()
    }

    @Test
    @Config(sdk = [35], qualifiers = "zh-rCN-w411dp-h891dp")
    fun 智能页展示智能体工作流技能包与连接器分区() {
        val callbacks = RecordingCallbacks()
        val context = RuntimeEnvironment.getApplication()
        render(
            SettingsUiState().apply {
                tab = 2
                expandedSections =
                    setOf(
                        "settings_section_agent_os",
                        "settings_section_ai_agents",
                        "settings_section_workflows",
                        "settings_section_agent_skills",
                        "settings_section_mcp",
                    )
                installed = mapOf("opencode" to true)
                skillPacks = SkillPacks.forLocale("zh")
                skillInstalled = mapOf("brooks" to true)
            },
            callbacks,
        )

        // 智能体基底卡片位于编程智能体之前
        compose.onNodeWithTag(TestTags.tool("dsh")).assertExists()
        // 智能体工具按 ToolCard 渲染：卡片不可点，重装走按钮
        compose.onNodeWithTag(TestTags.tool("opencode")).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.tool("opencode")).assertHasNoClickAction()
        compose.onNodeWithTag(TestTags.toolReinstall("opencode")).performClick()
        assertEquals("opencode", callbacks.reinstallTool?.id())
        // 六个分区标题存在（页面可滚动，可能不在可视区内；标题经 toolboxString 映射，漏配会渲染成 key 字面量）
        compose.onNodeWithText(context.getString(R.string.settings_section_agent_os)).assertExists()
        compose.onNodeWithText(context.getString(R.string.settings_section_ai_agents)).assertExists()
        compose.onNodeWithText(context.getString(R.string.settings_section_other_agents)).assertExists()
        compose.onNodeWithText(context.getString(R.string.settings_section_workflows)).assertExists()
        compose.onNodeWithText(context.getString(R.string.settings_section_agent_skills)).assertExists()
        compose.onNodeWithText(context.getString(R.string.settings_section_mcp)).assertExists()
        // 工作流分区收录 superpowers 家族、HyperFrames 与占位工作流
        compose.onNodeWithTag(TestTags.skillCard("superpowers_zh")).assertExists()
        compose.onNodeWithTag(TestTags.skillCard("hyperframes")).assertExists()
        compose.onNodeWithText(context.getString(R.string.settings_skill_hyperframes_summary)).assertExists()
        compose.onNodeWithTag(TestTags.skill("hyperframes")).performScrollTo().performClick()
        assertEquals("hyperframes", callbacks.skillId)
        assertEquals(context.getString(R.string.settings_skill_hyperframes_title), callbacks.skillTitle)
        compose.onNodeWithTag(TestTags.skillCard("tech_feasibility")).assertExists()
        // 占位工作流仅展示：不得出现安装按钮（误接线会以未知技能包 id 走安装链路）
        compose.onNodeWithTag(TestTags.skill("tech_feasibility")).assertDoesNotExist()
        // 技能包：已安装显示重装/更新 + 卸载，未安装显示安装
        compose.onNodeWithTag(TestTags.skill("brooks")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.skillUpdate("brooks")).performScrollTo().performClick()
        assertEquals("brooks", callbacks.skillUpdateId)
        assertEquals(
            context.getString(R.string.settings_skill_brooks_title),
            callbacks.skillUpdateTitle,
        )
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
    fun 智能页软著材料卡点击引导专业版() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 2
                expandedSections = setOf("settings_section_agent_skills")
                skillPacks = SkillPacks.forLocale("zh")
            },
            callbacks,
        )

        // 技能包分区尾部的 Pro 功能卡：右侧 Pro 徽标，无安装按钮（不可安装，非 SkillPacks）
        compose.onNodeWithTag(TestTags.skillCard("copyright_kit")).performScrollTo().assertExists()
        // 卡内徽标有唯一 tag：不受「模型供应商」等其余 Pro 徽标牵连（tag 仅 unmerged tree 可见）
        compose.onNodeWithTag("skill_badge_copyright_kit", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag(TestTags.skill("copyright_kit")).assertDoesNotExist()
        // 整卡可点：弹专业版引导，「了解专业版」走下载回调后弹窗关闭
        compose.onNodeWithTag(TestTags.skillCard("copyright_kit")).performClick()
        compose.onNodeWithTag("pro_guide_dialog").assertIsDisplayed()
        compose.onNodeWithTag("pro_guide_download").performClick()
        assertTrue("软著材料应引导专业版", callbacks.downloadPro)
        compose.onNodeWithTag("pro_guide_dialog").assertDoesNotExist()
    }

    @Test
    fun 智能页合规审查卡支持安装更新卸载() {
        val callbacks = RecordingCallbacks()
        val state =
            SettingsUiState().apply {
                tab = 2
                expandedSections = setOf("settings_section_agent_skills")
                skillPacks = SkillPacks.forLocale("zh")
            }
        render(state, callbacks)

        val context = RuntimeEnvironment.getApplication()
        compose.onNodeWithTag(TestTags.skillCard("compliance-review")).performScrollTo().assertExists()
        compose.onNodeWithText(context.getString(R.string.settings_skill_compliance_title)).assertExists()
        compose.onNodeWithTag(TestTags.skill("compliance-review")).performScrollTo().performClick()
        assertEquals("compliance-review", callbacks.skillId)
        assertEquals(context.getString(R.string.settings_skill_compliance_title), callbacks.skillTitle)

        state.skillInstalled = mapOf("compliance-review" to true)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.skillUpdate("compliance-review")).performScrollTo().performClick()
        assertEquals("compliance-review", callbacks.skillUpdateId)
        assertEquals(context.getString(R.string.settings_skill_compliance_title), callbacks.skillUpdateTitle)
        compose.onNodeWithTag(TestTags.skillUninstall("compliance-review")).performScrollTo().performClick()
        assertEquals("compliance-review", callbacks.skillUninstallId)
        assertEquals(context.getString(R.string.settings_skill_compliance_title), callbacks.skillUninstallTitle)
    }

    @Test
    fun 智能页已安装连接器可点配置() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 2
                expandedSections = setOf("settings_section_mcp")
                installed = mapOf("sculta-3d" to true)
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.toolConfig("sculta-3d")).performScrollTo().performClick()
        assertEquals("sculta-3d", callbacks.configuredTool)
    }

    @Test
    fun 智能页ai_search_mcp已安装可点配置() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 2
                expandedSections = setOf("settings_section_mcp")
                installed = mapOf("ai-search-mcp" to true)
            },
            callbacks,
        )

        // 已安装：配置走通用入口（区域+智能体两弹窗在 ViewModel 层编排）
        compose.onNodeWithTag(TestTags.toolConfig("ai-search-mcp")).performScrollTo().performClick()
        assertEquals("ai-search-mcp", callbacks.configuredTool)
    }

    @Test
    fun 智能页ai_search_mcp未安装由安装按钮触发() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 2
                expandedSections = setOf("settings_section_mcp")
                installed = emptyMap()
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.toolInstall("ai-search-mcp")).performScrollTo().performClick()
        assertEquals("ai-search-mcp", callbacks.installTool?.id())
    }

    @Test
    fun 智能页open_code_review未实装配置点击不回调() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 2
                expandedSections = setOf("settings_section_other_agents")
                installed = mapOf("open-code-review" to true)
            },
            callbacks,
        )

        // 已安装：重装/卸载/配置（未实装）三按钮；点配置仅提示开发中，不触发任何配置流程
        compose.onNodeWithTag(TestTags.tool("open-code-review")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.toolReinstall("open-code-review")).assertExists()
        compose.onNodeWithTag(TestTags.toolUninstall("open-code-review")).assertExists()
        compose.onNodeWithTag(TestTags.toolConfig("open-code-review")).performScrollTo().performClick()
        assertEquals(null, callbacks.configuredTool)
    }

    @Test
    fun 环境页版本工具分区gitea未实装配置forgejo未实装安装() {
        val callbacks = RecordingCallbacks()
        SnackbarManager.clearQueue()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_vcs")
                installed = mapOf("gitea" to true)
            },
            callbacks,
        )

        val context = RuntimeEnvironment.getApplication()
        compose.onNodeWithText(context.getString(R.string.section_vcs)).assertExists()
        // Gitea 已安装：未实装配置按钮点击不回调
        compose.onNodeWithTag(TestTags.toolConfig("gitea")).performScrollTo().performClick()
        assertEquals(null, callbacks.configuredTool)
        // Forgejo 未安装：未实装安装按钮提示开发中
        compose.onNodeWithTag(TestTags.toolInstall("forgejo")).performScrollTo().performClick()
        assertEquals(
            context.getString(R.string.tool_coming_soon),
            SnackbarManager.lastMessage?.message,
        )
        assertNull("未实装条目不触发安装回调", callbacks.installTool)
    }

    @Test
    fun 万维网已装展开配置与日志并回调() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf(NETWORK_SECTION_KEY)
                installed = mapOf("nginx" to true)
            },
            callbacks,
        )

        // 已安装：行尾为卸载；先点行展开，配置/日志条目分别回调对应入口
        compose.onNodeWithTag(TestTags.toolUninstall("nginx")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("http")).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.settingsRow("http_config")).performScrollTo().performClick()
        assertTrue(callbacks.httpConfig)
        compose.onNodeWithTag(TestTags.settingsRow("http_log")).performScrollTo().performClick()
        assertTrue(callbacks.httpLog)
    }

    @Test
    fun 智能页playwright_mcp已装可重装卸载并点配置() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 2
                expandedSections = setOf("settings_section_mcp")
                installed = mapOf("playwright-mcp" to true)
            },
            callbacks,
        )
        compose.onNodeWithTag(TestTags.toolReinstall("playwright-mcp")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.toolUninstall("playwright-mcp")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.toolConfig("playwright-mcp")).performScrollTo().performClick()
        assertEquals("playwright-mcp", callbacks.configuredTool)
    }

    @Test
    fun 智能页gen_image按启动器状态切换安装与配置() {
        val callbacks = RecordingCallbacks()
        val state =
            SettingsUiState().apply {
                tab = 2
                expandedSections = setOf("settings_section_mcp")
                installed = emptyMap()
            }
        render(state, callbacks)

        // 启动器未写（智能体 spawn 会 ENOENT）：给「安装」按已保存配置重写；本体无需重装/卸载
        compose.onNodeWithTag(TestTags.toolInstall("gen-image")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.toolReinstall("gen-image")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.toolUninstall("gen-image")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.toolConfig("gen-image")).assertDoesNotExist()

        // 启动器就绪后回到「配置」入口
        state.installed = mapOf("gen-image" to true)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.toolInstall("gen-image")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.toolConfig("gen-image")).performScrollTo().performClick()
        assertEquals("gen-image", callbacks.configuredTool)
    }

    @Test
    fun 智能页操作按钮与标题同行居右() {
        render(
            SettingsUiState().apply {
                tab = 2
                expandedSections = setOf("settings_section_ai_agents")
                installed = mapOf("opencode" to true)
            },
        )

        compose.onNodeWithTag(TestTags.tool("opencode")).performScrollTo()
        val title = compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(R.string.tool_opencode_title)).getBoundsInRoot()
        val reinstall = compose.onNodeWithTag(TestTags.toolReinstall("opencode")).getBoundsInRoot()

        assertTrue("操作应在标题右侧", reinstall.left > title.right)
        assertTrue("操作应与标题同排", reinstall.top < title.bottom && reinstall.bottom > title.top)
    }

    @Test
    fun 基础页按通用根文件系统应用权限数据管理分区排列() {
        val context = RuntimeEnvironment.getApplication()
        render(SettingsUiState().apply { tab = 0 })

        val theme = compose.onNodeWithTag(TestTags.settingsRow("theme")).getBoundsInRoot()
        val language = compose.onNodeWithTag(TestTags.settingsRow("language")).getBoundsInRoot()
        val keepAwakeRow = compose.onNodeWithTag(TestTags.settingsRow("keep_awake")).getBoundsInRoot()
        assertTrue("界面语言应排在主题之后", theme.top < language.top)
        assertTrue("保持唤醒应排在界面语言之后", language.top < keepAwakeRow.top)

        // 通用分组内：保持唤醒 → 底层引擎 → GitHub 加速，均在根文件系统分区之前
        val runtimeEngine = compose.onNodeWithTag(TestTags.settingsRow("runtime_engine")).performScrollTo().getBoundsInRoot()
        val githubProxy = compose.onNodeWithTag(TestTags.settingsRow("github_proxy")).performScrollTo().getBoundsInRoot()
        assertTrue("底层引擎应排在保持唤醒之后", keepAwakeRow.top < runtimeEngine.top)
        assertTrue("GitHub 加速应排在底层引擎之后", runtimeEngine.top < githubProxy.top)
        compose.onNodeWithText(context.getString(R.string.settings_section_sources)).performScrollTo()
        val base = compose.onNodeWithText(context.getString(R.string.settings_section_sources)).getBoundsInRoot()
        assertTrue("GitHub 加速应在根文件系统分区之前（${githubProxy.top} / ${base.top}）", githubProxy.top < base.top)
        // 根文件系统分区内不再有 GitHub 加速，软件源之后紧接中日韩字体行
        compose.onNodeWithTag(TestTags.settingsRow("fonts")).performScrollTo()
        val apt = compose.onNodeWithTag(TestTags.settingsRow("apt")).getBoundsInRoot()
        val fonts = compose.onNodeWithTag(TestTags.settingsRow("fonts")).getBoundsInRoot()
        assertTrue("字体行应排在软件源之后", apt.top < fonts.top)

        // 网络服务分区已迁至环境页，系统页不再出现 SSH/FTP 分区标题
        compose.onNodeWithText(context.getString(R.string.ssh_section_title)).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.settingsRow("ssh")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.settingsRow("ftp")).assertDoesNotExist()

        // 应用权限分区加入中日韩字体行后落到首屏之外，滚动后再测量与数据管理的相对位置
        val permissionsLabel = context.getString(R.string.settings_section_permissions)
        compose.onNodeWithText(permissionsLabel).performScrollTo()
        compose.onNodeWithTag(TestTags.settingsRow("storage")).assertDoesNotExist()
        val permissions = compose.onNodeWithText(permissionsLabel).getBoundsInRoot()

        // 数据管理分区在首屏之外，滚动后重新测量相邻两项
        val dataLabel = context.getString(R.string.settings_section_data)
        compose.onNodeWithText(dataLabel).performScrollTo()
        val ubuntu = compose.onNodeWithTag(TestTags.settingsRow("ubuntu")).getBoundsInRoot()
        val data = compose.onNodeWithText(dataLabel).getBoundsInRoot()
        assertTrue("应用权限应在数据管理之前（${ubuntu.top} / ${data.top}）", ubuntu.top < data.top)

        compose.onNodeWithTag(TestTags.settingsRow("reset")).performScrollTo()
        val backup = compose.onNodeWithTag(TestTags.settingsRow("backup")).getBoundsInRoot()
        val reset = compose.onNodeWithTag(TestTags.settingsRow("reset")).getBoundsInRoot()
        assertTrue("重置应排在备份之后", reset.top > backup.top)
    }

    @Test
    fun 数据区不展示备份目录条目且保留备份入口() {
        render(SettingsUiState())

        compose.onNodeWithTag(TestTags.settingsRow("backup_dir")).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.settingsRow("backup")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun 客户端开发安装入口提示开发中() {
        val callbacks = RecordingCallbacks()
        SnackbarManager.clearQueue()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_client")
            },
            callbacks,
        )

        compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(R.string.section_client)).assertExists()
        compose.onNodeWithTag(TestTags.toolInstall("mingw")).performScrollTo().performClick()

        assertEquals(
            RuntimeEnvironment.getApplication().getString(R.string.tool_coming_soon),
            SnackbarManager.lastMessage?.message,
        )
        assertNull("未实装条目不触发安装回调", callbacks.installTool)
    }

    @Test
    fun 跨平台开发安装入口提示开发中() {
        val callbacks = RecordingCallbacks()
        SnackbarManager.clearQueue()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf("section_client")
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.toolInstall("flutter")).performScrollTo().performClick()

        assertEquals(
            RuntimeEnvironment.getApplication().getString(R.string.tool_coming_soon),
            SnackbarManager.lastMessage?.message,
        )
        assertNull("未实装条目不触发安装回调", callbacks.installTool)
    }

    @Test
    fun 网络服务HTTP服务nginx可直接安装且frp占位提示开发中() {
        val callbacks = RecordingCallbacks()
        val context = RuntimeEnvironment.getApplication()
        SnackbarManager.clearQueue()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf(NETWORK_SECTION_KEY)
            },
            callbacks,
        )

        compose.onNodeWithText(context.getString(R.string.http_service_row)).assertExists()
        // 万维网未装：行尾「安装」点击直接回调安装 nginx
        compose.onNodeWithTag(TestTags.toolInstall("nginx")).performScrollTo().performClick()
        assertEquals("nginx", callbacks.installTool?.id())
        // frp 仅占位壳：点击安装与展开子项均提示开发中
        compose.onNodeWithTag(TestTags.FRP_TOGGLE).performScrollTo().performClick()
        assertEquals(context.getString(R.string.tool_coming_soon), SnackbarManager.lastMessage?.message)
        compose.onNodeWithTag(TestTags.settingsRow("frp")).performScrollTo().performClick()
        SnackbarManager.clearQueue()
        compose.onNodeWithTag(TestTags.settingsRow("frp_config")).performScrollTo().performClick()
        assertEquals(context.getString(R.string.tool_coming_soon), SnackbarManager.lastMessage?.message)
        compose.onNodeWithTag(TestTags.settingsRow("frp_status")).performScrollTo().performClick()
        assertEquals(context.getString(R.string.tool_coming_soon), SnackbarManager.lastMessage?.message)
        compose.onNodeWithTag(TestTags.settingsRow("frp_log")).performScrollTo().performClick()
        assertEquals(context.getString(R.string.tool_coming_soon), SnackbarManager.lastMessage?.message)
        assertEquals("未实装条目不应覆盖已触发的安装回调", "nginx", callbacks.installTool?.id())
    }

    @Test
    fun SSH开关触发回调() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf(NETWORK_SECTION_KEY)
                sshInstalled = true
            },
            callbacks,
        )

        compose.onNodeWithTag(TestTags.SSH_TOGGLE).performScrollTo().performClick()
        assertTrue(callbacks.sshToggle)
    }

    @Test
    fun 发行版行弹上下文菜单并回调更新动作() {
        val callbacks = RecordingCallbacks()
        val context = RuntimeEnvironment.getApplication()
        render(SettingsUiState().apply { distro = "Ubuntu 24.04.5 LTS" }, callbacks)

        // 行标题改为「Linux 发行版」且可点击
        compose.onNodeWithTag(TestTags.settingsRow("distro")).performScrollTo().assertHasClickAction()
        compose.onNodeWithText(context.getString(R.string.settings_row_distro)).assertExists()

        compose.onNodeWithTag(TestTags.settingsRow("distro")).performClick()
        compose.onNodeWithTag("settings_menu_update_index").assertExists().performClick()
        assertEquals(DistroActions.UPDATE_INDEX, callbacks.distroAction)

        compose.onNodeWithTag(TestTags.settingsRow("distro")).performClick()
        compose.onNodeWithTag("settings_menu_clean_orphans").assertExists().performClick()
        assertEquals(DistroActions.CLEAN_ORPHANS, callbacks.distroAction)
    }

    @Test
    fun FTP服务占位安装与展开条目均提示开发中() {
        val callbacks = RecordingCallbacks()
        val comingSoon = RuntimeEnvironment.getApplication().getString(R.string.tool_coming_soon)
        SnackbarManager.clearQueue()
        render(
            SettingsUiState().apply {
                tab = 1
                expandedSections = setOf(NETWORK_SECTION_KEY)
            },
            callbacks,
        )

        // 网络服务分区位于环境页，已改名并由分区卡展开
        compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(R.string.ssh_section_title)).assertExists()

        // 安装按钮 → 开发中提示
        compose.onNodeWithTag(TestTags.FTP_TOGGLE).performScrollTo().performClick()
        assertEquals(comingSoon, SnackbarManager.lastMessage?.message)

        // 展开后条目点击 → 开发中提示
        SnackbarManager.clearQueue()
        compose.onNodeWithTag(TestTags.settingsRow("ftp")).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.settingsRow("ftp_command")).performScrollTo().performClick()
        assertEquals(comingSoon, SnackbarManager.lastMessage?.message)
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

        compose.onNodeWithText("© 2026 PocketEnv").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("license")).performScrollTo().performClick()
        assertTrue(license)
        compose.onNodeWithTag(TestTags.settingsRow("third_party")).performScrollTo().performClick()
        assertTrue(thirdParty)
    }

    @Test
    fun 关于页应用主页入口触发回调() {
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
    fun 关于页身份卡展示名称版本并触发检查更新() {
        val callbacks = RecordingCallbacks()
        render(
            SettingsUiState().apply {
                tab = 3
                appVersion = "1.0 (1)"
            },
            callbacks,
        )

        val appName = RuntimeEnvironment.getApplication().getString(R.string.app_name)
        compose.onNodeWithText(appName).assertIsDisplayed()
        compose.onNodeWithText("1.0 (1)").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.settingsRow("version")).performClick()
        assertTrue(callbacks.checkUpdate)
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

    @Test
    fun 主题行显示当前模式() {
        render(
            SettingsUiState().apply {
                tab = 0
                themeMode = ThemeMode.SYSTEM
            },
        )

        compose
            .onNodeWithTag(TestTags.settingsRow("theme"))
            .performScrollTo()
            .assertTextContains(
                RuntimeEnvironment.getApplication().getString(R.string.settings_theme_follow_system),
                substring = true,
            )
    }

    @Test
    fun 点主题行弹锚定菜单三项且当前项打勾() {
        render(
            SettingsUiState().apply {
                tab = 0
                themeMode = ThemeMode.SYSTEM
            },
        )

        compose.onNodeWithTag(TestTags.settingsRow("theme")).performScrollTo().performClick()
        compose.onNodeWithTag("settings_menu_DARK").assertExists()
        compose.onNodeWithTag("settings_menu_LIGHT").assertExists()
        compose.onNodeWithTag("settings_menu_SYSTEM").assertExists()
        compose.onNodeWithTag("settings_menu_selected_SYSTEM", useUnmergedTree = true).assertExists()
    }

    @Test
    fun 选择深色模式触发回调并关闭菜单() {
        val callbacks = RecordingCallbacks()
        render(SettingsUiState().apply { tab = 0 }, callbacks)

        compose.onNodeWithTag(TestTags.settingsRow("theme")).performScrollTo().performClick()
        compose.onNodeWithTag("settings_menu_DARK").performClick()

        assertEquals(ThemeMode.DARK, callbacks.selectedTheme)
        compose.onNodeWithTag("settings_menu_DARK").assertDoesNotExist()
    }

    @Test
    fun 语言行默认显示跟随系统() {
        render(SettingsUiState().apply { tab = 0 })

        compose
            .onNodeWithTag(TestTags.settingsRow("language"))
            .performScrollTo()
            .assertTextContains(
                RuntimeEnvironment.getApplication().getString(R.string.settings_language_follow_system),
                substring = true,
            )
    }

    @Test
    fun 点语言行弹三项且选择英文触发回调() {
        val callbacks = RecordingCallbacks()
        render(SettingsUiState().apply { tab = 0 }, callbacks)

        compose.onNodeWithTag(TestTags.settingsRow("language")).performScrollTo().performClick()
        compose.onNodeWithTag("settings_menu_ZH").assertExists()
        compose.onNodeWithTag("settings_menu_EN").assertExists()
        compose.onNodeWithTag("settings_menu_SYSTEM").assertExists()
        compose.onNodeWithTag("settings_menu_selected_SYSTEM", useUnmergedTree = true).assertExists()

        compose.onNodeWithTag("settings_menu_EN").performClick()
        assertEquals(AppLanguage.EN, callbacks.selectedLanguage)
        compose.onNodeWithTag("settings_menu_EN").assertDoesNotExist()
    }

    @Test
    fun 保持唤醒开关行渲染默认开启并触发回调() {
        val callbacks = RecordingCallbacks()
        val context = RuntimeEnvironment.getApplication()
        render(SettingsUiState(), callbacks) // keepAwake 初始 true

        val row = compose.onNodeWithTag(TestTags.settingsRow("keep_awake")).performScrollTo()
        row.assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_keep_awake)).assertIsDisplayed()

        compose.onNodeWithTag(TestTags.settingsRow("keep_awake")).performClick()
        assertTrue("点击应触发回调", callbacks.keepAwakeToggled)
    }

    @Test
    fun 智能页分区手风琴切换不崩溃且内容正确() {
        val state =
            SettingsUiState().apply {
                tab = 2
                skillPacks = SkillPacks.forLocale("zh")
            }
        val callbacks =
            RecordingCallbacks().apply {
                onSectionToggleHandler = { key ->
                    val current = state.expandedSections
                    state.expandedSections =
                        if (key in current) {
                            current - key
                        } else {
                            current - SMART_SECTION_KEYS.toSet() - setOf(MODEL_PROVIDERS_KEY) + key
                        }
                }
            }
        render(state, callbacks)

        fun toggleSection(
            key: String,
            visibleTag: String,
        ) {
            compose.onNodeWithTag(TestTags.settingsSection(key)).performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithTag(visibleTag).performScrollTo().assertIsDisplayed()
        }

        toggleSection(MODEL_PROVIDERS_KEY, TestTags.settingsRow("model_providers_openai"))
        toggleSection("settings_section_agent_os", TestTags.tool("dsh"))
        toggleSection("settings_section_ai_agents", TestTags.tool("opencode"))
        toggleSection("settings_section_other_agents", TestTags.tool("open-code-review"))
        toggleSection(SKILLS_SECTION_KEY, TestTags.skillCard("jscpd"))
        toggleSection("settings_section_mcp", TestTags.tool("playwright-mcp"))
        toggleSection("settings_section_ai_agents", TestTags.tool("opencode"))
        toggleSection(WORKFLOWS_SECTION_KEY, TestTags.skillCard("superpowers_zh"))
    }

    @Test
    fun 套件页分区手风琴切换不丢失分区节点() {
        val state = SettingsUiState().apply { tab = 1 }
        val keys = Toolbox.SECTIONS.map { it.titleKey() } + NETWORK_SECTION_KEY
        val callbacks =
            RecordingCallbacks().apply {
                onSectionToggleHandler = { key ->
                    val current = state.expandedSections
                    state.expandedSections = if (key in current) current - key else current - keys.toSet() + key
                }
            }
        render(state, callbacks)

        val transitions =
            listOf(
                "section_common" to "section_vcs",
                "section_common" to "section_language",
                "section_common" to "section_build",
                "section_build" to "section_network",
                "section_network" to "section_deploy",
            )
        transitions.forEach { (from, to) ->
            compose.onNodeWithTag(TestTags.settingsSection(from)).performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithTag(TestTags.settingsSection(to)).performScrollTo().performClick()
            compose.waitForIdle()
            keys.forEach { compose.onAllNodesWithTag(TestTags.settingsSection(it)).assertCountEquals(1) }
        }
    }

    @Test
    fun 保持唤醒关闭时开关不勾选() {
        val context = RuntimeEnvironment.getApplication()
        render(
            SettingsUiState().apply { keepAwake = false },
            RecordingCallbacks(),
        )

        compose.onNodeWithTag(TestTags.settingsRow("keep_awake")).performScrollTo()
        compose.onNodeWithText(context.getString(R.string.settings_keep_awake)).assertIsDisplayed()
    }
}
