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
package cn.qqtheme.pocketenv.runtime.container

import android.system.OsConstants
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** RunningCommand：SIGINT 投递、无法定位 pid 时兜底 destroy 以及宽限期后升级信号。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RunningCommandTest {
    private val defaultSignaler = RunningCommand.signaler

    @Before
    fun setUp() {
        RunningCommand.signaler = defaultSignaler
    }

    @After
    fun tearDown() {
        RunningCommand.signaler = defaultSignaler
    }

    @Test
    fun `无在途命令时 sigint 返回 false`() {
        assertFalse(RunningCommand.sigint())
    }

    @Test
    fun `有 pid 时投递 SIGINT 并在宽限内退出不升级`() {
        val calls = CopyOnWriteArrayList<Pair<Int, Int>>()
        RunningCommand.signaler = { pid, signal -> calls.add(pid to signal) }
        val process = FakeProcess(pid = 4321, waitResults = listOf(true))
        RunningCommand.attach(process)
        try {
            assertTrue(RunningCommand.sigint())
            assertEquals(listOf(4321 to OsConstants.SIGINT), calls)
            assertTrue("升级线程应检查进程状态", process.escalationSeen.await(3, TimeUnit.SECONDS))
            assertFalse("宽限期内已退出不应 destroy", process.destroyed)
            assertFalse("宽限期内已退出不应强杀", process.forcibly)
        } finally {
            RunningCommand.detach(process)
        }
    }

    @Test
    fun `SIGINT 未被响应时依次升级 destroy 与 destroyForcibly`() {
        RunningCommand.signaler = { _, _ -> }
        val process = FakeProcess(pid = 99, waitResults = listOf(false, false))
        RunningCommand.attach(process)
        try {
            assertTrue(RunningCommand.sigint())
            assertTrue("应调用 destroy", process.destroyedLatch.await(3, TimeUnit.SECONDS))
            assertTrue("destroy 未退出应升级强杀", process.forciblyLatch.await(3, TimeUnit.SECONDS))
        } finally {
            RunningCommand.detach(process)
        }
    }

    @Test
    fun `destroy 后退出则不再强杀`() {
        RunningCommand.signaler = { _, _ -> }
        val process = FakeProcess(pid = 7, waitResults = listOf(false, true))
        RunningCommand.attach(process)
        try {
            assertTrue(RunningCommand.sigint())
            assertTrue("应调用 destroy", process.destroyedLatch.await(3, TimeUnit.SECONDS))
            assertFalse("destroy 后正常退出不应强杀", process.forciblyLatch.await(200, TimeUnit.MILLISECONDS))
        } finally {
            RunningCommand.detach(process)
        }
    }

    @Test
    fun `拿不到 pid 时直接 destroy 兜底`() {
        val calls = CopyOnWriteArrayList<Pair<Int, Int>>()
        RunningCommand.signaler = { pid, signal -> calls.add(pid to signal) }
        val process = FakeProcess(pid = null)
        RunningCommand.attach(process)
        try {
            assertTrue(RunningCommand.sigint())
            assertTrue("无 pid 应直接 destroy", process.destroyed)
            assertTrue("无 pid 不应投递信号", calls.isEmpty())
        } finally {
            RunningCommand.detach(process)
        }
    }

    @Test
    fun `信号投递失败时退回 destroy`() {
        RunningCommand.signaler = { _, _ -> throw IllegalStateException("gone") }
        val process = FakeProcess(pid = 123)
        RunningCommand.attach(process)
        try {
            assertTrue(RunningCommand.sigint())
            assertTrue("投递失败应直接 destroy", process.destroyed)
        } finally {
            RunningCommand.detach(process)
        }
    }

    @Test
    fun `detach 只解除同一进程实例`() {
        val calls = CopyOnWriteArrayList<Pair<Int, Int>>()
        RunningCommand.signaler = { pid, signal -> calls.add(pid to signal) }
        val first = FakeProcess(pid = 11, waitResults = listOf(true))
        val second = FakeProcess(pid = 12, waitResults = listOf(true))
        RunningCommand.attach(first)
        RunningCommand.detach(second)
        RunningCommand.attach(second)
        try {
            assertTrue(RunningCommand.sigint())
            assertEquals("应中断最新附加的进程", listOf(12 to OsConstants.SIGINT), calls)
            assertFalse("旧进程不应被操作", first.destroyed)
        } finally {
            RunningCommand.detach(second)
        }
    }

    private class FakeProcess(
        private val pid: Int?,
        private val waitResults: List<Boolean> = listOf(true),
    ) : Process() {
        @Volatile
        var destroyed: Boolean = false

        @Volatile
        var forcibly: Boolean = false

        @Volatile
        var exited: Boolean = false

        val destroyedLatch = CountDownLatch(1)
        val forciblyLatch = CountDownLatch(1)
        val escalationSeen = CountDownLatch(1)
        private var waitIndex = 0

        override fun toString(): String = if (pid == null) "Process[pid=?, hasExited=false]" else "Process[pid=$pid, hasExited=false]"

        override fun getOutputStream(): OutputStream = ByteArrayOutputStream()

        override fun getInputStream(): InputStream = ByteArrayInputStream(ByteArray(0))

        override fun getErrorStream(): InputStream = ByteArrayInputStream(ByteArray(0))

        override fun waitFor(): Int {
            exited = true
            return 0
        }

        override fun waitFor(
            timeout: Long,
            unit: TimeUnit,
        ): Boolean {
            escalationSeen.countDown()
            val result = waitResults.getOrElse(waitIndex++) { waitResults.lastOrNull() ?: true }
            if (result) exited = true
            return result
        }

        override fun exitValue(): Int = if (exited) 0 else throw IllegalThreadStateException()

        override fun destroy() {
            destroyed = true
            destroyedLatch.countDown()
        }

        override fun destroyForcibly(): Process {
            forcibly = true
            forciblyLatch.countDown()
            return this
        }
    }
}
