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
package cn.qqtheme.pocketenv.shared.ui.snackbar

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * 全局投递端契约：语义 → 类型/时长映射、去重、优先级与清场。
 *
 * <p>管理器是进程单例，故每例前后都清空队列与去重记忆，避免用例互相污染。
 */
class SnackbarManagerTest {
    @Before
    fun reset() {
        SnackbarManager.clearQueue()
    }

    @After
    fun cleanup() {
        SnackbarManager.clearQueue()
        SnackbarManager.dismissCurrent()
    }

    @Test
    fun `按语义给出默认类型与时长`() {
        SnackbarManager.success("已保存")
        assertEquals(SnackbarType.SUCCESS, SnackbarManager.lastMessage?.type)
        assertEquals(SnackbarDuration.SHORT, SnackbarManager.lastMessage?.duration)

        SnackbarManager.error("失败")
        assertEquals(SnackbarType.ERROR, SnackbarManager.lastMessage?.type)
        assertEquals(SnackbarDuration.LONG, SnackbarManager.lastMessage?.duration)

        SnackbarManager.warning("需要授权")
        assertEquals(SnackbarType.WARNING, SnackbarManager.lastMessage?.type)
        assertEquals(SnackbarDuration.MEDIUM, SnackbarManager.lastMessage?.duration)

        SnackbarManager.info("提示")
        assertEquals(SnackbarType.INFO, SnackbarManager.lastMessage?.type)
        assertEquals(SnackbarDuration.MEDIUM, SnackbarManager.lastMessage?.duration)
    }

    @Test
    fun `高优先级消息先于普通消息取出`() {
        SnackbarManager.info("普通消息")
        SnackbarManager.show("紧急消息", highPriority = true)
        runBlocking {
            assertEquals("紧急消息", SnackbarManager.next().message)
            assertEquals("普通消息", SnackbarManager.next().message)
        }
    }

    @Test
    fun `连续相同提示只保留一条`() {
        SnackbarManager.error("连接失败")
        SnackbarManager.error("连接失败")
        runBlocking {
            assertEquals("连接失败", SnackbarManager.next().message)
            assertNull(
                "重复投递不应再次入队",
                withTimeoutOrNull(300) { SnackbarManager.next() },
            )
        }
    }

    @Test
    fun `清空队列后可以再次投递相同提示`() {
        SnackbarManager.error("连接失败")
        SnackbarManager.clearQueue()
        SnackbarManager.error("连接失败")
        runBlocking {
            assertEquals("连接失败", SnackbarManager.next().message)
        }
    }
}
