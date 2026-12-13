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

import java.io.File
import java.io.IOException

/**
 * SSH 能力接口（跨 feature 隔离）。
 *
 * <p>由 host 侧实现（当前为 `runtime.service.TerminalService`）；settings 的 SSH 分区、
 * project 的 SSH 状态读取都依赖本接口，而非直接依赖服务实现类。
 */
interface SshController {
    fun isSshRunning(): Boolean

    /** 在后台（不占终端会话）运行 sshd。 */
    @Throws(IOException::class)
    fun startSsh()

    /** 停止 sshd；返回端口是否已释放。 */
    fun stopSsh(): Boolean

    /** sshd.log 文件。 */
    fun sshLog(): File

    companion object {
        /** SSH 端口，默认 8022。 */
        const val sshPort: Int = 8022
    }
}
