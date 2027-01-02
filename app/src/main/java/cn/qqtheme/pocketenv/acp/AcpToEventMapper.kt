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

import com.agentclientprotocol.client.GlobalSessionUpdateHandler
import com.agentclientprotocol.model.ContentBlock
import com.agentclientprotocol.model.SessionId
import com.agentclientprotocol.model.SessionUpdate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * PADE 语义的智能体回合事件流。由 [AcpToEventMapper] 把 ACP 会话更新与回合结束翻译而来，
 * 供界面渲染进度 / 文本 / 工具调用 / 错误。对应 Python 参考桥 `acp-to-agui` 的 AG-UI 事件。
 *
 * <p>事件随派活任务一起持久化到 SQLite（JSON 列），故需要 kotlinx.serialization 支持。
 */
@Serializable
sealed class AgentTurnEvent {
    /** 智能体思考片段（reasoning）。 */
    @Serializable
    data class Reasoning(
        val content: String,
    ) : AgentTurnEvent()

    /** 智能体文本内容片段（agent_message / agent_message_chunk 的 text）。 */
    @Serializable
    data class Text(
        val content: String,
    ) : AgentTurnEvent()

    /** 工具调用（tool_call / tool_call_update）。 */
    @Serializable
    data class ToolCall(
        val name: String,
        val input: String,
    ) : AgentTurnEvent()

    /** 回合正常结束。 */
    @Serializable
    data object Finished : AgentTurnEvent()

    /** 回合出错。 */
    @Serializable
    data class Error(
        val message: String,
    ) : AgentTurnEvent()
}

/**
 * 把 ACP 智能体的会话更新（[GlobalSessionUpdateHandler]）与回合结束（[PromptResponseEvent]）
 * 翻译成 [AgentTurnEvent] 流。
 *
 * 关键映射（对齐 Python 桥 `acp-to-agui`）：
 * - `agent_thought_chunk` → [AgentTurnEvent.Reasoning]
 * - `agent_message_chunk` / `agent_message` → [AgentTurnEvent.Text]
 * - `tool_call` → [AgentTurnEvent.ToolCall]
 * - 回合结束（prompt 返回 [PromptResponseEvent]，非 V1 的 session/update）→ [AgentTurnEvent.Finished]
 * - 其余（usage / session_info / state / available_commands …）不产生用户可见事件
 */
class AcpToEventMapper : GlobalSessionUpdateHandler {
    private val _events = Channel<AgentTurnEvent>(capacity = Channel.UNLIMITED)

    /** 事件流：消费方 collect 后按 [AgentTurnEvent] 渲染。 */
    val events: Flow<AgentTurnEvent> = _events.receiveAsFlow()

    /** 翻译一条 ACP 会话更新。实现 SDK 回调，供 [GlobalSessionUpdateHandler] 接线。 */
    override suspend fun onUnconnectedSessionUpdate(
        sessionId: SessionId,
        update: SessionUpdate,
        _meta: JsonElement?,
    ): Unit = onSessionUpdate(update)

    /** 翻译一条会话更新（可独立于 SDK 直接调用，便于测试）。 */
    fun onSessionUpdate(update: SessionUpdate) {
        when (update) {
            is SessionUpdate.AgentMessageChunk ->
                update.content?.asText()?.let { _events.trySend(AgentTurnEvent.Text(it)) }
            is SessionUpdate.AgentThoughtChunk ->
                update.content?.asText()?.let { _events.trySend(AgentTurnEvent.Reasoning(it)) }
            is SessionUpdate.ToolCall ->
                _events.trySend(
                    AgentTurnEvent.ToolCall(
                        update.title ?: "tool",
                        update.rawInput?.toString() ?: "",
                    ),
                )
            is SessionUpdate.ToolCallUpdate -> Unit
            else -> Unit
        }
    }

    /** 翻译回合结束（prompt 返回 [Event]，V1 无 turn_end 会话更新，回合结束走这里）。 */
    fun onTurnFinished() {
        _events.trySend(AgentTurnEvent.Finished)
    }

    /** 翻译回合失败/会话异常（进程退出、握手失败、prompt 异常）。 */
    fun onError(message: String) {
        _events.trySend(AgentTurnEvent.Error(message))
    }
}

private fun ContentBlock?.asText(): String? =
    when (this) {
        is ContentBlock.Text -> text
        else -> null
    }
