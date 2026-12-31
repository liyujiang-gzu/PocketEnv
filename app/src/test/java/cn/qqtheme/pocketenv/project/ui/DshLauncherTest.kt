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
package cn.qqtheme.pocketenv.project.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DshLauncherTest {
    private val app = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        DshLauncher.resetForTest()
        DshLauncher.mainPost = { action -> action() }
    }

    @After
    fun tearDown() {
        DshLauncher.resetForTest()
    }

    @Test
    fun `捕获URL后再次点击复用地址并在进程退出后清理`() {
        val urlLatch = CountDownLatch(1)
        val exitLatch = CountDownLatch(1)
        var opened: String? = null
        val listener =
            object : DshLauncher.Listener {
                override fun onDshUrl(url: String) {
                    opened = url
                    urlLatch.countDown()
                }

                override fun onDshExit() {
                    exitLatch.countDown()
                }

                override fun onDshError(message: String) = Unit
            }
        val process = FakeProcess("http://127.0.0.1:4321/\n")
        var starts = 0
        DshLauncher.processStarter = { _, _ ->
            starts++
            process
        }

        DshLauncher.launchOrOpen(app, "/root/work", listener)

        assertTrue("应捕获 DSH 输出中的 URL", urlLatch.await(5, TimeUnit.SECONDS))
        assertEquals("http://127.0.0.1:4321/", opened)

        var reopened: String? = null
        val second =
            object : DshLauncher.Listener {
                override fun onDshUrl(url: String) {
                    reopened = url
                }

                override fun onDshExit() = Unit

                override fun onDshError(message: String) = Unit
            }
        DshLauncher.launchOrOpen(app, "/root/work", second)
        assertEquals("再次点击应重新打开已记住的地址", opened, reopened)
        assertEquals("运行中不应重复启动进程", 1, starts)

        process.finish()
        assertTrue("进程退出后应回调退出清理", exitLatch.await(5, TimeUnit.SECONDS))

        val next = FakeProcess("http://127.0.0.1:4322/\n")
        val nextStarted = CountDownLatch(1)
        DshLauncher.processStarter = { _, _ ->
            starts++
            nextStarted.countDown()
            next
        }
        DshLauncher.launchOrOpen(app, "/root/work", second)
        assertTrue("退出清理后再次点击应启动新进程", nextStarted.await(5, TimeUnit.SECONDS))
        assertEquals("退出清理后再次点击应启动新进程", 2, starts)
        DshLauncher.stop()
    }

    @Test
    fun `启动日志逐行回调并在拿到地址后触发打开`() {
        val urlLatch = CountDownLatch(1)
        val logLatch = CountDownLatch(1)
        val logs = ArrayList<String>()
        var opened: String? = null
        val listener =
            object : DshLauncher.Listener {
                override fun onDshUrl(url: String) {
                    opened = url
                    urlLatch.countDown()
                }

                override fun onDshExit() = Unit

                override fun onDshError(message: String) = Unit

                override fun onDshLog(line: String) {
                    logs.add(line)
                    if (line.contains("starting")) logLatch.countDown()
                }
            }
        val process = FakeProcess("starting dsh web\nlistening on http://127.0.0.1:4321/\n")
        DshLauncher.processStarter = { _, _ -> process }

        DshLauncher.launchOrOpen(app, "/root/work", listener)

        assertTrue("应逐行回调启动日志", logLatch.await(5, TimeUnit.SECONDS))
        assertTrue("应捕获 DSH 输出中的 URL", urlLatch.await(5, TimeUnit.SECONDS))
        assertTrue("日志应包含启动行", logs.any { it.contains("starting dsh web") })
        assertEquals("http://127.0.0.1:4321/", opened)
        DshLauncher.stop()
    }

    @Test
    fun `未捕获URL且非零退出时回调错误`() {
        val started = CountDownLatch(1)
        val errorLatch = CountDownLatch(1)
        var error: String? = null
        val listener =
            object : DshLauncher.Listener {
                override fun onDshUrl(url: String) = Unit

                override fun onDshExit() = Unit

                override fun onDshError(message: String) {
                    error = message
                    errorLatch.countDown()
                }
            }
        val process = FakeProcess("dsh: command not found\n", exitCode = 127)
        DshLauncher.processStarter = { _, _ ->
            started.countDown()
            process
        }

        DshLauncher.launchOrOpen(app, "/root/work", listener)
        assertTrue(started.await(5, TimeUnit.SECONDS))
        process.finish()

        assertTrue("非零退出应回调错误", errorLatch.await(5, TimeUnit.SECONDS))
        assertTrue("错误信息应包含最后一行输出", error.orEmpty().contains("command not found"))
    }

    private class FakeProcess(
        output: String,
        private val exitCode: Int = 0,
    ) : Process() {
        private val input = ByteArrayInputStream(output.toByteArray())
        private val done = CountDownLatch(1)

        override fun getOutputStream(): OutputStream = ByteArrayOutputStream()

        override fun getInputStream(): InputStream = input

        override fun getErrorStream(): InputStream = ByteArrayInputStream(ByteArray(0))

        override fun waitFor(): Int {
            done.await()
            return exitCode
        }

        override fun exitValue(): Int {
            if (done.count == 0L) return exitCode
            throw IllegalThreadStateException()
        }

        override fun destroy() {
            done.countDown()
        }

        fun finish() {
            done.countDown()
        }
    }
}
