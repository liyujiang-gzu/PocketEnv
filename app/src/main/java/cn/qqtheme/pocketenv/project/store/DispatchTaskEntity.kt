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
package cn.qqtheme.pocketenv.project.store

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** 派活任务的 Room 实体：字段与 [cn.qqtheme.pocketenv.project.model.DispatchTask] 一一对应，事件流存 JSON。 */
@Entity(tableName = "dispatch_tasks")
internal data class DispatchTaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val task: String,
    @ColumnInfo(name = "project_name") val projectName: String,
    @ColumnInfo(name = "agent_id") val agentId: String,
    @ColumnInfo(name = "agent_name") val agentName: String,
    val workflow: String,
    val branch: String,
    @ColumnInfo(name = "base_branch") val baseBranch: String,
    @ColumnInfo(name = "worktree_dir") val worktreeDir: String,
    @ColumnInfo(name = "group_name") val group: String,
    @ColumnInfo(name = "events_json") val eventsJson: String,
    val error: String?,
    val stopped: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
