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

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import cn.qqtheme.pocketenv.shared.ui.components.EmptyState
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.components.ProBadge
import cn.qqtheme.pocketenv.shared.ui.summary
import cn.qqtheme.pocketenv.shared.ui.title

@Composable
private fun GitRows(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    val git = Toolbox.require(Toolbox.GIT_ID)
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
                Icon(
                    imageVector = if (gitExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        modifier = Modifier.testTag(TestTags.settingsRow("git")),
        // 未安装时不可展开（展开内容仅含已安装后的配置项）
        onClick = if (installed) callbacks::onGitSectionToggle else null,
    )
    if (gitExpanded && installed) {
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
}

/** Git 配置卡展开后的单个配置入口。 */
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

/** 环境页卡片行：普通工具卡或版本分组卡，搜索按卡片粒度匹配。 */
private sealed interface EnvRow {
    val card: FilterCard

    data class Tool(
        val tool: Toolbox.Tool,
        override val card: FilterCard,
    ) : EnvRow

    data class Group(
        val group: Toolbox.VersionGroup,
        val tools: List<Toolbox.Tool>,
        override val card: FilterCard,
    ) : EnvRow
}

/** 把分区压成卡片行：多版本成员折叠成一张分组卡，其余工具逐个成行。 */
private fun envRows(
    section: Toolbox.Section,
    context: Context,
): List<EnvRow> {
    val rows = mutableListOf<EnvRow>()
    val renderedGroups = mutableSetOf<String>()
    section.tools().forEach { tool ->
        val group = Toolbox.groupOf(tool.id())
        when {
            group == null ->
                rows +=
                    EnvRow.Tool(
                        tool,
                        FilterCard(tool.id(), tool.title(context), tool.summary(context), listOf(tool.id())),
                    )
            renderedGroups.add(group.titleKey()) -> {
                val members = section.tools().filter { it.id() in group.toolIds() }
                rows +=
                    EnvRow.Group(
                        group = group,
                        tools = members,
                        card =
                            FilterCard(
                                group.titleKey(),
                                group.title(context),
                                // 成员卡展开后可见的名字/简介/ id 一并参与搜索：搜 OpenJDK 21 要能命中分组
                                matchKeys = members.flatMap { listOf(it.id(), it.title(context), it.summary(context)) },
                            ),
                    )
            }
        }
    }
    return rows
}

@Composable
internal fun EnvTab(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    val context = LocalContext.current
    val separator = stringResource(R.string.settings_group_separator)
    var hitSections = 0
    val searching = state.toolQuery.isNotBlank()
    Toolbox.SECTIONS.forEach { section ->
        key(section.titleKey()) {
            // 网络服务分区固定在「语言运行时」之前，与普通分区共用折叠、搜索与手风琴
            if (section.titleKey() == Toolbox.SECTION_LANGUAGE_KEY) {
                val networkTitle = stringResource(R.string.ssh_section_title)
                val networkCards = networkServiceCards(context)
                val networkHits =
                    if (!searching) {
                        networkCards
                    } else {
                        networkCards.filter { SettingsFilter.matches(state.toolQuery, it, networkTitle) }
                    }
                if (networkHits.isNotEmpty()) {
                    hitSections++
                    val expanded = searching || NETWORK_SECTION_KEY in state.expandedSections
                    SectionDisclosure(
                        title = networkTitle,
                        count = networkHits.size,
                        expanded = expanded,
                        names = networkHits.joinToString(separator) { it.title },
                        tag = TestTags.settingsSection(NETWORK_SECTION_KEY),
                        onToggle = if (searching) null else ({ callbacks.onSectionToggle(NETWORK_SECTION_KEY) }),
                    )
                    if (expanded) {
                        // 子卡与「模型供应商」等可折叠卡保持一致：展开后左缩进并按 8dp 分隔
                        Column(
                            Modifier.fillMaxWidth().padding(start = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            NetworkServiceRows(
                                state = state,
                                callbacks = callbacks,
                                showSsh = networkHits.any { it.key == NETWORK_SSH_KEY },
                                showFtp = networkHits.any { it.key == NETWORK_FTP_KEY },
                                showHttp = networkHits.any { it.key == NETWORK_HTTP_KEY },
                                showFrp = networkHits.any { it.key == NETWORK_FRP_KEY },
                            )
                        }
                    }
                }
            }
            val sectionTitle = section.title(context)
            val rows = envRows(section, context)
            val hits =
                if (!searching) {
                    rows
                } else {
                    rows.filter { SettingsFilter.matches(state.toolQuery, it.card, sectionTitle) }
                }
            if (hits.isEmpty()) return@forEach
            hitSections++
            // 搜索态强制展开：命中项直接可操作，不必再点一次
            val expanded = searching || section.titleKey() in state.expandedSections
            val proSection = section.titleKey() == Toolbox.SECTION_DEPLOY_KEY
            SectionDisclosure(
                title = sectionTitle,
                // 搜索态分组强制展开，按实际渲染的卡片数计；未搜索时分组算一张卡
                count = if (searching) hits.sumOf { if (it is EnvRow.Group) it.tools.size else 1 } else hits.size,
                expanded = expanded,
                names = hits.joinToString(separator) { it.card.title },
                tag = TestTags.settingsSection(section.titleKey()),
                // 搜索态强制展开，点击不改写折叠集合
                onToggle = if (searching) null else ({ callbacks.onSectionToggle(section.titleKey()) }),
                action = if (proSection) ({ ProBadge() }) else null,
            )
            if (!expanded) return@forEach
            // 子卡与「模型供应商」等可折叠卡保持一致：展开后左缩进并按 8dp 分隔
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                hits.forEach { row ->
                    when (row) {
                        // Git 用可展开的配置卡替代普通工具卡：安装/卸载 + 提交署名/默认分支/HTTPS 凭据
                        is EnvRow.Tool ->
                            if (row.tool.id() == Toolbox.GIT_ID) {
                                GitRows(state, callbacks)
                            } else {
                                ToolCard(row.tool, state.installed[row.tool.id()] == true, state, callbacks, proOnly = proSection)
                            }
                        is EnvRow.Group -> VersionGroupCard(row.group, row.tools, state, callbacks)
                    }
                }
            }
        }
    }
    if (state.toolQuery.isNotBlank() && hitSections == 0) {
        EmptyState(
            text = stringResource(R.string.settings_search_empty, state.toolQuery),
            actionLabel = stringResource(R.string.settings_search_clear),
            onAction = { callbacks.onToolQueryChange("") },
        )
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
    // 搜索态强制展开，命中直接落到版本卡
    val searching = state.toolQuery.isNotBlank()
    val expanded = searching || group.titleKey() in state.expandedVersionGroups
    val installedNames = tools.filter { state.installed[it.id()] == true }.map { it.title(context) }
    val separator = stringResource(R.string.settings_group_separator)
    val versionCount = pluralStringResource(R.plurals.settings_group_versions, tools.size, tools.size)
    val currentVersion =
        when (group.titleKey()) {
            "group_node" -> state.nodeCurrentVersion.takeIf { it.isNotBlank() }?.let { "v$it" }
            "group_python" -> state.pythonCurrentVersion.takeIf { it.isNotBlank() }
            else -> null
        }
    val summary =
        versionCount +
            " · " +
            if (currentVersion != null) {
                stringResource(R.string.settings_group_current_version, currentVersion)
            } else if (installedNames.isEmpty()) {
                stringResource(R.string.settings_git_not_installed)
            } else {
                stringResource(R.string.settings_group_installed, installedNames.joinToString(separator))
            }
    ItemCard(
        title = group.title(context),
        subtitle = summary,
        // 右侧展开图标表达可点，与尾部动作区同一位置；Node.js 配置入口提升到父卡
        trailing = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (group.titleKey()) {
                    "group_node" -> {
                        ToolAction(
                            R.string.settings_tool_config,
                            TestTags.versionGroupConfig(group.titleKey()),
                        ) {
                            callbacks.onConfigureTool("node")
                        }
                    }
                    "group_python" -> {
                        ToolAction(
                            R.string.settings_tool_config,
                            TestTags.versionGroupConfig(group.titleKey()),
                        ) {
                            callbacks.onConfigureTool("python")
                        }
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        modifier = Modifier.testTag(TestTags.versionGroup(group.titleKey())),
        // 搜索态已强制展开，点击不再改写展开集合
        onClick = if (searching) null else ({ callbacks.onVersionGroupToggle(group.titleKey()) }),
    )
    if (expanded) {
        // 折叠卡展开的子卡：左缩进并按 8dp 分隔
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
}

/**
 * 智能标签页：智能体（沿用环境标签的 [ToolCard] 渲染）、技能包分区，
 * 以及 MCP Server 连接器分区（安装后自动注册到已安装智能体）。
 */
