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
package cn.qqtheme.pocketenv.project.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.ui.unit.sp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.AnchoredDropdownMenu
import cn.qqtheme.pocketenv.shared.ui.components.ContentCard
import cn.qqtheme.pocketenv.shared.ui.components.EmptyState
import cn.qqtheme.pocketenv.shared.ui.components.EnvironmentMenuItems
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerCallbacks
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.components.PocketDialog
import cn.qqtheme.pocketenv.shared.ui.components.SectionHeader
import cn.qqtheme.pocketenv.shared.ui.components.SideDrawerContent
import cn.qqtheme.pocketenv.shared.ui.components.SideDrawerLayout
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import cn.qqtheme.pocketenv.shared.ui.title

/** 项目台：环境状态条 + 工作区入口 + 项目卡片列表 + 顶栏菜单；弹窗统一由 [ProjectUiState.dialog] 驱动。 */
@Composable
fun WorkbenchScreen(
    state: ProjectUiState,
    callbacks: WorkbenchCallbacks,
) {
    SideDrawerLayout(
        open = state.drawerOpen,
        onOpen = callbacks::onOpenDrawer,
        onClose = { callbacks.onDrawerChanged(false) },
        onDrawerChanged = callbacks::onDrawerChanged,
        drawerContent = {
            SideDrawerContent(
                sessions = state.sessions,
                git = state.gitDrawer,
                gitCallbacks =
                    GitDrawerCallbacks(
                        onAction = callbacks::onGitAction,
                        onStage = callbacks::onGitStage,
                        onUnstage = callbacks::onGitUnstage,
                        onDiscard = callbacks::onGitDiscard,
                        onRename = callbacks::onGitRename,
                        onDelete = callbacks::onGitDelete,
                        onQueryChange = callbacks::onGitQueryChange,
                        onSearch = callbacks::onGitSearch,
                        onOpenFile = callbacks::onOpenGitFile,
                        onDiff = callbacks::onGitDiff,
                        onWorkspaceDir = callbacks::onGitWorkspaceDir,
                    ),
                onClose = { callbacks.onDrawerChanged(false) },
                onNewSession = callbacks::onNewSession,
                onSwitchSession = callbacks::onSwitchSession,
                onStopSession = callbacks::onStopSession,
                onOpenPro = callbacks::onOpenPro,
            )
        },
        overlay = {
            val selectedTask = state.tasks.firstOrNull { it.id == state.selectedTaskId }
            if (selectedTask != null) {
                TaskDetailOverlay(selectedTask, callbacks)
            } else {
                state.dialog?.let {
                    PocketDialog(it, onEvent = callbacks::onDialogEvent)
                }
            }
        },
    ) {
        val titleRes =
            when (state.activeTab) {
                ProjectTab.PROJECT -> R.string.project_title
                ProjectTab.DISPATCH -> R.string.project_title_dispatch
                ProjectTab.TASKS -> R.string.project_title_tasks
                ProjectTab.MINE -> R.string.project_title_mine
            }
        PageScaffold(
            title = stringResource(titleRes),
            navigationIcon = {
                IconButton(
                    onClick = callbacks::onOpenDrawer,
                    modifier = Modifier.testTag(TestTags.HUB_SESSIONS),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ViewSidebar,
                        contentDescription = stringResource(R.string.drawer_open),
                        tint = LocalContentColor.current,
                    )
                }
            },
            actions = { WorkbenchOverflowMenu(callbacks) },
            bottomBar = { PadeTabBar(state.activeTab, callbacks::onSelectTab) },
        ) { padding ->
            when (state.activeTab) {
                ProjectTab.PROJECT -> ProjectWorkbench(state, callbacks, padding)
                ProjectTab.DISPATCH -> DispatchWorkbench(state, callbacks)
                ProjectTab.TASKS -> TasksWorkbench(state, callbacks)
                ProjectTab.MINE -> MineWorkbench(callbacks)
            }
        }
    }
}

