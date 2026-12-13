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
package dev.ubox.pocketenv.terminal.repository

import com.termux.terminal.TerminalSession

/**
 * 命令执行协作：选择目标会话（当前运行中的会话，否则新建一个）并写入命令。
 *
 * <p>依赖通过构造注入的抽象提供，便于 JVM 单测（Mockito 可 mock final 的
 * [TerminalSession]）；TerminalActivity 只需接线真实实现。
 */
class CommandExecutor(
    private val source: SessionSource,
    private val factory: SessionFactory,
    private val sink: CommandSink,
) {
    fun interface SessionSource {
        fun current(): TerminalSession?
    }

    /** 新建会话并附加；失败返回 null。 */
    fun interface SessionFactory {
        fun create(): TerminalSession?
    }

    /** 向会话写入命令（追加换行由实现决定）。 */
    fun interface CommandSink {
        fun write(
            session: TerminalSession,
            command: String,
        )
    }

    /**
     * 执行命令：优先写入当前运行中的会话，否则新建一个再写入。
     *
     * @return true 表示命令已写入某个会话；false 表示无可用会话（新建失败），未写入。
     */
    fun execute(command: String): Boolean {
        var session = source.current()
        if (session == null || !session.isRunning()) {
            session = factory.create()
            if (session == null) return false
        }
        sink.write(session, command)
        return true
    }
}
