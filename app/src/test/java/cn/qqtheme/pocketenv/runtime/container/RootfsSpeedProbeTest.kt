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

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicReference

/** 测速探针契约测试：验证 DefaultSpeedProbe 的响应、超时、重定向与请求头边界。 */
class RootfsSpeedProbeTest {
    @Test
    fun `Given 预设速度映射 When 使用 FakeSpeedProbe 探测 Then 返回对应速度或兜底值`() {
        val fake =
            FakeSpeedProbe(
                speeds =
                    mapOf(
                        "https://fast.example.com/file" to 5_000_000L,
                        "https://slow.example.com/file" to 100_000L,
                        "https://down.example.com/file" to null,
                    ),
                fallback = 1_000L,
            )
        assertEquals("命中映射应返回预设速度", 5_000_000L, fake("https://fast.example.com/file"))
        assertEquals("命中映射应返回预设速度", 100_000L, fake("https://slow.example.com/file"))
        assertNull("显式 null 应覆盖兜底值", fake("https://down.example.com/file"))
        assertEquals("未命中映射应返回兜底速度", 1_000L, fake("https://unknown.example.com/file"))
    }

    @Test
    fun `Given HTTP 200 响应 When 探测 Then 返回正速度`() {
        val content = ByteArray(64 * 1024)
        LocalHttpServer { exchange ->
            exchange.sendResponseHeaders(200, content.size.toLong())
            exchange.responseBody.write(content)
        }.use { server ->
            val speed = DefaultSpeedProbe(sampleBytes = 16 * 1024, timeoutMs = 2_000)(server.url)
            assertNotNull("200 响应应返回速度", speed)
            assertTrue("返回速度应大于 0", speed!! > 0)
        }
    }

    @Test
    fun `Given HTTP 206 响应 When 探测 Then 返回正速度`() {
        val content = ByteArray(16 * 1024)
        LocalHttpServer { exchange ->
            exchange.responseHeaders.set("Content-Range", "bytes 0-16383/65536")
            exchange.sendResponseHeaders(206, content.size.toLong())
            exchange.responseBody.write(content)
        }.use { server ->
            val speed = DefaultSpeedProbe(sampleBytes = 16 * 1024, timeoutMs = 2_000)(server.url)
            assertNotNull("206 响应应返回速度", speed)
            assertTrue("返回速度应大于 0", speed!! > 0)
        }
    }

    @Test
    fun `Given HTTP 404 响应 When 探测 Then 返回 null`() {
        LocalHttpServer { exchange ->
            exchange.sendResponseHeaders(404, -1)
        }.use { server ->
            val speed = DefaultSpeedProbe()(server.url)
            assertNull("404 响应应返回 null", speed)
        }
    }

    @Test
    fun `Given 目标端口拒绝连接 When 探测 Then 返回 null`() {
        val port = ServerSocket(0).use { it.localPort }
        val speed = DefaultSpeedProbe(sampleBytes = 1024, timeoutMs = 500)("http://127.0.0.1:$port/file")
        assertNull("连接被拒绝应返回 null", speed)
    }

    @Test
    fun `Given 服务端响应超时 When 探测 Then 返回 null`() {
        LocalHttpServer { exchange ->
            Thread.sleep(1_000)
            exchange.sendResponseHeaders(200, -1)
        }.use { server ->
            val speed = DefaultSpeedProbe(sampleBytes = 1024, timeoutMs = 150)(server.url)
            assertNull("读取超时应返回 null", speed)
        }
    }

    @Test
    fun `Given 302 重定向 When 探测 Then 跟随重定向并返回速度`() {
        LocalHttpServer { exchange ->
            if (exchange.requestURI.path == "/file") {
                exchange.responseHeaders.set("Location", "http://127.0.0.1:${exchange.localAddress.port}/target")
                exchange.sendResponseHeaders(302, -1)
            } else {
                val content = ByteArray(32 * 1024)
                exchange.sendResponseHeaders(200, content.size.toLong())
                exchange.responseBody.write(content)
            }
        }.use { server ->
            val speed = DefaultSpeedProbe(sampleBytes = 16 * 1024, timeoutMs = 2_000)(server.url)
            assertNotNull("重定向后应返回速度", speed)
            assertTrue("返回速度应大于 0", speed!! > 0)
        }
    }

    @Test
    fun `Given 采样大小配置 When 探测 Then 发送对应 Range 与 identity 编码头`() {
        val rangeHeader = AtomicReference<String?>()
        val encodingHeader = AtomicReference<String?>()
        LocalHttpServer { exchange ->
            rangeHeader.set(exchange.requestHeaders.getFirst("Range"))
            encodingHeader.set(exchange.requestHeaders.getFirst("Accept-Encoding"))
            val content = ByteArray(16 * 1024)
            exchange.responseHeaders.set("Content-Range", "bytes 0-1023/65536")
            exchange.sendResponseHeaders(206, 1024)
            exchange.responseBody.write(content, 0, 1024)
        }.use { server ->
            val speed = DefaultSpeedProbe(sampleBytes = 1024, timeoutMs = 2_000)(server.url)
            assertNotNull("Range 响应应返回速度", speed)
            assertEquals("应发送字节范围请求", "bytes=0-1023", rangeHeader.get())
            assertEquals("应禁用压缩以保证测速口径一致", "identity", encodingHeader.get())
        }
    }

    @Test
    fun `Given 空响应体 When 探测 Then 返回 null`() {
        LocalHttpServer { exchange ->
            exchange.sendResponseHeaders(200, -1)
        }.use { server ->
            val speed = DefaultSpeedProbe()(server.url)
            assertNull("空响应应返回 null", speed)
        }
    }

    @Test
    fun `Given 非法采样参数 When 探测 Then 直接返回 null`() {
        assertNull(
            "sampleBytes 非正数应返回 null",
            DefaultSpeedProbe(sampleBytes = 0)("http://127.0.0.1:1/file"),
        )
        assertNull(
            "timeoutMs 非正数应返回 null",
            DefaultSpeedProbe(timeoutMs = 0)("http://127.0.0.1:1/file"),
        )
    }

    /** 本地回环 HTTP 服务器：测试不依赖任何外部服务。 */
    private class LocalHttpServer(
        private val handler: (HttpExchange) -> Unit,
    ) : Closeable {
        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val url: String get() = "http://127.0.0.1:${server.address.port}/file"

        init {
            server.createContext("/") { exchange ->
                try {
                    handler(exchange)
                } finally {
                    exchange.close()
                }
            }
            server.start()
        }

        override fun close() {
            server.stop(0)
        }
    }
}
