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
import cn.qqtheme.pocketenv.project.repository.ProjectRepository
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.terminal.ui.TerminalViewModel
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

/** TerminalViewModel 的单向数据流契约：状态不可变、事件驱动副作用。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TerminalViewModelTest {
    private val app = RuntimeEnvironment.getApplication()
    private val viewModel = TerminalViewModel(app)

    @Before
    fun clearSnackbar() {
        SnackbarManager.clearQueue()
    }

    @Test
    fun `终端推送已有远端时直接推送`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitRemoteUrlResult = "https://example.com/repo.git\n"
        viewModel.repository = repo

        viewModel.gitPush("/r")

        await { repo.calls().contains("gitPush") }
        assertEquals(listOf("gitInstalledStatus", "gitRemoteUrl", "gitPush"), repo.calls())
        assertTrue(viewModel.ui.value.dialog is DialogState.Output)
    }

    @Test
    fun `终端推送无远端时弹窗输入地址后添加远端并推送`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitRemoteUrlResult = ""
        viewModel.repository = repo

        viewModel.gitPush("/r")
        await { viewModel.ui.value.dialog is DialogState.Form }

        // 空地址保留弹窗并提示，不发起推送
        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf(" ")))
        assertEquals(listOf("gitInstalledStatus", "gitRemoteUrl"), repo.calls())
        assertTrue("空地址应保留弹窗", viewModel.ui.value.dialog is DialogState.Form)
        assertEquals(app.getString(R.string.project_git_remote_need_url), SnackbarManager.lastMessage?.message)

        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf(" git@github.com:me/repo.git ")))
        await { repo.calls().contains("gitPushToRemote:git@github.com:me/repo.git") }
        assertEquals(
            listOf("gitInstalledStatus", "gitRemoteUrl", "gitPushToRemote:git@github.com:me/repo.git"),
            repo.calls(),
        )
        assertTrue("确认后应进入推送输出弹窗", viewModel.ui.value.dialog is DialogState.Output)
    }

    @Test
    fun `showExitConfirm 产生纯数据退出确认弹窗`() =
        runBlocking {
            viewModel.showExitConfirm()
            val dialog = viewModel.ui.value.dialog as DialogState.Confirm
            assertEquals("退出弹窗标题", app.getString(R.string.terminal_exit_title), dialog.title)
            assertEquals("退出弹窗消息", app.getString(R.string.terminal_exit_message), dialog.message)
            assertEquals("退出弹窗确认文案", app.getString(R.string.terminal_exit), dialog.confirmLabel)
            assertTrue("退出弹窗应为危险样式", dialog.danger)
            assertEquals("退出弹窗取消文案", app.getString(R.string.dialog_cancel), dialog.dismissLabel)

            // ConfirmPressed 由宿主 Controller 收到 TerminalHostEvent.ExitRequested 执行实际退出
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            assertNull("确认后弹窗应关闭（副作用交由宿主）", viewModel.ui.value.dialog)
        }

    @Test
    fun `showRestartConfirm 产生纯数据重启确认弹窗`() =
        runBlocking {
            viewModel.showRestartConfirm()
            val dialog = viewModel.ui.value.dialog as DialogState.Confirm
            assertEquals("重启弹窗标题", app.getString(R.string.terminal_restart_title), dialog.title)
            assertEquals("重启弹窗消息", app.getString(R.string.terminal_restart_message), dialog.message)
            assertEquals("重启弹窗确认文案", app.getString(R.string.terminal_restart), dialog.confirmLabel)
            assertFalse("重启弹窗不应为危险样式", dialog.danger)
            assertTrue("重启弹窗应为警告样式", dialog.warning)
            assertEquals("重启弹窗取消文案", app.getString(R.string.dialog_cancel), dialog.dismissLabel)

            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            assertNull("确认后弹窗应关闭（副作用交由宿主）", viewModel.ui.value.dialog)
        }

    @Test
    fun `confirmStopSession 产生确认弹窗`() =
        runBlocking {
            viewModel.confirmStopSession(2, "1. bash · ~")
            val dialog = viewModel.ui.value.dialog as DialogState.Confirm
            assertTrue("消息包含会话标签", dialog.message.contains("1. bash"))
        }

    @Test
    fun `mutate 状态变更`() =
        runBlocking {
            viewModel.mutate { it.copy(title = "custom title", drawerOpen = true) }
            assertEquals("标题可变更", "custom title", viewModel.ui.value.title)
            assertTrue("抽屉可打开", viewModel.ui.value.drawerOpen)
        }

    private class FakeGitRepository(
        context: android.content.Context,
    ) : ProjectRepository(context) {
        private val queue = ConcurrentLinkedQueue<String>()
        var gitInstalledStatusResult: String = ""
        var gitRemoteUrlResult: String = ""

        fun calls(): List<String> = ArrayList(queue)

        private fun record(
            name: String,
            result: String = "",
        ): String {
            queue.add(name)
            return result
        }

        override fun gitInstalledStatus(): String = record("gitInstalledStatus", gitInstalledStatusResult)

        override fun gitRemoteUrl(dir: String): String = record("gitRemoteUrl", gitRemoteUrlResult)

        override fun gitPush(
            dir: String,
            onLine: Consumer<String>?,
        ): String = record("gitPush")

        override fun gitPushToRemote(
            dir: String,
            url: String,
            onLine: Consumer<String>?,
        ): String = record("gitPushToRemote:$url")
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
