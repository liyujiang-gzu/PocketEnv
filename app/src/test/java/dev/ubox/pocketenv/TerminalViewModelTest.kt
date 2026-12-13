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

import dev.ubox.pocketenv.terminal.ui.TerminalViewModel
import dev.ubox.pocketenv.shared.state.DialogState
import dev.ubox.pocketenv.terminal.repository.CommandStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** TerminalViewModel 的快捷命令 dialog 组装契约。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TerminalViewModelTest {
    private val app = RuntimeEnvironment.getApplication()
    private val viewModel = TerminalViewModel(app)

    // 各用例只断言同步的 ui.commands（addCommand 同步更新后再异步落盘），无需等待 DataStore。
    // DataStore 读写已在 Prefs 层固定到 IO 调度器，主线程发起也不会占住写槽。
    @Before
    fun bindStore() {
        viewModel.bind(CommandStore(app))
    }

    @Test
    fun `promptCommand 组装命令输入弹窗且确认后调用 onOk`() {
        var saved: String? = null
        viewModel.promptCommand(app.getString(R.string.terminal_new_command), "") { saved = it }
        val dialog = viewModel.ui.dialog as DialogState.Input
        dialog.onConfirm.accept("  echo hi  ")
        assertEquals("应把修剪后的命令交给 onOk", "echo hi", saved)
        assertNull("确认后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `promptCommand 编辑时预填原命令且确认回传修剪值`() {
        var updated: String? = null
        viewModel.promptCommand(app.getString(R.string.terminal_edit_command), "echo b") { updated = it }
        val dialog = viewModel.ui.dialog as DialogState.Input
        assertEquals("编辑弹窗应预填原命令（防新建/编辑接线错位）", "echo b", dialog.initial)
        dialog.onConfirm.accept("  ls -l  ")
        assertEquals("编辑确认应回传修剪值", "ls -l", updated)
        assertNull("确认后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `promptCommand 空输入忽略不保存但关闭弹窗`() {
        var saved: String? = null
        viewModel.promptCommand(app.getString(R.string.terminal_new_command), "") { saved = it }
        val dialog = viewModel.ui.dialog as DialogState.Input
        dialog.onConfirm.accept("   ")
        assertNull("空输入不应保存", saved)
        assertNull("空输入应关闭弹窗（复刻原 Activity：先 dismiss 再校验）", viewModel.ui.dialog)
    }

    @Test
    fun `confirmDeleteCommand 确认后删除命令`() {
        viewModel.addCommand("echo a")
        viewModel.addCommand("echo b")
        viewModel.confirmDeleteCommand(1)
        val dialog = viewModel.ui.dialog as DialogState.Confirm
        dialog.onConfirm.run()
        assertEquals("确认后应删除 index=1", listOf("echo a"), viewModel.commands())
        assertNull("删除后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `confirmDeleteCommand 取消不删除`() {
        viewModel.addCommand("echo a")
        viewModel.addCommand("echo b")
        viewModel.confirmDeleteCommand(0)
        val dialog = viewModel.ui.dialog as DialogState.Confirm
        dialog.onDismiss.run()
        assertEquals("取消后命令列表不变", listOf("echo a", "echo b"), viewModel.commands())
        assertNull("取消后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `confirmDeleteCommand 负数与末尾越界均不弹窗`() {
        viewModel.addCommand("echo a")
        viewModel.confirmDeleteCommand(-1)
        assertNull("负数下标不应弹窗", viewModel.ui.dialog)
        viewModel.confirmDeleteCommand(viewModel.commands().size)
        assertNull("末尾越界（== size）不应弹窗", viewModel.ui.dialog)
        assertEquals("越界不应改动列表", listOf("echo a"), viewModel.commands())
    }
}
