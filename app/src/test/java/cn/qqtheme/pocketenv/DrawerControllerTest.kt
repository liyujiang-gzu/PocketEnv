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

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.host.TerminalRoute
import cn.qqtheme.pocketenv.project.ui.openGitManagement
import cn.qqtheme.pocketenv.runtime.service.TerminalService
import cn.qqtheme.pocketenv.settings.repository.SettingsRepository
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.util.Prefs
import cn.qqtheme.pocketenv.system.host.MainActivity
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** 抽屉控制器级行为：工作区/路由目录解析、非仓库回退与无会话侧滑打开空态。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DrawerControllerTest {
    private val app = RuntimeEnvironment.getApplication()
    private val projectRepo = FakeProjectRepository(app).apply { gitInstalledStatusResult = "git=1" }
    private val terminalRepo = FakeProjectRepository(app).apply { gitInstalledStatusResult = "git=1" }
    private var activityController: ActivityController<MainActivity>? = null

    @Before
    fun setUp() =
        runBlocking {
            SnackbarManager.clearQueue()
            TestRootfs.reset(app)
            TestRootfs.fakeInstalled(app)
            val prefs = Prefs(app)
            prefs.clear()
            ConsentSection.setConsentGranted(app, true)
            prefs.putString(prefs.workspace, "~/drawer-work/")
            projectRepo.reset()
            terminalRepo.reset()
        }

    @After
    fun tearDown() {
        // 活动内的 SnackbarOverlay 会消费全局提示，先收起并销毁，避免污染后续用例的去重判断
        SnackbarManager.dismissCurrent()
        SnackbarManager.clearQueue()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        activityController?.destroy()
        activityController = null
    }

    @Test
    fun `项目台打开抽屉按解析后的工作区目录加载仓库`() {
        projectRepo.gitTopLevelResult = "/root/drawer-work\n"
        projectRepo.gitListFilesResult = "README.md\u0000"
        val activity = buildActivity()
        val controller = activity.projectController
        projectRepo.reset()

        // Git 分组的静默加载职责在物理开合回写（对齐终端页）
        controller.onDrawerChanged(true)

        await {
            projectRepo.events().contains(Call.GitTopLevel("/root/drawer-work")) &&
                controller.ui.gitDrawer.files
                    .any { it.path == "README.md" }
        }
        assertTrue(controller.ui.drawerOpen)
        assertEquals("/root/drawer-work", controller.ui.gitDrawer.repoRoot)
    }

    @Test
    fun `项目台打开抽屉非仓库时静默保留抽屉`() {
        projectRepo.gitTopLevelResult = ""
        val activity = buildActivity()
        val controller = activity.projectController
        projectRepo.reset()
        SnackbarManager.clearQueue()

        controller.onDrawerChanged(true)

        await {
            projectRepo.events().contains(Call.GitTopLevel("/root/drawer-work")) &&
                !controller.ui.gitDrawer.loading
        }
        // 自动加载静默：非仓库不弹警告，仅 Git 分组回落空态
        assertNull("自动加载不应投递提示：${SnackbarManager.lastMessage}", SnackbarManager.lastMessage)
        assertTrue("非仓库仍保留统一抽屉", controller.ui.drawerOpen)
        assertNull(controller.ui.gitDrawer.repoRoot)

        // 每次打开都重试加载：之后若在工作区执行 git init，下次打开抽屉即可被识别
        val before = projectRepo.events().count { it == Call.GitTopLevel("/root/drawer-work") }
        controller.onDrawerChanged(true)
        await { projectRepo.events().count { it == Call.GitTopLevel("/root/drawer-work") } > before }
        assertNull("自动加载始终静默：${SnackbarManager.lastMessage}", SnackbarManager.lastMessage)
    }

    @Test
    fun `项目台源码控制打开抽屉后重开仍按项目目录加载`() {
        projectRepo.gitTopLevels = mapOf("/root/drawer-work/web" to "/root/drawer-work/web\n")
        projectRepo.gitListFilesResult = "package.json\u0000"
        val activity = buildActivity()
        val controller = activity.projectController
        projectRepo.reset()

        // 项目菜单「源码控制」先按项目目录加载
        activity.projectVm.openGitManagement("/root/drawer-work/web")
        // 抽屉物理打开会再次刷新，必须沿用项目目录而不是覆盖成工作区
        controller.onDrawerChanged(true)

        await {
            controller.ui.gitDrawer.files
                .any { it.path == "package.json" } &&
                !controller.ui.gitDrawer.loading
        }
        assertEquals("/root/drawer-work/web", controller.ui.gitDrawer.repoRoot)
        assertEquals("/root/drawer-work/web", controller.ui.gitDir)
        assertFalse(
            "物理打开不应退回工作区加载：${projectRepo.events()}",
            projectRepo.events().contains(Call.GitTopLevel("/root/drawer-work")),
        )
    }

    @Test
    fun `项目台抽屉可见时重新可见会刷新源码控制`() {
        projectRepo.gitTopLevels = mapOf("/root/drawer-work/web" to "/root/drawer-work/web\n")
        projectRepo.gitListFilesResult = "package.json\u0000"
        val activity = buildActivity()
        val controller = activity.projectController
        // 模拟从项目菜单进入源码控制后离开再回来：抽屉仍可见
        activity.projectVm.openGitManagement("/root/drawer-work/web")
        await {
            controller.ui.gitDrawer.files
                .any { it.path == "package.json" }
        }
        projectRepo.reset()

        controller.onVisible()

        await { projectRepo.events().contains(Call.GitTopLevel("/root/drawer-work/web")) }
        assertEquals("/root/drawer-work/web", controller.ui.gitDir)
    }

    @Test
    fun `终端抽屉可见时重新可见会刷新源码控制`() {
        terminalRepo.gitTopLevelResult = "/root/work/visible\n"
        terminalRepo.gitListFilesResult = "README.md\u0000"
        val activity = buildActivity()
        val controller = activity.terminalController
        Shadows
            .shadowOf(app)
            .declareComponentUnbindable(ComponentName(app, TerminalService::class.java))
        val route = TerminalRoute(dir = "/root/work/visible")
        controller.onAttach(route)
        controller.onDrawerChanged(true)
        await { terminalRepo.events().contains(Call.GitTopLevel("/root/work/visible")) }
        terminalRepo.reset()

        // 从编辑器返回：离开后重新 attach，抽屉仍打开
        controller.onDetach()
        controller.onAttach(route)

        await { terminalRepo.events().contains(Call.GitTopLevel("/root/work/visible")) }
    }

    @Test
    fun `项目台无会话时侧滑打开会话空态抽屉`() {
        val activity = buildActivity()
        val controller = activity.projectController

        controller.onOpenDrawer()

        assertTrue("无会话侧滑也应打开抽屉", controller.ui.drawerOpen)
        assertTrue(controller.ui.sessions.isEmpty())
    }

    @Test
    fun `项目台长按结束运行中会话先确认再移除`() {
        val api = FakeSessionApi(running = true)
        val activity = buildActivity()
        activity.sessionApiOverride = api
        val controller = activity.projectController

        controller.onOpenDrawer()
        assertEquals(1, controller.ui.sessions.size)
        controller.onStopSession(0)

        // 运行中会话先弹确认，未真正移除
        val dialog = controller.ui.dialog
        assertTrue("运行中会话应先弹确认，实际：$dialog", dialog is DialogState.Confirm)
        assertEquals(1, api.sessions.size)

        activity.projectVm.onDialogEvent(DialogEvent.ConfirmPressed)

        assertEquals("确认后应移除会话", 0, api.sessions.size)
        assertTrue(controller.ui.sessions.isEmpty())
        // 结束最后一个会话：关闭抽屉并留在项目台，不自动进入终端
        assertFalse(controller.ui.drawerOpen)
        val stack = activity.navigator.backStack
        assertTrue("导航栈应已由组合注入", stack != null)
        assertFalse(
            "结束最后会话不应自动进入终端",
            stack!!.any { it is TerminalRoute },
        )
    }

    @Test
    fun `项目台结束已退出会话直接移除`() {
        val api = FakeSessionApi(running = false)
        val activity = buildActivity()
        activity.sessionApiOverride = api
        val controller = activity.projectController

        controller.onOpenDrawer()
        controller.onStopSession(0)

        assertEquals(0, api.sessions.size)
        assertNull("已退出会话不应弹确认：${controller.ui.dialog}", controller.ui.dialog)
    }

    @Test
    fun `终端打开抽屉按当前会话路由目录加载仓库`() {
        terminalRepo.gitTopLevelResult = "/root/work/route-project\n"
        terminalRepo.gitListFilesResult = "src/main.kt\u0000"
        val activity = buildActivity()
        val controller = activity.terminalController
        terminalRepo.reset()

        // 绑定返回 false 时不触发 onServiceConnected，保持无当前会话以验证路由目录回退
        Shadows
            .shadowOf(app)
            .declareComponentUnbindable(ComponentName(app, TerminalService::class.java))
        controller.onAttach(TerminalRoute(dir = "/root/work/route-project"))
        controller.onDrawerChanged(true)

        await {
            terminalRepo.events().contains(Call.GitTopLevel("/root/work/route-project")) &&
                controller.ui.repoFiles.isNotEmpty()
        }
        assertTrue(controller.ui.drawerOpen)
        assertEquals("/root/work/route-project", controller.ui.repoRoot)
        controller.onDetach()
    }

    @Test
    fun `终端未进入会话时按工作区目录加载 Git`() {
        terminalRepo.gitTopLevelResult = "/root/drawer-work\n"
        terminalRepo.gitListFilesResult = "README.md\u0000"
        val activity = buildActivity()
        val controller = activity.terminalController
        terminalRepo.reset()

        controller.onDrawerChanged(true)

        await {
            terminalRepo.events().contains(Call.GitTopLevel("/root/drawer-work")) &&
                controller.ui.repoFiles.isNotEmpty()
        }
        assertEquals("/root/drawer-work", controller.ui.repoRoot)
    }

    @Test
    fun `终端打开抽屉非仓库时静默保留抽屉`() {
        terminalRepo.gitTopLevelResult = ""
        val activity = buildActivity()
        val controller = activity.terminalController
        terminalRepo.reset()
        SnackbarManager.clearQueue()

        Shadows
            .shadowOf(app)
            .declareComponentUnbindable(ComponentName(app, TerminalService::class.java))
        controller.onAttach(TerminalRoute(dir = "/root/work/not-repo"))
        controller.onDrawerChanged(true)

        await {
            terminalRepo.events().contains(Call.GitTopLevel("/root/work/not-repo")) &&
                !controller.ui.repoLoading
        }
        // 自动加载静默：非仓库不弹警告，仅 Git 分组回落空态
        assertNull("自动加载不应投递提示：${SnackbarManager.lastMessage}", SnackbarManager.lastMessage)
        assertTrue("非仓库仍保留统一抽屉", controller.ui.drawerOpen)
        assertNull(controller.ui.repoRoot)
        assertFalse(controller.ui.repoLoading)

        // 每次打开都重试加载：之后若在目录里执行 git init，下次打开抽屉即可被识别
        val before = terminalRepo.events().count { it == Call.GitTopLevel("/root/work/not-repo") }
        controller.onDrawerChanged(true)
        await {
            terminalRepo.events().count { it == Call.GitTopLevel("/root/work/not-repo") } > before &&
                !controller.ui.repoLoading
        }
        assertNull("自动加载始终静默：${SnackbarManager.lastMessage}", SnackbarManager.lastMessage)
        assertFalse(controller.ui.repoLoading)
        controller.onDetach()
    }

    private fun buildActivity(): MainActivity {
        val controller =
            Robolectric
                .buildActivity(MainActivity::class.java)
        activityController = controller
        val activity = controller.get()
        activity.projectVm.repository = projectRepo
        activity.terminalVm.repository = terminalRepo
        // onResume 的设置状态检测在 Robolectric 下必然脚本失败并投错误提示，
        // 会与本用例「非仓库自动加载静默」的全局断言竞速；换成恒成功的假仓库
        activity.settingsVm.repository = FakeSettingsRepository(app)
        controller.setup()
        // Robolectric 下 Compose LaunchedEffect 未必在暂停主循环里自动执行，显式初始化控制器
        activity.projectController.onCreate()

        await {
            activity.projectVm.workspace != null &&
                projectRepo
                    .events()
                    .any { it is Call.ScanProjects } &&
                !activity.projectVm.ui.loading
        }
        SnackbarManager.clearQueue()
        return activity
    }

    /** 状态检测恒返回空输出：避免 onResume 的真实脚本在 Robolectric 下必然失败并投错误提示。 */
    private class FakeSettingsRepository(
        context: Context,
    ) : SettingsRepository(context) {
        override fun statusScriptOutput(): String = ""
    }

    /** 进程内假会话接口：注入 [MainActivity.sessionApiOverride] 供项目台结束会话用例使用。 */
    private class FakeSessionApi(
        running: Boolean,
    ) : TerminalSessionApi {
        val sessions =
            mutableListOf<TerminalSession>().apply { add(newSession(running)) }

        override fun isSshRunning(): Boolean = false

        override fun exit() {}

        override fun setOnExit(onExit: Runnable?) {}

        override fun sessions(): List<TerminalSession> = sessions.toList()

        override fun removeSession(session: TerminalSession) {
            sessions.remove(session)
        }

        override fun createSession(client: TerminalSessionClient): TerminalSession = error("用例不新建会话")

        override fun createSession(
            client: TerminalSessionClient,
            name: String?,
            guestCommand: String?,
        ): TerminalSession = error("用例不新建会话")

        override fun detachClient(fallback: TerminalSessionClient) {}

        override fun setKeepAwake(enabled: Boolean) {}

        private fun newSession(running: Boolean): TerminalSession =
            Mockito.mock(TerminalSession::class.java).apply {
                mSessionName = "shell"
                Mockito.`when`(isRunning()).thenReturn(running)
                Mockito.`when`(title).thenReturn("bash")
            }
    }
}
