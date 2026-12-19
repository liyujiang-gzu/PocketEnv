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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerWidth
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.components.PocketDialog
import cn.qqtheme.pocketenv.shared.ui.components.SectionHeader
import cn.qqtheme.pocketenv.shared.ui.components.SideDrawerContent
import cn.qqtheme.pocketenv.shared.ui.components.drawerSwipe
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** 项目台：环境状态条 + 工作区入口 + 项目卡片列表 + 顶栏菜单；弹窗统一由 [ProjectUiState.dialog] 驱动。 */
@Composable
fun ProjectHubScreen(
    state: ProjectUiState,
    callbacks: ProjectHubCallbacks,
) {
    // drawerState 为唯一真源：状态驱动 open/close 动画，返回键由官方抽屉重载处理
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    LaunchedEffect(state.drawerOpen) {
        if (state.drawerOpen) drawerState.open() else drawerState.close()
    }
    LaunchedEffect(drawerState) {
        // 丢弃新建抽屉的初始 false：它只是抽屉默认值而非用户关闭，否则返回本页会误关抽屉
        snapshotFlow { drawerState.isOpen }.drop(1).collectLatest { open ->
            if (!open) callbacks.onDrawerChanged(false)
        }
    }

    // 抽屉手势挂在包裹 ModalNavigationDrawer 的祖先 Box 上：关闭态从左侧右滑可打开抽屉，
    // 打开态从面板左滑可关闭；打开入口独立于顶栏图标，无会话时也展示空态而非跳转终端。
    Box(
        Modifier
            .fillMaxSize()
            .drawerSwipe(drawerState.isOpen) {
                if (drawerState.isOpen) callbacks.onDrawerChanged(false) else callbacks.onOpenDrawer()
            },
    ) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            // 打开态保留官方遮罩/返回关闭手势；关闭态由祖先 drawerSwipe 接管右滑打开
            gesturesEnabled = state.drawerOpen,
            drawerContent = {
                ModalDrawerSheet(drawerState = drawerState, modifier = Modifier.width(GitDrawerWidth)) {
                    SideDrawerContent(
                        sessions = state.sessions,
                        git = state.gitDrawer,
                        gitCallbacks =
                            GitDrawerCallbacks(
                                onAction = callbacks::onGitAction,
                                onMessageChange = callbacks::onGitMessageChange,
                                onCommit = callbacks::onGitCommit,
                                onStage = callbacks::onGitStage,
                                onUnstage = callbacks::onGitUnstage,
                                onDiscard = callbacks::onGitDiscard,
                                onRename = callbacks::onGitRename,
                                onDelete = callbacks::onGitDelete,
                                onQueryChange = callbacks::onGitQueryChange,
                                onSearch = callbacks::onGitSearch,
                                onOpenFile = callbacks::onOpenGitFile,
                            ),
                        onClose = { callbacks.onDrawerChanged(false) },
                        onNewSession = callbacks::onNewSession,
                        onSwitchSession = callbacks::onSwitchSession,
                    )
                }
            },
        ) {
            Box {
                PageScaffold(
                    title = stringResource(R.string.project_title),
                    actions = {
                        IconButton(
                            onClick = callbacks::onToggleDrawer,
                            modifier = Modifier.testTag(TestTags.HUB_SESSIONS),
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_sessions),
                                contentDescription = stringResource(R.string.terminal_drawer_title),
                                tint = LocalContentColor.current,
                            )
                        }
                        HubOverflowMenu(callbacks)
                    },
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
                                    AnchoredDropdownMenu(
                                        expanded = menu != null,
                                        onDismissRequest = callbacks::onProjectMenuDismiss,
                                        anchor = {
                                            ItemCard(
                                                title = project.name(),
                                                subtitle = project.type(),
                                                trailing = {
                                                    IconButton(
                                                        onClick = { callbacks.onProjectLongClick(project) },
                                                        modifier = Modifier.testTag(TestTags.projectMenu(project.name())),
                                                    ) {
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
                                        },
                                    ) {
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
                                            if (danger && index > 0) HorizontalDivider()
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = item.label,
                                                        color = if (danger) MaterialTheme.colorScheme.error else LocalContentColor.current,
                                                    )
                                                },
                                                onClick = { callbacks.onProjectMenuAction(item.key) },
                                                modifier = Modifier.testTag(TestTags.projectMenuItem(menu.project.name(), item.key)),
                                            )
                                        }
                                    }
                                }
                        }
                    }
                }

                state.dialog?.let {
                    PocketDialog(it, onEvent = callbacks::onDialogEvent)
                }
            }
        }
    }
}

