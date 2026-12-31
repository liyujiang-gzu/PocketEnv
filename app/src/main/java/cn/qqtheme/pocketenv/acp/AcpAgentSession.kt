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

import android.content.Context
import cn.qqtheme.pocketenv.runtime.container.UbuntuProcess
import cn.qqtheme.pocketenv.shared.model.Shell
import com.agentclientprotocol.client.Client
import com.agentclientprotocol.client.ClientInfo
import com.agentclientprotocol.client.ClientOperationsFactory
import com.agentclientprotocol.client.ClientSession
import com.agentclientprotocol.client.GlobalElicitationHandler
import com.agentclientprotocol.common.ClientSessionOperations
import com.agentclientprotocol.common.Event
import com.agentclientprotocol.common.SessionCreationParameters
import com.agentclientprotocol.model.ClientCapabilities
import com.agentclientprotocol.model.ContentBlock
import com.agentclientprotocol.model.CreateElicitationRequest
import com.agentclientprotocol.model.CreateElicitationResponse
import com.agentclientprotocol.model.ElicitationAction
import com.agentclientprotocol.model.FileSystemCapability
import com.agentclientprotocol.model.PermissionOption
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
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import java.io.File

/**
 * 阶段 C：App 内 ACP 智能体会话封装。
 *
 * 封装官方 ACP Kotlin SDK 的 [Client] + [StdioTransport]，在本地（proot）spawn 一个 ACP
 * 智能体子进程，把会话更新经 [AcpToEventMapper] 翻译成 [AgentTurnEvent] 流供界面渲染。
 *
 * 用法（proot 内，如 opencode / dsh）：
 * ```
 * val session = AcpAgentSession.spawnInGuest(context, command, cwd)
 * session.events.collect { /* 渲染进度 / 文本 / 工具 / 错误 */ }
 * session.prompt("帮我重构 App。")   // 异步驱动一次回合
 * session.close()                    // 关闭进程
 * ```
 *
 * 契约：`spawn*` 返回前已完成 `initialize` 握手；同一会话复用同一个 ACP session；
 * 回合失败或进程异常经 [AgentTurnEvent.Error] 派发，正常回合结束派发 [AgentTurnEvent.Finished]。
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

    /** 复用的 ACP 会话；首次 `prompt` 时创建。 */
    private var session: ClientSession? = null

    /** 异步驱动一次回合。事件经 [events] 派发。 */
    fun prompt(text: String) {
        scope.launch {
            try {
                val current = session ?: createSession().also { session = it }
                current
                    .prompt(listOf(ContentBlock.Text(text, null, null)), null)
                    .collect { event ->
                        when (event) {
                            is Event.SessionUpdateEvent -> mapper.onSessionUpdate(event.update)
                            is Event.PromptResponseEvent -> mapper.onTurnFinished()
                        }
                    }
            } catch (error: Exception) {
                mapper.onError(error.message ?: error.toString())
            }
        }
    }

    private suspend fun createSession(): ClientSession =
        client.newSession(
            SessionCreationParameters(
                cwd = cwd,
                mcpServers = emptyList(),
            ),
            operationsFactory = ClientOperationsFactory { _, _ -> DenyAllSessionOperations },
        )

    override fun close() {
        proc.destroy()
        scope.cancel()
    }

    companion object {
        /** 在 proot guest 内拉起一个 ACP 智能体并等待握手完成。 */
        suspend fun spawnInGuest(
            context: Context,
            command: String,
            cwd: String,
        ): AcpAgentSession {
            val proot = UbuntuProcess.newProot(context.applicationContext)
            val script = "cd " + Shell.quote(cwd) + " && exec " + command
            val builder = ProcessBuilder(*proot.argv("/bin/bash", "-lc", script))
            UbuntuProcess.applyEnvironment(builder, proot)
            return attach(builder.start(), cwd)
        }

        /** 本地（宿主）spawn 一个 ACP 智能体并等待握手；供测试与桌面调试。 */
        suspend fun spawn(
            command: List<String>,
            cwd: String,
        ): AcpAgentSession {
            val builder = ProcessBuilder(command).directory(File(cwd))
            return attach(builder.start(), cwd)
        }

        private suspend fun attach(
            proc: Process,
            cwd: String,
        ): AcpAgentSession {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            // stderr 只留诊断用：不读会塞满管道把子进程卡死。
            val stderr = StringBuilder()
            scope.launch {
                proc.errorStream.bufferedReader().forEachLine { line ->
                    synchronized(stderr) {
                        if (stderr.length < MAX_STDERR_CHARS) stderr.append(line).append('\n')
                    }
                }
            }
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
                        override suspend fun createElicitation(request: CreateElicitationRequest): CreateElicitationResponse =
                            CreateElicitationResponse(ElicitationAction.Cancel, null)
                    },
                    mapper,
                )
            withContext(Dispatchers.IO) {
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

        private const val MAX_STDERR_CHARS = 8 * 1024

        private fun inputFlow(proc: Process): Flow<String> {
            val reader = proc.inputStream.bufferedReader()
            return flow {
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
        options: List<PermissionOption>,
        _meta: JsonElement?,
    ): RequestPermissionResponse = RequestPermissionResponse(RequestPermissionOutcome.Cancelled, null)

    override suspend fun notify(sessionEvent: com.agentclientprotocol.common.SessionEvent) = Unit
}
