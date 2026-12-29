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
package cn.qqtheme.pocketenv.terminal.ui

import cn.qqtheme.pocketenv.host.TerminalRoute
import cn.qqtheme.pocketenv.shared.model.LaunchAction
import org.junit.Assert.assertEquals
import org.junit.Test

/** 终端会话路由状态机：各 pending 状态的优先级与一次性消费语义。 */
class TerminalSessionRouterTest {
    private val sessions =
        listOf(
            SessionSnapshot(name = "shell", running = true),
            SessionSnapshot(name = "build", running = true),
            SessionSnapshot(name = "stopped", running = false),
        )

    @Test
    fun `新建会话意图优先于命令与指定下标并清空其他待处理路由`() {
        val router =
            TerminalSessionRouter().apply {
                onRoute(
                    TerminalRoute(newSession = true, session = 1, command = "echo hi", name = "build"),
                    fresh = true,
                )
            }
        assertEquals(SessionRouteDecision.CreateDefault, router.onConnected(sessions, previousIndex = 0))
        // 一次性消费：再次连接按默认恢复逻辑附加离开前会话
        assertEquals(SessionRouteDecision.Attach(0), router.onConnected(sessions, previousIndex = 0))
    }

    @Test
    fun `指定会话下标有效时附加该会话并消费`() {
        val router =
            TerminalSessionRouter().apply {
                onRoute(TerminalRoute(session = 2), fresh = true)
            }
        assertEquals(SessionRouteDecision.Attach(2), router.onConnected(sessions, previousIndex = 0))
        assertEquals(SessionRouteDecision.Attach(0), router.onConnected(sessions, previousIndex = 0))
    }

    @Test
    fun `指定会话下标无效时回退到待处理命令`() {
        val router =
            TerminalSessionRouter().apply {
                onRoute(TerminalRoute(session = 9, command = "make", name = "build"), fresh = true)
            }
        assertEquals(
            SessionRouteDecision.Reuse(1, dir = null, action = LaunchAction.NONE),
            router.onConnected(sessions, previousIndex = 0),
        )
    }

    @Test
    fun `一次性命令同名运行中会话复用并记录目录与安装动作`() {
        val router =
            TerminalSessionRouter().apply {
                onRoute(
                    TerminalRoute(
                        command = "make dist",
                        name = "build",
                        dir = "/work/app",
                        action = LaunchAction.INSTALL_APK,
                    ),
                    fresh = true,
                )
            }
        assertEquals(
            SessionRouteDecision.Reuse(1, dir = "/work/app", action = LaunchAction.INSTALL_APK),
            router.onConnected(sessions, previousIndex = 0),
        )
    }

    @Test
    fun `一次性命令同名会话未运行时新建命令会话`() {
        val router =
            TerminalSessionRouter().apply {
                onRoute(
                    TerminalRoute(
                        command = "make",
                        name = "stopped",
                        dir = "/work/app",
                        action = LaunchAction.INSTALL_APK,
                    ),
                    fresh = true,
                )
            }
        assertEquals(
            SessionRouteDecision.RunCommand(
                command = "make",
                name = "stopped",
                dir = "/work/app",
                action = LaunchAction.INSTALL_APK,
            ),
            router.onConnected(sessions, previousIndex = 0),
        )
    }

    @Test
    fun `一次性命令无同名会话时新建命令会话`() {
        val router =
            TerminalSessionRouter().apply {
                onRoute(TerminalRoute(command = "echo hi", name = "agent", dir = "/work/app"), fresh = true)
            }
        assertEquals(
            SessionRouteDecision.RunCommand(
                command = "echo hi",
                name = "agent",
                dir = "/work/app",
                action = LaunchAction.NONE,
            ),
            router.onConnected(sessions, previousIndex = 0),
        )
    }

    @Test
    fun `一次性命令同名运行中会话复用并传递开发服务器动作`() {
        val router =
            TerminalSessionRouter().apply {
                onRoute(
                    TerminalRoute(
                        command = "npm run dev",
                        name = "build",
                        dir = "/root/work/web",
                        action = LaunchAction.DEV_SERVER,
                    ),
                    fresh = true,
                )
            }
        assertEquals(
            SessionRouteDecision.Reuse(1, dir = "/root/work/web", action = LaunchAction.DEV_SERVER),
            router.onConnected(sessions, previousIndex = 0),
        )
    }

    @Test
    fun `一次性命令新建会话传递发布导出动作`() {
        val router =
            TerminalSessionRouter().apply {
                onRoute(
                    TerminalRoute(
                        command = "npm run build",
                        name = "stopped",
                        dir = "/root/work/web",
                        action = LaunchAction.EXPORT_DIST,
                    ),
                    fresh = true,
                )
            }
        assertEquals(
            SessionRouteDecision.RunCommand(
                command = "npm run build",
                name = "stopped",
                dir = "/root/work/web",
                action = LaunchAction.EXPORT_DIST,
            ),
            router.onConnected(sessions, previousIndex = 0),
        )
    }

    @Test
    fun `无待处理意图时按离开前下标恢复或回退最后一个`() {
        val router = TerminalSessionRouter()
        assertEquals(SessionRouteDecision.Attach(1), router.onConnected(sessions, previousIndex = 1))
        assertEquals(SessionRouteDecision.Attach(2), router.onConnected(sessions, previousIndex = 9))
        assertEquals(SessionRouteDecision.CreateDefault, router.onConnected(emptyList(), previousIndex = -1))
    }

    @Test
    fun `非首次进入不覆盖当前待处理路由`() {
        val router =
            TerminalSessionRouter().apply {
                onRoute(TerminalRoute(command = "make", name = "build", dir = "/work/app"), fresh = true)
                onRoute(TerminalRoute(newSession = true, command = "other"), fresh = false)
            }
        assertEquals(
            SessionRouteDecision.Reuse(1, dir = "/work/app", action = LaunchAction.NONE),
            router.onConnected(sessions, previousIndex = 0),
        )
    }
}
