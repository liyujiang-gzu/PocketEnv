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
    fun `停留时长三档对应 4s7s10s`() {
        assertEquals(4_000L, SnackbarDuration.SHORT.millis)
        assertEquals(7_000L, SnackbarDuration.MEDIUM.millis)
        assertEquals(10_000L, SnackbarDuration.LONG.millis)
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
    fun `相同提示收起后可以再次投递`() {
        // 去重只针对「正在展示的那一条」：没有展示端（或已收起）时，重复操作必须重新提示。
        SnackbarManager.error("连接失败")
        SnackbarManager.error("连接失败")
        runBlocking {
            // 用超时兜住：消息被吞时必须失败，不能挂起整个测试套件
            assertEquals("连接失败", withTimeoutOrNull(1_000) { SnackbarManager.next() }?.message)
            assertEquals("连接失败", withTimeoutOrNull(1_000) { SnackbarManager.next() }?.message)
        }
    }

    @Test
    fun `清空队列会丢弃排队中的提示`() {
        SnackbarManager.error("连接失败")
        SnackbarManager.clearQueue()
        runBlocking {
            assertNull("清空后不应再取出提示", withTimeoutOrNull(300) { SnackbarManager.next() })
        }
    }

    @Test
    fun `等待模式展示后可收起`() {
        SnackbarManager.loading("加载中")
        assertEquals("加载中", SnackbarManager.loadingState.value?.message)
        assertEquals(SnackbarType.LOADING, SnackbarManager.loadingState.value?.type)
        SnackbarManager.hideLoading()
        assertNull("收起后不应残留等待提示", SnackbarManager.loadingState.value)
    }

    @Test
    fun `清空队列同时清理等待提示`() {
        SnackbarManager.loading("加载中")
        SnackbarManager.clearQueue()
        assertNull("清空后不应残留等待提示", SnackbarManager.loadingState.value)
    }

    @Test
    fun `等待模式作用域结束后收起`() =
        runBlocking {
            var seen: String? = null
            SnackbarManager.withLoading("加载中") {
                seen = SnackbarManager.loadingState.value?.message
            }
            assertEquals("加载中", seen)
            assertNull("块结束后不应残留等待提示", SnackbarManager.loadingState.value)
        }

    @Test
    fun `等待模式作用域在异常后仍收起`() {
        try {
            runBlocking {
                SnackbarManager.withLoading("加载中") { throw IllegalStateException("boom") }
            }
        } catch (_: IllegalStateException) {
            // 预期异常：验证 finally 仍收起等待提示
        }
        assertNull("异常后不应残留等待提示", SnackbarManager.loadingState.value)
    }
}
