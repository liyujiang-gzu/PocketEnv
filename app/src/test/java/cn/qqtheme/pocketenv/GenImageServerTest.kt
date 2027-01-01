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
package cn.qqtheme.pocketenv

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Gen Image 连接器服务行为：真实启动 Node 脚本，对本地假端点验证 MCP 工具契约。 */
class GenImageServerTest {
    private lateinit var workDir: File
    private var endpoint: FakeEndpoint? = null
    private var client: NodeClient? = null

    @Before
    fun setUp() {
        workDir = Files.createTempDirectory("gen-image-test").toFile()
    }

    @After
    fun tearDown() {
        client?.close()
        endpoint?.close()
        workDir.deleteRecursively()
    }

    @Test
    fun `服务脚本可被 node 语法检查通过`() {
        Assume.assumeTrue("Node.js 不可用，跳过", commandAvailable("node"))
        val path = serverScript()
        Assume.assumeTrue("未找到服务脚本", path.isFile)

        val process = ProcessBuilder("node", "--check", path.absolutePath).start()
        val done = process.waitFor(30, TimeUnit.SECONDS)
        if (!done) process.destroyForcibly()
        assertTrue("node --check 执行超时", done)
        assertTrue(
            "gen-image-mcp.cjs 语法错误：\n" + process.errorStream.bufferedReader().readText(),
            process.exitValue() == 0,
        )
    }

    @Test
    fun `脱离应用目录启动仍可响应 tools list 且 stream 为可选字段`() {
        startClient()
        val response = client!!.call("""{"jsonrpc":"2.0","id":1,"method":"tools/list"}""", id = 1)
        assertTrue("应声明 generate_image 工具", response.contains("\"name\":\"generate_image\""))
        assertTrue("应声明 stream 字段", response.contains("\"stream\":{\"type\":\"boolean\""))
        assertTrue(
            "stream 不得进入必填列表",
            response.contains("\"required\":[\"prompt\",\"output_path\"]"),
        )
        assertFalse(
            "stream 不应是必填项",
            response.contains("\"required\":[\"prompt\",\"output_path\",\"stream\"]"),
        )
    }

    @Test
    fun `未显式传 stream 时请求体不包含该字段`() {
        val fake = startClient()
        val output = File(workDir, "default.png")
        val response =
            client!!.call(
                generateRequest(
                    id = 2,
                    prompt = "a cat",
                    output = output,
                ),
                id = 2,
            )
        assertTrue("应返回成功结果：$response", response.contains("\"structuredContent\""))
        assertArrayEquals(FAKE_IMAGE, output.readBytes())
        val body = fake.requests.single()
        assertTrue("应转发 prompt", body.contains("\"prompt\":\"a cat\""))
        assertTrue("应使用配置的模型", body.contains("\"model\":\"model-a\""))
        assertFalse("默认请求体不应包含 stream：$body", body.contains("\"stream\""))
    }

    @Test
    fun `地址已带版本段时按填写版本请求`() {
        val fake = startClient(baseSuffix = "/v3")
        val output = File(workDir, "v3.png")
        val response =
            client!!.call(
                generateRequest(
                    id = 4,
                    prompt = "a bird",
                    output = output,
                ),
                id = 4,
            )
        assertTrue("应返回成功结果：$response", response.contains("\"structuredContent\""))
        assertEquals(listOf("/v3/images/generations"), fake.paths)
    }

    @Test
    fun `显式传 stream 时请求体透传该字段`() {
        val fake = startClient()
        val output = File(workDir, "stream.png")
        val response =
            client!!.call(
                generateRequest(
                    id = 3,
                    prompt = "a dog",
                    output = output,
                    stream = "true",
                ),
                id = 3,
            )
        assertTrue("应返回成功结果：$response", response.contains("\"structuredContent\""))
        assertArrayEquals(FAKE_IMAGE, output.readBytes())
        val body = fake.requests.single()
        assertTrue("显式 stream 应透传：$body", body.contains("\"stream\":true"))
    }

    private fun generateRequest(
        id: Int,
        prompt: String,
        output: File,
        stream: String? = null,
    ): String {
        val streamField = if (stream == null) "" else ",\"stream\":$stream"
        return """{"jsonrpc":"2.0","id":$id,"method":"tools/call","params":{"name":"generate_image","arguments":{"prompt":"$prompt","output_path":"${output.absolutePath}","model":"model-a"$streamField}}}"""
    }

