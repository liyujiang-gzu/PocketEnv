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
package cn.qqtheme.pocketenv

import android.os.Looper
import cn.qqtheme.pocketenv.acp.AgentTurnEvent
import cn.qqtheme.pocketenv.project.model.DispatchTask
import cn.qqtheme.pocketenv.project.model.TaskGroup
import cn.qqtheme.pocketenv.project.store.DispatchTaskStore
import cn.qqtheme.pocketenv.project.ui.AgentLoadState
import cn.qqtheme.pocketenv.project.ui.ProjectMenuKeys
import cn.qqtheme.pocketenv.project.ui.ProjectTemplateKeys
import cn.qqtheme.pocketenv.project.ui.ProjectViewModel
import cn.qqtheme.pocketenv.project.ui.dismissGitMissingDialog
import cn.qqtheme.pocketenv.project.ui.dismissNewProjectMenu
import cn.qqtheme.pocketenv.project.ui.selectNewProjectTemplate
import cn.qqtheme.pocketenv.project.ui.showGitInitConfirm
import cn.qqtheme.pocketenv.project.ui.showGitLogDialog
import cn.qqtheme.pocketenv.project.ui.showGitMissingDialog
import cn.qqtheme.pocketenv.project.ui.showNewHyperframesNameDialog
import cn.qqtheme.pocketenv.project.ui.showNewProjectMenu
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.UpdateMeta
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.title
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * ProjectViewModel 的同步状态契约（工作区、Git 引导弹窗）。
 *
 * <p>后台脚本协程（viewModelScope + Dispatchers.IO）在 JVM 单测里会真实跑 IO，
 * 故此处只测不触发 IO 的同步路径；脚本类逻辑由宿主侧集成测试覆盖。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectViewModelTest {
    private val app = RuntimeEnvironment.getApplication()
    private val viewModel = ProjectViewModel(app)

    /** 已实现模板：生产环境由 ProjectController 的动作表提供，这里用等价集合。 */
    private val implementedTemplates = setOf(ProjectTemplateKeys.VUE, ProjectTemplateKeys.ANDROID, ProjectTemplateKeys.HYPERFRAMES)

    // DataStore 文件在同测试类各方法间共享，逐方法清理以保证默认值断言稳定。
    @Before
    fun clearPrefs() {
        SnackbarManager.clearQueue()
        runBlocking {
            Prefs(app).clear()
        }
    }

    @Test
    fun `初始状态`() {
        assertTrue(viewModel.projects.isEmpty())
        assertTrue(viewModel.installedAgents.isEmpty())
        assertEquals(AgentLoadState.LOADING, viewModel.agentLoadState)
        assertNull(viewModel.workspace)
        assertNull(viewModel.ui.dialog)
    }

    @Test
    fun `loadWorkspace 使用默认工作区`() {
        runBlocking { viewModel.loadWorkspace() }

        assertEquals("~/work/", viewModel.workspace)
        assertEquals("~/work/", viewModel.ui.workspace)
    }

    @Test
    fun `saveWorkspace 更新状态并持久化`() {
        runBlocking { viewModel.saveWorkspace("~/proj") }

        assertEquals("~/proj", viewModel.workspace)
        assertEquals("~/proj", viewModel.ui.workspace)
        val prefs = Prefs(app)
        val stored = runBlocking { prefs.string(prefs.workspace) }
        assertEquals("~/proj", stored)
    }

    @Test
    fun `重启后恢复历史任务且不覆盖当前会话新任务`() {
        val store =
            FakeDispatchTaskStore(
                listOf(
                    dispatchTask("old", createdAt = 1_000L),
                    dispatchTask("newer", createdAt = 3_000L),
                ),
            )
        viewModel.taskStore = store
        viewModel.ui.tasks = listOf(dispatchTask("memory", createdAt = 2_000L))

        viewModel.loadPersistedTasks()

        await { viewModel.ui.tasks.map { it.id } == listOf("newer", "memory", "old") }
    }

    @Test
    fun `任务状态变更后重启恢复最新快照`() {
        val store = FakeDispatchTaskStore()
        viewModel.taskStore = store
        val task = dispatchTask("new", createdAt = 1_000L)

        viewModel.persistTask(task)
        viewModel.persistTask(task.copy(group = TaskGroup.DONE, stopped = true))
        await {
            store.tasks.singleOrNull()?.let { it.group == TaskGroup.DONE && it.stopped } == true
        }

        val restarted = ProjectViewModel(app)
        restarted.taskStore = store
        restarted.loadPersistedTasks()

        await {
            restarted.ui.tasks
                .singleOrNull()
                ?.let { it.group == TaskGroup.DONE && it.stopped } == true
        }
    }

    @Test
    fun `流式任务快照合并落库且终态立即保存`() {
        val written = CopyOnWriteArrayList<DispatchTask>()
        viewModel.taskStore =
            object : DispatchTaskStore {
                override suspend fun load(): List<DispatchTask> = emptyList()

                override suspend fun upsert(task: DispatchTask) {
                    written += task
                }
            }
        val base = dispatchTask("stream", createdAt = 1_000L)
        repeat(200) { index ->
            viewModel.persistTaskThrottled(
                base.copy(group = TaskGroup.RUN, events = listOf(AgentTurnEvent.Text("片段 $index"))),
            )
        }
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        await { written.isNotEmpty() }

        assertTrue("流式中间快照应按间隔合并，实际写入 ${written.size} 次", written.size <= 2)
        val latest = written.last()
        assertEquals("片段 199", (latest.events.single() as AgentTurnEvent.Text).content)

        val finished = base.copy(group = TaskGroup.REVIEW, events = listOf(AgentTurnEvent.Text("完成")))
        viewModel.persistTask(finished)
        await { written.lastOrNull() == finished }
        assertTrue("终态应立即追加，实际写入 ${written.size} 次", written.size <= 3)
    }

    @Test
    fun `单条任务写入失败不影响后续任务恢复`() {
        val written = mutableListOf<DispatchTask>()
        viewModel.taskStore =
            object : DispatchTaskStore {
                override suspend fun load(): List<DispatchTask> = emptyList()

                override suspend fun upsert(task: DispatchTask) {
                    if (task.id == "fail") throw IllegalStateException("磁盘已满")
                    written += task
                }
            }

        viewModel.persistTask(dispatchTask("fail", createdAt = 1_000L))
        viewModel.persistTask(dispatchTask("ok", createdAt = 2_000L))

        await {
            written.any { it.id == "ok" }
        }
    }

    private fun dispatchTask(
        id: String,
        createdAt: Long,
    ): DispatchTask =
        DispatchTask(
            id = id,
            title = "标题 $id",
            task = "任务 $id",
            projectName = "demo",
            agentId = "opencode",
            agentName = "OpenCode",
            workflow = "自由任务",
            branch = "feat/$id",
            baseBranch = "main",
            worktreeDir = "/root/work/.worktrees/$id",
            group = TaskGroup.WAIT,
            events = listOf(AgentTurnEvent.Text("事件 $id")),
            createdAt = createdAt,
        )

    private class FakeDispatchTaskStore(
        initial: List<DispatchTask> = emptyList(),
    ) : DispatchTaskStore {
        val tasks: MutableList<DispatchTask> = initial.toMutableList()

        override suspend fun load(): List<DispatchTask> = tasks.toList()

        override suspend fun upsert(task: DispatchTask) {
            tasks.removeAll { it.id == task.id }
            tasks.add(0, task)
        }
    }

    @Test
    fun `saveWorkspace 后新实例可读回`() {
        runBlocking {
            viewModel.saveWorkspace("~/proj")

            val restarted = ProjectViewModel(app)
            restarted.loadWorkspace()

            assertEquals("~/proj", restarted.workspace)
            assertEquals("~/proj", restarted.ui.workspace)
        }
    }

    @Test
    fun `saveWorkspace 空白输入忽略`() {
        runBlocking { viewModel.saveWorkspace("   ") }

        assertNull(viewModel.workspace)
    }

    @Test
    fun `git 缺失提示在同意未决时不弹出`() {
        viewModel.showGitMissingDialog(consentPending = true)

        assertNull(viewModel.ui.dialog)
    }

    @Test
    fun `git 缺失提示弹出引导弹窗`() {
        viewModel.showGitMissingDialog(consentPending = false)

        assertTrue(viewModel.ui.dialog is DialogState.Confirm)
    }

    @Test
    fun `dismissGitMissingDialog 关闭弹窗`() {
        viewModel.showGitMissingDialog(consentPending = false)
        viewModel.dismissGitMissingDialog()

        assertNull(viewModel.ui.dialog)
    }

    @Test
    fun `showCloneDialog 确认后经回调交给宿主克隆`() {
        var cloned: String? = null
        viewModel.showCloneDialog { url -> cloned = url }
        val dialog = viewModel.ui.dialog as DialogState.Input
        viewModel.onDialogEvent(DialogEvent.InputSubmitted("  https://gitee.com/x.git  "))
        assertEquals("应把修剪后的 URL 交给宿主", "https://gitee.com/x.git", cloned)
        assertNull("确认后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `selectNewProjectTemplate 点 vue 触发 Vue3 新建`() {
        var vue3 = false
        viewModel.showNewProjectMenu(implementedTemplates)
        viewModel.selectNewProjectTemplate(ProjectTemplateKeys.VUE, mapOf(ProjectTemplateKeys.VUE to { vue3 = true }))
        assertTrue("点 vue 应触发 Vue3 新建", vue3)
        assertNull("选择后菜单应关闭", viewModel.ui.newProjectMenu)
    }

    @Test
    fun `selectNewProjectTemplate 点 android 触发 Android 新建`() {
        var android = false
        viewModel.showNewProjectMenu(implementedTemplates)
        viewModel.selectNewProjectTemplate(ProjectTemplateKeys.ANDROID, mapOf(ProjectTemplateKeys.ANDROID to { android = true }))
        assertTrue("点 android 应触发 Android 新建", android)
        assertNull("选择后菜单应关闭", viewModel.ui.newProjectMenu)
    }

    @Test
    fun `showNewProjectMenu 顺序固定且 HyperFrames 紧随 Android`() {
        viewModel.showNewProjectMenu(implementedTemplates)
        val menu = viewModel.ui.newProjectMenu!!
        assertEquals(
            "模板顺序应为 Vue、Android、HyperFrames、SpringBoot、uni-app x、GoFrame、Wails 及其余语言/框架，无 C/C++",
            listOf(
                "import",
                "vue",
                "android",
                "hyperframes",
                "springboot",
                "uniappx",
                "goframe",
                "wails",
                "react",
                "php",
                "kotlin",
                "rust",
                "python",
                "java",
                "flutter",
            ),
            menu.items.map { it.key },
        )
    }

    @Test
    fun `showNewProjectMenu 未实现模板标记为警告色`() {
        viewModel.showNewProjectMenu(implementedTemplates)
        val menu = viewModel.ui.newProjectMenu!!
        assertEquals(
            "仅已实现的 Vue 3、Android 与 HyperFrames 不带警告色",
            setOf("import", "vue", "android", "hyperframes"),
            menu.items.map { it.key }.toSet() - menu.warningKeys,
        )
        assertEquals(
            "其余模板都应进入警告色集合",
            menu.items.map { it.key }.toSet() - setOf("import", "vue", "android", "hyperframes"),
            menu.warningKeys,
        )
    }

    @Test
    fun `selectNewProjectTemplate 点 hyperframes 触发 HyperFrames 新建`() {
        var hyperframes = false
        viewModel.showNewProjectMenu(implementedTemplates)
        viewModel.selectNewProjectTemplate(
            ProjectTemplateKeys.HYPERFRAMES,
            mapOf(ProjectTemplateKeys.HYPERFRAMES to { hyperframes = true }),
        )
        assertTrue("点 hyperframes 应触发 HyperFrames 新建", hyperframes)
        assertNull("选择后菜单应关闭", viewModel.ui.newProjectMenu)
    }

    @Test
    fun `showNewHyperframesNameDialog 默认填入 hello-video 且校验名称`() {
        var created: String? = null
        viewModel.showNewHyperframesNameDialog { created = it }
        val dialog = viewModel.ui.dialog as DialogState.Input
        assertEquals(app.getString(R.string.project_new_hyperframes_title), dialog.title)
        assertEquals("默认项目名应为 hello-video", "hello-video", dialog.initial)

        viewModel.onDialogEvent(DialogEvent.InputSubmitted("bad name"))
        assertNull("非法名称不应创建", created)
        assertEquals(app.getString(R.string.project_name_invalid), SnackbarManager.lastMessage?.message)
        assertEquals("校验失败应保留弹窗", dialog, viewModel.ui.dialog)

        viewModel.onDialogEvent(DialogEvent.InputSubmitted("  my-video  "))
        assertEquals("应把修剪后的名称交给创建回调", "my-video", created)
        assertNull("确认后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `selectNewProjectTemplate 非 Vue 模板提示开发中`() {
        var vue3 = false
        viewModel.showNewProjectMenu(implementedTemplates)
        viewModel.selectNewProjectTemplate("kotlin", mapOf(ProjectTemplateKeys.VUE to { vue3 = true }))
        assertFalse("非 Vue 模板不应触发 Vue 新建", vue3)
        assertEquals(app.getString(R.string.project_coming_soon), SnackbarManager.lastMessage?.message)
        assertNull("选择后菜单应关闭", viewModel.ui.newProjectMenu)
    }

    @Test
    fun `showNewProjectMenu 警告色跟随已实现集合`() {
        viewModel.showNewProjectMenu(setOf(ProjectTemplateKeys.VUE))
        val menu = viewModel.ui.newProjectMenu!!
        assertFalse("已实现的 vue 不应带警告色", ProjectTemplateKeys.VUE in menu.warningKeys)
        assertTrue("未实现的 android 应带警告色", ProjectTemplateKeys.ANDROID in menu.warningKeys)
    }

    @Test
    fun `dismissNewProjectMenu 关闭菜单`() {
        viewModel.showNewProjectMenu(implementedTemplates)
        viewModel.dismissNewProjectMenu()
        assertNull("关闭后菜单应为空", viewModel.ui.newProjectMenu)
    }

    @Test
    fun `showGitLogDialog 空输出显示暂无提交`() {
        viewModel.showGitLogDialog("", "/tmp/demo")
        val list = viewModel.ui.dialog as DialogState.GitLogList
        assertTrue("空仓库不应有提交项", list.items.isEmpty())
        assertEquals(app.getString(R.string.project_log_empty), list.emptyLabel)
    }

    @Test
    fun `showGitLogDialog 解析提交为可点击列表项`() {
        viewModel.showGitLogDialog("* \u001eabc1234\u001f1766100030\u001falice\u001f修复登录\u001f\n", "/tmp/demo")
        val list = viewModel.ui.dialog as DialogState.GitLogList
        val item = list.items.single()
        assertEquals("abc1234", item.hash)
        assertEquals("修复登录", item.subject)
        assertTrue("副文案应含短 hash", item.meta.contains("abc1234"))
        assertTrue("副文案应含作者", item.meta.contains("alice"))
    }

    @Test
    fun `confirmDeleteProject 两次确认后才执行删除`() {
        var deleted: Pair<String, String>? = null
        viewModel.confirmDeleteProject("demo", "/tmp/demo") { name, dir -> deleted = name to dir }
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        assertNull("第一次确认不应删除", deleted)
        assertTrue("应弹第二次确认", viewModel.ui.dialog is DialogState.Confirm)
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        assertEquals("第二次确认后才删除", "demo" to "/tmp/demo", deleted)
        assertNull("删除后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `openProjectMenu agent 检测中菜单提示检测中`() {
        viewModel.agentLoadState = AgentLoadState.LOADING
        viewModel.openProjectMenu(Projects.Project("web", "Vite · Node.js · Git 仓库")) { _, _ -> }
        val menu = viewModel.ui.projectMenu
        assertTrue("检测中也应弹上下文菜单", menu != null)
        assertEquals(app.getString(R.string.project_checking_agents), menu!!.message)
        assertTrue("检测中不提供动作项", menu.items.isEmpty())
    }

    @Test
    fun `openProjectMenu agent 检测失败提供重试项`() {
        viewModel.agentLoadState = AgentLoadState.FAILED
        viewModel.lastAgentError = "boom"
        val actions = mutableListOf<String>()
        viewModel.openProjectMenu(Projects.Project("web", "Vite · Node.js · Git 仓库")) { key, _ ->
            actions.add(key)
        }
        val menu = viewModel.ui.projectMenu!!
        assertTrue(menu.message!!.contains("boom"))
        assertTrue("检测失败应给出重试项", menu.items.any { it.key == "retry-agents" })
        viewModel.onProjectMenuAction("retry-agents")
        assertEquals("重试项应交由宿主执行", listOf("retry-agents"), actions)
        assertNull("选择后菜单应关闭", viewModel.ui.projectMenu)
    }

    @Test
    fun `openProjectMenu 检测失败无错误消息时不显示 null`() {
        viewModel.agentLoadState = AgentLoadState.FAILED
        viewModel.lastAgentError = null
        viewModel.openProjectMenu(Projects.Project("web", "Vite · Node.js · Git 仓库")) { _, _ -> }
        val message = viewModel.ui.projectMenu!!.message!!
        assertFalse("空错误消息不应渲染成 null：$message", message.contains("null"))
    }

    @Test
    fun `openProjectMenu Maven 项目前两位是运行与生成发布包`() {
        viewModel.agentLoadState = AgentLoadState.DONE
        viewModel.installedAgents.clear()
        viewModel.openProjectMenu(Projects.Project("svc", "Spring Boot · Maven")) { _, _ -> }
        val keys =
            viewModel.ui.projectMenu!!
                .items
                .map { it.key }
        assertEquals(listOf(ProjectMenuKeys.RUN, ProjectMenuKeys.GENERATE_RELEASE), keys.take(2))
    }

    @Test
    fun `openProjectMenu 导出位于重命名之前`() {
        viewModel.agentLoadState = AgentLoadState.DONE
        viewModel.installedAgents.clear()
        viewModel.openProjectMenu(Projects.Project("svc", "Maven")) { _, _ -> }
        val keys =
            viewModel.ui.projectMenu!!
                .items
                .map { it.key }
        assertEquals("导出应紧邻重命名之前", keys.indexOf(ProjectMenuKeys.RENAME) - 1, keys.indexOf(ProjectMenuKeys.EXPORT))
    }

    @Test
    fun `openExportMenu 选择格式后回调`() {
        val formats = ArrayList<Boolean>()
        viewModel.openExportMenu(Projects.Project("svc", "Maven")) { formats.add(it) }
        val menu = viewModel.ui.projectMenu!!
        assertEquals(listOf(ProjectMenuKeys.EXPORT_TAR, ProjectMenuKeys.EXPORT_ZIP), menu.items.map { it.key })
        assertEquals(app.getString(R.string.project_export_format), menu.message)
        viewModel.onProjectMenuAction(ProjectMenuKeys.EXPORT_ZIP)
        assertEquals(listOf(true), formats)
        assertNull("选择后关闭菜单", viewModel.ui.projectMenu)
    }

    @Test
    fun `openProjectMenu 普通项目没有运行项`() {
        viewModel.agentLoadState = AgentLoadState.DONE
        viewModel.installedAgents.clear()
        viewModel.openProjectMenu(Projects.Project("docs", "通用目录")) { _, _ -> }
        val keys =
            viewModel.ui.projectMenu!!
                .items
                .map { it.key }
        assertFalse(keys.contains(ProjectMenuKeys.RUN))
        assertFalse(keys.contains(ProjectMenuKeys.GENERATE_RELEASE))
    }

    @Test
    fun `dismissProjectMenu 清空菜单并丢弃处理器`() {
        viewModel.agentLoadState = AgentLoadState.DONE
        viewModel.installedAgents.clear()
        var actions = 0
        viewModel.openProjectMenu(Projects.Project("web", "Vite · Node.js")) { _, _ -> actions++ }
        viewModel.dismissProjectMenu()
        assertNull("关闭后不应保留菜单状态", viewModel.ui.projectMenu)
        viewModel.onProjectMenuAction("git-init")
        assertEquals("菜单关闭后不应再分发动作", 0, actions)
    }

    @Test
    fun `openProjectMenu 无 agent 且非 git android vite 提供去设置`() {
        viewModel.agentLoadState = AgentLoadState.DONE
        viewModel.installedAgents.clear()
        var openedSettings = false
        viewModel.openProjectMenu(Projects.Project("doc", "Doc · 其他")) { key, _ ->
            if (key == "settings") openedSettings = true
        }
        assertTrue(
            "无 agent 应给出设置项",
            viewModel.ui.projectMenu!!
                .items
                .any { it.key == "settings" },
        )
        viewModel.onProjectMenuAction("settings")
        assertTrue("选择后应触发打开设置", openedSettings)
    }

    @Test
    fun `openProjectMenu 组装操作菜单并分发改动`() {
        viewModel.agentLoadState = AgentLoadState.DONE
        viewModel.installedAgents.clear()
        viewModel.workspace = "~/work"
        val actions = mutableListOf<String>()
        viewModel.openProjectMenu(Projects.Project("web", "Vite · Node.js · Git 仓库")) { key, _ ->
            actions.add(key)
        }
        val keys =
            viewModel.ui.projectMenu!!
                .items
                .map { it.key }
        // Vite+Git：run 在前，Git 管理一项，重命名紧邻删除之前，delete 末尾
        assertEquals(keys.first(), "run")
        assertTrue(keys.contains("git-manage"))
        assertEquals(
            app.getString(R.string.project_menu_git_manage),
            viewModel.ui.projectMenu!!
                .items
                .single { it.key == "git-manage" }
                .label,
        )
        assertFalse("Git 管理已合并，不应再出现独立 Git 动作", keys.any { it.startsWith("git-") && it != "git-manage" })
        assertEquals("重命名应在删除之前", "rename", keys[keys.size - 2])
        assertEquals(keys.last(), "delete")
        viewModel.onProjectMenuAction("git-manage")
        assertEquals("git-manage", actions.single())
        assertNull("选择后菜单应关闭", viewModel.ui.projectMenu)
    }

    @Test
    fun `showRenameProjectDialog 预填当前名称`() {
        viewModel.showRenameProjectDialog("web", "/root/work/web")
        val dialog = viewModel.ui.dialog as DialogState.Input
        assertEquals(app.getString(R.string.project_action_rename), dialog.title)
        assertEquals("web", dialog.initial)
        assertEquals(app.getString(R.string.project_name_label), dialog.label)
    }

    @Test
    fun `openProjectMenu 已安装编程智能体收敛到打开方式二级菜单`() {
        viewModel.agentLoadState = AgentLoadState.DONE
        viewModel.installedAgents.clear()
        viewModel.installedAgents["open-code-review"] = Toolbox.require("open-code-review")
        viewModel.installedAgents["claude"] = Toolbox.require("claude")
        viewModel.workspace = "~/work"
        viewModel.openProjectMenu(Projects.Project("web", "Vite · Node.js · Git 仓库")) { _, _ -> }
        val menu = viewModel.ui.projectMenu!!
        val keys = menu.items.map { it.key }
        assertTrue("主菜单应提供打开方式入口", keys.contains(ProjectMenuKeys.OPEN_WITH))
        assertFalse("智能体条目应收敛进二级菜单", keys.any { it.startsWith(ProjectMenuKeys.AGENT_PREFIX) })
        assertEquals(ProjectMenuKeys.OPEN_WITH, menu.submenuKey)
        val submenuKeys = menu.submenuItems.map { it.key }
        assertFalse("代码审查 CLI 不应出现在项目菜单", submenuKeys.contains(ProjectMenuKeys.agent("open-code-review")))
        assertTrue("编程智能体应正常出现", submenuKeys.contains(ProjectMenuKeys.agent("claude")))
        assertEquals(
            app.getString(R.string.project_open_with_format, Toolbox.require("claude").title(app)),
            menu.submenuItems.single { it.key == ProjectMenuKeys.agent("claude") }.label,
        )
    }

    @Test
    fun `openProjectMenu 无已安装智能体时不提供打开方式`() {
        viewModel.agentLoadState = AgentLoadState.DONE
        viewModel.installedAgents.clear()
        viewModel.workspace = "~/work"
        viewModel.openProjectMenu(Projects.Project("web", "Vite · Node.js · Git 仓库")) { _, _ -> }
        val menu = viewModel.ui.projectMenu!!
        assertFalse(menu.items.any { it.key == ProjectMenuKeys.OPEN_WITH })
        assertNull(menu.submenuKey)
        assertTrue(menu.submenuItems.isEmpty())
    }

    @Test
    fun `openProjectMenu 非 Git 项目提供 Git 初始化`() {
        viewModel.agentLoadState = AgentLoadState.DONE
        viewModel.installedAgents.clear()
        viewModel.workspace = "~/work"
        val actions = mutableListOf<String>()
        viewModel.openProjectMenu(Projects.Project("web", "Vite · Node.js")) { key, _ ->
            actions.add(key)
        }
        val keys =
            viewModel.ui.projectMenu!!
                .items
                .map { it.key }
        assertTrue(keys.contains("git-init"))
        assertFalse(keys.contains("git-manage"))
        viewModel.onProjectMenuAction("git-init")
        assertEquals(listOf("git-init"), actions)
    }

    @Test
    fun `showGitInitConfirm 确认后回调`() {
        var confirmed = false
        viewModel.showGitInitConfirm("web") { confirmed = true }
        val dialog = viewModel.ui.dialog as DialogState.Confirm
        assertEquals(app.getString(R.string.project_git_init_title), dialog.title)
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        assertTrue(confirmed)
        assertNull(viewModel.ui.dialog)
    }

    @Test
    fun `runTask 带等待提示时执行期间显示 loading 结束后收起`() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        var done = false
        viewModel.runTask(
            "loading-test",
            {
                entered.countDown()
                release.await(5, TimeUnit.SECONDS)
                "ok"
            },
            onDone = { done = true },
            onError = { error -> fail(error.message) },
            loadingMessage = "加载中",
        )
        assertTrue("任务应已开始执行", entered.await(5, TimeUnit.SECONDS))
        await { SnackbarManager.loadingState.value?.message == "加载中" }
        release.countDown()
        await { done }
        await { SnackbarManager.loadingState.value == null }
    }

    @Test
    fun `refreshAgents 收集已安装的基底编程与业务智能体`() {
        viewModel.repository =
            FakeProjectRepository(app).apply {
                agentsStatusResult = "opencode=1\nclaude=1\ndsh=1\npi=1\nopen-code-review=1\nainovel-cli=1\n"
            }
        viewModel.refreshAgents()
        await { viewModel.ui.agentState == AgentLoadState.DONE }
        for (id in listOf("opencode", "claude", "dsh", "pi", "open-code-review", "ainovel-cli")) {
            assertTrue("应收集已安装智能体 $id", viewModel.installedAgents.containsKey(id))
            assertTrue("UI 状态应包含 $id", viewModel.ui.installedAgents.any { it.id() == id })
        }
    }

    @Test
    fun `openProjectMenu 非编程智能体不进入打开方式且按无编程智能体提示`() {
        viewModel.agentLoadState = AgentLoadState.DONE
        viewModel.installedAgents.clear()
        for (id in listOf("dsh", "pi", "open-code-review", "ainovel-cli")) {
            viewModel.installedAgents[id] = Toolbox.require(id)
        }
        viewModel.workspace = "~/work"
        viewModel.openProjectMenu(Projects.Project("doc", "Doc · 其他")) { _, _ -> }

        val menu = viewModel.ui.projectMenu!!
        assertFalse("非编程智能体不应出现在项目打开方式", menu.items.any { it.key == ProjectMenuKeys.OPEN_WITH })
        assertTrue("submenu 应为空", menu.submenuItems.isEmpty())
        assertTrue(
            "仅安装非编程智能体仍应按无编程智能体引导去设置",
            menu.items.any { it.key == ProjectMenuKeys.SETTINGS },
        )
    }

    // ---------------- 版本更新（启动检查 + 详情弹窗） ----------------

    /** 构造返回固定 update.json 的 fake repository，避免真实网络；仅用于版本检查用例，勿在调用其他 repository 方法的测试中复用。 */
    private fun fakeUpdateRepo(
        json: String,
        onFetch: ((String) -> Unit)? = null,
    ) {
        viewModel.repository =
            FakeProjectRepository(app).apply {
                fetchUpdateMetaTextHandler = { url ->
                    onFetch?.invoke(url)
                    json
                }
            }
    }

    @Test
    fun `checkUpdateOnStartup 未同意隐私政策时不发起请求且不消耗启动检查`() {
        runBlocking { ConsentSection.setConsentGranted(app, false) }
        val fetched = CountDownLatch(1)
        var fetches = 0
        fakeUpdateRepo("{}") {
            fetches++
            fetched.countDown()
        }
        viewModel.checkUpdateOnStartup()
        viewModel.checkUpdateOnStartup()
        assertFalse("同意前不得出站请求", fetched.await(200, TimeUnit.MILLISECONDS))
        assertEquals("同意前不得出站请求", 0, fetches)
        runBlocking { ConsentSection.setConsentGranted(app, true) }
        viewModel.checkUpdateOnStartup()
        await { fetches == 1 }
        assertEquals("同意后只补做一次检查", 1, fetches)
    }

    @Test
    fun `同意隐私政策后补做启动更新检查`() {
        runBlocking { ConsentSection.setConsentGranted(app, false) }
        var fetches = 0
        fakeUpdateRepo("{}") { fetches++ }
        viewModel.showConsent(hub = true, Runnable {})
        viewModel.onDialogEvent(DialogEvent.ConsentConfirmed(listOf("privacy", "agreement")))
        await { fetches == 1 }
        assertFalse(ConsentSection.needsConsent())
    }

    @Test
    fun `checkUpdateOnStartup 远端更高时置 newVersion`() {
        runBlocking { ConsentSection.setConsentGranted(app, true) }
        fakeUpdateRepo("""{"versionCode":${BuildConfig.VERSION_CODE + 1},"versionName":"9.9.9","releaseNotes":"说明","releaseUrlGitee":"https://gitee.com/x/releases","releaseUrlGitHub":"https://github.com/x/releases"}""")
        viewModel.checkUpdateOnStartup()
        await { viewModel.ui.newVersion != null }
        assertEquals("9.9.9", viewModel.ui.newVersion!!.versionName())
    }

    @Test
    fun `checkUpdateOnStartup 远端不高于本地时 newVersion 保持空`() {
        runBlocking { ConsentSection.setConsentGranted(app, true) }
        var fetched = false
        fakeUpdateRepo(
            """{"versionCode":${BuildConfig.VERSION_CODE},"versionName":"9.9.9"}""",
        ) { fetched = true }
        viewModel.checkUpdateOnStartup()
        await { fetched }
        assertNull(viewModel.ui.newVersion)
    }

    @Test
    fun `checkUpdateOnStartup 拉取失败时静默不置 newVersion`() {
        runBlocking { ConsentSection.setConsentGranted(app, true) }
        var attempts = 0
        viewModel.repository =
            FakeProjectRepository(app).apply {
                fetchUpdateMetaTextHandler = {
                    attempts++
                    throw java.io.IOException("net down")
                }
            }
        viewModel.checkUpdateOnStartup()
        await { attempts >= 1 }
        assertNull(viewModel.ui.newVersion)
        assertNull("启动检查失败静默处理，不弹错误提示", SnackbarManager.lastMessage)
    }

    @Test
    fun `checkUpdateOnStartup 每次启动只查一次`() {
        runBlocking { ConsentSection.setConsentGranted(app, true) }
        var fetches = 0
        fakeUpdateRepo("{}") { fetches++ }
        viewModel.checkUpdateOnStartup()
        viewModel.checkUpdateOnStartup()
        viewModel.checkUpdateOnStartup()
        await { fetches == 1 }
    }

    @Test
    fun `showUpdateDialog 打开确认弹窗并隐藏徽标，确认跳 Gitee 发布页`() {
        val meta =
            UpdateMeta(
                BuildConfig.VERSION_CODE + 1,
                "9.9.9",
                "说明",
                "https://gitee.com/x/releases",
                "https://github.com/x/releases",
            )
        viewModel.ui.newVersion = meta
        var opened: String? = null
        viewModel.showUpdateDialog { opened = it }

        val dialog = viewModel.ui.dialog as DialogState.Confirm
        assertEquals(app.getString(R.string.settings_new_version_title, "9.9.9"), dialog.title)
        assertNull("打开弹窗即视为已读，徽标隐藏", viewModel.ui.newVersion)

        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        assertEquals("https://gitee.com/x/releases", opened)
        assertNull(viewModel.ui.dialog)
    }

    @Test
    fun `showUpdateDialog 无新版本时不弹窗`() {
        viewModel.ui.newVersion = null
        viewModel.showUpdateDialog { assertNotNull(it) }
        assertNull(viewModel.ui.dialog)
    }
}
