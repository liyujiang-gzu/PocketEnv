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

import cn.qqtheme.pocketenv.acp.AcpSession
import cn.qqtheme.pocketenv.acp.AgentTurnEvent
import cn.qqtheme.pocketenv.acp.ProcessStarter
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Toolbox
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 派活状态机契约：会话就绪后发送任务，并把事件与结束态回传。 */
class DispatchControllerTest {
    private class FakeSession : AcpSession {
        private val channel = Channel<AgentTurnEvent>(Channel.UNLIMITED)
        override val events: Flow<AgentTurnEvent> = channel.receiveAsFlow()
        val prompts = ArrayList<String>()
        var closed = false

        override fun prompt(text: String) {
            prompts.add(text)
            channel.trySend(AgentTurnEvent.Text("正在处理"))
            channel.trySend(AgentTurnEvent.Finished)
        }

        override fun close() {
            closed = true
            channel.close()
        }
    }

    @Test
    fun `启动后发送任务并收集事件直到结束`() =
        runBlocking {
            val session = FakeSession()
            val states = ArrayList<DispatchState>()
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            var factoryCalls = 0
            val starter =
                object : ProcessStarter {
                    override fun start(
                        command: String,
                        cwd: String,
                    ): Process = error("测试不应启动真实进程")
                }
            val controller =
                DispatchController(
                    processStarter = starter,
                    scope = scope,
                    onStateChange = { states.add(it) },
                    sessionFactory = { _, _, _ ->
                        factoryCalls++
                        session
                    },
                )
            try {
                val started =
                    controller.start(
                        project = Projects.Project("demo", "Git 仓库"),
                        tool = Toolbox.require("opencode"),
                        command = "opencode acp",
                        task = "修复登录限流",
                        dir = "/tmp/worktree",
                    )
                assertTrue("应启动成功", started)

                withTimeout(3_000) {
                    while (states.lastOrNull() !is DispatchState.Idle) delay(10)
                }
                assertEquals("任务应在会话创建后发送", listOf("修复登录限流"), session.prompts)
                assertEquals(1, factoryCalls)
                assertTrue("应进入 Running 状态", states.any { it is DispatchState.Running })
                assertTrue("应进入 Finished 状态", states.any { it is DispatchState.Finished })
                assertTrue("会话结束后应关闭", session.closed)
            } finally {
                scope.cancel()
            }
        }
}
