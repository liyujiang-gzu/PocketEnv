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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * 全局 curl 包装器（assets/guest/ubox-curl）的行为回归。
 *
 * 包装器安装为 /usr/local/bin/curl，覆盖终端与安装脚本里的全部 curl 调用；
 * 这里用假 curl 驱动真实脚本，验证参数过滤、断点续传、重试边界与流式透传，
 * 不依赖外部网络。
 */
class GuestCurlTest {
    private val wrapper: File? =
        listOf("app/src/main/assets/guest/ubox-curl", "src/main/assets/guest/ubox-curl")
            .map { File(it) }
            .firstOrNull { it.isFile }

    @Test
    fun `下载到文件时过滤超时并追加续传与重试参数`() {
        val result = runWithFakeCurl(okBody(), listOf("-fsSL", "--max-time", "300", "-m", "5", "--max-time=10", "-H", "User-Agent: test", "https://example.com/a.bin", "-o", "out.bin", "--progress-bar"))
        assertEquals(0, result.code)
        val args = result.calls.single()
        assertTrue("应保留原参数：$args", args.containsAll(listOf("-fsSL", "-H", "User-Agent: test", "https://example.com/a.bin", "-o", "out.bin", "--progress-bar")))
        assertFalse("应过滤 --max-time：$args", args.contains("--max-time") || args.contains("--max-time=10") || args.contains("300"))
        assertFalse("应过滤 -m：$args", args.contains("-m") || args.contains("5"))
        val resumeIndex = args.indexOf("-C")
        assertTrue("下载到文件应追加 -C -：$args", resumeIndex >= 0 && args.getOrNull(resumeIndex + 1) == "-")
        assertTrue("应追加连接超时：$args", args.contains("--connect-timeout"))
        assertTrue("应追加重试间隔：$args", args.contains("--retry-delay"))
    }

    @Test
    fun `组合短选项 -fsSLo 也识别为下载到文件`() {
        val result = runWithFakeCurl(okBody(), listOf("-fsSLo", "out.bin", "https://example.com/a.bin"))
        assertEquals(0, result.code)
        val args = result.calls.single()
        assertTrue("应追加 -C -：$args", args.contains("-C"))
        assertTrue("应保留 -fsSLo：$args", args.contains("-fsSLo"))
    }

    @Test
    fun `瞬时网络错误会循环续传直到成功`() {
        val result = runWithFakeCurl(failUntil(3, 28), listOf("-o", "out.bin", "https://example.com/a.bin"))
        assertEquals(0, result.code)
        assertEquals("前两次失败后应续传成功", 3, result.calls.size)
        for (args in result.calls) {
            assertTrue("每次续传都应带 -C -：$args", args.contains("-C"))
        }
    }

    @Test
    fun `瞬时网络错误最多重试八次`() {
        val result = runWithFakeCurl(failAlways(28), listOf("-o", "out.bin", "https://example.com/a.bin"))
        assertEquals(28, result.code)
        assertEquals(8, result.calls.size)
    }

    @Test
    fun `HTTP 错误快速失败不重试`() {
        val result = runWithFakeCurl(failAlways(22), listOf("-o", "out.bin", "https://example.com/a.bin"))
        assertEquals(22, result.code)
        assertEquals(1, result.calls.size)
    }

    @Test
    fun `流式管道不续传不重试`() {
        val result = runWithFakeCurl(failAlways(28), listOf("-fsSL", "https://example.com/install.sh"))
        assertEquals(28, result.code)
        assertEquals(1, result.calls.size)
        val args = result.calls.single()
        assertFalse("流式输出不能加 -C：$args", args.contains("-C"))
        assertFalse("流式输出不能加 --retry-delay：$args", args.contains("--retry-delay"))
    }

    @Test
    fun `输出到 stdout 时不按文件下载处理`() {
        val result = runWithFakeCurl(failAlways(28), listOf("-fsSL", "https://example.com/install.sh", "-o", "-"))
        assertEquals(28, result.code)
        assertEquals(1, result.calls.size)
        assertFalse("stdout 不能加 -C：${result.calls.single()}", result.calls.single().contains("-C"))
    }

