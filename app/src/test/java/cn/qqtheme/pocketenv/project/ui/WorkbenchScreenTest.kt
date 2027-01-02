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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.acp.AgentTurnEvent
import cn.qqtheme.pocketenv.project.model.DispatchTask
import cn.qqtheme.pocketenv.project.model.TaskGroup
import cn.qqtheme.pocketenv.shared.model.GitChangeFile
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.model.GitOpsStatus
import cn.qqtheme.pocketenv.shared.model.GitOpsTree
import cn.qqtheme.pocketenv.shared.model.GitSearchHit
import cn.qqtheme.pocketenv.shared.model.GitSearchState
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDir
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.UpdateMeta
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerState
import cn.qqtheme.pocketenv.shared.ui.components.SessionItem
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class WorkbenchScreenTest {
    @get:Rule val compose = createComposeRule()
    private val context = RuntimeEnvironment.getApplication()

    private class RecordingCallbacks : WorkbenchCallbacks {
        var edited = false
        var selectedTab: ProjectTab? = null
        var cloned = false
        var created = false
        var newTemplate: String? = null
        var newMenuDismissed = false
        var terminal = false
        var settings = false
        var openUpdate = false
        var restart = false
        var exit = false
        var longClicked: Projects.Project? = null
        var drawerOpen: Boolean? = null
        var drawerOpens = 0
        var switched = -1
        var newSession = 0
        var gitAction: String? = null
        var gitFile: String? = null

        override fun onEditWorkspace() {
            edited = true
        }

        override fun onSelectTab(tab: ProjectTab) {
            selectedTab = tab
        }

        override fun onCloneProject() {
            cloned = true
        }

        override fun onNewProject() {
            created = true
        }

        override fun onNewProjectTemplate(key: String) {
            newTemplate = key
        }

        override fun onNewProjectMenuDismiss() {
            newMenuDismissed = true
        }

        override fun onProjectLongClick(project: Projects.Project) {
            longClicked = project
        }

        var menuAction: String? = null

        override fun onProjectMenuAction(key: String) {
            menuAction = key
        }

        override fun onProjectMenuDismiss() {}

        override fun onOpenTerminal() {
            terminal = true
        }

        override fun onOpenSettings() {
            settings = true
        }

        override fun onOpenUpdate() {
            openUpdate = true
        }

        override fun onRestartEnvironment() {
            restart = true
        }

        override fun onExit() {
            exit = true
        }

        override fun onOpenDrawer() {
            drawerOpens++
        }

        var stoppedIndex = -1

        override fun onStopSession(index: Int) {
            stoppedIndex = index
        }

        override fun onDrawerChanged(open: Boolean) {
            drawerOpen = open
        }

        override fun onSwitchSession(index: Int) {
            switched = index
        }

        override fun onNewSession() {
            newSession++
        }

        override fun onGitAction(key: String) {
            gitAction = key
        }

        var workspaceDir: GitWorkspaceDir? = null

        override fun onGitWorkspaceDir(dir: GitWorkspaceDir) {
            workspaceDir = dir
        }

        var gitStage: String? = null

        override fun onGitStage(path: String) {
            gitStage = path
        }

        var gitDiff: Pair<String, GitChangeKind>? = null

        override fun onGitDiff(
            path: String,
            kind: GitChangeKind,
        ) {
            gitDiff = path to kind
        }

        var gitUnstage: String? = null
        var gitUnstageOrigin: String? = null

        override fun onGitUnstage(
            path: String,
            originPath: String?,
        ) {
            gitUnstage = path
            gitUnstageOrigin = originPath
        }

        var gitDiscard: Pair<String, GitChangeKind>? = null
        var gitDiscardOrigin: String? = null

        override fun onGitDiscard(
            path: String,
            kind: GitChangeKind,
            originPath: String?,
        ) {
            gitDiscard = path to kind
            gitDiscardOrigin = originPath
        }

        override fun onOpenGitFile(path: String) {
            gitFile = path
        }

        var gitRenameRequested: String? = null

        override fun onGitRename(path: String) {
            gitRenameRequested = path
        }

        var gitDeleted: String? = null

        override fun onGitDelete(path: String) {
            gitDeleted = path
        }

        var gitQuery: String? = null

        override fun onGitQueryChange(query: String) {
            gitQuery = query
        }

        var gitSearch: String? = null

        override fun onGitSearch(query: String) {
            gitSearch = query
        }

        override fun onDialogEvent(event: cn.qqtheme.pocketenv.shared.state.DialogEvent) {}

        var dispatchProject: String? = null

        override fun onDispatchProject(projectName: String) {
            dispatchProject = projectName
        }

        var dispatchAgent: String? = null

        override fun onDispatchAgent(agentId: String) {
            dispatchAgent = agentId
        }

        var dispatchBaseBranch: String? = null

        override fun onDispatchBaseBranch(branch: String) {
            dispatchBaseBranch = branch
        }

        var dispatchTask: String? = null

        override fun onDispatchTaskChange(task: String) {
            dispatchTask = task
        }

        var dispatchStarted = false

        override fun onDispatchStart() {
            dispatchStarted = true
        }

        var dispatchStopped = false

        override fun onDispatchStop() {
            dispatchStopped = true
        }

        var taskFilter: TaskFilter? = null

        override fun onTaskFilter(filter: TaskFilter) {
            taskFilter = filter
        }

        var taskOpened: String? = null

        override fun onTaskOpen(taskId: String) {
            taskOpened = taskId
        }

        var taskClosed = false

        override fun onTaskClose() {
            taskClosed = true
        }
    }

    private fun render(
        state: ProjectUiState,
        callbacks: WorkbenchCallbacks,
    ) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                WorkbenchScreen(state = state, callbacks = callbacks)
            }
        }
    }

    @Test
    fun 顶栏菜单依次为设置重启退出() {
        val callbacks = RecordingCallbacks()
        render(ProjectUiState(), callbacks)
        compose.onNodeWithTag(TestTags.HUB_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.menu_settings)).performClick()
        assertTrue(callbacks.settings)

        compose.onNodeWithTag(TestTags.HUB_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.terminal_menu_restart)).performClick()
        assertTrue(callbacks.restart)

        compose.onNodeWithTag(TestTags.HUB_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.terminal_menu_exit)).performClick()
        assertTrue(callbacks.exit)
    }

    @Test
    fun 工作区与新建克隆入口可点击() {
        val callbacks = RecordingCallbacks()
        val state = ProjectUiState().apply { workspace = "~/work/" }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.HUB_WORKSPACE).performClick()
        compose.onNodeWithTag(TestTags.HUB_CLONE).performClick()
        compose.onNodeWithTag(TestTags.HUB_NEW).performClick()
        assertTrue(callbacks.edited)
        assertTrue(callbacks.cloned)
        assertTrue(callbacks.created)
    }

    @Test
    fun 底部标签栏默认展示项目且点击派活切换到派活tab() {
        val callbacks = RecordingCallbacks()
        render(ProjectUiState(), callbacks)

        val tabs = compose.onNodeWithTag(TestTags.HUB_PADE_TABS).assertIsDisplayed()
        val projectTab = compose.onNodeWithTag(TestTags.HUB_TAB_PROJECT).assertIsDisplayed()
        val dispatchTab = compose.onNodeWithTag(TestTags.HUB_TAB_DISPATCH).assertIsDisplayed()

        projectTab.performClick()
        assertTrue(callbacks.selectedTab == ProjectTab.PROJECT)

        dispatchTab.performClick()
        assertTrue(callbacks.selectedTab == ProjectTab.DISPATCH)
    }

    @Test
    fun 底部标签切换时顶栏标题跟随为对应工作台() {
        val state = ProjectUiState()
        render(state, RecordingCallbacks())

        compose.onNodeWithText(context.getString(R.string.project_title)).assertIsDisplayed()
        listOf(
            ProjectTab.DISPATCH to R.string.project_title_dispatch,
            ProjectTab.TASKS to R.string.project_title_tasks,
            ProjectTab.MINE to R.string.project_title_mine,
            ProjectTab.PROJECT to R.string.project_title,
        ).forEach { (tab, titleRes) ->
            compose.runOnIdle { state.activeTab = tab }
            compose.onNodeWithText(context.getString(titleRes)).assertIsDisplayed()
        }
    }

    @Test
    fun 派活页从已安装智能体选择且支持opencode和dsh() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                activeTab = ProjectTab.DISPATCH
                projects = listOf(Projects.Project("web", "Git 仓库"))
                installedAgents =
                    listOf(
                        Toolbox.require("opencode"),
                        Toolbox.require("dsh"),
                    )
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.HUB_PADE_AGENT + "_opencode").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.HUB_PADE_AGENT + "_dsh").assertIsDisplayed().performClick()
        assertEquals("dsh", callbacks.dispatchAgent)
    }

    @Test
    fun 派活页未支持的各分组智能体提示开发中() {
        SnackbarManager.clearQueue()
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                activeTab = ProjectTab.DISPATCH
                projects = listOf(Projects.Project("web", "Git 仓库"))
                installedAgents =
                    listOf(
                        Toolbox.require("pi"),
                        Toolbox.require("claude"),
                        Toolbox.require("open-code-review"),
                    )
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.HUB_PADE_AGENT + "_claude").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.HUB_PADE_AGENT + "_open-code-review").assertIsDisplayed().performClick()

        assertNull("未支持智能体不应被选中", callbacks.dispatchAgent)
        assertEquals(context.getString(R.string.project_coming_soon), SnackbarManager.lastMessage?.message)
    }

    @Test
    fun 派活页展示项目chip与分支基线并可切换() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                activeTab = ProjectTab.DISPATCH
                projects =
                    listOf(
                        Projects.Project("PocketEnv", "Android"),
                        Projects.Project("website", "Vue"),
                    )
                dispatch.projectName = "PocketEnv"
                dispatch.branches = listOf("main", "develop")
                dispatch.baseBranch = "main"
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.HUB_PADE_PROJECT + "_website").assertIsDisplayed().performClick()
        assertEquals("website", callbacks.dispatchProject)
        compose.onNodeWithTag(TestTags.HUB_PADE_BASE_PREFIX + "develop").assertIsDisplayed().performClick()
        assertEquals("develop", callbacks.dispatchBaseBranch)
    }

    @Test
    fun 派活页三步骤默认全部展开() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                activeTab = ProjectTab.DISPATCH
                projects = listOf(Projects.Project("PocketEnv", "Android"))
                installedAgents = listOf(Toolbox.require("opencode"))
                dispatch.projectName = "PocketEnv"
                dispatch.branches = listOf("main")
                dispatch.baseBranch = "main"
                dispatch.agentId = "opencode"
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.HUB_PADE_STEP_PREFIX + "1").assertExists()
        compose.onNodeWithTag(TestTags.HUB_PADE_STEP_PREFIX + "2").assertExists()
        compose.onNodeWithTag(TestTags.HUB_PADE_STEP_PREFIX + "3").assertExists()
        compose.onNodeWithTag(TestTags.HUB_PADE_PROJECT + "_PocketEnv").assertExists()
        compose.onNodeWithTag(TestTags.HUB_PADE_BASE_PREFIX + "main").assertExists()
        compose.onNodeWithTag(TestTags.HUB_PADE_AGENT + "_opencode").assertExists()
        compose.onNodeWithTag(TestTags.HUB_PADE_TASK).assertExists()
    }

    @Test
    fun 派活页摘要栏展示任务并触发派活() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                activeTab = ProjectTab.DISPATCH
                projects = listOf(Projects.Project("PocketEnv", "Android"))
                installedAgents = listOf(Toolbox.require("opencode"))
                dispatch.projectName = "PocketEnv"
                dispatch.branches = listOf("main")
                dispatch.baseBranch = "main"
                dispatch.agentId = "opencode"
                dispatch.task = "修复登录限流"
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.HUB_PADE_SUMMARY).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.HUB_PADE_TASK).assertTextContains("修复登录限流")
        compose.onNodeWithTag(TestTags.HUB_PADE_START).performClick()
        assertTrue(callbacks.dispatchStarted)
    }

    @Test
    fun 派活页运行中摘要栏展示停止入口() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                activeTab = ProjectTab.DISPATCH
                projects = listOf(Projects.Project("PocketEnv", "Android"))
                installedAgents = listOf(Toolbox.require("opencode"))
                dispatch.projectName = "PocketEnv"
                dispatch.branches = listOf("main")
                dispatch.baseBranch = "main"
                dispatch.running = true
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.HUB_PADE_STOP).assertIsDisplayed().performClick()
        assertTrue(callbacks.dispatchStopped)
    }

    @Test
    fun 任务页展示筛选与分组卡片并可打开详情() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                activeTab = ProjectTab.TASKS
                tasks =
                    listOf(
                        DispatchTask(
                            id = "t1",
                            title = "登录接口加限流",
                            task = "登录接口加限流",
                            projectName = "PocketEnv",
                            agentId = "opencode",
                            agentName = "OpenCode",
                            workflow = "自由任务",
                            branch = "feat/task-1",
                            baseBranch = "main",
                            worktreeDir = "/root/work/.worktrees/PocketEnv-feat-task-1",
                            group = TaskGroup.REVIEW,
                        ),
                    )
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.HUB_PADE_TASK_FILTER_PREFIX + "RUN").performClick()
        assertEquals(TaskFilter.RUN, callbacks.taskFilter)
        compose.onNodeWithTag(TestTags.HUB_PADE_TASK_CARD_PREFIX + "t1").assertIsDisplayed().performClick()
        assertEquals("t1", callbacks.taskOpened)
    }

    @Test
    fun 任务详情层展示事件流并可关闭() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                activeTab = ProjectTab.TASKS
                selectedTaskId = "t1"
                tasks =
                    listOf(
                        DispatchTask(
                            id = "t1",
                            title = "登录接口加限流",
                            task = "登录接口加限流",
                            projectName = "PocketEnv",
                            agentId = "opencode",
                            agentName = "OpenCode",
                            workflow = "自由任务",
                            branch = "feat/task-1",
                            baseBranch = "main",
                            worktreeDir = "/root/work/.worktrees/PocketEnv-feat-task-1",
                            group = TaskGroup.RUN,
                            events = listOf(AgentTurnEvent.Text("正在改写限流中间件")),
                        ),
                    )
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.HUB_PADE_TASK_DETAIL).assertIsDisplayed()
        compose.onAllNodesWithText("正在改写限流中间件").assertCountEquals(2)
        compose.onNodeWithTag(TestTags.HUB_PADE_TASK_DETAIL_CLOSE).performClick()
        assertTrue(callbacks.taskClosed)
    }

    @Test
    fun 顶部状态条默认展示SSH与FTP与HTTP未运行() {
        render(ProjectUiState(), RecordingCallbacks())

        listOf(
            R.string.status_ssh_stopped,
            R.string.status_ftp_stopped,
            R.string.status_http_stopped,
        ).forEach { res ->
            compose.onNodeWithText(context.getString(res)).assertExists()
        }
    }

    @Test
    fun 顶部状态条按运行态展示SSH与FTP与HTTP运行中() {
        val state =
            ProjectUiState().apply {
                sshRunning = true
                ftpRunning = true
                httpRunning = true
            }
        render(state, RecordingCallbacks())

        listOf(
            R.string.status_ssh_running,
            R.string.status_ftp_running,
            R.string.status_http_running,
        ).forEach { res ->
            compose.onNodeWithText(context.getString(res)).assertExists()
        }
    }

    @Test
    fun 顶部状态条默认展示零个会话() {
        render(ProjectUiState(), RecordingCallbacks())
        compose.onNodeWithText(context.getString(R.string.status_sessions_count, 0)).assertExists()
    }

    @Test
    fun 顶部状态条按运行中会话数展示() {
        render(ProjectUiState().apply { runningSessions = 2 }, RecordingCallbacks())
        compose.onNodeWithText(context.getString(R.string.status_sessions_count, 2)).assertExists()
    }

    @Test
    fun 发现新版本徽标渲染并可点击打开更新() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                newVersion = UpdateMeta(99, "9.9", "说明", "https://gitee.com/x", "https://github.com/x")
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.HUB_NEW_VERSION).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.HUB_NEW_VERSION).performClick()
        assertTrue("点击徽标应路由 onOpenUpdate", callbacks.openUpdate)
    }

    @Test
    fun 无新版本时不渲染徽标() {
        val callbacks = RecordingCallbacks()
        render(ProjectUiState().apply { newVersion = null }, callbacks)

        compose.onNodeWithTag(TestTags.HUB_NEW_VERSION).assertDoesNotExist()
        assertFalse(callbacks.openUpdate)
    }

    @Test
    fun 新建菜单列出模板并路由选中项() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                newProjectMenu =
                    NewProjectMenu(
                        listOf(
                            DialogState.MenuItem("vue", "Vue 3 项目"),
                            DialogState.MenuItem("kotlin", "Kotlin 项目"),
                        ),
                        setOf("kotlin"),
                    )
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.newProjectItem("vue")).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.newProjectItem("kotlin")).performClick()
        assertEquals("点模板项应把 key 交给宿主", "kotlin", callbacks.newTemplate)
        assertFalse("选中模板后不应再触发打开菜单", callbacks.created)
    }

    @Test
    fun 新建菜单内容超出高度时显示翻页箭头() {
        val callbacks = RecordingCallbacks()
        val items = (0 until 14).map { DialogState.MenuItem("t$it", "模板 $it") }
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                newProjectMenu = NewProjectMenu(items, emptySet())
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.MENU_SCROLL_DOWN).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag(TestTags.MENU_SCROLL_UP).assertDoesNotExist()

        // 点底部箭头翻一屏：顶部箭头随之出现
        compose.onNodeWithTag(TestTags.MENU_SCROLL_DOWN).performClick()
        compose.onNodeWithTag(TestTags.MENU_SCROLL_UP).assertIsDisplayed()
    }

    @Test
    fun 新建菜单内容不满一屏时不显示翻页箭头() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                newProjectMenu = NewProjectMenu(listOf(DialogState.MenuItem("vue", "Vue 3 项目")), emptySet())
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.MENU_SCROLL_DOWN).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.MENU_SCROLL_UP).assertDoesNotExist()
    }

    @Test
    fun 项目列表点击整条弹菜单且行尾箭头为纯指示() {
        val callbacks = RecordingCallbacks()
        val project = Projects.Project("web", "Git 仓库 · Node.js")
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
                projects = listOf(project)
            }
        render(state, callbacks)

        compose.onNodeWithText("web").assertIsDisplayed()

        // 单击整条：统一打开「打开方式」菜单（不再区分单/多 Agent 直开）
        compose.onNodeWithTag(TestTags.project("web")).performClick()
        assertEquals(project, callbacks.longClicked)

        // 行尾箭头为纯指示：原 MoreVert 按钮不再存在
        compose.onNodeWithTag(TestTags.projectMenu("web")).assertDoesNotExist()

        // 长按同样弹菜单
        callbacks.longClicked = null
        compose.onNodeWithTag(TestTags.project("web")).performTouchInput { longClick() }
        assertEquals(project, callbacks.longClicked)
    }

    @Test
    fun 项目上下文菜单锚定卡片并分发选择() {
        val callbacks = RecordingCallbacks()
        val project = Projects.Project("web", "Git 仓库 · Node.js")
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
                projects = listOf(project)
                projectMenu =
                    ProjectContextMenu(
                        project = project,
                        items =
                            listOf(
                                DialogState.MenuItem("run", "运行"),
                                DialogState.MenuItem("delete", "删除"),
                            ),
                        dangerKey = "delete",
                        message = project.name(),
                    )
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.projectMenuItem("web", "run")).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.projectMenuItem("web", "delete")).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.projectMenuItem("web", "run")).performClick()
        assertEquals("run", callbacks.menuAction)
    }

    @Test
    fun 项目上下文菜单打开方式进入二级菜单并返回() {
        val callbacks = RecordingCallbacks()
        val project = Projects.Project("web", "Git 仓库 · Node.js")
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
                projects = listOf(project)
                projectMenu =
                    ProjectContextMenu(
                        project = project,
                        items =
                            listOf(
                                DialogState.MenuItem(ProjectMenuKeys.OPEN_WITH, "打开方式"),
                                DialogState.MenuItem(ProjectMenuKeys.DELETE, "删除"),
                            ),
                        dangerKey = ProjectMenuKeys.DELETE,
                        message = project.name(),
                        submenuKey = ProjectMenuKeys.OPEN_WITH,
                        submenuItems =
                            listOf(
                                DialogState.MenuItem(ProjectMenuKeys.agent("claude"), "使用 Claude 打开"),
                                DialogState.MenuItem(ProjectMenuKeys.agent("codex"), "使用 Codex 打开"),
                            ),
                    )
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.projectMenuItem("web", ProjectMenuKeys.OPEN_WITH)).assertIsDisplayed().performClick()
        assertNull("进入二级菜单不应触发动作", callbacks.menuAction)
        compose.onNodeWithTag(TestTags.projectMenuBack("web")).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.projectMenuItem("web", ProjectMenuKeys.agent("claude"))).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.projectMenuItem("web", ProjectMenuKeys.DELETE)).assertDoesNotExist()

        compose.onNodeWithTag(TestTags.projectMenuBack("web")).performClick()
        compose.onNodeWithTag(TestTags.projectMenuItem("web", ProjectMenuKeys.OPEN_WITH)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.projectMenuItem("web", ProjectMenuKeys.agent("claude"))).assertDoesNotExist()

        compose.onNodeWithTag(TestTags.projectMenuItem("web", ProjectMenuKeys.OPEN_WITH)).performClick()
        compose.onNodeWithTag(TestTags.projectMenuItem("web", ProjectMenuKeys.agent("claude"))).performClick()
        assertEquals(ProjectMenuKeys.agent("claude"), callbacks.menuAction)
    }

    @Test
    fun 项目上下文菜单随状态关闭() {
        val callbacks = RecordingCallbacks()
        val project = Projects.Project("web", "Git 仓库 · Node.js")
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
                projects = listOf(project)
                projectMenu =
                    ProjectContextMenu(
                        project = project,
                        items = listOf(DialogState.MenuItem("run", "运行")),
                        message = project.name(),
                    )
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.projectMenuItem("web", "run")).assertIsDisplayed()
        // 关闭由状态驱动：ViewModel 清空 projectMenu 后菜单立即消失
        state.projectMenu = null
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.projectMenuItem("web", "run")).assertDoesNotExist()
    }

    @Test
    fun 空列表展示空态并可打开终端() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.HUB_EMPTY).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.project_open_terminal)).performClick()
        assertTrue(callbacks.terminal)
    }

    @Test
    fun 扫描失败展示错误文案() {
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
                scanError = "boom"
            }
        render(state, RecordingCallbacks())
        compose
            .onNodeWithText(
                context.getString(R.string.project_scan_failed, "boom"),
            ).assertIsDisplayed()
    }

    @Test
    fun 列表条目不再展示运行卡() {
        val callbacks = RecordingCallbacks()
        // Android / Vite 项目的「运行」入口已移到长按弹窗，列表条目一律不显示运行卡
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
                projects =
                    listOf(
                        Projects.Project("app", "Android · Gradle"),
                        Projects.Project("web", "Vite · Node.js · Git 仓库"),
                        Projects.Project("lib", "Git 仓库 · Node.js"),
                    )
            }
        render(state, callbacks)

        compose.onNodeWithText(context.getString(R.string.project_action_run)).assertDoesNotExist()
    }

    @Test
    fun Git管理抽屉展示工具栏与文件树并可关闭() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                drawerOpen = true
                gitDrawer =
                    GitDrawerState(
                        repoRoot = "/home/ubuntu/work/web",
                        files = GitOpsTree.buildTree(listOf("README.md", "src/main.kt")),
                    )
            }
        render(state, callbacks)

        compose.onNodeWithText(context.getString(R.string.terminal_menu_git)).assertIsDisplayed()
        for (key in listOf("pull", "push", "log")) {
            compose.onNodeWithTag("git_action_$key").assertIsDisplayed()
        }
        compose.onNodeWithTag("git_file_README.md").assertIsDisplayed()

        compose.onNodeWithTag(TestTags.TERMINAL_DRAWER_CLOSE).performClick()
        assertEquals(false, callbacks.drawerOpen)
    }

    @Test
    fun Git管理抽屉搜索过滤文件名并展示命中() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                drawerOpen = true
                gitDrawer =
                    GitDrawerState(
                        repoRoot = "/home/ubuntu/work/web",
                        files = GitOpsTree.buildTree(listOf("README.md", "src/main.kt")),
                        search = GitSearchState().withQuery("main"),
                    )
            }
        render(state, callbacks)

        compose.onNodeWithTag("git_file_src/main.kt").assertIsDisplayed()
        compose.onNodeWithTag("git_file_README.md").assertDoesNotExist()

        compose.runOnIdle {
            state.gitDrawer =
                state.gitDrawer.copy(
                    search = state.gitDrawer.search.copy(searched = "main", hits = listOf(GitSearchHit("src/main.kt", 2, "fun main() {}"))),
                )
        }
        compose.onNodeWithTag("git_hit_src/main.kt:2").assertIsDisplayed()
        compose.onNodeWithTag("git_hit_src/main.kt:2").performClick()
        assertEquals("src/main.kt", callbacks.gitFile)
    }

    @Test
    fun Git管理抽屉无跟踪文件时列出工作区目录并可点击切换() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                drawerOpen = true
                gitDrawer =
                    GitDrawerState(
                        workspaceDirs =
                            listOf(
                                GitWorkspaceDir("alpha", "/root/work/alpha"),
                                GitWorkspaceDir("beta", "/root/work/beta"),
                            ),
                    )
            }
        render(state, callbacks)
        compose.waitForIdle()

        compose.onNodeWithTag("git_workspace_dir_alpha").assertIsDisplayed()
        compose.onNodeWithTag("git_workspace_dir_beta").assertIsDisplayed()
        compose.onNodeWithTag("git_workspace_dir_beta").performClick()
        compose.waitForIdle()
        assertEquals("/root/work/beta", callbacks.workspaceDir?.path)
    }

    @Test
    fun Git管理抽屉空仓库展示提示且隐藏提交栏() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                drawerOpen = true
                gitDrawer = GitDrawerState(repoRoot = "/home/ubuntu/work/web", files = emptyList())
            }
        render(state, callbacks)

        compose.onNodeWithText(context.getString(R.string.terminal_git_empty_hint)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.TERMINAL_GIT_SEARCH).assertIsDisplayed()
    }

    @Test
    fun Git管理抽屉修改文件菜单可查看差异() {
        val callbacks = RecordingCallbacks()
        val files =
            GitOpsTree.buildTree(
                listOf("src/main.kt"),
                GitOpsStatus.parseFileStatuses(" M src/main.kt\u0000"),
            )
        val state =
            ProjectUiState().apply {
                drawerOpen = true
                gitDrawer =
                    GitDrawerState(
                        repoRoot = "/home/ubuntu/work/web-diff",
                        files = files,
                        statusKnown = true,
                        changes = GitChanges(unstaged = listOf(GitChangeFile("src/main.kt", 'M'))),
                    )
            }
        render(state, callbacks)
        compose.waitForIdle()
        compose.onNodeWithTag("git_file_src").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_src/main.kt").performTouchInput { longClick() }
        compose.waitForIdle()

        compose.onNodeWithTag("git_menu_diff_src/main.kt").assertIsDisplayed().performClick()
        assertEquals("src/main.kt" to GitChangeKind.UNSTAGED, callbacks.gitDiff)
    }

    @Test
    fun Git管理抽屉提交栏与长按菜单操作触发回调() {
        val callbacks = RecordingCallbacks()
        val files =
            GitOpsTree.buildTree(
                listOf("src/main.kt", "README.md", "notes.md"),
                GitOpsStatus.parseFileStatuses(
                    "R  src/main.kt\u0000src/old.kt\u0000 M README.md\u0000?? notes.md\u0000",
                ),
            )
        val state =
            ProjectUiState().apply {
                drawerOpen = true
                gitDrawer =
                    GitDrawerState(
                        repoRoot = "/home/ubuntu/work/web-actions",
                        files = files,
                        statusKnown = true,
                        changes =
                            GitChanges(
                                staged = listOf(GitChangeFile("src/main.kt", 'R', "src/old.kt")),
                                unstaged = listOf(GitChangeFile("README.md", 'M')),
                                untracked = listOf(GitChangeFile("notes.md", 'U')),
                            ),
                    )
            }
        render(state, callbacks)
        compose.waitForIdle()

        compose.onNodeWithTag("git_changes_list").assertDoesNotExist()
        // 暂存 1 / 变更数 3：提交按钮显示计数，点击走提交动作（弹窗由 ViewModel 层验证）
        compose.onNodeWithText(context.getString(R.string.terminal_git_commit_count, 1, 3)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.TERMINAL_GIT_SEARCH).assertIsDisplayed()
        compose.onNodeWithTag("git_action_commit").performClick()
        assertEquals("commit", callbacks.gitAction)

        compose.onNodeWithTag("git_file_src").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("git_file_src/main.kt").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_unstage_src/main.kt").performClick()
        assertEquals("src/main.kt", callbacks.gitUnstage)
        assertEquals("src/old.kt", callbacks.gitUnstageOrigin)

        compose.onNodeWithTag("git_file_src/main.kt").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_discard_src/main.kt").performClick()
        assertEquals("src/main.kt" to GitChangeKind.STAGED, callbacks.gitDiscard)
        assertEquals("src/old.kt", callbacks.gitDiscardOrigin)

        compose.onNodeWithTag("git_file_README.md").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_stage_README.md").performClick()
        assertEquals("README.md", callbacks.gitStage)

        compose.onNodeWithTag("git_file_README.md").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_discard_README.md").performClick()
        assertEquals("README.md" to GitChangeKind.UNSTAGED, callbacks.gitDiscard)
        assertEquals(null, callbacks.gitDiscardOrigin)

        compose.onNodeWithTag("git_file_README.md").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_rename_README.md").performClick()
        assertEquals("README.md", callbacks.gitRenameRequested)

        compose.onNodeWithTag("git_file_README.md").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_delete_README.md").performClick()
        assertEquals("README.md", callbacks.gitDeleted)

        compose.onNodeWithTag("git_file_notes.md").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_rename_notes.md").assertExists()
        compose.onNodeWithTag("git_menu_delete_notes.md").assertExists()
        compose.onNodeWithTag("git_menu_rename_notes.md").performClick()
        assertEquals("notes.md", callbacks.gitRenameRequested)

        compose.onNodeWithTag("git_file_notes.md").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_delete_notes.md").performClick()
        assertEquals("notes.md", callbacks.gitDeleted)

        compose.onNodeWithTag("git_file_notes.md").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_discard_notes.md").performClick()
        assertEquals("notes.md" to GitChangeKind.UNTRACKED, callbacks.gitDiscard)
        assertEquals(null, callbacks.gitDiscardOrigin)

        // 目录行长按同样提供重命名/删除
        compose.onNodeWithTag("git_file_src").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("git_menu_rename_src").assertExists()
        compose.onNodeWithTag("git_menu_delete_src").assertExists()
        compose.onNodeWithTag("git_menu_rename_src").performClick()
        assertEquals("src", callbacks.gitRenameRequested)
    }

    @Test
    fun 顶栏侧边栏图标纯打开抽屉() {
        val callbacks = RecordingCallbacks()
        render(ProjectUiState(), callbacks)

        compose
            .onNodeWithContentDescription(context.getString(R.string.drawer_open))
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, callbacks.drawerOpens)
    }

    @Test
    fun 会话抽屉展示会话并可切换() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                drawerOpen = true
                sessions =
                    listOf(
                        SessionItem("1. bash", running = true, current = false),
                        SessionItem("2. node", running = true, current = false),
                    )
            }
        render(state, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithText("2. node").assertIsDisplayed().performClick()
        assertEquals(1, callbacks.switched)
    }

    @Test
    fun 会话行长按弹出结束会话菜单并触发回调() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                drawerOpen = true
                sessions = listOf(SessionItem("1. bash", running = true, current = false))
            }
        render(state, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithTag("session_row_0").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("session_menu_stop").assertIsDisplayed().performClick()
        assertEquals(0, callbacks.stoppedIndex)
    }

    @Test
    fun 会话抽屉关闭按钮同步状态() {
        val callbacks = RecordingCallbacks()
        render(ProjectUiState().apply { drawerOpen = true }, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.TERMINAL_DRAWER_CLOSE).performClick()
        assertEquals(false, callbacks.drawerOpen)
    }

    @Test
    fun 会话抽屉标题新建会话触发回调() {
        val callbacks = RecordingCallbacks()
        render(ProjectUiState().apply { drawerOpen = true }, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.SESSION_NEW).assertIsDisplayed().performClick()
        assertEquals(1, callbacks.newSession)
    }

    @Test
    fun 会话抽屉空态展示提示() {
        render(ProjectUiState().apply { drawerOpen = true }, RecordingCallbacks())
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithText(context.getString(R.string.terminal_no_sessions)).assertIsDisplayed()
    }

    @Test
    fun Git管理抽屉外侧点击关闭() {
        val callbacks = RecordingCallbacks()
        render(
            ProjectUiState().apply {
                drawerOpen = true
            },
            callbacks,
        )

        // 点击抽屉面板外的遮罩（scrim）即关闭
        compose.onRoot().performTouchInput { click(Offset(width * 0.9f, height * 0.5f)) }
        compose.waitForIdle()
        assertEquals(false, callbacks.drawerOpen)
    }

    @Test
    fun 抽屉按会话与Git两个分组展示且不再有页签() {
        val state =
            ProjectUiState().apply {
                drawerOpen = true
                sessions = listOf(SessionItem("1. bash", running = true, current = false))
                gitDrawer =
                    GitDrawerState(
                        repoRoot = "/root/work/demo",
                        files = GitOpsTree.buildTree(listOf("README.md")),
                    )
            }
        render(state, RecordingCallbacks())
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithText(context.getString(R.string.terminal_drawer_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.terminal_menu_git)).assertIsDisplayed()
        compose.onNodeWithText("1. bash").assertIsDisplayed()
        compose.onNodeWithTag("drawer_tab_sessions").assertDoesNotExist()
        compose.onNodeWithTag("drawer_tab_git").assertDoesNotExist()
    }

    @Test
    fun 右滑可打开项目台抽屉() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                sessions = listOf(SessionItem("1. bash", running = true, current = false))
            }
        render(state, callbacks)
        compose.waitForIdle()

        compose.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.05f, height * 0.5f),
                end = Offset(width * 0.8f, height * 0.5f),
            )
        }
        compose.waitForIdle()
        assertEquals(1, callbacks.drawerOpens)
    }

    @Test
    fun 左滑可关闭项目台抽屉() {
        val callbacks = RecordingCallbacks()
        render(ProjectUiState().apply { drawerOpen = true }, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.8f, height * 0.5f),
                end = Offset(width * 0.05f, height * 0.5f),
            )
        }
        compose.waitForIdle()
        assertEquals(false, callbacks.drawerOpen)
    }
}
