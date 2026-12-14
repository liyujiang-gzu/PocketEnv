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

import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/** Gen Image 连接器服务脚本：必须是语法合法的 Node 脚本，且不引入 npm 依赖。 */
class GenImageServerTest {
    @Test
    fun `服务脚本可被 node 语法检查通过`() {
        val node = "node"
        val path =
            File("src/main/assets/guest/gen-image-mcp.cjs")
                .let { if (it.isFile) it else File("app/src/main/assets/guest/gen-image-mcp.cjs") }
        Assume.assumeTrue("Node.js 不可用，跳过", commandAvailable(node))
        Assume.assumeTrue("未找到服务脚本", path.isFile)

        val process = ProcessBuilder(node, "--check", path.absolutePath).start()
        val done = process.waitFor(30, TimeUnit.SECONDS)
        if (!done) process.destroyForcibly()
        assertTrue("node --check 执行超时", done)
        assertTrue(
            "gen-image-mcp.cjs 语法错误：\n" + process.errorStream.bufferedReader().readText(),
            process.exitValue() == 0,
        )
    }

    @Test
    fun `服务脚本只依赖 Node 内建模块`() {
        val path =
            File("src/main/assets/guest/gen-image-mcp.cjs")
                .let { if (it.isFile) it else File("app/src/main/assets/guest/gen-image-mcp.cjs") }
        Assume.assumeTrue("未找到服务脚本", path.isFile)
        val source = path.readText()
        assertTrue("不应出现 node_modules 路径", !source.contains("node_modules"))
        // 每个 require("...") 都必须以 node: 开头，杜绝引入任何 npm 包。
        val requires = Regex("require\\(\"([^\"]+)\"\\)").findAll(source).map { it.groupValues[1] }.toList()
        assertTrue("应至少 require 一个内建模块", requires.isNotEmpty())
        for (mod in requires) {
            assertTrue("require 引入了非内建模块: $mod", mod.startsWith("node:"))
        }
    }

    private fun commandAvailable(command: String): Boolean {
        val process = ProcessBuilder("bash", "-lc", "command -v $command").start()
        val done = process.waitFor(10, TimeUnit.SECONDS)
        if (!done) process.destroyForcibly()
        return done && process.exitValue() == 0
    }

    @Test
    fun `stream 为可选且默认不发送`() {
        val source = readServerSource()
        assertTrue("工具声明应含 stream 字段", source.contains("stream: {"))
        // stream 不得进入 required，否则每次调用都会被强制传。
        assertTrue(
            "stream 不应是必填项",
            source.contains("required: [\"prompt\", \"output_path\"]") && !source.contains("\"stream\""),
        )
        // 只有显式给出时才写入请求体，默认不发送以适配拒绝该字段的服务。
        assertTrue("应仅在显式给出时透传 stream", source.contains("args.stream !== undefined"))
    }

    private fun readServerSource(): String {
        val path =
            File("src/main/assets/guest/gen-image-mcp.cjs")
                .let { if (it.isFile) it else File("app/src/main/assets/guest/gen-image-mcp.cjs") }
        Assume.assumeTrue("未找到服务脚本", path.isFile)
        return path.readText()
    }
}
