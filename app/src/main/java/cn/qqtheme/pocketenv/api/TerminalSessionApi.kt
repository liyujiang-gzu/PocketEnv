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
package cn.qqtheme.pocketenv.api

import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import java.io.IOException

/**
 * 终端会话控制接口（跨 feature 隔离）。
 *
 * <p>由 `runtime.service.TerminalService` 实现；project 重置环境、读取 SSH 运行态与
 * 会话列表时依赖本接口，而非直接依赖服务实现类。
 */
interface TerminalSessionApi {
    fun isSshRunning(): Boolean

    /** 结束全部会话/SSH，停止前台服务。 */
    fun exit()

    fun setOnExit(onExit: Runnable?)

    /** 当前全部会话（项目台会话抽屉只读快照）。 */
    fun sessions(): List<TerminalSession>

    /** 结束并移除单个会话。 */
    fun removeSession(session: TerminalSession)

    /** 新建默认登录会话。 */
    @Throws(IOException::class)
    fun createSession(client: TerminalSessionClient): TerminalSession

    /** 新建一次性命令会话；[guestCommand] 为 null 时启动登录 shell。 */
    @Throws(IOException::class)
    fun createSession(
        client: TerminalSessionClient,
        name: String?,
        guestCommand: String?,
    ): TerminalSession

    /** 终端页离开时把全部会话回调切换到空实现。 */
    fun detachClient(fallback: TerminalSessionClient)

    /** 是否持有会话唤醒锁。 */
    fun isWakeLockHeld(): Boolean

    /** 开关会话唤醒锁。 */
    fun setWakeLock(hold: Boolean)
}
