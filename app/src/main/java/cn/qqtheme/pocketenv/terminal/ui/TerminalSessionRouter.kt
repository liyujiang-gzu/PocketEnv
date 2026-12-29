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
import cn.qqtheme.pocketenv.shared.ui.TerminalSupport

/** 会话只读快照：路由决策只需要名称与运行状态，不依赖 Termux 会话对象。 */
data class SessionSnapshot(
    val name: String?,
    val running: Boolean,
)

/** 服务连接后的路由决策；具体会话操作由控制器执行。 */
sealed interface SessionRouteDecision {
    /** 新建默认会话。 */
    data object CreateDefault : SessionRouteDecision

    /** 附加到指定下标会话。 */
    data class Attach(
        val index: Int,
    ) : SessionRouteDecision

    /** 复用同名运行中会话，并记录本次目录/安装/开发服务器/发布导出标记。 */
    data class Reuse(
        val index: Int,
        val dir: String?,
        val installAfterBuild: Boolean,
        val devServer: Boolean = false,
        val exportDist: Boolean = false,
    ) : SessionRouteDecision

    /** 新建并运行一次性命令会话。 */
    data class RunCommand(
        val command: String,
        val name: String?,
        val dir: String?,
        val installAfterBuild: Boolean,
        val devServer: Boolean = false,
        val exportDist: Boolean = false,
    ) : SessionRouteDecision
}

/**
 * 终端会话路由状态机：保存路由传入的一次性意图，在服务连接时按固定优先级消费一次。
 *
 * <p>优先级：新建会话 → 指定会话下标（有效时）→ 一次性命令（同名运行中会话复用，否则新建）
 * → 恢复离开前当前会话 → 新建默认会话。纯逻辑不接触服务与视图，便于单测覆盖所有分支。
 */
class TerminalSessionRouter {
    private var command: String? = null
    private var name: String? = null
    private var dir: String? = null
    private var sessionIndex: Int? = null
    private var newSession: Boolean = false
    private var installAfterBuild: Boolean = false
    private var devServer: Boolean = false
    private var exportDist: Boolean = false

    /** 记录一次路由意图；仅首次进入（[fresh]）消费路由字段，返回复用时保留待处理状态。 */
    fun onRoute(
        route: TerminalRoute,
        fresh: Boolean,
    ) {
        if (!fresh) return
        command = route.command
        name = route.name
        dir = route.dir
        sessionIndex = route.session
        newSession = route.newSession
        installAfterBuild = route.installAfterBuild
        devServer = route.devServer
        exportDist = route.exportDist
    }

    /** 服务连接后按当前会话列表与离开前下标给出唯一决策；被选中的意图随即清空。 */
    fun onConnected(
        sessions: List<SessionSnapshot>,
        previousIndex: Int,
    ): SessionRouteDecision {
        if (newSession) {
            newSession = false
            command = null
            name = null
            dir = null
            sessionIndex = null
            installAfterBuild = false
            devServer = false
            exportDist = false
            return SessionRouteDecision.CreateDefault
        }
        val targetIndex = sessionIndex
        sessionIndex = null
        if (targetIndex != null && targetIndex in sessions.indices) {
            return SessionRouteDecision.Attach(targetIndex)
        }
        val pending = command
        if (pending != null) {
            val sessionName = name
            val sessionDir = dir
            val installAfter = installAfterBuild
            val devServerCommand = devServer
            val exportDistCommand = exportDist
            command = null
            name = null
            dir = null
            installAfterBuild = false
            devServer = false
            exportDist = false
            val existing =
                sessionName?.let { target ->
                    sessions.indexOfFirst { it.name == target && it.running }
                } ?: -1
            if (existing >= 0) {
                return SessionRouteDecision.Reuse(
                    existing,
                    sessionDir,
                    installAfter,
                    devServerCommand,
                    exportDistCommand,
                )
            }
            return SessionRouteDecision.RunCommand(
                pending,
                sessionName,
                sessionDir,
                installAfter,
                devServerCommand,
                exportDistCommand,
            )
        }
        val index = TerminalSupport.restoreSessionIndex(sessions.size, previousIndex)
        return if (index < 0) SessionRouteDecision.CreateDefault else SessionRouteDecision.Attach(index)
    }
}
