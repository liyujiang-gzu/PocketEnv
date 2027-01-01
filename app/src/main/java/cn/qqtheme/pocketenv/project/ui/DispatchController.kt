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

import cn.qqtheme.pocketenv.acp.AcpAgentSession
import cn.qqtheme.pocketenv.acp.AcpSession
import cn.qqtheme.pocketenv.acp.AgentTurnEvent
import cn.qqtheme.pocketenv.acp.ProcessStarter
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Toolbox
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 派活控制器：封装 ACP 会话的生命周期与状态机。
 *
 * 状态机：
 * - Idle       ：无活动会话
 * - Spawning   ：正在启动 ACP 会话（握手中）
 * - Running    ：会话运行中，收集事件流
 * - Finished   ：会话正常结束（收到 Finished 事件）
 * - Error      ：会话异常结束（错误/进程异常）
 *
 * 迁移规则：
 * - Idle + start()     -> Spawning -> Running
 * - Running + stop()   -> Idle
 * - Running + Finished -> Finished -> Idle
 * - Running + Error    -> Error -> Idle
 * - Spawning + Error   -> Error -> Idle
 * - 任何状态 + reset() -> Idle
 *
 * 线程安全：所有方法必须在主线程调用；内部用协程跨线程收集事件，状态回写通过 [onStateChange] 回到主线程。
 */
