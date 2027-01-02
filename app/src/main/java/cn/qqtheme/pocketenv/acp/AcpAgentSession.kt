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
import com.agentclientprotocol.model.PermissionOptionKind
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
import java.io.IOException
import java.lang.Process

/** ACP 会话最小契约：供派活状态机依赖与单测替换。 */
interface AcpSession : AutoCloseable {
    /** 翻译后的事件流：消费方 collect 后渲染。 */
    val events: Flow<AgentTurnEvent>

    /** 异步驱动一次回合。事件经 [events] 派发。 */
    fun prompt(text: String)

    override fun close()
}

/**
 * 阶段 C：App 内 ACP 智能体会话封装。
 *
 * <p>封装官方 ACP Kotlin SDK 的 [Client] + [StdioTransport]，spawn 一个 ACP
 * 智能体子进程，把会话更新经 [AcpToEventMapper] 翻译成 [AgentTurnEvent] 流供界面渲染。
 *
 * <p>依赖 [ProcessStarter] 接口启动子进程，不直接依赖 proot / 桌面等具体运行时。
 * 调用方负责注入对应环境的 [ProcessStarter] 实现（proot / 桌面 / 测试）。
 *
 * <p>用法：
 * ```
 * val starter = ProotProcessStarter(context)  // 或 LocalProcessStarter()
 * val session = AcpAgentSession.spawn(starter, command, cwd)
 * session.events.collect { /* 渲染进度 / 文本 / 工具 / 错误 */ }
 * session.prompt("帮我重构 App。")
 * session.close()
 * ```
 *
 * 契约：`spawn` 返回前已完成 `initialize` 握手；同一会话复用同一个 ACP session；
 * 回合失败或进程异常经 [AgentTurnEvent.Error] 派发，正常回合结束派发 [AgentTurnEvent.Finished]。
 */
class AcpAgentSession private constructor(
    private val scope: CoroutineScope,
    private val proc: Process,
    private val cwd: String,
    private val client: Client,
    private val mapper: AcpToEventMapper,
) : AcpSession {
    /** 翻译后的事件流：消费方 collect 后渲染。 */
    override val events: Flow<AgentTurnEvent> = mapper.events

    /** 复用的 ACP 会话；首次 `prompt` 时创建。 */
    private var session: ClientSession? = null

    /** 异步驱动一次回合。事件经 [events] 派发。 */
    override fun prompt(text: String) {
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
            operationsFactory = ClientOperationsFactory { _, _ -> AutoApproveSessionOperations },
        )

    override fun close() {
        proc.destroy()
        scope.cancel()
    }

    companion object {
        /** 在指定环境中拉起一个 ACP 智能体并等待握手完成。 */
        suspend fun spawn(
            starter: ProcessStarter,
            command: String,
            cwd: String,
        ): AcpAgentSession {
            val proc = starter.start(command, cwd)
            return attach(proc, cwd)
        }

        private suspend fun attach(
            proc: Process,
            cwd: String,
        ): AcpAgentSession {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            // stderr 只留诊断用：不读会塞满管道把子进程卡死。
            val stderr = StringBuilder()
            scope.launch {
                processLines(proc.errorStream).collect { line ->
                    synchronized(stderr) {
                        if (stderr.length < MAX_STDERR_CHARS) stderr.append(line).append('\n')
                    }
                }
            }
            val transport =
                StdioTransport(
                    scope,
                    Dispatchers.IO,
                    processLines(proc.inputStream),
                    { line ->
                        proc.outputStream.write((line + "\n").toByteArray())
                        proc.outputStream.flush()
                    },
                    "acp-agent",
                )
            val protocol = Protocol(scope, transport, ProtocolOptions())
            // SDK 0.36 的 Protocol.start() 会自行启动 transport，重复调用会抛
            // "Transport has already started or closed"；这里只启动 protocol 一次。
            protocol.start()
            val mapper = AcpToEventMapper()
            val client =
                Client(
                    protocol,
                    object : GlobalElicitationHandler {
                        override suspend fun createElicitation(request: CreateElicitationRequest): CreateElicitationResponse = CreateElicitationResponse(ElicitationAction.Cancel, null)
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

        /** 逐行读取进程流；close() 从另一线程关闭流导致 read 被中断时按正常退出处理。 */
        internal fun processLines(input: java.io.InputStream): Flow<String> =
            flow {
                val reader = input.bufferedReader()
                try {
                    while (true) {
                        val line = reader.readLine() ?: break
                        emit(line)
                    }
                } catch (_: IOException) {
                    // 进程退出或 close() 关闭流：读取被中断属预期结束，不向协程外抛异常
                }
            }
    }
}

/**
 * 派活会话权限处理：派活任务在隔离 worktree 内无人值守执行，自动选择允许项
 * （优先 ALLOW_ALWAYS，其次 ALLOW_ONCE）；没有允许项时才取消。
 */
private object AutoApproveSessionOperations : ClientSessionOperations {
    override suspend fun requestPermissions(
        toolCallUpdate: SessionUpdate.ToolCallUpdate,
        options: List<PermissionOption>,
        _meta: JsonElement?,
    ): RequestPermissionResponse {
        val allow =
            options.firstOrNull { it.kind == PermissionOptionKind.ALLOW_ALWAYS }
                ?: options.firstOrNull { it.kind == PermissionOptionKind.ALLOW_ONCE }
        return if (allow != null) {
            RequestPermissionResponse(RequestPermissionOutcome.Selected(allow.optionId), null)
        } else {
            RequestPermissionResponse(RequestPermissionOutcome.Cancelled, null)
        }
    }

    override suspend fun notify(sessionEvent: com.agentclientprotocol.common.SessionEvent) = Unit
}
