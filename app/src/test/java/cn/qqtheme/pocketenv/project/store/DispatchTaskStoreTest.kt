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
import androidx.room.Room
import cn.qqtheme.pocketenv.acp.AgentTurnEvent
import cn.qqtheme.pocketenv.project.model.DispatchTask
import cn.qqtheme.pocketenv.project.model.TaskGroup
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 派活任务持久化契约：重启后任务按时间倒序恢复、内容完整、运行态收敛。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DispatchTaskStoreTest {
    private val app: Context = RuntimeEnvironment.getApplication()
    private lateinit var database: PocketEnvDatabase

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(app, PocketEnvDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    /** 模拟进程重启：同一数据库文件重新打开存储实例。 */
    private fun reopenedStore(): RoomDispatchTaskStore = RoomDispatchTaskStore(database.dispatchTaskDao())

    @Test
    fun `重启后按创建时间倒序恢复任务且字段与事件完整`() =
        runBlocking {
            val store = reopenedStore()
            val older = task("older", createdAt = 1_000L, group = TaskGroup.DONE)
            val newer =
                task("newer", createdAt = 2_000L, group = TaskGroup.REVIEW).copy(
                    events =
                        listOf(
                            AgentTurnEvent.Reasoning("先分析"),
                            AgentTurnEvent.Text("改代码"),
                            AgentTurnEvent.ToolCall("edit", "{}"),
                            AgentTurnEvent.Finished,
                            AgentTurnEvent.Error("失败"),
                        ),
                    error = "提示",
                    stopped = true,
                )
            store.upsert(older)
            store.upsert(newer)

            val loaded = reopenedStore().load()

            assertEquals(listOf("newer", "older"), loaded.map { it.id })
            assertEquals(newer, loaded.first())
        }

    @Test
    fun `同一任务状态更新后重启只保留最新快照`() =
        runBlocking {
            val store = reopenedStore()
            val original = task("same", createdAt = 1_000L, group = TaskGroup.WAIT)
            store.upsert(original)
            val updated =
                original.copy(
                    group = TaskGroup.DONE,
                    events = listOf(AgentTurnEvent.Text("完成")),
                    stopped = true,
                )
            store.upsert(updated)

            val loaded = reopenedStore().load()

            assertEquals(1, loaded.size)
            assertEquals(updated, loaded.single())
        }

    @Test
    fun `重启后上次运行中的任务按已停止恢复且不会再次显示运行中`() =
        runBlocking {
            reopenedStore().upsert(task("running", createdAt = 1_000L, group = TaskGroup.RUN))

            val firstLoad = reopenedStore().load()
            val secondLoad = reopenedStore().load()

            val restored = firstLoad.single()
            assertEquals(TaskGroup.DONE, restored.group)
            assertTrue(restored.stopped)
            assertEquals(restored, secondLoad.single())
        }

    private fun task(
        id: String,
        createdAt: Long,
        group: TaskGroup,
    ): DispatchTask =
        DispatchTask(
            id = id,
            title = "标题 $id",
            task = "任务 $id",
            projectName = "demo",
            agentId = "opencode",
            agentName = "OpenCode",
            workflow = "自由任务",
            branch = "feat/$id",
            baseBranch = "main",
            worktreeDir = "/root/work/.worktrees/$id",
            group = group,
            createdAt = createdAt,
        )
}
