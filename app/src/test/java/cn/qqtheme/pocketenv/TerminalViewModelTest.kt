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
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.terminal.repository.CommandStore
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

/** TerminalViewModel 的单向数据流契约：状态不可变、事件驱动副作用。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TerminalViewModelTest {
    private val app = RuntimeEnvironment.getApplication()
    private val viewModel = TerminalViewModel(app)

    // 各用例只断言同步的 ui.commands（addCommand 同步更新后再异步落盘），无需等待 DataStore。
    // DataStore 读写已在 Prefs 层固定到 IO 调度器，主线程发起也不会占住写槽。
    // 跨用例共享同一 DataStore 文件，先清空避免上一条用例的命令混入本用例断言；
    // bind 触发的载入是异步的，其晚到回写由 ViewModel 的变更代数护栏丢弃。
    @Before
    fun bindStore() =
        runBlocking {
            CommandStore(app).clear()
            viewModel.bind(CommandStore(app))
        }

    /** 载入晚于本地变更时不得回写旧快照（CI 曾偶发覆盖，见 2026-12-15 流水线失败）。 */
    @Test
    fun `初始载入晚于本地变更时不覆盖已加命令`() =
        runBlocking {
            CommandStore(app).save(listOf("old"))
            viewModel.bind(CommandStore(app))
            viewModel.addCommand("new")

            // 给在途载入足够机会回写；有护栏时它必须被丢弃
            val looper = Shadows.shadowOf(Looper.getMainLooper())
            val deadline = System.currentTimeMillis() + 1_000
            while (System.currentTimeMillis() < deadline) {
                looper.idle()
                Thread.sleep(5)
            }
            assertEquals("晚到的载入不得覆盖本地新增命令", listOf("new"), viewModel.commands())
        }

    @Test
    fun `promptNewCommand 组装命令输入弹窗且 InputSubmitted 后保存`() =
        runBlocking {
            viewModel.promptNewCommand()
            val dialog = viewModel.ui.value.dialog as DialogState.Input
            assertEquals("新建弹窗标题应为新建", app.getString(R.string.terminal_new_command), dialog.title)
            assertEquals("新建弹窗初始值为空", "", dialog.initial)

            viewModel.onDialogEvent(DialogEvent.InputSubmitted("  echo hi  "))
            // 事件处理在同一协程上下文同步完成（内部用 viewModelScope.launch，测试用 runBlocking 等待）
            assertEquals("应保存修剪后的命令", listOf("echo hi"), viewModel.commands())
            assertNull("确认后弹窗应关闭", viewModel.ui.value.dialog)
        }

    @Test
    fun `promptEditCommand 组装编辑弹窗预填原命令且 InputSubmitted 后更新`() =
        runBlocking {
            viewModel.addCommand("echo original")
            viewModel.promptEditCommand(0)
            val dialog = viewModel.ui.value.dialog as DialogState.Input
            assertEquals("编辑弹窗标题应为编辑", app.getString(R.string.terminal_edit_command), dialog.title)
            assertEquals("编辑弹窗应预填原命令", "echo original", dialog.initial)

            viewModel.onDialogEvent(DialogEvent.InputSubmitted("  ls -l  "))
            assertEquals("应更新为修剪后的命令", listOf("ls -l"), viewModel.commands())
            assertNull("确认后弹窗应关闭", viewModel.ui.value.dialog)
        }

    @Test
    fun `promptNewCommand 空输入忽略不保存且关闭弹窗`() =
        runBlocking {
            viewModel.promptNewCommand()
            viewModel.onDialogEvent(DialogEvent.InputSubmitted("   "))
            assertEquals("空输入不应保存任何命令", emptyList<String>(), viewModel.commands())
            assertNull("空输入应关闭弹窗（先关闭再校验）", viewModel.ui.value.dialog)
        }

    @Test
    fun `confirmDeleteCommand 确认后删除命令`() =
        runBlocking {
            viewModel.addCommand("echo a")
            viewModel.addCommand("echo b")
            viewModel.confirmDeleteCommand(1)
            val dialog = viewModel.ui.value.dialog as DialogState.Confirm
            assertEquals("确认弹窗消息应为待删命令", "echo b", dialog.message)

            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            assertEquals("确认后应删除 index=1", listOf("echo a"), viewModel.commands())
            assertNull("删除后弹窗应关闭", viewModel.ui.value.dialog)
        }

    @Test
    fun `confirmDeleteCommand Dismiss 取消不删除`() =
        runBlocking {
            viewModel.addCommand("echo a")
            viewModel.addCommand("echo b")
            viewModel.confirmDeleteCommand(0)

            viewModel.onDialogEvent(DialogEvent.Dismiss)
            assertEquals("取消后命令列表不变", listOf("echo a", "echo b"), viewModel.commands())
            assertNull("取消后弹窗应关闭", viewModel.ui.value.dialog)
        }

    @Test
    fun `confirmDeleteCommand 负数与末尾越界均不弹窗`() =
        runBlocking {
            viewModel.addCommand("echo a")
            viewModel.confirmDeleteCommand(-1)
            assertNull("负数下标不应弹窗", viewModel.ui.value.dialog)
            viewModel.confirmDeleteCommand(viewModel.commands().size)
            assertNull("末尾越界（== size）不应弹窗", viewModel.ui.value.dialog)
            assertEquals("越界不应改动列表", listOf("echo a"), viewModel.commands())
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
}
