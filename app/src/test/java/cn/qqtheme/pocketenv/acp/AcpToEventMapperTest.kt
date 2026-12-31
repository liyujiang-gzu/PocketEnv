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
package cn.qqtheme.pocketenv.acp

import com.agentclientprotocol.model.Annotations
import com.agentclientprotocol.model.ContentBlock
import com.agentclientprotocol.model.MessageId
import com.agentclientprotocol.model.SessionUpdate
import com.agentclientprotocol.model.ToolCallId
import com.agentclientprotocol.model.ToolCallStatus
import com.agentclientprotocol.model.ToolKind
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [AcpToEventMapper] 的单元测试：从长期行为契约出发——ACP 会话更新应稳定翻译成
 * 结构化 [AgentTurnEvent]，供界面渲染；会话无关的更新不产生用户可见事件。
 */
class AcpToEventMapperTest {
    private fun text(content: String): ContentBlock = ContentBlock.Text(content, Annotations(emptyList(), null, null), null)

    private fun collectEvents(block: (AcpToEventMapper) -> Unit): List<AgentTurnEvent> =
        runBlocking {
            val mapper = AcpToEventMapper()
            block(mapper)
            mapper.events.take(1).toList()
        }

    @Test
    fun agentMessageChunk翻译为文本事件() {
        val events = collectEvents { it.onSessionUpdate(SessionUpdate.AgentMessageChunk(text("hello"), MessageId("m1"), null)) }
        assertEquals(listOf(AgentTurnEvent.Text("hello")), events)
    }

    @Test
    fun agentThoughtChunk翻译为思考事件() {
        val events = collectEvents { it.onSessionUpdate(SessionUpdate.AgentThoughtChunk(text("reasoning…"), MessageId("m2"), null)) }
        assertEquals(listOf(AgentTurnEvent.Reasoning("reasoning…")), events)
    }

    @Test
    fun toolCall翻译为工具事件() {
        val events =
            collectEvents {
                it.onSessionUpdate(
                    SessionUpdate.ToolCall(
                        toolCallId = ToolCallId("call_1"),
                        title = "bash",
                        kind = ToolKind.EXECUTE,
                        status = ToolCallStatus.IN_PROGRESS,
                        content = emptyList(),
                        locations = emptyList(),
                        rawInput = null,
                        rawOutput = null,
                        _meta = null,
                    ),
                )
            }
        assertEquals(listOf(AgentTurnEvent.ToolCall("bash", "")), events)
    }

    @Test
    fun promptResponse触发回合结束事件() {
        val events =
            collectEvents {
                it.onTurnFinished()
            }
        assertEquals(listOf(AgentTurnEvent.Finished), events)
    }
}
