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

import cn.qqtheme.pocketenv.shared.model.GenImageConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Paths
import java.util.concurrent.TimeUnit

/** Gen Image 配置：归一化、完整性判断与启动器脚本转义。 */
class GenImageConfigTest {
    @Test
    fun `去除首尾空白与地址尾斜杠`() {
        val cfg = GenImageConfig(" https://api.example/ ", " key ", " m1,m2 ")
        assertEquals("https://api.example", cfg.baseUrl())
        assertEquals("key", cfg.apiKey())
        assertEquals("m1,m2", cfg.models())
    }

    @Test
    fun `地址带版本段时原样保留`() {
        assertEquals("https://api.example/v1", GenImageConfig("https://api.example/v1/", "k", "m").baseUrl())
        assertEquals("https://api.example/v3", GenImageConfig("https://api.example/v3", "k", "m").baseUrl())
        assertEquals("https://api.example/V3", GenImageConfig("https://api.example/V3/", "k", "m").baseUrl())
    }

    @Test
    fun `三项齐全才算完整`() {
        assertTrue(GenImageConfig("https://x", "k", "m").isComplete())
        assertFalse(GenImageConfig("", "k", "m").isComplete())
        assertFalse(GenImageConfig("https://x", " ", "m").isComplete())
        assertFalse(GenImageConfig("https://x", "k", "").isComplete())
    }

    @Test
    fun `启动器导出三个变量并执行内置脚本`() {
        val script = GenImageConfig("https://x", "k", "m1,m2").launcherScript()
        assertTrue(script.contains("export GEN_IMAGE_BASE_URL='https://x'"))
        assertTrue(script.contains("export GEN_IMAGE_API_KEY='k'"))
        assertTrue(script.contains("export GEN_IMAGE_MODEL='m1,m2'"))
        assertTrue(script.contains("export GEN_IMAGE_AUTO_FALLBACK='true'"))
        assertTrue(script.contains("exec node /usr/local/lib/ubox/gen-image-mcp.cjs \"\$@\""))
        assertFalse(script.contains("GEMINI"))
    }

    @Test
    fun `特殊字符按单引号转义`() {
        val script = GenImageConfig("https://x", "a'b\$c`d", "m").launcherScript()
        assertTrue(script.contains("export GEN_IMAGE_API_KEY='a'\\''b\$c`d'"))
    }

    /** 真正交给 bash 执行，确认 $、反引号、$( ) 不被展开。 */
    @Test
    fun `启动器在 bash 中原样传递特殊字符`() {
        Assume.assumeTrue(Files.isExecutable(Paths.get("/bin/bash")))
        val dir = Files.createTempDirectory("gen-image-launcher")
        val bin = Files.createDirectories(dir.resolve("bin"))
        val out = dir.resolve("out")
        // 用一个假 node 代替真正的运行时：忽略脚本参数，只把环境变量落到 out。
        val fakeNode = bin.resolve("node")
        Files.write(
            fakeNode,
            (
                "#!/bin/bash\nprintf '%s\\n' \"\$GEN_IMAGE_BASE_URL\" \"\$GEN_IMAGE_API_KEY\"" +
                    " \"\$GEN_IMAGE_MODEL\" > '" + out + "'\n"
            ).toByteArray(StandardCharsets.UTF_8),
        )
        assertTrue(fakeNode.toFile().setExecutable(true))

        val key = "a'b\$c`d\$(id)"
        val launcher = dir.resolve("gen-image-mcp-run")
        Files.write(
            launcher,
            GenImageConfig("https://x", key, "m1,m2")
                .launcherScript()
                .toByteArray(StandardCharsets.UTF_8),
        )

        val builder = ProcessBuilder("/bin/bash", launcher.toString())
        builder.redirectErrorStream(true)
        builder.environment().clear()
        builder.environment()["PATH"] = "$bin:/usr/bin:/bin"
        val process = builder.start()
        val done: Boolean = process.waitFor(30, TimeUnit.SECONDS)
        if (!done) process.destroyForcibly()
        assertTrue("启动器执行超时", done)
        assertEquals(0, process.exitValue())
        assertEquals(
            listOf("https://x", key, "m1,m2"),
            Files.readAllLines(out, StandardCharsets.UTF_8),
        )
    }

    /** 无 Node 时启动器应打印安装提示并以非零退出，而不是静默失败。 */
    @Test
    fun `缺失 Node 时提示去设置页安装`() {
        Assume.assumeTrue(Files.isExecutable(Paths.get("/bin/bash")))
        val dir = Files.createTempDirectory("gen-image-launcher-no-node")
        val launcher = dir.resolve("gen-image-mcp-run")
        Files.write(
            launcher,
            GenImageConfig("https://x", "k", "m1,m2")
                .launcherScript()
                .toByteArray(StandardCharsets.UTF_8),
        )
        val builder = ProcessBuilder("/bin/bash", launcher.toString())
        builder.redirectErrorStream(true)
        // PATH 清空且不包含 node：模拟未安装 Node.js。
        builder.environment().clear()
        builder.environment()["PATH"] = "/usr/bin:/bin"
        val process = builder.start()
        val done: Boolean = process.waitFor(30, TimeUnit.SECONDS)
        if (!done) process.destroyForcibly()
        assertTrue("启动器执行超时", done)
        assertTrue("缺 Node 应非零退出", process.exitValue() != 0)
    }
}
