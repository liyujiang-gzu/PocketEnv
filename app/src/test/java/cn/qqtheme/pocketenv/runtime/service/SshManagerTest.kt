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
package cn.qqtheme.pocketenv.runtime.service

import android.system.OsConstants
import cn.qqtheme.pocketenv.TestRootfs
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** SshManager：启动/停止/自行退出守候、过期进程清理与端口释放轮询。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SshManagerTest {
    private val app = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() =
        runBlocking {
            Prefs(app).clear()
            TestRootfs.reset(app)
        }

    @After
    fun tearDown() {
        TestRootfs.reset(app)
    }

    @Test
    fun `启动后写日志并传端口参数 自行退出会释放状态并通知`() {
        val platform = FakePlatform()
        val process = FakeProcess()
        platform.process = process
        val changed = CountDownLatch(2)
        val listener = SshManager.Listener { changed.countDown() }
        val manager = SshManager(app, listener, platform)

        manager.start()

        assertTrue(manager.isRunning())
        assertEquals(1, platform.started.size)
        val (args, log) = platform.started.single()
        assertEquals("/usr/local/bin/ubox-sshd", args[0])
        assertEquals(SshApi.SSH_PORT.toString(), args[1])
        assertEquals(platform.log, log)
        assertEquals(platform.log, manager.logFile())

        // 重复启动不再拉起第二个进程
        manager.start()
        assertEquals(1, platform.started.size)

        process.finish()
        assertTrue("自行退出应刷新状态回调", changed.await(5, TimeUnit.SECONDS))
        assertFalse(manager.isRunning())
    }

    @Test
    fun `端口被占用时先清理遗留 sshd 再启动`() {
        val platform = FakePlatform()
        platform.listening = true
        platform.pids = listOf(42)
        platform.signals = mutableListOf()
        platform.onSignal = { _, signal ->
            if (signal == OsConstants.SIGTERM) platform.listening = false
        }
        val manager = SshManager(app, SshManager.Listener {}, platform)

        manager.start()

        assertTrue(manager.isRunning())
        assertEquals(1, platform.started.size)
        assertEquals(listOf(42 to OsConstants.SIGTERM), platform.signals)
    }

    @Test
    fun `端口被其他程序占用时拒绝启动`() {
        val platform = FakePlatform().apply { listening = true }
        val manager = SshManager(app, SshManager.Listener {}, platform)

        val error = assertThrows(IOException::class.java) { manager.start() }

        assertTrue(error.message!!.contains(SshApi.SSH_PORT.toString()))
        assertTrue("不应拉起新进程", platform.started.isEmpty())
        assertFalse(manager.isRunning())
    }

    @Test
    fun `停止时释放进程和端口并返回 true`() {
        val platform = FakePlatform()
        val process = FakeProcess()
        platform.process = process
        val changes = AtomicInteger()
        val manager = SshManager(app, SshManager.Listener { changes.incrementAndGet() }, platform)
        manager.start()
        val beforeStop = changes.get()

        val freed = manager.stop()

        assertTrue(freed)
        assertFalse(manager.isRunning())
        assertTrue("应结束句柄", process.destroyed)
        assertEquals("stop 应通知状态变化", beforeStop + 1, changes.get())
    }

    @Test
    fun `SIGTERM 超时后补发 SIGKILL 并由端口释放判定结果`() {
        val platform = FakePlatform()
        platform.process = FakeProcess()
        val manager = SshManager(app, SshManager.Listener {}, platform)
        manager.start()

        platform.listening = true
        platform.pids = listOf(77)
        platform.signals = mutableListOf()
        platform.onSignal = { _, signal ->
            if (signal == OsConstants.SIGKILL) platform.listening = false
        }

        val freed = manager.stop()

        assertTrue(freed)
        assertEquals(
            listOf(77 to OsConstants.SIGTERM, 77 to OsConstants.SIGKILL),
            platform.signals,
        )
        assertTrue("应等待 1 秒后升级", platform.slept.sum() >= 1_000)
    }

    @Test
    fun `端口仍被其他程序占用时停止返回 false`() {
        val platform = FakePlatform().apply { listening = true }
        val manager = SshManager(app, SshManager.Listener {}, platform)

        assertFalse(manager.stop())
        assertTrue(platform.signals.isEmpty())
    }

    @Test
    fun `quiet 停止不触发状态通知也不改启停偏好`() {
        val platform = FakePlatform()
        platform.process = FakeProcess(releaseOnDestroy = false)
        val changes = AtomicInteger()
        val manager = SshManager(app, SshManager.Listener { changes.incrementAndGet() }, platform)
        manager.start()
        val before = changes.get()

        manager.stopQuietly()

        assertFalse(manager.isRunning())
        assertEquals(before, changes.get())
    }

    @Test
    fun `findSshPids 识别 proot 长命令行与 guest sshd 并跳过自身`() {
        val proc = File(app.cacheDir, "fake-proc-${System.nanoTime()}").apply { mkdirs() }
        try {
            val longArgs = "-b /a".repeat(400) + "\u0000/usr/local/bin/ubox-sshd\u0000122"
            writeCmdline(File(proc, "100"), longArgs)
            writeCmdline(File(proc, "101"), "/usr/sbin/sshd\u0000-D\u0000")
            writeCmdline(File(proc, "102"), "/usr/sbin/sshd")
            writeCmdline(File(proc, "self"), "ubox-sshd")
            File(proc, "200").mkdirs()
            File(proc, "201").writeText("")

            val pids = SshManager.findSshPids(proc, selfPid = 999)

            assertEquals(listOf(100, 101), pids.sorted())
        } finally {
            proc.deleteRecursively()
        }
    }

    @Test
    fun `awaitPortFree 按注入时钟轮询直到超时`() {
        var now = 0L
        val sleeps = mutableListOf<Long>()
        var listening = true
        val result =
            SshManager.awaitPortFree(
                timeoutMs = 250,
                now = { now },
                sleep = {
                    sleeps.add(it)
                    now += it
                },
                isPortListening = { listening },
            )
        assertFalse(result)
        assertEquals(listOf(100L, 100L, 100L), sleeps)

        now = 0L
        sleeps.clear()
        listening = true
        val freed =
            SshManager.awaitPortFree(
                timeoutMs = 500,
                now = { now },
                sleep = {
                    sleeps.add(it)
                    now += it
                    if (sleeps.size == 2) listening = false
                },
                isPortListening = { listening },
            )
        assertTrue(freed)
        assertEquals(2, sleeps.size)
    }

    private fun writeCmdline(
        dir: File,
        raw: String,
    ) {
        dir.mkdirs()
        File(dir, "cmdline").writeText(raw)
    }

    private class FakePlatform : SshManager.Platform {
        val log = File("/tmp/sshd-test.log")
        val started = mutableListOf<Pair<Array<String>, File>>()
        var process: FakeProcess = FakeProcess()
        var pids: List<Int> = emptyList()
        var listening: Boolean = false
        var signals: MutableList<Pair<Int, Int>> = mutableListOf()
        var onSignal: (Int, Int) -> Unit = { _, _ -> }
        val slept = mutableListOf<Long>()
        private var clock = 0L

        override fun logFile(): File = log

        override fun startDetached(
            args: Array<String>,
            logFile: File,
        ): Process {
            started.add(args to logFile)
            return process
        }

        override fun findSshPids(): List<Int> = pids

        override fun signal(
            pid: Int,
            signal: Int,
        ) {
            signals.add(pid to signal)
            onSignal(pid, signal)
        }

        override fun isPortListening(): Boolean = listening

        override fun now(): Long = clock

        override fun sleep(ms: Long) {
            slept.add(ms)
            clock += ms
        }

        override fun postMain(block: () -> Unit) = block()
    }

    private class FakeProcess(
        private val releaseOnDestroy: Boolean = true,
    ) : Process() {
        @Volatile
        private var alive = true
        private val done = CountDownLatch(1)

        @Volatile
        var destroyed: Boolean = false

        fun finish() {
            alive = false
            done.countDown()
        }

        override fun getOutputStream(): OutputStream = ByteArrayOutputStream()

        override fun getInputStream(): InputStream = ByteArrayInputStream(ByteArray(0))

        override fun getErrorStream(): InputStream = ByteArrayInputStream(ByteArray(0))

        override fun waitFor(): Int {
            done.await()
            return 0
        }

        override fun waitFor(
            timeout: Long,
            unit: TimeUnit,
        ): Boolean = destroyed || done.await(timeout, unit)

        override fun exitValue(): Int = 0

        override fun isAlive(): Boolean = alive

        override fun destroy() {
            destroyed = true
            if (releaseOnDestroy) finish()
        }

        override fun destroyForcibly(): Process = this
    }
}
