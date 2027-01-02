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

import android.content.Context
import android.os.Looper
import cn.qqtheme.pocketenv.project.ui.ProjectTab
import cn.qqtheme.pocketenv.project.ui.ProjectTemplateKeys
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.settings.repository.SettingsRepository
import cn.qqtheme.pocketenv.shared.model.BackupPaths
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.state.InstallPhase
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.util.Prefs
import cn.qqtheme.pocketenv.system.host.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch

/** 项目台 Controller 级编排：首帧分流、初始化完成回调、同意弹窗与 onResume 刷新。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectControllerTest {
    private val app = RuntimeEnvironment.getApplication()
    private val projectRepo = FakeProjectRepository(app).apply { gitInstalledStatusResult = "git=1" }
    private val opened = mutableListOf<ActivityController<MainActivity>>()

    @Before
    fun setUp() =
        runBlocking {
            SnackbarManager.clearQueue()
            TestRootfs.reset(app)
            Prefs(app).clear()
            ConsentSection.setConsentGranted(app, true)
            projectRepo.reset()
            projectRepo.hyperframesStatusResult = "hyperframes=1"
        }

    @After
    fun tearDown() {
        SnackbarManager.dismissCurrent()
        SnackbarManager.clearQueue()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        opened.forEach { it.destroy() }
        opened.clear()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `进入工作台时检测到本地备份弹出列表`() {
        TestRootfs.fakeInstalled(app)
        val dir = BackupPaths.localDir(StorageBridge(app).guestRoot).apply { mkdirs() }
        File(dir, "rootfs.tar.gz").writeText("rootfs")
        try {
            val controller = buildActivity().projectController

            controller.onCreate()

            await { controller.ui.dialog is DialogState.LocalBackups }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `已安装且初始化完成时首帧直接展示项目台`() {
        TestRootfs.fakeInstalled(app)
        val controller = buildActivity().projectController

        assertTrue(controller.hubVisible)
        controller.onCreate()
        assertTrue(controller.hubVisible)
        await { projectRepo.events().any { it is Call.ScanProjects } }
    }

    @Test
    fun `已安装但初始化未完成时进入权限步骤`() {
        TestRootfs.fakeInstalled(app)
        Rootfs(app).markSetupPending()
        val controller = buildActivity().projectController

        assertFalse(controller.hubVisible)
        assertEquals(InstallPhase.PERMISSIONS, controller.installUi.phase)

        controller.onCreate()

        assertFalse(controller.hubVisible)
        assertEquals(InstallPhase.PERMISSIONS, controller.installUi.phase)
        assertEquals("", controller.installUi.status)
        assertEquals(0f, controller.installUi.progress)
        assertFalse(controller.installUi.indeterminate)
    }

    @Test
    fun `未安装时进入安装向导选源页`() {
        TestRootfs.reset(app)
        val controller = buildActivity().projectController

        assertFalse(controller.hubVisible)
        controller.onCreate()

        assertFalse(controller.hubVisible)
        assertEquals(InstallPhase.SOURCE, controller.installUi.phase)
    }

    @Test
    fun `安装向导阶段同意未决时弹窗挂在安装状态上`() {
        TestRootfs.fakeInstalled(app)
        Rootfs(app).markSetupPending()
        runBlocking { ConsentSection.setConsentGranted(app, false) }
        val controller = buildActivity().projectController

        controller.onCreate()

        assertTrue(controller.installUi.dialog is DialogState.Consent)
        assertNull(controller.ui.dialog)
    }

    @Test
    fun `初始化完成回调清除待初始化标记并进入项目台`() {
        TestRootfs.fakeInstalled(app)
        Rootfs(app).markSetupPending()
        val activity = buildActivity()
        val controller = activity.projectController
        controller.onCreate()
        assertTrue(Rootfs(app).isSetupPending())

        activity.onboardingVm.onSetupDone?.invoke()

        assertFalse(Rootfs(app).isSetupPending())
        assertTrue(controller.hubVisible)
        await { projectRepo.events().any { it is Call.ScanProjects } }
    }

    @Test
    fun `返回项目台时 onResume 刷新项目列表与 Git 状态`() {
        TestRootfs.fakeInstalled(app)
        val controller = buildActivity().projectController
        controller.onCreate()
        await { projectRepo.events().any { it is Call.ScanProjects } }
        projectRepo.reset()

        controller.onResume()

        await {
            projectRepo.events().any { it is Call.ScanProjects } &&
                projectRepo.events().contains(Call.GitInstalledStatus)
        }
    }

    @Test
    fun `项目页重新可见时静默刷新项目列表`() {
        TestRootfs.fakeInstalled(app)
        val controller = buildActivity().projectController
        controller.onCreate()
        await { projectRepo.events().any { it is Call.ScanProjects } }
        projectRepo.reset()
        projectRepo.scanOutput = "package.json,|new\n"
        controller.ui.projects = listOf(Projects.Project("old", "Old"))
        val gate = CountDownLatch(1)
        projectRepo.scanGate = gate
        try {
            controller.onVisible()
            await { projectRepo.events().any { it is Call.ScanProjects } }
            assertFalse("静默刷新不应切回加载态", controller.ui.loading)
            assertEquals(
                "加载完成前保留旧列表",
                "old",
                controller.ui.projects
                    .single()
                    .name(),
            )
        } finally {
            gate.countDown()
            projectRepo.scanGate = null
        }
        await {
            controller.ui.projects
                .singleOrNull()
                ?.name() == "new"
        }
        assertFalse(controller.ui.loading)
    }

    @Test
    fun `未安装时取消与返回键直接弹AppExit退出确认`() {
        TestRootfs.reset(app)
        val activity = buildActivity()
        val controller = activity.projectController
        controller.onCreate()

        controller.onCancelInstall()
        val cancelDialog = controller.installUi.dialog as DialogState.Confirm
        assertEquals("退出弹窗标题", app.getString(R.string.terminal_exit_title), cancelDialog.title)
        assertEquals("退出弹窗消息", app.getString(R.string.terminal_exit_message), cancelDialog.message)
        assertEquals("退出弹窗确认文案", app.getString(R.string.terminal_exit), cancelDialog.confirmLabel)
        assertTrue("退出弹窗应为危险样式", cancelDialog.danger)

        // 关闭弹窗不退出、不残留
        controller.onDialogEvent(DialogEvent.Dismiss)
        assertNull(controller.installUi.dialog)

        // 选源区取消按钮同属取消安装，也直接弹 AppExit 确认
        controller.showCancelConfirm()
        assertEquals(
            "选源区取消应直接弹 AppExit 确认",
            app.getString(R.string.terminal_exit_title),
            (controller.installUi.dialog as DialogState.Confirm).title,
        )
        controller.onDialogEvent(DialogEvent.Dismiss)

        // 物理返回键：直接弹同一个退出确认，不直接结束页面
        controller.setBackInterceptEnabled(true)
        activity.onBackPressedDispatcher.onBackPressed()
        val backDialog = controller.installUi.dialog as DialogState.Confirm
        assertEquals("返回键应直接弹 AppExit 确认", app.getString(R.string.terminal_exit_title), backDialog.title)
        assertFalse("返回键只弹确认框，不应直接结束页面", activity.isFinishing)
    }

    @Test
    fun `项目台返回键仍弹AppExit退出确认`() {
        TestRootfs.fakeInstalled(app)
        val activity = buildActivity()
        val controller = activity.projectController
        controller.onCreate()
        controller.setBackInterceptEnabled(true)

        activity.onBackPressedDispatcher.onBackPressed()

        val dialog = controller.ui.dialog as DialogState.Confirm
        assertEquals("项目台返回键弹退出确认", app.getString(R.string.terminal_exit_title), dialog.title)
        assertNull("退出确认挂在项目台状态上", controller.installUi.dialog)
        assertFalse("返回键只弹确认框，不应直接结束页面", activity.isFinishing)
    }

    @Test
    fun `Git 抽屉未识别动作键提示错误而不是静默无响应`() {
        TestRootfs.fakeInstalled(app)
        val controller = buildActivity().projectController
        controller.ui.gitDrawer = controller.ui.gitDrawer.copy(repoRoot = "/root/work/demo")

        controller.onGitAction("unknown-action")

        assertEquals(
            "未识别键必须给出可见反馈，否则与「按钮没反应」无法区分",
            app.getString(R.string.terminal_git_unknown_action, "unknown-action"),
            SnackbarManager.lastMessage?.message,
        )
    }

    @Test
    fun `进入派活页读取项目分支并默认当前分支`() {
        TestRootfs.fakeInstalled(app)
        projectRepo.scanOutput = "package.json,|demo\n"
        val controller = buildActivity().projectController
        controller.onCreate()
        await { controller.ui.projects.any { it.name() == "demo" } }
        projectRepo.gitBranchesResult = "main\ndevelop\n"
        projectRepo.gitCurrentBranchResult = "develop\n"

        controller.onSelectTab(ProjectTab.DISPATCH)

        await { controller.ui.dispatch.branches == listOf("main", "develop") }
        assertEquals("develop", controller.ui.dispatch.baseBranch)
        assertTrue(projectRepo.events().contains(Call.GitBranches("/root/work/demo")))
        assertTrue(projectRepo.events().contains(Call.GitCurrentBranch("/root/work/demo")))
    }

    @Test
    fun `派活创建工作树失败时提示错误且不切换任务页`() {
        TestRootfs.fakeInstalled(app)
        val controller = buildActivity().projectController
        controller.onCreate()
        await { !controller.ui.loading }
        controller.ui.projects = listOf(Projects.Project("demo", "Git 仓库"))
        controller.ui.installedAgents = listOf(Toolbox.require("opencode"))
        controller.ui.dispatch.projectName = "demo"
        controller.ui.dispatch.agentId = "opencode"
        controller.ui.dispatch.branches = listOf("main")
        controller.ui.dispatch.baseBranch = "main"
        controller.ui.dispatch.task = "修复登录限流"
        projectRepo.createWorktreeError = java.io.IOException("worktree 失败")

        controller.onDispatchStart()

        await {
            controller.ui.dispatch.error
                ?.contains("worktree 失败") == true
        }
        assertEquals(ProjectTab.PROJECT, controller.ui.activeTab)
        assertTrue(controller.ui.tasks.isEmpty())
        assertFalse(controller.ui.dispatch.preparing)
        assertTrue(
            SnackbarManager.lastMessage?.message?.contains("worktree 失败") == true,
        )
    }

    @Test
    fun `HyperFrames 模板命令可用时弹名称输入框`() {
        TestRootfs.fakeInstalled(app)
        val controller = buildActivity().projectController
        controller.onCreate()

        controller.onNewProjectTemplate(ProjectTemplateKeys.HYPERFRAMES)

        await { controller.ui.dialog is DialogState.Input }
        val dialog = controller.ui.dialog as DialogState.Input
        assertEquals(app.getString(R.string.project_new_hyperframes_title), dialog.title)
        assertEquals("默认项目名应为 hello-video", "hello-video", dialog.initial)
    }

    @Test
    fun `HyperFrames 模板命令缺失时提示先安装且不弹名称输入框`() {
        TestRootfs.fakeInstalled(app)
        projectRepo.hyperframesStatusResult = "hyperframes=0"
        val controller = buildActivity().projectController
        controller.onCreate()

        controller.onNewProjectTemplate(ProjectTemplateKeys.HYPERFRAMES)

        await { SnackbarManager.lastMessage?.message == app.getString(R.string.project_hyperframes_missing) }
        assertNull("命令缺失不应进入项目名输入弹窗", controller.ui.dialog)
    }

    private fun buildActivity(): MainActivity {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        opened += controller
        val activity = controller.get()
        activity.projectVm.repository = projectRepo
        activity.settingsVm.repository = FakeSettingsRepository(app)
        controller.setup()
        return activity
    }

    /** 状态检测恒返回空输出，避免 onResume 的设置页脚本在 Robolectric 下失败投提示。 */
    private class FakeSettingsRepository(
        context: Context,
    ) : SettingsRepository(context) {
        override fun statusScriptOutput(): String = ""
    }

    /** 只覆盖项目台首帧刷新所需查询的 fake；未覆盖方法不访问真实 rootfs。 */
}
