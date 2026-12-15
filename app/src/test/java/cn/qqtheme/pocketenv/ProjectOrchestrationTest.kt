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
import cn.qqtheme.pocketenv.project.repository.ProjectRepository
import cn.qqtheme.pocketenv.project.ui.GitState
import cn.qqtheme.pocketenv.project.ui.ProjectViewModel
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.util.Prefs
import cn.qqtheme.pocketenv.system.host.ConsentSection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.function.Consumer

/**
 * 项目动作编排链的单测：注入 fake [ProjectRepository]，验证
 * build→install→refresh、release 检测→构建、git status→commit、删除→refresh
 * 各链的调用顺序与错误回调。script 内容由 Projects/GitOps 纯函数承担，不在此复测。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectOrchestrationTest {
    private val app = RuntimeEnvironment.getApplication()
    private val repo = FakeRepository(app)
    private val viewModel = ProjectViewModel(app).also { it.repository = repo }

    @Before
    fun setUp() {
        runBlocking {
            Prefs(app).clear()
            ConsentSection.setConsentGranted(app, false)
        }
        viewModel.workspace = Projects.DEFAULT_WORKSPACE
        viewModel.lastSnack = null
        repo.reset()
    }

    @Test
    fun `buildAndInstallApk 成功后先装 APK 再刷新列表`() {
        repo.buildDebugApkResult = "app-debug.apk"

        viewModel.buildAndInstallApk(androidProject(), Runnable { repo.recordHostEvent("install") })

        // 构建→安装→刷新：安装发生在刷新（scanProjects）之前
        await { repo.calls().contains("scanProjects") }
        val calls = repo.calls()
        assertTrue(
            "构建后应先安装再刷新，实际：$calls",
            calls.indexOf("install") < calls.indexOf("scanProjects"),
        )
        assertEquals(listOf("buildDebugApk", "install", "scanProjects"), calls)
    }

    @Test
    fun `runViteDev 走仓库并在可终止弹窗中执行`() {
        val gate = CountDownLatch(1)
        repo.runViteDevGate = gate
        viewModel.runViteDev(Projects.Project("web", "Vue 3"))

        await { repo.calls().contains("runViteDev") }
        assertEquals(listOf("runViteDev"), repo.calls())
        val dialog = viewModel.ui.dialog as DialogState.Output
        assertEquals(app.getString(R.string.project_run_started, "web"), dialog.title)
        assertTrue("Vite 运行弹窗应忙", dialog.busy)
        assertTrue("Vite 运行弹窗应可终止", dialog.stoppable)

        gate.countDown()
        await { (viewModel.ui.dialog as? DialogState.Output)?.busy == false }
    }

    @Test
    fun `buildViteRelease 走仓库并在可终止弹窗中执行`() {
        val gate = CountDownLatch(1)
        repo.buildViteReleaseGate = gate
        viewModel.buildViteRelease(Projects.Project("web", "Vue 3"))

        await { repo.calls().contains("buildViteRelease") }
        assertEquals(listOf("buildViteRelease"), repo.calls())
        val dialog = viewModel.ui.dialog as DialogState.Output
        assertEquals(app.getString(R.string.project_action_generate_release_started, "web"), dialog.title)
        assertTrue("Vite 构建弹窗应忙", dialog.busy)
        assertTrue("Vite 构建弹窗应可终止", dialog.stoppable)

        gate.countDown()
        await { (viewModel.ui.dialog as? DialogState.Output)?.busy == false }
    }

    @Test
    fun `generateRelease 已签名且无同名包则构建 release 并刷新`() {
        repo.checkReleaseSigningResult = "signed"

        viewModel.generateRelease(androidProject()) {}

        await { repo.calls().contains("scanProjects") }
        assertEquals(
            listOf("checkReleaseSigning", "existingReleaseApk", "buildReleaseApk", "scanProjects"),
            repo.calls(),
        )
    }

    @Test
    fun `generateRelease 已有发布包时弹重新生成与安装菜单`() {
        repo.checkReleaseSigningResult = "signed"
        repo.existingReleaseApkResult = "app-release.apk"
        var installed: String? = null

        viewModel.generateRelease(androidProject()) { installed = it }

        await { viewModel.ui.dialog is DialogState.Menu }
        val menu = viewModel.ui.dialog as DialogState.Menu
        assertEquals(listOf("regenerate", "install"), menu.items.map { it.key })
        assertTrue(menu.message?.contains("app-release.apk") == true)
        // 仅检测，未自动重新构建
        assertEquals(listOf("checkReleaseSigning", "existingReleaseApk"), repo.calls())

        viewModel.onDialogEvent(DialogEvent.MenuSelected("install"))
        assertEquals("app-release.apk", installed)
        assertTrue(viewModel.ui.dialog == null)
    }

    @Test
    fun `generateRelease 已有发布包时选择重新生成走构建`() {
        repo.checkReleaseSigningResult = "signed"
        repo.existingReleaseApkResult = "app-release.apk"

        viewModel.generateRelease(androidProject()) {}
        await { viewModel.ui.dialog is DialogState.Menu }
        viewModel.onDialogEvent(DialogEvent.MenuSelected("regenerate"))

        await { repo.calls().contains("scanProjects") }
        assertEquals(
            listOf("checkReleaseSigning", "existingReleaseApk", "buildReleaseApk", "scanProjects"),
            repo.calls(),
        )
    }

    @Test
    fun `generateRelease 检测失败时提示错误`() {
        repo.checkReleaseSigningError = IllegalStateException("boom")

        viewModel.generateRelease(androidProject()) {}

        await { repo.calls().contains("checkReleaseSigning") }
        await { viewModel.lastSnack != null }
        assertEquals(viewModel.lastSnack?.long, true)
        assertTrue(viewModel.lastSnack?.message?.contains("boom") == true)
        // 未触发任何构建
        assertEquals(listOf("checkReleaseSigning"), repo.calls())
    }

    @Test
    fun `startGitCommit 无变更时提示且不弹提交框`() {
        repo.gitStatusResult = "" // porcelain -z 空

        viewModel.startGitCommit("app", "/work/app")

        await { viewModel.lastSnack != null }
        assertEquals(listOf("gitStatus"), repo.calls())
        assertTrue(viewModel.ui.dialog !is DialogState.Checklist)
    }

    @Test
    fun `startGitCommit 有变更则弹提交框并落盘`() {
        repo.gitStatusResult = "M app/src/File.kt\u0000"
        viewModel.startGitCommit("app", "/work/app")

        await { viewModel.ui.dialog is DialogState.Checklist }
        assertEquals(listOf("gitStatus"), repo.calls())

        // 确认提交，验证走 commit 并刷新
        viewModel.onDialogEvent(DialogEvent.ChecklistConfirmed(listOf("app/src/File.kt"), "msg"))
        await { repo.calls().contains("scanProjects") }
        assertEquals(listOf("gitStatus", "commit", "scanProjects"), repo.calls())
    }

    @Test
    fun `deleteProject 删除目录后刷新列表`() {
        viewModel.deleteProject("/work/app")

        await { repo.calls().contains("scanProjects") }
        assertEquals(listOf("deleteProject", "scanProjects"), repo.calls())
    }

    @Test
    fun `checkGitInstalled 未安装返回 MISSING`() {
        var state: GitState? = null
        repo.gitInstalledStatusResult = "git=0"

        viewModel.checkGitInstalled { state = it }

        await { state != null }
        assertEquals(GitState.MISSING, state)
        assertEquals(listOf("gitInstalledStatus"), repo.calls())
    }

    @Test
    fun `openGitManagement 定位仓库根并加载文件树`() {
        repo.gitTopLevelResult = "/home/ubuntu/work/web\n"
        repo.gitListFilesResult = "README.md\u0000src/main.kt\u0000"

        viewModel.openGitManagement("/home/ubuntu/work/web")

        await {
            viewModel.ui.gitDrawer.files
                .isNotEmpty()
        }
        assertEquals("/home/ubuntu/work/web", viewModel.ui.gitDrawer.repoRoot)
        assertTrue("抽屉应打开", viewModel.ui.gitDrawerOpen)
        assertEquals(listOf("gitTopLevel", "gitListFiles"), repo.calls())
    }

    @Test
    fun `gitInit 执行后刷新项目列表`() {
        viewModel.gitInit("/home/ubuntu/work/web")

        await { repo.calls().contains("scanProjects") }
        assertTrue("应执行 git init", repo.calls().contains("gitInit"))
    }

    // ---------------- 测试替身 ----------------

    private fun androidProject(): Projects.Project = Projects.Project("app", "Android")

    /** 记录调用顺序的 fake repository；未覆盖的方法会抛错，避免误调真实 IO。 */
    private class FakeRepository(
        context: Context,
    ) : ProjectRepository(context) {
        private val queue = ConcurrentLinkedQueue<String>()
        var buildDebugApkResult: String = ""
        var checkReleaseSigningResult: String = "unsigned"
        var checkReleaseSigningError: Exception? = null
        var existingReleaseApkResult: String = ""
        var gitStatusResult: String = ""
        var gitInstalledStatusResult: String = ""
        var gitTopLevelResult: String = ""
        var gitListFilesResult: String = ""

        /** 用于让 Vite 运行任务在执行中停留，便于断言弹窗状态。 */
        var runViteDevGate: CountDownLatch? = null

        /** 用于让 Vite 构建任务在执行中停留，便于断言弹窗状态。 */
        var buildViteReleaseGate: CountDownLatch? = null

        fun reset() = queue.clear()

        /** 按调用顺序返回记录的方法名。 */
        fun calls(): List<String> = ArrayList(queue)

        /** 宿主侧事件（如 onBuilt 触发安装）也记入同序队列，供断言安装/刷新先后。 */
        fun recordHostEvent(name: String) {
            queue.add(name)
        }

        private fun record(
            name: String,
            result: String,
        ): String {
            queue.add(name)
            return result
        }

        override fun buildDebugApk(
            dir: String,
            onLine: Consumer<String>?,
        ): String = record("buildDebugApk", buildDebugApkResult)

        override fun runViteDev(
            dir: String,
            onLine: Consumer<String>?,
        ): String {
            queue.add("runViteDev")
            runViteDevGate?.await(5, TimeUnit.SECONDS)
            return ""
        }

        override fun buildViteRelease(
            dir: String,
            onLine: Consumer<String>?,
        ): String {
            queue.add("buildViteRelease")
            buildViteReleaseGate?.await(5, TimeUnit.SECONDS)
            return ""
        }

        override fun checkReleaseSigning(dir: String): String {
            queue.add("checkReleaseSigning")
            checkReleaseSigningError?.let { throw it }
            return checkReleaseSigningResult
        }

        override fun buildReleaseApk(
            dir: String,
            onLine: Consumer<String>?,
        ): String = record("buildReleaseApk", "app-release.apk")

        override fun existingReleaseApk(dir: String): String = record("existingReleaseApk", existingReleaseApkResult)

        override fun gitStatus(dir: String): String = record("gitStatus", gitStatusResult)

        override fun gitTopLevel(dir: String): String = record("gitTopLevel", gitTopLevelResult)

        override fun gitListFiles(dir: String): String = record("gitListFiles", gitListFilesResult)

        override fun gitInit(
            dir: String,
            onLine: Consumer<String>?,
        ): String = record("gitInit", "")

        override fun commit(
            dir: String,
            files: List<String>,
            message: String,
            onLine: Consumer<String>?,
        ): String = record("commit", "")

        override fun deleteProject(
            dir: String,
            onLine: Consumer<String>?,
        ): String = record("deleteProject", "")

        override fun scanProjects(workspace: String?): String = record("scanProjects", "")

        override fun gitInstalledStatus(): String = record("gitInstalledStatus", gitInstalledStatusResult)

        override fun agentsStatus(): String = record("agentsStatus", "")
    }

    private fun await(
        timeoutMs: Long = 10_000,
        condition: () -> Boolean,
    ) {
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            looper.idle()
            if (condition()) return
            Thread.sleep(10)
        }
        looper.idle()
        assertTrue("等待条件超时（${timeoutMs}ms）", condition())
    }
}
