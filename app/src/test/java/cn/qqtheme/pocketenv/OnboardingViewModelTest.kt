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
import cn.qqtheme.pocketenv.onboarding.repository.OnboardingRepository
import cn.qqtheme.pocketenv.onboarding.ui.OnboardingViewModel
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.installCommand
import cn.qqtheme.pocketenv.shared.model.installIfMissingCommand
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.state.EnvTaskStatus.DONE
import cn.qqtheme.pocketenv.shared.state.EnvTaskStatus.FAILED
import cn.qqtheme.pocketenv.shared.state.InstallPhase
import cn.qqtheme.pocketenv.shared.ui.title
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.function.Consumer

/**
 * 首次安装流程编排链的单测：注入 fake [OnboardingRepository]，
 * 验证 tools/opencode 流式安装、APT 源选择、重试与完成回调的编排顺序。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnboardingViewModelTest {
    private val app = RuntimeEnvironment.getApplication()
    private val repo = FakeRepository(app)
    private val viewModel = OnboardingViewModel(app).also { it.repository = repo }

    @Before
    fun setUp() {
        repo.reset()
    }

    @Test
    fun `选择APT源进入工具安装阶段`() {
        viewModel.onAptSourceSelected("tuna")
        assertEquals("tuna", viewModel.installUi.aptMirror)
        assertEquals(InstallPhase.TOOLS, viewModel.installUi.phase)
    }

    @Test
    fun `工具装完进入编程环境阶段`() {
        viewModel.onInstallTools()

        await { viewModel.installUi.phase == InstallPhase.ENV_BUNDLE }
        // 先切 APT 源脚本，再装工具
        assertEquals(listOf("installTools", "installTools"), repo.calls())
    }

    @Test
    fun `工具安装失败进入FAILED并保留可重试阶段`() {
        repo.installToolsError = IllegalStateException("apt boom")

        viewModel.onInstallTools()

        await { viewModel.installUi.phase == InstallPhase.FAILED }
        assertEquals(InstallPhase.TOOLS, viewModel.installUi.failedFrom)
        assertTrue(viewModel.installUi.status.contains("apt boom"))

        // 重试回到工具阶段
        viewModel.onRetryInstall()
        assertEquals(InstallPhase.TOOLS, viewModel.installUi.phase)
    }

    @Test
    fun `按node到python到智能体顺序安装所选`() {
        var done = false
        viewModel.onSetupDone = { done = true }
        // 先进入编程环境阶段
        viewModel.onAptSourceSelected("tuna")
        viewModel.onInstallTools()
        await { viewModel.installUi.phase == InstallPhase.ENV_BUNDLE }

        repo.reset()
        viewModel.onPickAgent("claude")
        viewModel.onInstallEnvBundle()
        await { done }
        assertEquals(
            listOf(
                Toolbox.require("node").installIfMissingCommand(),
                Toolbox.require("python").installIfMissingCommand(),
                Toolbox.require("claude").installCommand(),
            ),
            repo.scripts(),
        )
        assertEquals(listOf(DONE, DONE, DONE), viewModel.installUi.envTasks.map { it.status })
        // 组件目录单一来源：任务 id 与标题均由目录派生
        assertEquals(listOf("node", "python", "agent"), viewModel.installUi.envTasks.map { it.id })
        assertEquals(listOf(Toolbox.require("node").title(app), Toolbox.require("python").title(app), "Claude Code"), viewModel.installUi.envTasks.map { it.title })
    }

    @Test
    fun `只选智能体时跳过node与python`() {
        var done = false
        viewModel.onSetupDone = { done = true }
        viewModel.onToggleNode()
        viewModel.onTogglePython()

        viewModel.onInstallEnvBundle()
        await { done }
        assertEquals(listOf(Toolbox.require("opencode").installCommand()), repo.scripts())
    }

    @Test
    fun `全不勾选时视为跳过直接完成`() {
        var done = false
        viewModel.onSetupDone = { done = true }
        viewModel.onToggleNode()
        viewModel.onTogglePython()
        viewModel.onPickAgent(null)

        viewModel.onInstallEnvBundle()
        await { done }
        assertTrue(repo.scripts().isEmpty())
    }

    @Test
    fun `编程环境安装失败可重试且不继续后续任务`() {
        var done = false
        viewModel.onSetupDone = { done = true }
        repo.installEnvError = IllegalStateException("npm boom")
        viewModel.onPickAgent("claude")

        viewModel.onInstallEnvBundle()
        await { viewModel.installUi.phase == InstallPhase.FAILED }
        assertEquals(InstallPhase.ENV_BUNDLE, viewModel.installUi.failedFrom)
        assertTrue(viewModel.installUi.status.contains("npm boom"))
        // node 失败后不再继续 python / 智能体
        assertEquals(listOf(Toolbox.require("node").installIfMissingCommand()), repo.scripts())
        assertEquals(
            FAILED,
            viewModel.installUi.envTasks
                .first { it.id == "node" }
                .status,
        )

        // 重试回到编程环境阶段，再次安装全部选中项
        repo.installEnvError = null
        repo.reset()
        viewModel.onRetryInstall()
        assertEquals(InstallPhase.ENV_BUNDLE, viewModel.installUi.phase)
        viewModel.onInstallEnvBundle()
        await { done }
        assertEquals(
            listOf(
                Toolbox.require("node").installIfMissingCommand(),
                Toolbox.require("python").installIfMissingCommand(),
                Toolbox.require("claude").installCommand(),
            ),
            repo.scripts(),
        )
    }

    @Test
    fun `跳过工具直接进入项目台`() {
        var done = 0
        viewModel.onSetupDone = { done++ }

        viewModel.onInstallTools()
        viewModel.onSkipTools()

        await { done == 1 }
        assertEquals(1, done)
    }

    @Test
    fun `有旧数据时先走备份确认再安装`() {
        val legacyDir = File(File(app.filesDir, "ubox"), "rootfs")
        legacyDir.mkdirs()
        var started = false
        var declined = false
        viewModel.onStartRootfsInstall = { _, _, _ -> started = true }
        viewModel.onExitApp = { declined = true }

        viewModel.onStartInstall(1, "", "")
        assertTrue(viewModel.installUi.dialog is DialogState.Confirm)
        assertEquals(InstallPhase.BACKUP, viewModel.installUi.phase)
        assertFalse(started)

        // 确认继续 → 触发安装
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        assertTrue(started)

        // 重新进入备份链：放弃 → 触发 onExitApp（finish）
        viewModel.onStartInstall(1, "", "")
        viewModel.onDialogEvent(DialogEvent.Dismiss)
        assertTrue(declined)
    }

    @Test
    fun `无旧数据直接安装`() {
        var started = false
        viewModel.onStartRootfsInstall = { _, _, _ -> started = true }

        viewModel.onStartInstall(1, "", "")

        assertTrue(started)
        assertEquals(null, viewModel.installUi.dialog)
    }

    @Test
    fun `取消安装直接弹AppExit确认弹窗`() {
        var exited = false
        var dismissed = false
        viewModel.onCancelExit = { exited = true }
        viewModel.onExitApp = { dismissed = true }

        viewModel.onCancelInstall()
        val dialog = viewModel.installUi.dialog as DialogState.Confirm
        assertEquals("退出弹窗标题", app.getString(R.string.terminal_exit_title), dialog.title)
        assertEquals("退出弹窗消息", app.getString(R.string.terminal_exit_message), dialog.message)
        assertEquals("退出弹窗确认文案", app.getString(R.string.terminal_exit), dialog.confirmLabel)
        assertTrue("退出弹窗应为危险样式", dialog.danger)

        viewModel.onDialogEvent(DialogEvent.Dismiss) // 点取消关闭
        assertFalse(exited)
        assertFalse(dismissed)
        assertEquals(null, viewModel.installUi.dialog)

        viewModel.onCancelInstall()
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed) // 确认退出
        assertTrue(exited)
        assertEquals(null, viewModel.installUi.dialog)
    }

    @Test
    fun `重试编程环境或APT源阶段回到对应阶段`() {
        viewModel.installUi.failedFrom = InstallPhase.ENV_BUNDLE
        viewModel.onRetryInstall()
        assertEquals(InstallPhase.ENV_BUNDLE, viewModel.installUi.phase)

        viewModel.installUi.failedFrom = InstallPhase.APT_SOURCE
        viewModel.onRetryInstall()
        assertEquals(InstallPhase.APT_SOURCE, viewModel.installUi.phase)

        viewModel.installUi.failedFrom = InstallPhase.BACKUP
        viewModel.onRetryInstall()
        assertEquals(InstallPhase.SOURCE, viewModel.installUi.phase)
    }

    @Test
    fun `编程环境默认勾选node与python并推荐opencode`() {
        assertEquals("opencode", viewModel.installUi.pickedAgent)
        assertTrue(viewModel.installUi.nodeEnabled)
        assertTrue(viewModel.installUi.pythonEnabled)
    }

    @Test
    fun `选中npm类智能体强制勾选node且不可取消`() {
        // 用户先取消 node（默认选中的 opencode 不依赖 node）
        viewModel.onToggleNode()
        assertFalse(viewModel.installUi.nodeEnabled)

        viewModel.onPickAgent("claude")
        assertEquals("claude", viewModel.installUi.pickedAgent)
        assertTrue(viewModel.installUi.nodeEnabled)

        // npm 类智能体选中期间取消 node 应被忽略
        viewModel.onToggleNode()
        assertTrue(viewModel.installUi.nodeEnabled)
    }

    @Test
    fun `切回curl类智能体恢复node原选择`() {
        viewModel.onToggleNode()
        assertFalse(viewModel.installUi.nodeEnabled)

        viewModel.onPickAgent("claude")
        assertTrue(viewModel.installUi.nodeEnabled)

        viewModel.onPickAgent("opencode")
        assertFalse(viewModel.installUi.nodeEnabled)
    }

    @Test
    fun `取消选择智能体不改变node偏好`() {
        viewModel.onToggleNode()
        viewModel.onPickAgent("codex")
        assertTrue(viewModel.installUi.nodeEnabled)

        viewModel.onPickAgent(null)
        assertEquals(null, viewModel.installUi.pickedAgent)
        assertFalse(viewModel.installUi.nodeEnabled)
    }

    @Test
    fun `可切换python勾选`() {
        viewModel.onTogglePython()
        assertFalse(viewModel.installUi.pythonEnabled)
        viewModel.onTogglePython()
        assertTrue(viewModel.installUi.pythonEnabled)
    }

    @Test
    fun `跳过编程环境直接进入项目台`() {
        var done = 0
        viewModel.onSetupDone = { done++ }

        viewModel.onSkipEnvBundle()

        await { done == 1 }
        assertEquals(1, done)
    }

    @Test
    fun `完成引导后编程环境选择重置为默认`() {
        viewModel.onTogglePython()
        viewModel.onPickAgent("claude")
        viewModel.onSkipEnvBundle()

        assertEquals("opencode", viewModel.installUi.pickedAgent)
        assertTrue(viewModel.installUi.nodeEnabled)
        assertTrue(viewModel.installUi.pythonEnabled)
    }

    @Test
    fun `继续权限进入APT源阶段`() {
        viewModel.onContinuePermissions()
        assertEquals(InstallPhase.APT_SOURCE, viewModel.installUi.phase)
    }

    // ---------------- 测试替身 ----------------

    /** 记录调用顺序的 fake repository；记录安装脚本与触发失败。 */
    private class FakeRepository(
        context: Context,
    ) : OnboardingRepository(context) {
        val queue = ConcurrentLinkedQueue<String>()
        var installToolsError: Exception? = null
        var installEnvError: Exception? = null

        fun reset() = queue.clear()

        fun calls(): List<String> = ArrayList(queue)

        fun scripts(): List<String> = queue.filter { it.startsWith("installEnv:") }.map { it.removePrefix("installEnv:") }

        override fun installTools(
            script: String,
            timeoutMs: Long,
            onLine: Consumer<String>,
        ): String {
            queue.add("installTools")
            installToolsError?.let { throw it }
            return ""
        }

        override fun installEnv(
            script: String,
            timeoutMs: Long,
            onLine: Consumer<String>,
        ): String {
            queue.add("installEnv:" + script)
            installEnvError?.let { throw it }
            return ""
        }
    }
}
