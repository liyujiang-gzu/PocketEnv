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
package dev.ubox.pocketenv.ui.compose.project

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.model.Projects
import dev.ubox.pocketenv.ui.compose.components.ContentCard
import dev.ubox.pocketenv.ui.compose.components.EmptyState
import dev.ubox.pocketenv.ui.compose.components.ItemCard
import dev.ubox.pocketenv.ui.compose.components.PageScaffold
import dev.ubox.pocketenv.ui.compose.components.PocketDialog
import dev.ubox.pocketenv.ui.compose.components.SectionHeader
import dev.ubox.pocketenv.ui.compose.components.TestTags
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme

/** 项目台：环境状态条 + 工作区入口 + 项目卡片列表 + 顶栏菜单；弹窗统一由 [ProjectUiState.dialog] 驱动。 */
@Composable
fun ProjectHubScreen(
    state: ProjectUiState,
    callbacks: ProjectHubCallbacks,
    snackbarHostState: SnackbarHostState? = null,
) {
    Box {
        PageScaffold(
            title = stringResource(R.string.project_title),
            actions = { HubOverflowMenu(callbacks) },
            snackbarHostState = snackbarHostState,
        ) { padding ->
            LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 环境状态条：Ubuntu 就绪/未就绪、已装智能体数量、SSH 运行状态
                item {
                    EnvironmentStatusBar(
                        agentState = state.agentState,
                        installedAgents = state.installedAgents.size,
                        sshRunning = state.sshRunning,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    )
                }

                item { SectionHeader(stringResource(R.string.project_workspace_label)) }
                item {
                    ItemCard(
                        title = state.workspace,
                        subtitle = stringResource(R.string.project_workspace_hint),
                        modifier = Modifier.testTag(TestTags.HUB_WORKSPACE),
                        onClick = callbacks::onEditWorkspace,
                    )
                }

                item {
                    SectionHeader(
                        title = stringResource(R.string.project_section_projects),
                        action = {
                            Row {
                                TextButton(
                                    onClick = callbacks::onCloneProject,
                                    modifier = Modifier.testTag(TestTags.HUB_CLONE),
                                ) { Text(stringResource(R.string.project_clone)) }
                                TextButton(
                                    onClick = callbacks::onNewProject,
                                    modifier = Modifier.testTag(TestTags.HUB_NEW),
                                ) { Text(stringResource(R.string.project_new)) }
                            }
                        },
                    )
                }
                when {
                    state.loading ->
                        item {
                            ContentCard {
                                Text(
                                    text = stringResource(R.string.project_loading),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    state.scanError != null ->
                        item {
                            ContentCard {
                                Text(
                                    text = stringResource(R.string.project_scan_failed, state.scanError.orEmpty()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    state.projects.isEmpty() ->
                        item {
                            ContentCard(contentPadding = PaddingValues()) {
                                EmptyState(
                                    text = stringResource(R.string.project_empty),
                                    actionLabel = stringResource(R.string.project_open_terminal),
                                    onAction = callbacks::onOpenTerminal,
                                    modifier = Modifier.padding(16.dp).testTag(TestTags.HUB_EMPTY),
                                )
                            }
                        }
                    else ->
                        items(state.projects, key = { it.name() }) { project ->
                            if (Projects.isAndroidType(project.type()) || Projects.isViteType(project.type())) {
                                // Android（构建 & 安装）、Vite（启动开发服务器）：index 0 显示「运行」快捷操作
                                ContentCard {
                                    Row(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .testTag(TestTags.projectRun(project.name()))
                                                .clickable(onClick = { callbacks.onProjectRun(project) }),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.project_action_run),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Spacer(Modifier.weight(1f))
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                            ItemCard(
                                title = project.name(),
                                subtitle = project.type(),
                                trailing = {
                                    IconButton(onClick = { callbacks.onProjectLongClick(project) }) {
                                        Icon(
                                            Icons.Default.MoreVert,
                                            contentDescription = stringResource(R.string.menu_more),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                                modifier = Modifier.testTag(TestTags.project(project.name())),
                                onClick = { callbacks.onProjectClick(project) },
                                onLongClick = { callbacks.onProjectLongClick(project) },
                            )
                        }
                }
            }
        }

        state.dialog?.let { PocketDialog(it) }
    }
}

@Composable
private fun HubOverflowMenu(callbacks: ProjectHubCallbacks) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag(TestTags.HUB_MENU),
        ) {
            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.menu_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.project_open_terminal)) },
                onClick = {
                    expanded = false
                    callbacks.onOpenTerminal()
                },
                leadingIcon = { Icon(Icons.Default.Terminal, contentDescription = stringResource(R.string.project_open_terminal)) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_settings)) },
                onClick = {
                    expanded = false
                    callbacks.onOpenSettings()
                },
                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.menu_settings)) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.terminal_menu_restart)) },
                onClick = {
                    expanded = false
                    callbacks.onRestartEnvironment()
                },
                leadingIcon = { Icon(Icons.Default.RestartAlt, contentDescription = stringResource(R.string.terminal_menu_restart)) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.terminal_menu_exit)) },
                onClick = {
                    expanded = false
                    callbacks.onExit()
                },
                leadingIcon = { Icon(Icons.Default.Logout, contentDescription = stringResource(R.string.terminal_menu_exit)) },
            )
        }
    }
}