/** 项目 tab 内容：环境状态条 + 工作区 + 项目卡片列表（移除「启动 DSH」入口）。 */
@Composable
private fun ProjectWorkbench(
    state: ProjectUiState,
    callbacks: WorkbenchCallbacks,
    padding: PaddingValues,
) {
    LazyColumn(
        modifier = Modifier.padding(padding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 环境状态条：Ubuntu 就绪/未就绪、已装智能体数量、SSH/FTP/HTTP 运行状态
        item {
            EnvironmentStatusBar(
                agentState = state.agentState,
                runningSessions = state.runningSessions,
                sshRunning = state.sshRunning,
                ftpRunning = state.ftpRunning,
                httpRunning = state.httpRunning,
                hasNewVersion = state.newVersion != null,
                onOpenUpdate = callbacks::onOpenUpdate,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            )
        }

        item {
            SectionHeader(title = stringResource(R.string.project_workspace_label))
        }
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
                        NewProjectMenuButton(state.newProjectMenu, callbacks)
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
                    val menu = state.projectMenu?.takeIf { it.project.name() == project.name() }
                    var submenuOpen by remember(menu) { mutableStateOf(false) }
                    AnchoredDropdownMenu(
                        expanded = menu != null,
                        onDismissRequest = callbacks::onProjectMenuDismiss,
                        anchor = {
                            // trailing 留空：ItemCard 自动显示纯指示行尾箭头（不可点击/长按），
                            // 菜单统一由点击或长按整条触发
                            ItemCard(
                                title = project.name(),
                                subtitle = project.type(),
                                modifier = Modifier.testTag(TestTags.project(project.name())),
                                onClick = { callbacks.onProjectLongClick(project) },
                                onLongClick = { callbacks.onProjectLongClick(project) },
                            )
                        },
                    ) {
                        if (menu != null && submenuOpen && menu.submenuKey != null && menu.submenuItems.isNotEmpty()) {
                            // 二级菜单复用同一弹层：嵌套 Popup 会被外层当成点击外部而关闭
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_back)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) },
                                onClick = { submenuOpen = false },
                                modifier = Modifier.testTag(TestTags.projectMenuBack(menu.project.name())),
                            )
                            HorizontalDivider()
                            menu.submenuItems.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.label) },
                                    onClick = { callbacks.onProjectMenuAction(item.key) },
                                    modifier = Modifier.testTag(TestTags.projectMenuItem(menu.project.name(), item.key)),
                                )
                            }
                        } else {
                            menu?.message?.let { message ->
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                                HorizontalDivider()
                            }
                            menu?.items?.forEachIndexed { index, item ->
                                val danger = item.key == menu.dangerKey
                                val warning = item.key in menu.warningKeys
                                val hasSubmenu = item.key == menu.submenuKey && menu.submenuItems.isNotEmpty()
                                if (danger && index > 0) HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = item.label,
                                            color =
                                                when {
                                                    danger -> MaterialTheme.colorScheme.error
                                                    warning -> LocalPocketWarning.current
                                                    else -> LocalContentColor.current
                                                },
                                        )
                                    },
                                    trailingIcon =
                                        if (hasSubmenu) {
                                            { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }
                                        } else {
                                            null
                                        },
                                    onClick = {
                                        if (hasSubmenu) {
                                            submenuOpen = true
                                        } else {
                                            callbacks.onProjectMenuAction(item.key)
                                        }
                                    },
                                    modifier = Modifier.testTag(TestTags.projectMenuItem(menu.project.name(), item.key)),
                                )
                            }
                        }
                    }
                }
        }
    }
}

/** 底部标签栏：项目 / 派活 / 任务 / 我的（PADE 工作台）。 */
@Composable
private fun PadeTabBar(
    activeTab: ProjectTab,
    onSelectTab: (ProjectTab) -> Unit,
) {
    NavigationBar(modifier = Modifier.testTag(TestTags.HUB_PADE_TABS)) {
        NavigationBarItem(
            selected = activeTab == ProjectTab.PROJECT,
            onClick = { onSelectTab(ProjectTab.PROJECT) },
            icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
            label = { Text(stringResource(R.string.project_tab_project)) },
            modifier = Modifier.testTag(TestTags.HUB_TAB_PROJECT),
        )
        NavigationBarItem(
            selected = activeTab == ProjectTab.DISPATCH,
            onClick = { onSelectTab(ProjectTab.DISPATCH) },
            icon = { Icon(Icons.Filled.Send, contentDescription = null) },
            label = { Text(stringResource(R.string.project_tab_dispatch)) },
            modifier = Modifier.testTag(TestTags.HUB_TAB_DISPATCH),
        )
        NavigationBarItem(
            selected = activeTab == ProjectTab.TASKS,
            onClick = { onSelectTab(ProjectTab.TASKS) },
            icon = { Icon(Icons.Filled.Assignment, contentDescription = null) },
            label = { Text(stringResource(R.string.project_tab_tasks)) },
            modifier = Modifier.testTag(TestTags.HUB_TAB_TASKS),
        )
        NavigationBarItem(
            selected = activeTab == ProjectTab.MINE,
            onClick = { onSelectTab(ProjectTab.MINE) },
            icon = { Icon(Icons.Filled.Person, contentDescription = null) },
            label = { Text(stringResource(R.string.project_tab_mine)) },
            modifier = Modifier.testTag(TestTags.HUB_TAB_MINE),
        )
    }
}

