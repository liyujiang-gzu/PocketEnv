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
package dev.ubox.pocketenv

import dev.ubox.pocketenv.activity.ProjectViewModel
import dev.ubox.pocketenv.model.Projects
import dev.ubox.pocketenv.ui.compose.components.DialogState
import dev.ubox.pocketenv.ui.compose.project.AgentLoadState
import dev.ubox.pocketenv.util.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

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

    // DataStore 文件在同测试类各方法间共享，逐方法清理以保证默认值断言稳定。
    @Before
    fun clearPrefs() =
        runBlocking {
            Prefs(app).clear()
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
        dialog.onConfirm.accept("  https://gitee.com/x.git  ")
        assertEquals("应把修剪后的 URL 交给宿主", "https://gitee.com/x.git", cloned)
        assertNull("确认后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `showNewProjectMenu 点 vue 触发 Vue3 新建`() {
        var vue3 = false
        viewModel.showNewProjectMenu(onNewVue3 = { vue3 = true })
        val dialog = viewModel.ui.dialog as DialogState.Menu
        dialog.onSelect.accept("vue")
        assertTrue("点 vue 应触发 Vue3 新建", vue3)
        assertNull("选择后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `showCommitDialog 空选择提示 need_file 且不关闭弹窗`() {
        viewModel.showCommitDialog("demo", "/tmp/demo", listOf("a.txt", "b.txt")) { _, _, _, _ -> }
        val dialog = viewModel.ui.dialog as DialogState.Checklist
        dialog.onConfirm.accept(emptyList(), "feat: x")
        assertEquals("空选择应提示 need_file", app.getString(R.string.project_commit_need_file), viewModel.lastSnack?.message)
        assertTrue("空选择不应关闭弹窗", viewModel.ui.dialog is DialogState.Checklist)
    }

    @Test
    fun `showCommitDialog 空白信息提示 need_message 且不关闭弹窗`() {
        viewModel.showCommitDialog("demo", "/tmp/demo", listOf("a.txt", "b.txt")) { _, _, _, _ -> }
        val dialog = viewModel.ui.dialog as DialogState.Checklist
        dialog.onConfirm.accept(listOf("a.txt"), "   ")
        assertEquals("空白信息应提示 need_message", app.getString(R.string.project_commit_need_message), viewModel.lastSnack?.message)
        assertTrue("空白信息不应关闭弹窗", viewModel.ui.dialog is DialogState.Checklist)
    }

    @Test
    fun `showCommitDialog 有效提交经回调执行`() {
        var captured: List<String>? = null
        var message: String? = null
        viewModel.showCommitDialog("demo", "/tmp/demo", listOf("a.txt", "b.txt")) { _, _, chosen, msg ->
            captured = chosen
            message = msg
        }
        val dialog = viewModel.ui.dialog as DialogState.Checklist
        dialog.onConfirm.accept(listOf("b.txt"), "  feat: x  ")
        assertEquals("应传勾选文件", listOf("b.txt"), captured)
        assertEquals("应传修剪后的提交信息", "feat: x", message)
        assertNull("有效提交后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `showGitLogDialog 空输出显示暂无提交`() {
        viewModel.showGitLogDialog("")
        val output = viewModel.ui.dialog as DialogState.Output
        assertEquals(app.getString(R.string.project_log_empty), output.text)
    }

    @Test
    fun `confirmDeleteProject 两次确认后才执行删除`() {
        var deleted: Pair<String, String>? = null
        viewModel.confirmDeleteProject("demo", "/tmp/demo") { name, dir -> deleted = name to dir }
        val first = viewModel.ui.dialog as DialogState.Confirm
        first.onConfirm.run()
        assertNull("第一次确认不应删除", deleted)
        val second = viewModel.ui.dialog as DialogState.Confirm
        second.onConfirm.run()
        assertEquals("第二次确认后才删除", "demo" to "/tmp/demo", deleted)
        assertNull("删除后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `showNoSigningDialog 点配置签名提示开发中`() {
        viewModel.showNoSigningDialog()
        val dialog = viewModel.ui.dialog as DialogState.Confirm
        assertEquals(app.getString(R.string.project_generate_release_no_signing), dialog.message)
        dialog.onConfirm.run()
        assertEquals("确认后应提示开发中", app.getString(R.string.project_coming_soon), viewModel.lastSnack?.message)
        assertNull("确认后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `onReleaseSigningChecked 未签名走占位弹窗不构建`() {
        var built: Projects.Project? = null
        viewModel.onReleaseSigningChecked(Projects.Project("app", "Android · Gradle"), "unsigned") { built = it }
        assertTrue("未签名应弹占位", viewModel.ui.dialog is DialogState.Confirm)
        assertNull("未签名不应构建", built)
    }

    @Test
    fun `onReleaseSigningChecked 已签名触发构建`() {
        var built: Projects.Project? = null
        viewModel.onReleaseSigningChecked(Projects.Project("app", "Android · Gradle"), "signed") { built = it }
        assertEquals("已签名应触发构建", Projects.Project("app", "Android · Gradle"), built)
        assertNull("构建时不应弹占位", viewModel.ui.dialog)
    }
}
