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
package cn.qqtheme.pocketenv.host

import androidx.navigation3.runtime.NavKey
import cn.qqtheme.pocketenv.shared.model.LaunchAction
import kotlinx.serialization.Serializable

/**
 * 终端页路由。`command` 非空时在项目目录执行该命令（拉起 agent）；`name` 为会话名。
 * `command` 为 null 时开普通会话。`dir` 为 Git 管理定位用的 guest 绝对目录（项目目录；
 * 独立打开终端时为工作区，null 时由控制器回退到默认工作区）。
 * `session` 为项目台会话列表直接切换的目标会话下标；无效时回退到默认会话。
 * `newSession` 为项目台会话列表「新建会话」：进入后无条件新建并附加会话。
 */
@Serializable
data class TerminalRoute(
    val name: String? = null,
    val command: String? = null,
    val dir: String? = null,
    val session: Int? = null,
    val newSession: Boolean = false,
    /** 项目页一次性动作结束后的宿主后续行为。 */
    val action: LaunchAction = LaunchAction.NONE,
) : NavKey