/** 我的 tab 占位工作台：智能体 / 代码库 / 设置等入口占位。 */
@Composable
private fun MineWorkbench(callbacks: WorkbenchCallbacks) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            SectionHeader(title = stringResource(R.string.pade_mine_title))
        }
        item {
            ContentCard {
                Text(
                    text = stringResource(R.string.pade_mine_placeholder),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(16.dp).testTag(TestTags.HUB_PADE_MINE),
                )
            }
        }
    }
}

@Composable
private fun WorkbenchOverflowMenu(callbacks: WorkbenchCallbacks) {
    var expanded by remember { mutableStateOf(false) }
    AnchoredDropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false },
        anchor = {
            IconButton(
                onClick = { expanded = true },
                modifier = Modifier.testTag(TestTags.HUB_MENU),
            ) {
                Icon(Icons.Default.MoreHoriz, contentDescription = stringResource(R.string.menu_more))
            }
        },
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.menu_settings)) },
            onClick = {
                expanded = false
                callbacks.onOpenSettings()
            },
            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.menu_settings)) },
        )
        EnvironmentMenuItems(
            onRestart = {
                expanded = false
                callbacks.onRestartEnvironment()
            },
            onExit = {
                expanded = false
                callbacks.onExit()
            },
        )
    }
}

/** 新建项目：锚定「新建」按钮的模板上下文菜单；模板多于一屏，由菜单组件限高滚动。 */
@Composable
private fun NewProjectMenuButton(
    menu: NewProjectMenu?,
    callbacks: WorkbenchCallbacks,
) {
    AnchoredDropdownMenu(
        expanded = menu != null,
        onDismissRequest = callbacks::onNewProjectMenuDismiss,
        maxHeight = NewProjectMenuMaxHeight,
        anchor = {
            TextButton(
                onClick = callbacks::onNewProject,
                modifier = Modifier.testTag(TestTags.HUB_NEW),
            ) { Text(stringResource(R.string.project_new)) }
        },
    ) {
        val current = menu
        if (current != null) {
            current.items.forEachIndexed { index, item ->
                val warning = item.key in current.warningKeys
                // 已实现模板与「敬请期待」模板之间加分隔线，保留原弹窗的警告色分组
                if (warning && index > 0 && current.items[index - 1].key !in current.warningKeys) {
                    HorizontalDivider()
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = item.label,
                            color = if (warning) LocalPocketWarning.current else LocalContentColor.current,
                        )
                    },
                    onClick = { callbacks.onNewProjectTemplate(item.key) },
                    modifier = Modifier.testTag(TestTags.newProjectItem(item.key)),
                )
            }
        }
    }
}

/** 新建项目模板菜单高度上限：14 个模板超过一屏，限高后由菜单组件滚动。 */
private val NewProjectMenuMaxHeight = 360.dp

/** 环境状态 chip 字号：略小于 labelSmall，压缩状态条视觉体积。 */
private val StatusChipFontSize = 10.sp

/**
 * 环境状态条：Ubuntu 就绪 / 运行中会话数 / SSH、FTP、HTTP 运行状态 / 发现新版本徽标。
 * 每个 chip 自带圆角背景，超宽时经 [FlowRow] 自动换行。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnvironmentStatusBar(
    agentState: AgentLoadState,
    runningSessions: Int,
    sshRunning: Boolean,
    ftpRunning: Boolean,
    httpRunning: Boolean,
    hasNewVersion: Boolean,
    onOpenUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
            normal = agentState == AgentLoadState.DONE,
        )

        // 运行中的终端会话数（含普通终端与智能体）；无会话时背景置灰
        StatusChip(
            text = stringResource(R.string.status_sessions_count, runningSessions),
            color = if (runningSessions > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
            normal = runningSessions > 0,
        )

        // SSH / FTP / HTTP 服务状态
        ServiceStatusChip(sshRunning, R.string.status_ssh_running, R.string.status_ssh_stopped)
        ServiceStatusChip(ftpRunning, R.string.status_ftp_running, R.string.status_ftp_stopped)
        ServiceStatusChip(httpRunning, R.string.status_http_running, R.string.status_http_stopped)

        // 发现新版本徽标（启动检查到新版本且本次启动未读过时渲染）
        if (hasNewVersion) NewVersionChip(onOpenUpdate)
    }
}

/** 网络服务状态 chip：运行中高亮，未运行用中性色。 */
@Composable
private fun ServiceStatusChip(
    running: Boolean,
    runningRes: Int,
    stoppedRes: Int,
) {
    StatusChip(
        text = stringResource(if (running) runningRes else stoppedRes),
        color = if (running) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
        normal = running,
    )
}

