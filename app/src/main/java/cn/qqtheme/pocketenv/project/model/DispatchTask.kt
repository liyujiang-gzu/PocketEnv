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
package cn.qqtheme.pocketenv.project.model

import cn.qqtheme.pocketenv.acp.AgentTurnEvent

/** 任务分组：对齐 PADE 任务页原型的四组。 */
enum class TaskGroup {
    WAIT,
    REVIEW,
    RUN,
    DONE,
}

/** 任务卡片与详情的数据快照（由派活状态机实时更新，并持久化到 SQLite）。 */
data class DispatchTask(
    val id: String,
    val title: String,
    val task: String,
    val projectName: String,
    val agentId: String,
    val agentName: String,
    val workflow: String,
    val branch: String,
    val baseBranch: String,
    val worktreeDir: String,
    val group: TaskGroup,
    val events: List<AgentTurnEvent> = emptyList(),
    val error: String? = null,
    val stopped: Boolean = false,
    /** 创建时间戳（毫秒），用于任务列表持久化后的降序排序。 */
    val createdAt: Long = 0L,
)
