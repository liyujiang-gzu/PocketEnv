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
package cn.qqtheme.pocketenv.project.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** 运行中智能体匹配：会话名形如「项目 · 智能体标题」，按后缀匹配运行中的智能体。 */
class RunningAgentsTest {
    @Test
    fun `按会话名后缀匹配运行中的智能体标题`() {
        val sessions = listOf("blog · Claude", "app · Codex", "blog · Bash")
        assertEquals(listOf("Claude", "Codex"), matchRunningAgents(sessions, listOf("Claude", "Codex", "Gemini")))
    }

    @Test
    fun `无匹配会话时返回空`() {
        assertEquals(emptyList<String>(), matchRunningAgents(listOf("blog · Bash"), listOf("Claude")))
        assertEquals(emptyList<String>(), matchRunningAgents(emptyList(), listOf("Claude")))
    }

    @Test
    fun `标题前缀不误判为运行中`() {
        // 会话「blog · Claude Code」不应命中标题「Claude」（须整段后缀匹配）
        assertEquals(emptyList<String>(), matchRunningAgents(listOf("blog · Claude Code"), listOf("Claude")))
    }

    @Test
    fun `同标题去重且保持标题顺序`() {
        val sessions = listOf("a · Codex", "b · Claude")
        assertEquals(listOf("Claude", "Codex"), matchRunningAgents(sessions, listOf("Claude", "Codex", "Claude")))
    }
}
