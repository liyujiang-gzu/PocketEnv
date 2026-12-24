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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.components.PocketDialog
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import cn.qqtheme.pocketenv.shared.ui.title

/** 设置页：系统 / 环境 / 智能 / 关于四个 Tab，SSH 分区并入系统页。 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
    onLicense: () -> Unit,
    onThirdParty: () -> Unit,
    onPrivacy: () -> Unit,
    onAgreement: () -> Unit,
    onOfficialSite: () -> Unit,
) {
    Box {
        PageScaffold(
            title = stringResource(R.string.title_settings),
            onBack = callbacks::onBack,
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                PrimaryTabRow(selectedTabIndex = state.tab) {
                    TABS.forEachIndexed { index, titleRes ->
                        Tab(
                            selected = state.tab == index,
                            onClick = { callbacks.onSelectTab(index) },
                            text = { Text(stringResource(titleRes)) },
                        )
                    }
                }
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .verticalScroll(state.scroll)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (state.tab) {
                        0 -> SystemTab(state, callbacks)
                        1 -> EnvTab(state, callbacks)
                        2 -> SmartTab(state, callbacks)
                        else ->
                            AboutTab(
                                state,
                                callbacks,
                                onLicense,
                                onThirdParty,
                                onPrivacy,
                                onAgreement,
                                onOfficialSite,
                            )
                    }
                }
            }
        }
        state.dialog?.let { dialog ->
            PocketDialog(
                state = dialog,
                onEvent = { event -> callbacks.onDialogEvent(event) },
            )
        }
    }
}

private val TABS =
    listOf(
        R.string.settings_tab_system,
        R.string.settings_tab_env,
        R.string.settings_tab_smart,
        R.string.settings_tab_about,
    )

private object NoOpSettingsCallbacks : SettingsCallbacks {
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

    override fun onBattery() {}

    override fun onStorage() {}

    override fun onUbuntu() {}

    override fun onBackup() {}

    override fun onRestore() {}

    override fun onReset() {}

    override fun onSourceRepo() {}

    override fun onFeedback() {}

    override fun onCheckUpdate() {}

    override fun onDialogEvent(event: DialogEvent) {}
}

/** 预览共用的已填充状态；[tab] 指定当前分区。 */
@Composable
private fun SettingsPreview(tab: Int) {
    val state =
        SettingsUiState().apply {
            this.tab = tab
            kernel = "6.8.0-generic"
            distro = "Ubuntu 24.04.3 LTS"
            mirror = "腾讯云（广州）"
            sshInstalled = true
            sshKeyCount = 2
            sshHasPassword = true
            sshCommands = listOf("ssh -p 8022 ubuntu@192.168.1.100")
            battery = true
            storage = true
            ubuntu = false
            appVersion = "1.2.0 (build 31)"
            copyright = "© 2026 ubox dev"
            installed =
                mapOf(
                    "git" to true,
                    "node" to true,
                    "python" to true,
                    "golang" to false,
                    "mysql" to false,
                    "postgres" to false,
                    "opencode" to true,
                    "claude" to false,
                    "codex" to false,
                )
            skillPacks = SkillPacks.forLocale("zh")
            skillInstalled = mapOf("brooks" to true)
        }
    PocketEnvTheme(useDynamicColor = false) {
        SettingsScreen(
            state = state,
            callbacks = NoOpSettingsCallbacks,
            onLicense = {},
            onThirdParty = {},
            onPrivacy = {},
            onAgreement = {},
            onOfficialSite = {},
        )
    }
}

@Preview(name = "Settings system tab")
@Composable
private fun SettingsSystemPreview() = SettingsPreview(tab = 0)

@Preview(name = "Settings env tab")
@Composable
private fun SettingsEnvPreview() = SettingsPreview(tab = 1)

@Preview(name = "Settings smart tab")
@Composable
private fun SettingsSmartPreview() = SettingsPreview(tab = 2)

@Preview(name = "Settings about tab")
@Composable
private fun SettingsAboutPreview() = SettingsPreview(tab = 3)