class DispatchController(
    /** 进程启动器（proot / local / test）。 */
    private val processStarter: ProcessStarter,
    /** 协程作用域（通常用 lifecycleScope）。 */
    private val scope: CoroutineScope,
    /** 状态变更回调：由 UI 层实现，把状态同步到 [DispatchUiState]。 */
    private val onStateChange: (DispatchState) -> Unit,
    /** 会话工厂：默认拉起真实 ACP 会话，单测可注入 fake 会话。 */
    private val sessionFactory: suspend (ProcessStarter, String, String) -> AcpSession = { starter, command, cwd ->
        AcpAgentSession.spawn(starter, command, cwd)
    },
) {
    /** 当前状态。 */
    private var state: DispatchState = DispatchState.Idle
        private set(value) {
            field = value
            onStateChange(value)
        }

    /** 当前会话（仅在 Spawning/Running/Finished/Error 时非空）。 */
    private var session: AcpSession? = null

    /** 事件收集协程（仅在 Running 时非空）。 */
    private var collectJob: Job? = null

    /** 当前正在进行的派活上下文（用于错误/完成时携带）。 */
    private var currentContext: DispatchContext? = null

    /** 获取当前状态（供外部查询）。 */
    fun currentState(): DispatchState = state

    /** 是否正在运行（Running 状态）。 */
    fun isRunning(): Boolean = state is DispatchState.Running

    /** 是否处于任意活动状态（Spawning/Running）。 */
    fun isActive(): Boolean = state is DispatchState.Spawning || state is DispatchState.Running

    /**
     * 启动派活。
     *
     * @param project  目标项目
     * @param tool     选中的智能体工具
     * @param command  智能体的 ACP 启动命令
     * @param task     用户输入的任务描述
     * @param dir      项目在 guest 内的绝对路径
     * @return true 表示启动成功，false 表示校验失败或已在运行中
     */
    fun start(
        project: Projects.Project,
        tool: Toolbox.Tool,
        command: String,
        task: String,
        dir: String,
    ): Boolean {
        // 幂等：已在运行中直接返回 false（由调用方决定是否先 stop）
        if (isActive()) return false

        // 校验
        if (task.trim().isEmpty()) return false

        // 保存上下文供后续状态使用
        currentContext = DispatchContext(project, tool, command, task, dir)

        // 切 Spawning
        state = DispatchState.Spawning(project, tool)

        collectJob =
            scope.launch {
                try {
                    // 进程启动/握手可能涉及 guest 文件系统，放 IO 线程避免阻塞主线程
                    val newSession =
                        withContext(Dispatchers.IO) {
                            sessionFactory(processStarter, command, dir)
                        }
                    session = newSession

                    // 本地事件累积，避免在 when 表达式中访问 state.events 导致智能转型失败
                    var events = emptyList<AgentTurnEvent>()

                    // 切 Running
                    state = DispatchState.Running(project, tool, newSession, events)

                    // 会话就绪后再发送初始任务：此时 newSession 已创建，prompt 不会丢
                    newSession.prompt(task)

                    // 收集事件流
                    newSession.events.collect { event ->
                        when (event) {
                            is AgentTurnEvent.Finished -> {
                                // 正常结束：先切 Finished 再回 Idle（让 UI 有机会展示完成态）
                                state = DispatchState.Finished(project, tool, event, events)
                                cleanup()
                                state = DispatchState.Idle
                            }
                            is AgentTurnEvent.Error -> {
                                // 错误结束
                                state = DispatchState.Error(project, tool, event.message, events)
                                cleanup()
                                state = DispatchState.Idle
                            }
                            else -> {
                                // 中间事件：保持 Running，更新事件列表
                                events += event
                                state = DispatchState.Running(project, tool, session!!, events)
                            }
                        }
                    }
                } catch (error: CancellationException) {
                    // 主动 stop/reset 触发的取消不是错误，保持 Idle
                    throw error
                } catch (error: Exception) {
                    // 启动/握手阶段异常
                    val ctx = currentContext ?: return@launch
                    state = DispatchState.Error(ctx.project, ctx.tool, error.message ?: error.toString(), emptyList())
                    cleanup()
                    state = DispatchState.Idle
                }
            }

        return true
    }

    /**
     * 停止当前派活。
     *
     * @return true 表示有会话被停止，false 表示本身无活动会话
     */
    fun stop(): Boolean {
        if (!isActive()) return false
        cleanup()
        state = DispatchState.Idle
        return true
    }

    /** 强制重置到 Idle（用于环境重置、退出等场景）。 */
    fun reset() {
        if (isActive()) {
            cleanup()
        }
        state = DispatchState.Idle
    }

    /** 清理会话与收集协程。 */
    private fun cleanup() {
        collectJob?.cancel()
        collectJob = null
        session?.close()
        session = null
    }

    /** 供测试/调试注入 mock 会话（仅内部测试用）。 */
    internal fun injectSessionForTest(mockSession: AcpSession) {
        session = mockSession
    }

    /** 内部派活上下文，供状态机各状态携带。 */
    private data class DispatchContext(
        val project: Projects.Project,
        val tool: Toolbox.Tool,
        val command: String,
        val task: String,
        val dir: String,
    )
}

/**
 * 派活状态机状态。
 *
 * 设计为 sealed class，保证状态穷尽；每个状态携带渲染所需的最小上下文。
 */
sealed class DispatchState {
    /** 空闲：无活动会话。 */
    object Idle : DispatchState()

    /** 启动中：正在握手/拉起进程。 */
    data class Spawning(
        val project: Projects.Project,
        val tool: Toolbox.Tool,
    ) : DispatchState()

    /** 运行中：会话已建立，正在收集事件流。 */
    data class Running(
        val project: Projects.Project,
        val tool: Toolbox.Tool,
        val session: AcpSession,
        val events: List<AgentTurnEvent> = emptyList(),
    ) : DispatchState()

    /** 正常结束：收到 Finished 事件。 */
    data class Finished(
        val project: Projects.Project,
        val tool: Toolbox.Tool,
        val finishedEvent: AgentTurnEvent.Finished,
        val events: List<AgentTurnEvent> = emptyList(),
    ) : DispatchState()

    /** 错误结束：进程异常、握手失败、收到 Error 事件。 */
    data class Error(
        val project: Projects.Project,
        val tool: Toolbox.Tool,
        val message: String,
        val events: List<AgentTurnEvent> = emptyList(),
    ) : DispatchState()
}
