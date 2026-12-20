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

import cn.qqtheme.pocketenv.shared.ui.TerminalSupport
import org.junit.Assert.assertEquals
import org.junit.Test

/** TerminalSupport.restoreSessionIndex 单测：返回终端时优先保留离开前的当前会话。 */
class TerminalSupportRestoreTest {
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
