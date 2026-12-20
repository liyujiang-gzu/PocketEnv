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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.components.SectionHeader
import cn.qqtheme.pocketenv.shared.ui.title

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
                        callbacks.onUninstallTool(git, keepData = true)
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
internal fun EnvTab(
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
            // 遇到组内任一成员即渲染分组卡；组内其余成员不再单独出卡
            val renderedGroups = mutableSetOf<String>()
            section.tools().forEach { tool ->
                val group = Toolbox.groupOf(tool.id())
                if (group == null) {
                    ToolCard(
                        tool = tool,
                        installed = state.installed[tool.id()] == true,
                        state = state,
                        callbacks = callbacks,
                    )
                } else if (renderedGroups.add(group.titleKey())) {
                    VersionGroupCard(
                        group = group,
                        tools = section.tools().filter { it.id() in group.toolIds() },
                        state = state,
                        callbacks = callbacks,
                    )
                }
            }
        }
    }
}

/** 多版本工具分组卡：默认折叠，标题下显示版本数与已安装摘要，展开后逐个显示版本卡。 */
@Composable
private fun VersionGroupCard(
    group: Toolbox.VersionGroup,
    tools: List<Toolbox.Tool>,
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    val context = LocalContext.current
    val expanded = group.titleKey() in state.expandedVersionGroups
    val installedNames = tools.filter { state.installed[it.id()] == true }.map { it.title(context) }
    val separator = stringResource(R.string.settings_group_separator)
    val versionCount = pluralStringResource(R.plurals.settings_group_versions, tools.size, tools.size)
    val summary =
        versionCount +
            " · " +
            if (installedNames.isEmpty()) {
                stringResource(R.string.settings_git_not_installed)
            } else {
                stringResource(R.string.settings_group_installed, installedNames.joinToString(separator))
            }
    ItemCard(
        title = group.title(context),
        subtitle = summary,
        leading = {
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        },
        // 分组卡用左侧展开图标表达可点，空 trailing 阻止 ItemCard 再补右侧箭头
        trailing = {},
        modifier = Modifier.testTag(TestTags.versionGroup(group.titleKey())),
        onClick = { callbacks.onVersionGroupToggle(group.titleKey()) },
    )
    if (expanded) {
        tools.forEach { tool ->
            ToolCard(
                tool = tool,
                installed = state.installed[tool.id()] == true,
                state = state,
                callbacks = callbacks,
            )
        }
    }
}

/**
 * 智能标签页：智能体（沿用环境标签的 [ToolCard] 渲染）、技能包分区，
 * 以及 MCP Server 连接器分区（安装后自动注册到已安装智能体）。
 */