    @Test
    fun `服务端不支持续传时退化为整包重下`() {
        val result = runWithFakeCurl(failResumeWith33(), listOf("-o", "out.bin", "https://example.com/a.bin"))
        assertEquals(0, result.code)
        assertEquals(2, result.calls.size)
        assertTrue("首次应带 -C：${result.calls[0]}", result.calls[0].contains("-C"))
        assertFalse("重试应去掉 -C：${result.calls[1]}", result.calls[1].contains("-C"))
        assertTrue("重试仍保留连接超时：${result.calls[1]}", result.calls[1].contains("--connect-timeout"))
    }

    @Test
    fun `用户已指定 -C 时不重复追加`() {
        val result = runWithFakeCurl(okBody(), listOf("-C", "100", "-o", "out.bin", "https://example.com/a.bin"))
        assertEquals(0, result.code)
        val args = result.calls.single()
        assertEquals("只保留用户自己的 -C：$args", 1, args.count { it == "-C" })
        assertTrue("保留用户续传偏移：$args", args.getOrNull(args.indexOf("-C") + 1) == "100")
    }

    private fun okBody(): String =
        """
        printf -- '--CALL--\n' >> "${'$'}FAKE_LOG"
        printf '%s\n' "${'$'}@" >> "${'$'}FAKE_LOG"
        exit 0
        """.trimIndent()

    private fun failAlways(exitCode: Int): String =
        """
        printf -- '--CALL--\n' >> "${'$'}FAKE_LOG"
        printf '%s\n' "${'$'}@" >> "${'$'}FAKE_LOG"
        exit $exitCode
        """.trimIndent()

    private fun failUntil(
        times: Int,
        exitCode: Int,
    ): String =
        """
        n=0
        [ -f "${'$'}FAKE_COUNT" ] && n=${'$'}(cat "${'$'}FAKE_COUNT")
        n=${'$'}((n + 1))
        echo "${'$'}n" > "${'$'}FAKE_COUNT"
        printf -- '--CALL--\n' >> "${'$'}FAKE_LOG"
        printf '%s\n' "${'$'}@" >> "${'$'}FAKE_LOG"
        [ "${'$'}n" -lt $times ] && exit $exitCode
        exit 0
        """.trimIndent()

    private fun failResumeWith33(): String =
        """
        printf -- '--CALL--\n' >> "${'$'}FAKE_LOG"
        printf '%s\n' "${'$'}@" >> "${'$'}FAKE_LOG"
        for a in "${'$'}@"; do [ "${'$'}a" = "-C" ] && exit 33; done
        exit 0
        """.trimIndent()

    private fun runWithFakeCurl(
        body: String,
        args: List<String>,
    ): Result {
        assumeTrue("需要 bash", File("/bin/bash").exists())
        val script = wrapper ?: return Result(0, emptyList())
        val dir = Files.createTempDirectory("guest-curl-test").toFile()
        try {
            val fake = File(dir, "fake-curl")
            fake.writeText("#!/bin/bash\n$body\n")
            fake.setExecutable(true)
            val log = File(dir, "calls.log")
            val env = mapOf("UBOX_CURL" to fake.absolutePath, "UBOX_CURL_RETRY_DELAY" to "0", "FAKE_LOG" to log.absolutePath, "FAKE_COUNT" to File(dir, "count").absolutePath)
            val builder = ProcessBuilder(listOf("bash", script.absolutePath) + args)
            builder.redirectErrorStream(true)
            builder.environment().putAll(env)
            val process = builder.start()
            val output = process.inputStream.bufferedReader().readText()
            val code = process.waitFor()
            val calls = parseCalls(log)
            return Result(code, calls, output)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun parseCalls(log: File): List<List<String>> {
        if (!log.isFile) return emptyList()
        val calls = ArrayList<List<String>>()
        var current: MutableList<String>? = null
        for (line in log.readLines()) {
            if (line == "--CALL--") {
                current = ArrayList()
                calls.add(current)
            } else {
                current?.add(line)
            }
        }
        return calls
    }

    private data class Result(
        val code: Int,
        val calls: List<List<String>>,
        val output: String = "",
    )
}
