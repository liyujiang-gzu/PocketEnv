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
package cn.qqtheme.pocketenv.terminal.repository

import com.termux.terminal.TerminalSession
import cn.qqtheme.pocketenv.terminal.repository.CommandExecutor.CommandSink
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`

/** CommandExecutor 分支：当前会话运行/退出、新建失败。 */
class CommandExecutorTest {
    @Test
    fun `当前会话运行则写入当前会话`() {
        val current = mock(TerminalSession::class.java)
        `when`(current.isRunning).thenReturn(true)
        val sink = mock(CommandSink::class.java)
        val executor = CommandExecutor({ current }, { failCreate() }, sink)

        assertTrue(executor.execute("ls"))
        verify(sink).write(current, "ls")
    }

    @Test
    fun `无当前会话则新建并写入新会话`() {
        val created = mock(TerminalSession::class.java)
        val sink = mock(CommandSink::class.java)
        val executor = CommandExecutor({ null }, { created }, sink)

        assertTrue(executor.execute("cd ~/work/PocketEnv"))
        verify(sink).write(created, "cd ~/work/PocketEnv")
    }

    @Test
    fun `当前会话已退出则新建并写入新会话`() {
        val exited = mock(TerminalSession::class.java)
        `when`(exited.isRunning).thenReturn(false)
        val created = mock(TerminalSession::class.java)
        val sink = mock(CommandSink::class.java)
        val executor = CommandExecutor({ exited }, { created }, sink)

        assertTrue(executor.execute("make"))
        verify(sink).write(created, "make")
    }

    @Test
    fun `新建失败则不写入并返回 false`() {
        val sink = mock(CommandSink::class.java)
        val executor = CommandExecutor({ null }, { null }, sink)

        assertFalse(executor.execute("ls"))
        verifyNoInteractions(sink)
    }

    /** 不应走到新建：当前会话已运行。 */
    private fun failCreate(): TerminalSession = throw AssertionError("当前会话运行中不应新建会话")
}
