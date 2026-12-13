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

import android.content.Context
import dev.ubox.pocketenv.terminal.ui.TerminalActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 会话显示名格式：无标题文字「会话N」，有标题文字「N. 名称 · 标题」。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionLabelTest {
    private fun ctx(): Context = RuntimeEnvironment.getApplication()

    @Test
    fun `默认会话无标题显示会话编号`() {
        assertEquals(
            ctx().getString(R.string.terminal_session_unnamed, 1),
            TerminalActivity.sessionLabel(ctx(), 1, null, null),
        )
    }

    @Test
    fun `默认会话有标题只显示编号和标题`() {
        assertEquals("2. bash", TerminalActivity.sessionLabel(ctx(), 2, null, "bash"))
    }

    @Test
    fun `自定义名称无标题显示编号和名称`() {
        assertEquals("3. 安装 curl", TerminalActivity.sessionLabel(ctx(), 3, "安装 curl", null))
    }

    @Test
    fun `自定义名称有标题显示编号名称和标题`() {
        assertEquals("3. 安装 curl · bash", TerminalActivity.sessionLabel(ctx(), 3, "安装 curl", "bash"))
    }

    @Test
    fun `空标题视为无标题`() {
        assertEquals(
            ctx().getString(R.string.terminal_session_unnamed, 4),
            TerminalActivity.sessionLabel(ctx(), 4, null, ""),
        )
    }

    @Test
    fun `自定义名称配空标题只显示名称`() {
        assertEquals("5. 卸载 vim", TerminalActivity.sessionLabel(ctx(), 5, "卸载 vim", ""))
    }
}
