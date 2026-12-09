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

import dev.ubox.pocketenv.activity.TerminalViewModel
import dev.ubox.pocketenv.ui.compose.components.DialogState
import dev.ubox.pocketenv.util.CommandStore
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
}
