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

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import cn.qqtheme.pocketenv.FakeProjectRepository
import cn.qqtheme.pocketenv.TestRootfs
import cn.qqtheme.pocketenv.acp.ProcessStarter
import cn.qqtheme.pocketenv.await
import cn.qqtheme.pocketenv.host.AppHost
import cn.qqtheme.pocketenv.host.Navigator
import cn.qqtheme.pocketenv.host.TerminalRoute
import cn.qqtheme.pocketenv.onboarding.ui.OnboardingViewModel
import cn.qqtheme.pocketenv.project.model.DispatchTask
import cn.qqtheme.pocketenv.project.model.TaskGroup
import cn.qqtheme.pocketenv.project.store.DispatchTaskStore
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 派活控制器到存储的行为契约：创建、停止、异常终止的任务快照可跨重启恢复。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectControllerDispatchTest {
    private val app = RuntimeEnvironment.getApplication()
    private val projectRepo = FakeProjectRepository(app).apply { gitInstalledStatusResult = "git=1" }
    private lateinit var activityController: ActivityController<ComponentActivity>

    @Before
    fun setUp() {
        SnackbarManager.clearQueue()
        TestRootfs.reset(app)
        TestRootfs.fakeInstalled(app)
        runBlocking { Prefs(app).clear() }
        projectRepo.reset()
        activityController = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    }

    @After
    fun tearDown() {
        SnackbarManager.clearQueue()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        activityController.destroy()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `派活创建任务落库且停止后的快照可跨重启恢复`() {
        val store = RecordingStore()
        val starter = BlockingStarter()
        val controller = buildController(store, starter)
        try {
            controller.onDispatchStart()
            await { store.tasks.singleOrNull()?.group == TaskGroup.RUN }
            val created = store.tasks.single()
            assertEquals("修复登录限流", created.task)
            assertEquals("demo", created.projectName)
            assertEquals(TaskGroup.RUN, created.group)

            controller.onDispatchStop()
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
        } finally {
            starter.release()
        }
    }

    @Test
    fun `会话启动失败后等待处理的错误快照可跨重启恢复`() {
        val store = RecordingStore()
        val controller = buildController(store, FailingStarter())
        controller.onDispatchStart()

        await {
            store.tasks.singleOrNull()?.let { it.group == TaskGroup.WAIT && it.error != null } == true
        }
        val failed = store.tasks.single()
        assertTrue("失败原因应随任务保存", failed.error?.contains("模拟启动失败") == true)

        val restarted = ProjectViewModel(app)
        restarted.taskStore = store
        restarted.loadPersistedTasks()
        await {
            restarted.ui.tasks
                .singleOrNull()
                ?.let { it.group == TaskGroup.WAIT && it.error != null } == true
        }
        assertEquals(failed, restarted.ui.tasks.single())
    }

    private fun buildController(
        store: DispatchTaskStore,
        starter: ProcessStarter,
    ): ProjectController {
        val viewModel =
            ProjectViewModel(app).apply {
                repository = projectRepo
                taskStore = store
                workspace = "~/work/"
            }
        return ProjectController(
            host = FakeProjectHost(activityController.get()),
            navigator = FakeNavigator(),
            viewModel = viewModel,
            installFlow = OnboardingViewModel(app),
            processStarter = starter,
        ).apply {
            ui.projects = listOf(Projects.Project("demo", "Git 仓库"))
            ui.installedAgents = listOf(Toolbox.require("opencode"))
            ui.dispatch.projectName = "demo"
            ui.dispatch.agentId = "opencode"
            ui.dispatch.branches = listOf("main")
            ui.dispatch.baseBranch = "main"
            ui.dispatch.task = "修复登录限流"
        }
    }

    private class RecordingStore : DispatchTaskStore {
        private val records = mutableListOf<DispatchTask>()
        val tasks: List<DispatchTask> get() = synchronized(records) { records.toList() }

        override suspend fun load(): List<DispatchTask> = tasks

        override suspend fun upsert(task: DispatchTask) {
            synchronized(records) {
                records.removeAll { it.id == task.id }
                records.add(0, task)
            }
        }
    }

    private class BlockingStarter : ProcessStarter {
        private val gate = CountDownLatch(1)

        override fun start(
            command: String,
            cwd: String,
        ): Process {
            gate.await(5, TimeUnit.SECONDS)
            throw IOException("测试不启动真实进程")
        }

        fun release() = gate.countDown()
    }

    private class FailingStarter : ProcessStarter {
        override fun start(
            command: String,
            cwd: String,
        ): Process = throw IOException("模拟启动失败")
    }

    private class FakeProjectHost(
        private val delegate: ComponentActivity,
    ) : AppHost,
        LifecycleOwner by delegate,
        ViewModelStoreOwner by delegate {
        override val activity: Activity get() = delegate

        override val context: Context get() = delegate

        override val restartTarget: Class<out Activity> get() = ComponentActivity::class.java

        override val backupLauncher: ActivityResultLauncher<Intent> get() = error("测试未使用备份启动器")

        override val importLauncher: ActivityResultLauncher<Intent> get() = error("测试未使用导入启动器")

        override fun startTerminalService() = Unit

        override fun bindTerminalService(
            connection: ServiceConnection,
            flags: Int,
        ): Boolean = false

        override fun unbindTerminalService(connection: ServiceConnection) = Unit

        override val terminalSessionApi: cn.qqtheme.pocketenv.api.TerminalSessionApi? get() = null

        override fun terminalServiceConnection(
            onConnected: (cn.qqtheme.pocketenv.api.SshApi, cn.qqtheme.pocketenv.api.TerminalSessionApi) -> Unit,
            onDisconnected: () -> Unit,
        ): ServiceConnection =
            object : ServiceConnection {
                override fun onServiceConnected(
                    name: ComponentName?,
                    service: android.os.IBinder?,
                ) = Unit

                override fun onServiceDisconnected(name: ComponentName?) = Unit
            }

        override fun startActivity(intent: Intent) = Unit

        override fun finish() = Unit

        override fun finishAndRemoveTask() = Unit

        override fun recreate() = Unit
    }

    private class FakeNavigator : Navigator {
        override fun openSettings(
            tab: Int?,
            openGitConfig: Boolean,
        ) = Unit

        override fun navigateToTerminal(route: TerminalRoute) = Unit

        override fun openProfessional() = Unit

        override fun openDesktop() = Unit

        override fun openWebPage(
            url: String,
            title: String,
        ) = Unit

        override fun openEditor(
            guestPath: String,
            title: String,
        ) = Unit

        override fun navigateToProjectReset() = Unit

        override fun back() = Unit

        override fun open(
            name: String?,
            command: String?,
        ) = Unit
    }
}
