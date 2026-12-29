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

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/**
 * JSONC 读写器（assets/guest/ubox-jsonc.cjs）的行为回归。
 *
 * MiMoCode 的 MCP 注册直接写用户的 mimocode.json(c)，JVM 侧测试只能断言生成命令的字符串；
 * 这里用真实 Node 执行脚本，验证注释、尾逗号与同名项替换，避免配置被静默写坏。
 */
class GuestJsoncTest {
    private lateinit var workDir: File

    private val guestDir: File? =
        listOf("app/src/main/assets/guest", "src/main/assets/guest")
            .map { File(it) }
            .firstOrNull { it.isDirectory }

    @Before
    fun setUp() {
        workDir = Files.createTempDirectory("guest-jsonc-test").toFile()
    }

    @After
    fun tearDown() {
        workDir.deleteRecursively()
    }

    @Test
    fun `JSONC 新增与移除 MCP 配置并保留注释`() {
        val script = requireScript()
        val file = File(workDir, "mimocode.jsonc")
        file.writeText(
            """
            {
              // keep me
              "${'$'}schema": "https://mimo.xiaomi.com/mimocode/config.json",
              "model": "xiaomi/mimo",
            }
            """.trimIndent() + "\n",
        )

        val aiSearch = """{"type":"local","command":["playwright","mcp","--headless"]}"""
        val (addCode, addOut) = runNode(script, "add", file.absolutePath, "ai-search", aiSearch)
        assertEquals("新增 MCP 配置失败：\n$addOut", 0, addCode)
        val afterAdd = file.readText()
        assertTrue("应保留原有注释", afterAdd.contains("// keep me"))
        assertTrue(
            "应写入 ai-search 配置",
            afterAdd.contains("\"ai-search\"") && afterAdd.contains("\"command\":[\"playwright\",\"mcp\",\"--headless\"]"),
        )

        val genImage = """{"type":"local","command":["/usr/local/bin/gen-image-mcp-run"]}"""
        val (secondCode, secondOut) = runNode(script, "add", file.absolutePath, "gen-image", genImage)
        assertEquals("追加第二个 MCP 配置失败：\n$secondOut", 0, secondCode)
        assertTrue("应保留已有项", file.readText().contains("\"ai-search\"") && file.readText().contains("\"gen-image\""))

        val sculta = """{"type":"local","command":["sculta-3d-mcp"]}"""
        val (replaceCode, replaceOut) = runNode(script, "add", file.absolutePath, "ai-search", sculta)
        assertEquals("替换已有 MCP 配置失败：\n$replaceOut", 0, replaceCode)
        val afterReplace = file.readText()
        assertTrue("应写入新配置", afterReplace.contains("\"sculta-3d-mcp\""))
        assertFalse("旧配置应被替换", afterReplace.contains("\"playwright\""))

        val (removeCode, removeOut) = runNode(script, "remove", file.absolutePath, "gen-image")
        assertEquals("移除 MCP 配置失败：\n$removeOut", 0, removeCode)
        val afterRemove = file.readText()
        assertFalse("应移除 gen-image", afterRemove.contains("\"gen-image\""))
        assertTrue("仍应保留 ai-search", afterRemove.contains("\"ai-search\""))
        assertTrue("仍应保留注释", afterRemove.contains("// keep me"))
    }

    @Test
    fun `JSONC 目标文件不存在时自动创建父目录`() {
        val script = requireScript()
        val file = File(workDir, "nested/mimocode.json")
        val entry = """{"type":"local","command":["ai-search-mcp"]}"""

        val (code, output) = runNode(script, "add", file.absolutePath, "ai-search", entry)
        assertEquals("创建配置文件失败：\n$output", 0, code)
        assertTrue("应自动创建父目录与配置文件", file.isFile)
        val text = file.readText()
        assertTrue("应包含 mcp 对象", text.contains("\"mcp\""))
        assertTrue("应包含注册项", text.contains("\"ai-search\"") && text.contains("\"ai-search-mcp\""))
    }

    private fun requireScript(): File {
        assumeTrue("Node.js 不可用，跳过", commandAvailable("node"))
        val path = File(guestDir, "ubox-jsonc.cjs")
        assumeTrue("未找到 ubox-jsonc.cjs", path.isFile)
        return path
    }

    private fun commandAvailable(command: String): Boolean {
        val process = ProcessBuilder("bash", "-lc", "command -v $command").start()
        val done = process.waitFor(10, TimeUnit.SECONDS)
        if (!done) process.destroyForcibly()
        return done && process.exitValue() == 0
    }

    private fun runNode(
        script: File,
        vararg args: String,
    ): Pair<Int, String> {
        val process =
            ProcessBuilder(listOf("node", script.absolutePath) + args)
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().readText()
        val done = process.waitFor(30, TimeUnit.SECONDS)
        if (!done) process.destroyForcibly()
        assertTrue("node 执行超时", done)
        return process.exitValue() to output
    }
}
