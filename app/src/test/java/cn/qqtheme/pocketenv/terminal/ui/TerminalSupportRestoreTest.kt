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
package cn.qqtheme.pocketenv.terminal.ui

import android.view.KeyEvent
import cn.qqtheme.pocketenv.shared.ui.TerminalSupport
import org.junit.Assert.assertEquals
import org.junit.Test

/** TerminalSupport 单测：restoreSessionIndex 返回终端时保留当前会话；extraKeyKeyCode 符号标签映射。 */
class TerminalSupportRestoreTest {
    @Test
    fun `符号标签映射到对应keyCode`() {
        assertEquals(KeyEvent.KEYCODE_ESCAPE, TerminalSupport.extraKeyKeyCode("ESC"))
        assertEquals(KeyEvent.KEYCODE_ENTER, TerminalSupport.extraKeyKeyCode("⏎"))
        assertEquals(KeyEvent.KEYCODE_DEL, TerminalSupport.extraKeyKeyCode("⌫"))
        assertEquals(KeyEvent.KEYCODE_FORWARD_DEL, TerminalSupport.extraKeyKeyCode("⌦"))
        assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, TerminalSupport.extraKeyKeyCode("←"))
        assertEquals(KeyEvent.KEYCODE_MOVE_END, TerminalSupport.extraKeyKeyCode("END"))
    }

    @Test
    fun `直接输入字符的标签不走keyCode映射`() {
        assertEquals(-1, TerminalSupport.extraKeyKeyCode("/"))
        assertEquals(-1, TerminalSupport.extraKeyKeyCode("-"))
        assertEquals(-1, TerminalSupport.extraKeyKeyCode("SIGINT"))
    }

    @Test
    fun `无会话返回负一`() {
        assertEquals(-1, TerminalSupport.restoreSessionIndex(0, 0))
        assertEquals(-1, TerminalSupport.restoreSessionIndex(0, -1))
    }

    @Test
    fun `当前会话仍在列表时沿用其下标`() {
        assertEquals(1, TerminalSupport.restoreSessionIndex(3, 1))
        assertEquals(0, TerminalSupport.restoreSessionIndex(3, 0))
    }

    @Test
    fun `当前会话已不在列表时回退最后一个`() {
        assertEquals(2, TerminalSupport.restoreSessionIndex(3, -1))
    }

    @Test
    fun `越界下标回退最后一个`() {
        assertEquals(2, TerminalSupport.restoreSessionIndex(3, 5))
    }
}
