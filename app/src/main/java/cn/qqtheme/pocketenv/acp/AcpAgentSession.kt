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

import com.agentclientprotocol.client.Client
import com.agentclientprotocol.client.ClientInfo
import com.agentclientprotocol.client.ClientOperationsFactory
import com.agentclientprotocol.client.GlobalElicitationHandler
import com.agentclientprotocol.common.ClientSessionOperations
import com.agentclientprotocol.common.SessionCreationParameters
import com.agentclientprotocol.model.ClientCapabilities
import com.agentclientprotocol.model.ContentBlock
import com.agentclientprotocol.model.CreateElicitationResponse
import com.agentclientprotocol.model.ElicitationAction
import com.agentclientprotocol.model.FileSystemCapability
import com.agentclientprotocol.model.RequestPermissionOutcome
import com.agentclientprotocol.model.RequestPermissionResponse
import com.agentclientprotocol.model.SessionUpdate
import com.agentclientprotocol.protocol.Protocol
import com.agentclientprotocol.protocol.ProtocolOptions
import com.agentclientprotocol.transport.StdioTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * 阶段 C：App 内 ACP 智能体会话封装。
 *
 * 封装官方 ACP Kotlin SDK 的 [Client] + [StdioTransport]，在本地（proot）spawn 一个 ACP
 * 智能体子进程，把会话更新经 [AcpToEventMapper] 翻译成 [AgentTurnEvent] 流供界面渲染。
 *
 * 用法（proot 内，如 opencode）：
 * ```
 * val session = AcpAgentSession.spawn(
 *     command = listOf("/data/data/.../opencode", "acp"),
 *     cwd = "/workspace",
 * )
 * session.events.collect { /* 渲染进度 / 文本 / 工具 / 错误 */ }
 * session.prompt("帮我重构 App。")   // 异步驱动一次回合
 * session.close()                    // 关闭进程
 * ```
 *
 * 说明：proot 真机端到端验证留待真机环境；本封装保证 App 侧接线可编译、结构正确。
 */
class AcpAgentSession private constructor(
    private val scope: CoroutineScope,
    private val proc: Process,
    private val cwd: String,
    private val client: Client,
    private val mapper: AcpToEventMapper,
) : AutoCloseable {
    /** 翻译后的事件流：消费方 collect 后渲染。 */
    val events: Flow<AgentTurnEvent> = mapper.events

    /** 异步驱动一次回合。事件经 [events] 流派发。 */
    fun prompt(text: String) {
        scope.launch {
            val session =
                client.newSession(
                    SessionCreationParameters(
                        cwd = cwd,
                        mcpServers = emptyList(),
                    ),
                    operationsFactory = ClientOperationsFactory { _, _ -> DenyAllSessionOperations },
                )
            session
                .prompt(listOf(ContentBlock.Text(text, null, null)), null)
                .collect { /* 事件已由 GlobalSessionUpdateHandler 转发到 mapper */ }
            mapper.onTurnFinished()
        }
    }

    override fun close() {
        proc.destroy()
        scope.cancel()
    }

    companion object {
        /** 本地 spawn 一个 ACP 智能体并返回会话封装。 */
        fun spawn(
            command: List<String>,
            cwd: String,
        ): AcpAgentSession {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val proc = ProcessBuilder(command).directory(java.io.File(cwd)).start()
            val transport =
                StdioTransport(
                    scope,
                    Dispatchers.IO,
                    inputFlow(proc),
                    { line ->
                        proc.outputStream.write((line + "\n").toByteArray())
                        proc.outputStream.flush()
                    },
                    "acp-agent",
                )
            transport.start()
            val protocol = Protocol(scope, transport, ProtocolOptions())
            protocol.start()
            val mapper = AcpToEventMapper()
            val client =
                Client(
                    protocol,
                    object : GlobalElicitationHandler {
                        override suspend fun createElicitation(
                            request: com.agentclientprotocol.model.CreateElicitationRequest,
                        ): CreateElicitationResponse = CreateElicitationResponse(ElicitationAction.Cancel, null)
                    },
                    mapper,
                )
            scope.launch {
                client.initialize(
                    ClientInfo(
                        protocolVersion = 1,
                        capabilities =
                            ClientCapabilities(
                                fs = FileSystemCapability(false, false, null),
                            ),
                    ),
                )
            }
            return AcpAgentSession(scope, proc, cwd, client, mapper)
        }

        private fun inputFlow(proc: Process): kotlinx.coroutines.flow.Flow<String> {
            val reader = proc.inputStream.bufferedReader()
            return kotlinx.coroutines.flow.flow {
                while (true) {
                    val line = reader.readLine() ?: break
                    emit(line)
                }
            }
        }
    }
}

/** 拒绝一切权限请求的最小会话操作实现（App 侧审批 UI 后续替换）。 */
private object DenyAllSessionOperations : ClientSessionOperations {
    override suspend fun requestPermissions(
        toolCallUpdate: SessionUpdate.ToolCallUpdate,
        options: List<com.agentclientprotocol.model.PermissionOption>,
        _meta: kotlinx.serialization.json.JsonElement?,
    ): RequestPermissionResponse = RequestPermissionResponse(RequestPermissionOutcome.Cancelled, null)

    override suspend fun notify(sessionEvent: com.agentclientprotocol.common.SessionEvent) = Unit
}
