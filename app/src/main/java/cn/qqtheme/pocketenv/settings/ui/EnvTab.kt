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
