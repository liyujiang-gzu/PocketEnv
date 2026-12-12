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
package dev.ubox.pocketenv.ui.compose.terminal

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * 终端页路由。`command` 非空时在项目目录执行该命令（拉起 agent）；`name` 为会话名。
 * `command` 为 null 时开普通会话。
 */
@Serializable
data class TerminalRoute(
    val name: String? = null,
    val command: String? = null,
) : NavKey
