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

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.ContentCard
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.components.PocketDialog
import cn.qqtheme.pocketenv.shared.ui.components.SectionHeader
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.summary
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning
import cn.qqtheme.pocketenv.shared.ui.theme.PocketBackground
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
                if (state.status.isNotEmpty()) {
                    Text(
                        text = state.status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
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

/** Git / Node / Python / Go / MySQL / PostgreSQL / Gen Image 已安装时可配置（弹窗式）。 */
private val CONFIGURABLE = setOf("git", "node", "python", "golang", "mysql", "postgres", "gen-image")

/** 已安装且可配置：弹窗式工具或 MCP 连接器。 */
private fun isConfigurable(tool: Toolbox.Tool) = tool.id() in CONFIGURABLE || Toolbox.isConnector(tool.id())

/** 仅保留「配置」入口的连接器：本体随 rootfs 常驻，无需安装/重装/卸载。 */
private fun isConfigOnly(tool: Toolbox.Tool) = tool.id() == "gen-image"

@Composable
private fun SystemTab(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    SectionHeader(stringResource(R.string.settings_section_sources))
    InfoCard(R.string.settings_row_kernel, state.kernel)
    InfoCard(R.string.settings_row_distro, state.distro)
    ItemCard(
        title = stringResource(R.string.settings_row_apt),
        subtitle = state.mirror,
        modifier = Modifier.testTag(TestTags.settingsRow("apt")),
        onClick = callbacks::onChooseMirror,
    )

    SectionHeader(stringResource(R.string.ssh_section_title))
    SshRows(state, callbacks)

    SectionHeader(stringResource(R.string.settings_section_permissions))
    PermissionCard(
        titleRes = R.string.project_permissions_notification,
        descRes = R.string.settings_notification_desc,
        checked = state.notification,
        tag = "notification",
        onClick = callbacks::onNotification,
    )
    PermissionCard(
        titleRes = R.string.project_permissions_battery,
        descRes = R.string.settings_battery_desc,
        checked = state.battery,
        tag = "battery",
        onClick = callbacks::onBattery,
    )
    PermissionCard(
        titleRes = R.string.project_permissions_storage,
        descRes = R.string.settings_storage_desc,
        checked = state.storage,
        tag = "storage",
        onClick = callbacks::onStorage,
    )
    PermissionCard(
        titleRes = R.string.project_permissions_ubuntu,
        descRes = R.string.settings_ubuntu_desc,
        checked = state.ubuntu,
        tag = "ubuntu",
        onClick = callbacks::onUbuntu,
    )

    SectionHeader(stringResource(R.string.settings_section_data))
    ItemCard(
        title = stringResource(R.string.settings_row_backup),
        subtitle = stringResource(R.string.settings_backup_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("backup")),
        onClick = callbacks::onBackup,
    )
    ItemCard(
        title = stringResource(R.string.settings_row_restore),
        subtitle = stringResource(R.string.settings_restore_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("restore")),
        onClick = callbacks::onRestore,
    )
    // 破坏性操作压轴，error 色标题提示风险
    ItemCard(
        title = stringResource(R.string.settings_row_reset),
        subtitle = stringResource(R.string.settings_reset_desc),
        titleColor = MaterialTheme.colorScheme.error,
        modifier = Modifier.testTag(TestTags.settingsRow("reset")),
        onClick = callbacks::onReset,
    )
}

@Composable
private fun SshRows(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    var sshExpanded by rememberSaveable { mutableStateOf(false) }
    val stateText =
        when {
            state.sshBusy && state.sshRunning -> stringResource(R.string.ssh_stopping)
            state.sshBusy -> stringResource(R.string.ssh_starting)
            !state.sshInstalled -> stringResource(R.string.ssh_not_installed)
            state.sshRunning -> stringResource(R.string.ssh_running)
            else -> stringResource(R.string.ssh_stopped)
        }
    val action =
        when {
            !state.sshInstalled -> stringResource(R.string.ssh_install)
            state.sshRunning -> stringResource(R.string.ssh_stop)
            else -> stringResource(R.string.ssh_start)
        }
    ItemCard(
        title = stringResource(R.string.ssh_service_row, SshApi.SSH_PORT),
        subtitle = stateText,
        leading = {
            Icon(
                imageVector = if (sshExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        },
        trailing = {
            TextButton(
                onClick = callbacks::onSshToggle,
                enabled = !state.sshBusy,
                modifier = Modifier.testTag(TestTags.SSH_TOGGLE),
            ) { Text(action, color = if (state.sshRunning) LocalPocketWarning.current else MaterialTheme.colorScheme.primary) }
        },
        modifier = Modifier.testTag(TestTags.settingsRow("ssh")),
        onClick = { sshExpanded = !sshExpanded },
    )
    if (sshExpanded) {
        ContentCard {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag(TestTags.settingsRow("ssh_command"))
                        .clickable(onClick = callbacks::onSshCopy),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ssh_command_row),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    SelectionContainer {
                        Text(
                            text =
                                if (state.sshCommands.isEmpty()) {
                                    stringResource(R.string.ssh_no_wifi)
                                } else {
                                    state.sshCommands.joinToString("\n")
                                },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(onClick = callbacks::onSshCopy) {
                    Text(stringResource(R.string.ssh_copy))
                }
            }
        }
        ItemCard(
            title = stringResource(R.string.ssh_add_key_row),
            subtitle =
                if (state.sshKeyCount > 0) {
                    stringResource(R.string.ssh_keys_count, state.sshKeyCount)
                } else {
                    stringResource(R.string.ssh_keys_hint)
                },
            modifier = Modifier.testTag(TestTags.settingsRow("ssh_keys")),
            onClick = callbacks::onSshAddKey,
        )
        ItemCard(
            title = stringResource(R.string.ssh_password_row),
            subtitle =
                if (state.sshHasPassword) {
                    stringResource(R.string.ssh_password_set)
                } else {
                    stringResource(R.string.ssh_password_unset)
                },
            modifier = Modifier.testTag(TestTags.settingsRow("ssh_password")),
            onClick = callbacks::onSshSetPassword,
        )
        ItemCard(
            title = stringResource(R.string.ssh_log_row),
            subtitle = stringResource(R.string.ssh_log_desc),
            modifier = Modifier.testTag(TestTags.settingsRow("ssh_log")),
            onClick = callbacks::onSshLog,
        )
        Text(
            text = stringResource(R.string.ssh_vpn_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/**
 * 源码控制分区：Git 的可折叠卡片，交互与系统页「局域网访问」一致。
 * 展开后展示提交署名 / 默认分支 / 凭据管理三个入口。
 */
@Composable
private fun GitRows(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    val git = Toolbox.find("git")!!
    val gitExpanded = state.gitSectionExpanded
    val installed = state.installed[git.id()] == true
    ItemCard(
        title = stringResource(R.string.tool_git_title),
        subtitle =
            if (installed) {
                stringResource(R.string.settings_git_installed)
            } else {
                stringResource(R.string.settings_git_not_installed)
            },
        leading = {
            Icon(
                imageVector = if (gitExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        },
        trailing = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (installed) {
                    ToolAction(R.string.settings_reinstall, TestTags.toolReinstall(git.id())) {
                        callbacks.onReinstallTool(git)
                    }
                    ToolAction(
                        R.string.settings_uninstall,
                        TestTags.toolUninstall(git.id()),
                        MaterialTheme.colorScheme.error,
                    ) {
                        callbacks.onUninstallTool(git)
                    }
                } else {
                    ToolAction(R.string.settings_install, TestTags.toolInstall(git.id())) {
                        callbacks.onInstallTool(git)
                    }
                }
            }
        },
        modifier = Modifier.testTag(TestTags.settingsRow("git")),
        // 未安装时不可展开（展开内容仅含已安装后的配置项）
        onClick = if (installed) callbacks::onGitSectionToggle else null,
    )
    if (gitExpanded && installed) {
        GitConfigRow(
            R.string.settings_git_config_author,
            TestTags.settingsRow("git_author"),
        ) { callbacks.onGitConfigAction(GitConfigKeys.AUTHOR) }
        GitConfigRow(
            R.string.settings_git_config_branch,
            TestTags.settingsRow("git_branch"),
        ) { callbacks.onGitConfigAction(GitConfigKeys.BRANCH) }
        GitConfigRow(
            R.string.settings_git_config_credentials,
            TestTags.settingsRow("git_credentials"),
        ) { callbacks.onGitConfigAction(GitConfigKeys.CREDENTIALS) }
    }
}

/** 源码控制展开后的单个配置入口。 */
@Composable
private fun GitConfigRow(
    labelRes: Int,
    tag: String,
    onClick: () -> Unit,
) {
    ItemCard(
        title = stringResource(labelRes),
        modifier = Modifier.testTag(tag),
        onClick = onClick,
    )
}

@Composable
private fun EnvTab(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    val context = LocalContext.current
    Toolbox.SECTIONS.forEach { section ->
        SectionHeader(section.title(context))
        if (section.titleKey() == Toolbox.SECTION_SOURCE_KEY) {
            // 源码控制分区：Git 的可展开配置卡，替代普通工具卡
            GitRows(state, callbacks)
        } else {
            section.tools().forEach { tool ->
                ToolCard(
                    tool = tool,
                    installed = state.installed[tool.id()] == true,
                    callbacks = callbacks,
                )
            }
        }
    }
}

/**
 * 智能标签页：智能体（沿用环境标签的 [ToolCard] 渲染）、技能包分区，
 * 以及 MCP Server 连接器分区（安装后自动注册到已安装智能体）。
 */
@Composable
private fun SmartTab(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    SectionHeader(Toolbox.AI_AGENT_SECTION.title(LocalContext.current))
    Toolbox.AI_AGENT_SECTION.tools().forEach { tool ->
        ToolCard(
            tool = tool,
            installed = state.installed[tool.id()] == true,
            callbacks = callbacks,
        )
    }

    SectionHeader(stringResource(R.string.settings_section_agent_skills))
    Text(
        text = stringResource(R.string.settings_skill_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    state.skillPacks.forEach { pack ->
        val title = skillTitle(pack.id())
        val installed = state.skillInstalled[pack.id()] == true
        ItemCard(
            title = title,
            subtitle = skillSummary(pack.id()),
            trailing = {
                if (installed) {
                    ToolAction(
                        R.string.settings_uninstall,
                        TestTags.skillUninstall(pack.id()),
                        MaterialTheme.colorScheme.error,
                    ) {
                        callbacks.onSkillUninstall(pack.id(), title)
                    }
                } else {
                    ToolAction(R.string.settings_install, TestTags.skill(pack.id())) {
                        callbacks.onSkillInstall(pack.id(), title)
                    }
                }
            },
            modifier = Modifier.testTag(TestTags.skillCard(pack.id())),
        )
    }

    SectionHeader(Toolbox.MCP_SECTION.title(LocalContext.current))
    Toolbox.MCP_SECTION.tools().forEach { tool ->
        ToolCard(
            tool = tool,
            installed = state.installed[tool.id()] == true,
            callbacks = callbacks,
        )
    }
}

/** 技能包标题与简介的资源 id 映射，未列出的按 jscpd 兜底。 */
private data class SkillText(
    val title: Int,
    val summary: Int,
)

private val SKILL_TEXTS =
    mapOf(
        "superpowers" to
            SkillText(
                R.string.settings_skill_superpowers_title,
                R.string.settings_skill_superpowers_summary,
            ),
        "superpowers_zh" to
            SkillText(
                R.string.settings_skill_superpowers_zh_title,
                R.string.settings_skill_superpowers_zh_summary,
            ),
        "brooks" to
            SkillText(
                R.string.settings_skill_brooks_title,
                R.string.settings_skill_brooks_summary,
            ),
        "impeccable" to
            SkillText(
                R.string.settings_skill_impeccable_title,
                R.string.settings_skill_impeccable_summary,
            ),
    )

private val FALLBACK_SKILL_TEXT =
    SkillText(R.string.settings_skill_jscpd_title, R.string.settings_skill_jscpd_summary)

@Composable
private fun skillTitle(id: String): String = stringResource((SKILL_TEXTS[id] ?: FALLBACK_SKILL_TEXT).title)

@Composable
private fun skillSummary(id: String): String = stringResource((SKILL_TEXTS[id] ?: FALLBACK_SKILL_TEXT).summary)

@Composable
private fun ToolCard(
    tool: Toolbox.Tool,
    installed: Boolean,
    callbacks: SettingsCallbacks,
) {
    val context = LocalContext.current
    val comingSoonMessage = stringResource(R.string.tool_coming_soon)
    val actions: @Composable () -> Unit = {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isConfigOnly(tool)) {
                ToolAction(R.string.settings_tool_config, TestTags.toolConfig(tool.id())) {
                    callbacks.onConfigureTool(tool.id())
                }
            } else if (installed) {
                ToolAction(R.string.settings_reinstall, TestTags.toolReinstall(tool.id())) {
                    callbacks.onReinstallTool(tool)
                }
                ToolAction(
                    R.string.settings_uninstall,
                    TestTags.toolUninstall(tool.id()),
                    MaterialTheme.colorScheme.error,
                ) {
                    callbacks.onUninstallTool(tool)
                }
                if (isConfigurable(tool)) {
                    ToolAction(
                        R.string.settings_tool_config,
                        TestTags.toolConfig(tool.id()),
                    ) {
                        callbacks.onConfigureTool(tool.id())
                    }
                }
            } else {
                ToolAction(R.string.settings_install, TestTags.toolInstall(tool.id())) {
                    if (tool.kind() == Toolbox.Kind.COMING_SOON) {
                        SnackbarManager.info(comingSoonMessage)
                    } else {
                        callbacks.onInstallTool(tool)
                    }
                }
            }
        }
    }
    ItemCard(
        title = tool.title(context),
        subtitle = tool.summary(context),
        // 操作与标题同行居右，与技能包卡一致
        trailing = actions,
        modifier = Modifier.testTag(TestTags.tool(tool.id())),
    )
}

/** 工具卡内的文字操作：统一内边距与测试标签，卸载等危险操作由调用方指定颜色。 */
@Composable
private fun ToolAction(
    labelRes: Int,
    tag: String,
    color: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        modifier = Modifier.testTag(tag),
    ) {
        Text(stringResource(labelRes), color = color)
    }
}

@Composable
private fun AboutTab(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
    onLicense: () -> Unit,
    onThirdParty: () -> Unit,
    onPrivacy: () -> Unit,
    onAgreement: () -> Unit,
    onOfficialSite: () -> Unit,
) {
    AboutIdentityCard(state, callbacks)

    SectionHeader(stringResource(R.string.settings_section_channels))
    ItemCard(
        title = stringResource(R.string.settings_row_official),
        subtitle = stringResource(R.string.settings_official_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("official")),
        onClick = onOfficialSite,
    )
    ItemCard(
        title = stringResource(R.string.settings_row_source),
        subtitle = stringResource(R.string.settings_about_source_repos),
        modifier = Modifier.testTag(TestTags.settingsRow("source")),
        onClick = callbacks::onSourceRepo,
    )
    ItemCard(
        title = stringResource(R.string.settings_row_feedback),
        subtitle = stringResource(R.string.settings_feedback_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("feedback")),
        onClick = callbacks::onFeedback,
    )

    SectionHeader(stringResource(R.string.settings_section_terms))
    ItemCard(
        title = stringResource(R.string.settings_row_privacy),
        subtitle = stringResource(R.string.settings_privacy_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("privacy")),
        onClick = onPrivacy,
    )
    ItemCard(
        title = stringResource(R.string.settings_row_agreement),
        subtitle = stringResource(R.string.settings_agreement_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("agreement")),
        onClick = onAgreement,
    )

    SectionHeader(stringResource(R.string.settings_section_licenses))
    ItemCard(
        title = stringResource(R.string.settings_row_license),
        subtitle = stringResource(R.string.settings_license_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("license")),
        onClick = onLicense,
    )
    ItemCard(
        title = stringResource(R.string.settings_row_third_party),
        subtitle = stringResource(R.string.settings_third_party_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("third_party")),
        onClick = onThirdParty,
    )

    // 版权小字收为页脚，不占独立分区头
    ContentCard(modifier = Modifier.padding(top = 8.dp)) {
        Text(
            text = state.copyright,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 关于页顶部身份卡：居中展示图标 + 名称 + 版本，检查更新作为卡内动作。 */
@Composable
private fun AboutIdentityCard(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    ContentCard(
        modifier = Modifier.testTag(TestTags.settingsRow("identity")),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 24.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 图标由「黑底 + 前景矢量」两层组成，与启动器图标一致；黑底取主题背景令牌
            Box(
                modifier =
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PocketBackground),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = state.appVersion,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = callbacks::onCheckUpdate,
                modifier = Modifier.testTag(TestTags.settingsRow("version")),
            ) { Text(stringResource(R.string.settings_check_update)) }
        }
    }
}

@Composable
private fun InfoCard(
    titleRes: Int,
    value: String,
) {
    ItemCard(
        title = stringResource(titleRes),
        subtitle = value.ifEmpty { stringResource(R.string.settings_reading) },
    )
}

@Composable
private fun PermissionCard(
    titleRes: Int,
    descRes: Int,
    checked: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    ItemCard(
        title = stringResource(titleRes),
        subtitle = stringResource(descRes),
        trailing = { Switch(checked = checked, onCheckedChange = { onClick() }) },
        modifier = Modifier.testTag(TestTags.settingsRow(tag)),
        onClick = onClick,
    )
}

/** 预览用空实现：所有回调 no-op，避免 Activity 依赖。 */
private object NoOpSettingsCallbacks : SettingsCallbacks {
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