/**
 * chip 公共骨架：圆角背景 + 6dp 状态点 + labelSmall 文案（项目台环境状态条共用）。
 *
 * <p>[onClick] 非 null 时整块可点击；点、文案间距 6dp，水平/垂直内边距 10/5dp。
 */
@Composable
private fun ChipScaffold(
    text: String,
    dotColor: Color,
    background: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        modifier =
            modifier
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(50),
        color = background,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                modifier = Modifier.size(6.dp),
                shape = CircleShape,
                color = dotColor,
            ) {}
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = StatusChipFontSize),
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** 状态小部件：圆角背景 + 状态点 + 文案，宽度由内容决定（供 [FlowRow] 换行）。 */
@Composable
private fun StatusChip(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    normal: Boolean = false,
) {
    ChipScaffold(
        text = text,
        dotColor = color,
        background = if (normal) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** 发现新版本徽标：红点 + 文案，整块可点击，打开更新详情弹窗。 */
@Composable
private fun NewVersionChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ChipScaffold(
        text = stringResource(R.string.status_new_version),
        dotColor = MaterialTheme.colorScheme.error,
        background = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = modifier.testTag(TestTags.HUB_NEW_VERSION),
        onClick = onClick,
    )
}

/** 预览用空实现：所有回调 no-op，避免 Activity 依赖。 */
private object NoOpWorkbenchCallbacks : WorkbenchCallbacks {
    override fun onEditWorkspace() {}

    override fun onSelectTab(tab: ProjectTab) {}

    override fun onDispatchProject(projectName: String) {}

    override fun onDispatchAgent(agentId: String) {}

    override fun onDispatchBaseBranch(branch: String) {}

    override fun onDispatchTaskChange(task: String) {}

    override fun onDispatchStart() {}

    override fun onDispatchStop() {}

    override fun onTaskFilter(filter: TaskFilter) {}

    override fun onTaskOpen(taskId: String) {}

    override fun onTaskClose() {}

    override fun onCloneProject() {}

    override fun onNewProject() {}

    override fun onNewProjectTemplate(key: String) {}

    override fun onNewProjectMenuDismiss() {}

    override fun onProjectLongClick(project: Projects.Project) {}

    override fun onProjectMenuAction(key: String) {}

    override fun onProjectMenuDismiss() {}

    override fun onOpenTerminal() {}

    override fun onOpenSettings() {}

    override fun onOpenUpdate() {}

    override fun onRestartEnvironment() {}

    override fun onExit() {}

    override fun onOpenDrawer() {}

    override fun onDrawerChanged(open: Boolean) {}

    override fun onSwitchSession(index: Int) {}

    override fun onNewSession() {}

    override fun onStopSession(index: Int) {}

    override fun onGitAction(key: String) {}

    override fun onGitStage(path: String) {}

    override fun onGitDiff(
        path: String,
        kind: GitChangeKind,
    ) {}

    override fun onGitUnstage(
        path: String,
        originPath: String?,
    ) {}

    override fun onGitDiscard(
        path: String,
        kind: GitChangeKind,
        originPath: String?,
    ) {}

    override fun onGitRename(path: String) {}

    override fun onGitDelete(path: String) {}

    override fun onOpenGitFile(path: String) {}

    override fun onGitQueryChange(query: String) {}

    override fun onGitSearch(query: String) {}

    override fun onDialogEvent(event: DialogEvent) {}
}

@Preview(name = "Workbench with projects")
@Composable
private fun WorkbenchPreview() {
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
        WorkbenchScreen(state = state, callbacks = NoOpWorkbenchCallbacks)
    }
}

@Preview(name = "Workbench empty")
@Composable
private fun WorkbenchEmptyPreview() {
    val state =
        ProjectUiState().apply {
            workspace = "~/work"
            loading = false
            agentState = AgentLoadState.DONE
            projects = emptyList()
        }
    PocketEnvTheme(useDynamicColor = false) {
        WorkbenchScreen(state = state, callbacks = NoOpWorkbenchCallbacks)
    }
}