/** 环境状态条：显示 Ubuntu 就绪状态、已装智能体数量、SSH 运行状态 */
@Composable
private fun EnvironmentStatusBar(
    agentState: AgentLoadState,
    installedAgents: Int,
    sshRunning: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Ubuntu 状态
            StatusChip(
                text =
                    when (agentState) {
                        AgentLoadState.LOADING -> stringResource(R.string.status_ubuntu_loading)
                        AgentLoadState.DONE -> stringResource(R.string.status_ubuntu_ready)
                        AgentLoadState.FAILED -> stringResource(R.string.status_ubuntu_error)
                    },
                color =
                    when (agentState) {
                        AgentLoadState.LOADING -> MaterialTheme.colorScheme.onSurfaceVariant
                        AgentLoadState.DONE -> MaterialTheme.colorScheme.tertiary
                        AgentLoadState.FAILED -> MaterialTheme.colorScheme.error
                    },
                modifier = Modifier.weight(1f),
            )

            // 智能体数量
            StatusChip(
                text = stringResource(R.string.status_agents_count, installedAgents),
                color = if (installedAgents > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )

            // SSH 状态
            StatusChip(
                text = if (sshRunning) stringResource(R.string.status_ssh_running) else stringResource(R.string.status_ssh_stopped),
                color = if (sshRunning) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 状态小部件：文字 */
@Composable
private fun StatusChip(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** 预览用空实现：所有回调 no-op，避免 Activity 依赖。 */
private object NoOpHubCallbacks : ProjectHubCallbacks {
    override fun onEditWorkspace() {}

    override fun onCloneProject() {}

    override fun onNewProject() {}

    override fun onProjectClick(project: Projects.Project) {}

    override fun onProjectLongClick(project: Projects.Project) {}

    override fun onProjectRun(project: Projects.Project) {}

    override fun onOpenTerminal() {}

    override fun onOpenSettings() {}

    override fun onRestartEnvironment() {}

    override fun onExit() {}
}

@Preview(name = "ProjectHub with projects")
@Composable
private fun ProjectHubPreview() {
    val state =
        ProjectUiState().apply {
            workspace = "~/work"
            loading = false
            agentState = AgentLoadState.DONE
            projects =
                listOf(
                    Projects.Project("my-app", "Android"),
                    Projects.Project("web-site", "Web"),
                )
        }
    PocketEnvTheme(useDynamicColor = false) {
        ProjectHubScreen(state = state, callbacks = NoOpHubCallbacks)
    }
}

@Preview(name = "ProjectHub empty")
@Composable
private fun ProjectHubEmptyPreview() {
    val state =
        ProjectUiState().apply {
            workspace = "~/work"
            loading = false
            agentState = AgentLoadState.DONE
            projects = emptyList()
        }
    PocketEnvTheme(useDynamicColor = false) {
        ProjectHubScreen(state = state, callbacks = NoOpHubCallbacks)
    }
}
