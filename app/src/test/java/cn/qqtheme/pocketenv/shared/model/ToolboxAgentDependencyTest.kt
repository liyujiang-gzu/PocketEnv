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
package cn.qqtheme.pocketenv.shared.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 编程智能体是否依赖 node：npm 类依赖，curl 类不依赖。 */
class ToolboxAgentDependencyTest {
    private fun agent(id: String): Toolbox.Tool = Toolbox.aiAgents().first { it.id() == id }

    @Test
    fun `npm 类智能体依赖 node`() {
        assertTrue(agent("claude").needsNode())
        assertTrue(agent("codex").needsNode())
        assertTrue(agent("copilot").needsNode())
        assertTrue(agent("kilo").needsNode())
        assertTrue(agent("codebuddy").needsNode())
        assertTrue(agent("dsh").needsNode())
    }

    @Test
    fun `curl 类智能体不依赖 node`() {
        assertFalse(agent("opencode").needsNode())
        assertFalse(agent("qodercn").needsNode())
        assertFalse(agent("qodercli").needsNode())
        assertFalse(agent("qwen").needsNode())
        assertFalse(agent("antigravity").needsNode())
        assertFalse(agent("pi").needsNode())
        assertFalse(agent("grok").needsNode())
        assertFalse(agent("kiro").needsNode())
    }
}
