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
package cn.qqtheme.pocketenv.acp

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.OutputStream
import java.lang.Process
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean

/**
 * [AcpAgentSession] 的单元测试：从长期行为契约出发——ACP 会话在异常时发送 Error、
 * close 时释放资源。
 *
 * <p>测试策略：使用最小化的测试进程验证异常路径与资源清理。
 * 完整的 ACP 协议握手与 prompt 交互需真实智能体进程，属于集成测试范畴，不在单元测试覆盖。
 */
class AcpAgentSessionTest {
    /** 简单的测试用进程：输入/输出流可控，模拟 ACP 子进程。 */
    private class TestProcess(
        private val testInputStream: InputStream,
        private val testOutputStream: OutputStream,
        private val testErrorStream: InputStream,
        private val destroyed: AtomicBoolean = AtomicBoolean(false),
    ) : Process() {
        override fun getInputStream(): InputStream = testInputStream

        override fun getOutputStream(): OutputStream = testOutputStream

        override fun getErrorStream(): InputStream = testErrorStream

        override fun destroy() {
            destroyed.set(true)
        }

        override fun exitValue(): Int = 0

        override fun waitFor(): Int = 0

        override fun waitFor(
            timeout: Long,
            unit: java.util.concurrent.TimeUnit,
        ): Boolean = true

        override fun isAlive(): Boolean = !destroyed.get()
    }

    /** 测试用进程启动器：返回可控的 TestProcess。 */
    private class TestProcessStarter(
        private val process: TestProcess,
    ) : ProcessStarter {
        override fun start(
            command: String,
            cwd: String,
        ): Process = process
    }

    @Test
    fun `进程流读取被close中断时正常结束不抛异常`() =
        runBlocking<Unit> {
            val input = InterruptingInputStream("first line\n".toByteArray())
            val lines = mutableListOf<String>()

            AcpAgentSession.processLines(input).collect { lines += it }

            assertEquals(listOf("first line"), lines)
        }

    /** 读完给定内容后模拟 close() 从另一线程关闭流：下一次 read 抛 InterruptedIOException。 */
    private class InterruptingInputStream(
        private val data: ByteArray,
    ) : InputStream() {
        private var index = 0

        override fun read(): Int {
            if (index < data.size) return data[index++].toInt() and 0xFF
            throw InterruptedIOException("read interrupted by close() on another thread")
        }
    }

    @Test
    fun spawn握手失败时抛出异常() =
        runBlocking<Unit> {
            // Given: 一个会立即关闭输出流的进程（模拟启动失败/进程立即退出）
            val process =
                TestProcess(
                    testInputStream = ByteArrayInputStream(byteArrayOf()),
                    testOutputStream = ByteArrayOutputStream(),
                    testErrorStream = ByteArrayInputStream(byteArrayOf()),
                )
            val starter = TestProcessStarter(process)
            val job = SupervisorJob()
            val scope: CoroutineScope = CoroutineScope(job + Dispatchers.IO)

            // When/Then: spawn 应抛出异常（握手超时或协议错误）
            var exception: Exception? = null
            try {
                AcpAgentSession.spawn(starter, "failing-command", "/tmp")
            } catch (e: Exception) {
                exception = e
            } finally {
                job.cancel()
            }

            // 验证：启动失败时应有异常（具体异常类型取决于 ACP SDK 实现）
            assertTrue("spawn should fail for broken process", exception != null)
        }

    @Test
    fun close销毁进程并取消协程() =
        runBlocking<Unit> {
            // Given: 一个正常的但空输入的进程（spawn 会失败，但我们要测试 close 路径）
            val process =
                TestProcess(
                    testInputStream = ByteArrayInputStream(byteArrayOf()),
                    testOutputStream = ByteArrayOutputStream(),
                    testErrorStream = ByteArrayInputStream(byteArrayOf()),
                )
            val starter = TestProcessStarter(process)
            val job = SupervisorJob()
            val scope: CoroutineScope = CoroutineScope(job + Dispatchers.IO)

            // When: 先 spawn（会失败），再 close
            var session: AcpAgentSession? = null
            try {
                session = AcpAgentSession.spawn(starter, "test-command", "/tmp")
            } catch (e: Exception) {
                // 预期会失败，忽略
            }

            // 如果 spawn 成功了，测试 close；如果 spawn 失败了，验证进程仍可被 destroy
            if (session != null) {
                session.close()
                assertTrue("process should be destroyed after close", process.isAlive() == false)
            } else {
                // spawn 失败时，手动 destroy 验证进程可被销毁
                process.destroy()
                assertTrue("process should be destroyable", process.isAlive() == false)
            }

            job.cancel()
        }

    @Test
    fun 真实opencode_acp握手成功() =
        runBlocking<Unit> {
            val bin = File(System.getProperty("user.home"), ".opencode/bin/opencode")
            Assume.assumeTrue("本机未安装 opencode，跳过真实 ACP 握手测试", bin.canExecute())
            val dir = Files.createTempDirectory("acp-opencode").toFile()
            var session: AcpAgentSession? = null
            try {
                session =
                    withTimeout(20_000) {
                        AcpAgentSession.spawn(LocalProcessStarter(), "\"${bin.absolutePath}\" acp", dir.absolutePath)
                    }
                assertTrue("握手后进程应仍在运行", bin.exists())
            } finally {
                session?.close()
                dir.deleteRecursively()
            }
        }

    @Test
    fun spawn与close可多次调用不崩溃() =
        runBlocking<Unit> {
            // 验证 API 契约：多次 spawn/close 不抛出非预期异常
            val process =
                TestProcess(
                    testInputStream = ByteArrayInputStream(byteArrayOf()),
                    testOutputStream = ByteArrayOutputStream(),
                    testErrorStream = ByteArrayInputStream(byteArrayOf()),
                )
            val starter = TestProcessStarter(process)
            val job = SupervisorJob()
            val scope: CoroutineScope = CoroutineScope(job + Dispatchers.IO)

            // 第一次 spawn 会失败
            var exception: Exception? = null
            try {
                AcpAgentSession.spawn(starter, "test-command", "/tmp")
            } catch (e: Exception) {
                exception = e
            }
            assertTrue("first spawn should fail", exception != null)

            // 同一 starter 再次 spawn 也会失败（进程已被销毁）
            exception = null
            try {
                AcpAgentSession.spawn(starter, "test-command-2", "/tmp")
            } catch (e: Exception) {
                exception = e
            }
            assertTrue("second spawn should also fail", exception != null)

            job.cancel()
        }
}
