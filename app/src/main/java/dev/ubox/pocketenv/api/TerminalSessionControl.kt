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
package dev.ubox.pocketenv.api

/**
 * 终端会话控制接口（跨 feature 隔离）。
 *
 * <p>由 `runtime.service.TerminalService` 实现；project 重置环境、读取 SSH 运行态时依赖本接口。
 */
interface TerminalSessionControl {
    fun isSshRunning(): Boolean

    /** 结束全部会话/SSH，停止前台服务。 */
    fun exit()

    fun setOnExit(onExit: Runnable?)
}