    private fun startClient(baseSuffix: String = ""): FakeEndpoint {
        Assume.assumeTrue("Node.js 不可用，跳过", commandAvailable("node"))
        val path = serverScript()
        Assume.assumeTrue("未找到服务脚本", path.isFile)
        val fake = FakeEndpoint().also { endpoint = it }
        client =
            NodeClient(
                script = path,
                workDir = workDir,
                env =
                    mapOf(
                        "GEN_IMAGE_BASE_URL" to fake.baseUrl + baseSuffix,
                        "GEN_IMAGE_API_KEY" to "test-key",
                        "GEN_IMAGE_MODEL" to "model-a",
                        "GEN_IMAGE_AUTO_FALLBACK" to "false",
                    ),
            ).also { it.start() }
        return fake
    }

    private fun serverScript(): File =
        File("src/main/assets/guest/gen-image-mcp.cjs")
            .let { if (it.isFile) it else File("app/src/main/assets/guest/gen-image-mcp.cjs") }

    private fun commandAvailable(command: String): Boolean {
        val process = ProcessBuilder("bash", "-lc", "command -v $command").start()
        val done = process.waitFor(10, TimeUnit.SECONDS)
        if (!done) process.destroyForcibly()
        return done && process.exitValue() == 0
    }

    /** 本地假 OpenAI Images 端点：记录请求体并返回固定图片。 */
    private class FakeEndpoint : AutoCloseable {
        val requests = CopyOnWriteArrayList<String>()
        val paths = CopyOnWriteArrayList<String>()
        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)

        val baseUrl: String get() = "http://127.0.0.1:${server.address.port}"

        init {
            listOf("/v1/images/generations", "/v3/images/generations").forEach { path ->
                server.createContext(path) { exchange ->
                    paths.add(exchange.requestURI.path)
                    val body = exchange.requestBody.bufferedReader().use { it.readText() }
                    requests.add(body)
                    val base64 = Base64.getEncoder().encodeToString(FAKE_IMAGE)
                    val payload =
                        """{"data":[{"b64_json":"$base64","mime_type":"image/png"}]}""".toByteArray()
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, payload.size.toLong())
                    exchange.responseBody.use { it.write(payload) }
                }
            }
            server.start()
        }

        override fun close() {
            server.stop(0)
        }
    }

    /** 启动 Node MCP 子进程，按行发送 JSON-RPC 并按 id 等待响应。 */
    private class NodeClient(
        script: File,
        workDir: File,
        env: Map<String, String>,
    ) : AutoCloseable {
        private val process: Process =
            ProcessBuilder("node", script.absolutePath)
                .directory(workDir)
                .also { builder -> builder.environment().putAll(env) }
                .start()
        private val lines = LinkedBlockingQueue<String>()

        fun start() {
            Thread(
                {
                    process.inputStream.bufferedReader().use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            lines.offer(line)
                        }
                    }
                },
                "gen-image-stdout",
            ).apply { isDaemon = true }.start()
            Thread(
                {
                    process.errorStream.bufferedReader().use { reader ->
                        while (reader.readLine() != null) {
                            // 排空 stderr，避免子进程管道写满阻塞
                        }
                    }
                },
                "gen-image-stderr",
            ).apply { isDaemon = true }.start()
        }

        fun call(
            json: String,
            id: Int,
        ): String {
            process.outputStream.write((json + "\n").toByteArray())
            process.outputStream.flush()
            val deadline = System.currentTimeMillis() + 15_000
            while (System.currentTimeMillis() < deadline) {
                val line = lines.poll(deadline - System.currentTimeMillis(), TimeUnit.MILLISECONDS) ?: break
                if (line.contains("\"id\":$id")) return line
            }
            throw AssertionError("等待 MCP 响应超时（id=$id）")
        }

        override fun close() {
            process.destroyForcibly()
            process.waitFor(5, TimeUnit.SECONDS)
        }
    }

    private companion object {
        private val FAKE_IMAGE = byteArrayOf(1, 2, 3, 4)
    }
}
