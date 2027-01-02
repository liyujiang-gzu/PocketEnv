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

import android.content.Context
import android.util.Log
import cn.qqtheme.pocketenv.acp.AgentTurnEvent
import cn.qqtheme.pocketenv.project.model.DispatchTask
import cn.qqtheme.pocketenv.project.model.TaskGroup
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** 派活任务持久化接口：测试可注入内存 fake，生产使用 Room 实现。 */
interface DispatchTaskStore {
    /** 读取持久化任务（新任务在前）；上次运行中的任务按已停止恢复。 */
    suspend fun load(): List<DispatchTask>

    /** 写入或覆盖单条任务。 */
    suspend fun upsert(task: DispatchTask)
}

/** 基于 Room 的派活任务存储：任务行与事件 JSON 落盘。 */
internal class RoomDispatchTaskStore(
    private val dao: DispatchTaskDao,
) : DispatchTaskStore {
    override suspend fun load(): List<DispatchTask> {
        val tasks = dao.loadAll().map { it.toTask() }
        return tasks.map { task ->
            if (task.group == TaskGroup.RUN) {
                // 进程重启后已无活动会话：运行中的任务按已停止恢复，避免出现永远运行中的假任务
                task.copy(group = TaskGroup.DONE, stopped = true).also { dao.upsert(it.toEntity()) }
            } else {
                task
            }
        }
    }

    override suspend fun upsert(task: DispatchTask) {
        dao.upsert(task.toEntity())
    }

    private fun DispatchTaskEntity.toTask(): DispatchTask =
        DispatchTask(
            id = id,
            title = title,
            task = task,
            projectName = projectName,
            agentId = agentId,
            agentName = agentName,
            workflow = workflow,
            branch = branch,
            baseBranch = baseBranch,
            worktreeDir = worktreeDir,
            group = TaskGroup.entries.firstOrNull { it.name == group } ?: TaskGroup.DONE,
            events = decodeEvents(eventsJson),
            error = error,
            stopped = stopped,
            createdAt = createdAt,
        )

    private fun DispatchTask.toEntity(): DispatchTaskEntity {
        val now = System.currentTimeMillis()
        return DispatchTaskEntity(
            id = id,
            title = title,
            task = task,
            projectName = projectName,
            agentId = agentId,
            agentName = agentName,
            workflow = workflow,
            branch = branch,
            baseBranch = baseBranch,
            worktreeDir = worktreeDir,
            group = group.name,
            eventsJson = encodeEvents(events),
            error = error,
            stopped = stopped,
            createdAt = if (createdAt > 0L) createdAt else now,
            updatedAt = now,
        )
    }

    private fun encodeEvents(events: List<AgentTurnEvent>): String = json.encodeToString(eventsSerializer, events)

    private fun decodeEvents(raw: String): List<AgentTurnEvent> =
        try {
            json.decodeFromString(eventsSerializer, raw)
        } catch (error: IllegalArgumentException) {
            // 旧版本/损坏的事件 JSON 不阻断任务列表加载，只丢事件流
            Log.w(TAG, "decode dispatch task events failed", error)
            emptyList()
        }

    companion object {
        private const val TAG = "DispatchTaskStore"
        private val json =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }
        private val eventsSerializer = ListSerializer(AgentTurnEvent.serializer())

        /** 生产入口：取进程单例数据库的 DAO。 */
        fun create(context: Context): RoomDispatchTaskStore = RoomDispatchTaskStore(PocketEnvDatabase.get(context).dispatchTaskDao())
    }
}