@Composable
private fun HubOverflowMenu(callbacks: ProjectHubCallbacks) {
    var expanded by remember { mutableStateOf(false) }
    AnchoredDropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false },
        anchor = {
            IconButton(
                onClick = { expanded = true },
                modifier = Modifier.testTag(TestTags.HUB_MENU),
            ) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.menu_more))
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

/** 新建项目：锚定「新建」按钮的模板上下文菜单；模板多于一屏，限高后纵向滚动。 */
@Composable
private fun NewProjectMenuButton(
    menu: NewProjectMenu?,
    callbacks: ProjectHubCallbacks,
) {
    AnchoredDropdownMenu(
        expanded = menu != null,
        onDismissRequest = callbacks::onNewProjectMenuDismiss,
        anchor = {
            TextButton(
                onClick = callbacks::onNewProject,
                modifier = Modifier.testTag(TestTags.HUB_NEW),
            ) { Text(stringResource(R.string.project_new)) }
        },
    ) {
        val current = menu
        if (current != null) {
            val scroll = rememberScrollState()
            val scope = rememberCoroutineScope()
            Box(Modifier.heightIn(max = NewProjectMenuMaxHeight)) {
                Column(Modifier.verticalScroll(scroll)) {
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
                // 翻页箭头覆盖在上下边缘：只在对应方向还有内容时出现，滚到头自动消失
                MenuScrollArrow(
                    up = true,
                    visible = scroll.canScrollBackward,
                    onClick = { scope.launch { scroll.animateScrollBy(-scroll.viewportSize.toFloat()) } },
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                MenuScrollArrow(
                    up = false,
                    visible = scroll.canScrollForward,
                    onClick = { scope.launch { scroll.animateScrollBy(scroll.viewportSize.toFloat()) } },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

/** 新建项目模板菜单高度上限：14 个模板超过一屏，限高后纵向滚动。 */
private val NewProjectMenuMaxHeight = 360.dp

/** 滚动箭头条高度：只占一小条，覆盖在菜单内容边缘。 */
private val MenuScrollArrowHeight = 20.dp

/** 菜单滚动提示箭头：还有内容可滚时显示在上下边缘，点击滚动一屏（一屏 = 可视高度）。 */
@Composable
private fun MenuScrollArrow(
    up: Boolean,
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(MenuScrollArrowHeight)
                .background(MenuDefaults.containerColor)
                .clickable(onClick = onClick)
                .testTag(if (up) TestTags.MENU_SCROLL_UP else TestTags.MENU_SCROLL_DOWN),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (up) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = stringResource(if (up) R.string.menu_scroll_up else R.string.menu_scroll_down),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(MenuScrollArrowHeight),
        )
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

    override fun onNewProjectTemplate(key: String) {}

    override fun onNewProjectMenuDismiss() {}

    override fun onProjectClick(project: Projects.Project) {}

    override fun onProjectLongClick(project: Projects.Project) {}

    override fun onProjectMenuAction(key: String) {}

    override fun onProjectMenuDismiss() {}

    override fun onOpenTerminal() {}

    override fun onOpenSettings() {}

    override fun onRestartEnvironment() {}

    override fun onExit() {}

    override fun onToggleDrawer() {}

    override fun onOpenDrawer() {}

    override fun onDrawerChanged(open: Boolean) {}

    override fun onSwitchSession(index: Int) {}

    override fun onNewSession() {}

    override fun onGitAction(key: String) {}

    override fun onGitMessageChange(message: String) {}

    override fun onGitCommit() {}

    override fun onGitStage(path: String) {}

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
