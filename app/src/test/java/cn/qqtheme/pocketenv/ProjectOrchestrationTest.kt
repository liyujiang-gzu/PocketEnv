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
import cn.qqtheme.pocketenv.project.ui.checkGitInstalled
import cn.qqtheme.pocketenv.project.ui.checkReleaseSigning
import cn.qqtheme.pocketenv.project.ui.gitInit
import cn.qqtheme.pocketenv.project.ui.gitPush
import cn.qqtheme.pocketenv.project.ui.openGitManagement
import cn.qqtheme.pocketenv.project.ui.startGitCommit
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.util.Prefs
import cn.qqtheme.pocketenv.system.host.ConsentSection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.ConcurrentLinkedQueue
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
        SnackbarManager.clearQueue()
        repo.reset()
    }

    @Test
    fun `startGitCommit 无变更时提示且不弹提交框`() {
        repo.gitStatusResult = "" // porcelain -z 空

        viewModel.startGitCommit("app", "/work/app")

        await { SnackbarManager.lastMessage != null }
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
                .isNotEmpty() &&
                repo.calls().contains("gitStatus")
        }
        assertEquals("/home/ubuntu/work/web", viewModel.ui.gitDrawer.repoRoot)
        assertTrue("抽屉应打开", viewModel.ui.gitDrawerOpen)
        assertEquals(listOf("gitTopLevel", "gitListFiles", "gitStatus"), repo.calls())
    }

    @Test
    fun `Git变动加载失败仍打开抽屉并提示`() {
        repo.gitTopLevelResult = "/home/ubuntu/work/web\n"
        repo.gitListFilesResult = "README.md\u0000"
        repo.gitStatusError = IllegalStateException("boom")

        viewModel.openGitManagement("/home/ubuntu/work/web")

        await { SnackbarManager.lastMessage != null }
        assertTrue("抽屉应打开", viewModel.ui.gitDrawerOpen)
        assertEquals("/home/ubuntu/work/web", viewModel.ui.gitDrawer.repoRoot)
        assertTrue(
            "文件树应已加载",
            viewModel.ui.gitDrawer.files
                .isNotEmpty(),
        )
        assertNull("变动失败时保持未加载", viewModel.ui.gitDrawer.changes)
    }

    @Test
    fun `空仓库提交后刷新文件树与变动分组`() {
        repo.gitTopLevelResult = "/home/ubuntu/work/web\n"
        repo.gitListFilesResult = ""
        repo.gitStatusResult = "?? README.md\u0000"
        viewModel.openGitManagement("/home/ubuntu/work/web")
        await {
            viewModel.ui.gitDrawer.changes
                ?.untracked == listOf("README.md")
        }
        assertTrue(
            "初始无受版本管理文件",
            viewModel.ui.gitDrawer.files
                .isEmpty(),
        )

        viewModel.startGitCommit("web", "/home/ubuntu/work/web")
        await { viewModel.ui.dialog is DialogState.Checklist }

        // 提交完成后仓库有了受版本管理文件：刷新结果改写为已提交状态
        repo.gitListFilesResult = "README.md\u0000"
        repo.gitStatusResult = ""
        viewModel.onDialogEvent(DialogEvent.ChecklistConfirmed(listOf("README.md"), "init"))

        await {
            viewModel.ui.gitDrawer.files
                .isNotEmpty() &&
                viewModel.ui.gitDrawer.changes
                    ?.isEmpty == true
        }
        assertEquals(
            listOf("README.md"),
            viewModel.ui.gitDrawer.files
                .map { it.path },
        )
    }

    @Test
    fun `已有远端地址时直接推送`() {
        repo.gitRemoteUrlResult = "https://example.com/repo.git\n"

        viewModel.gitPush("/home/ubuntu/work/web")

        await { repo.calls().contains("scanProjects") }
        assertEquals(listOf("gitRemoteUrl", "gitPush", "scanProjects"), repo.calls())
    }

    @Test
    fun `未配置远端时弹窗输入地址后添加远端并推送`() {
        repo.gitRemoteUrlResult = ""
        viewModel.gitPush("/home/ubuntu/work/web")
        await { viewModel.ui.dialog is DialogState.Form }

        // 空地址保留弹窗并提示，不发起推送
        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("   ")))
        assertEquals(listOf("gitRemoteUrl"), repo.calls())
        assertTrue(viewModel.ui.dialog is DialogState.Form)
        assertEquals(app.getString(R.string.project_git_remote_need_url), SnackbarManager.lastMessage?.message)

        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf(" git@github.com:me/repo.git ")))
        await { repo.calls().contains("scanProjects") }
        assertEquals(
            listOf("gitRemoteUrl", "gitPushToRemote:git@github.com:me/repo.git", "scanProjects"),
            repo.calls(),
        )
        assertTrue("确认后应关闭输入弹窗", viewModel.ui.dialog is DialogState.Output)
    }

    @Test
    fun `gitInit 执行后刷新项目列表`() {
        viewModel.gitInit("/home/ubuntu/work/web")

        await { repo.calls().contains("scanProjects") }
        assertTrue("应执行 git init", repo.calls().contains("gitInit"))
    }

    @Test
    fun `生成发布包前签名缺失则弹窗且不构建`() {
        repo.releaseSigningResult = "SIGNING=0\nDETAIL=未找到 signingConfigs.release 签名配置"
        var started = false

        viewModel.checkReleaseSigning(Projects.Project("app", "Android · Gradle")) { started = true }

        await { viewModel.ui.dialog is DialogState.Menu }
        assertFalse("缺签名不应进入构建", started)
        val dialog = viewModel.ui.dialog as DialogState.Menu
        assertEquals(app.getString(R.string.project_signing_missing_title), dialog.title)
        assertEquals(listOf("cancel", "generate"), dialog.items.map { it.key })
        assertEquals(setOf("generate"), dialog.warningKeys)
        assertTrue("弹窗应说明缺失原因", dialog.message.contains("未找到 signingConfigs.release 签名配置"))
        assertEquals(listOf("releaseSigningCheck"), repo.calls())
    }

    @Test
    fun `签名就绪或判断不了时直接构建`() {
        var started = 0
        repo.releaseSigningResult = "SIGNING=1"
        viewModel.checkReleaseSigning(Projects.Project("app", "Android · Gradle")) { started++ }
        await { started == 1 }

        repo.reset()
        repo.releaseSigningResult = "SIGNING=?"
        viewModel.checkReleaseSigning(Projects.Project("app", "Android · Gradle")) { started++ }
        await { started == 2 }
        assertTrue("判断不了时不拦构建", viewModel.ui.dialog !is DialogState.Menu)
    }

    @Test
    fun `缺签名弹窗选先生成签名提示开发中`() {
        repo.releaseSigningResult = "SIGNING=0"
        viewModel.checkReleaseSigning(Projects.Project("app", "Android · Gradle")) {}
        await { viewModel.ui.dialog is DialogState.Menu }

        viewModel.onDialogEvent(DialogEvent.MenuSelected("generate"))

        assertEquals(app.getString(R.string.project_coming_soon), SnackbarManager.lastMessage?.message)
        assertNull("提示后关闭弹窗", viewModel.ui.dialog)
    }

    @Test
    fun `缺签名弹窗选放弃直接关闭且不提示`() {
        repo.releaseSigningResult = "SIGNING=0"
        viewModel.checkReleaseSigning(Projects.Project("app", "Android · Gradle")) {}
        await { viewModel.ui.dialog is DialogState.Menu }

        viewModel.onDialogEvent(DialogEvent.MenuSelected("cancel"))

        assertNull(viewModel.ui.dialog)
        assertNull(SnackbarManager.lastMessage)
    }

    // ---------------- 测试替身 ----------------

    /** 记录调用顺序的 fake repository；未覆盖的方法会抛错，避免误调真实 IO。 */
    private class FakeRepository(
        context: Context,
    ) : ProjectRepository(context) {
        private val queue = ConcurrentLinkedQueue<String>()
        var gitStatusResult: String = ""
        var gitStatusError: Exception? = null
        var gitInstalledStatusResult: String = ""
        var gitTopLevelResult: String = ""
        var gitListFilesResult: String = ""
        var releaseSigningResult: String = "SIGNING=1"

        fun reset() {
            queue.clear()
            gitStatusError = null
        }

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

        override fun gitStatus(dir: String): String {
            queue.add("gitStatus")
            gitStatusError?.let { throw it }
            return gitStatusResult
        }

        var gitRemoteUrlResult: String = ""

        override fun gitRemoteUrl(dir: String): String = record("gitRemoteUrl", gitRemoteUrlResult)

        override fun gitPush(
            dir: String,
            onLine: Consumer<String>?,
        ): String = record("gitPush", "")

        override fun gitPushToRemote(
            dir: String,
            url: String,
            onLine: Consumer<String>?,
        ): String = record("gitPushToRemote:$url", "")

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

        override fun releaseSigningCheck(dir: String): String = record("releaseSigningCheck", releaseSigningResult)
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
