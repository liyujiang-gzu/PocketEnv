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
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * 共享下载器（assets/guest/ubox-fetch）的行为回归。
 *
 * 该脚本被 ubox-node / ubox-install / ubox-android-sdk / ubox-rust 复用，是直装工具
 * 「下载 + SHA-256 校验 + 多源回退」的唯一实现；JVM 侧测试只能断言生成的命令字符串，
 * 无法保护这段逻辑。这里用真实 bash 驱动它，用 file:// 本地文件替代网络，不依赖外部服务。
 */
class GuestFetchTest {
    private val guestDir: File? =
        listOf("app/src/main/assets/guest", "src/main/assets/guest")
            .map { File(it) }
            .firstOrNull { it.isDirectory }

    /** 所有 shell 脚本（含被 source 的 ubox-fetch）至少要能被 bash 解析，否则安装命令一跑就语法错误。 */
    @Test
    fun `所有 guest shell 脚本都能被 bash 解析`() {
        val dir = guestDir ?: return
        for (file in dir.listFiles { candidate -> candidate.name.startsWith("ubox-") } ?: emptyArray()) {
            val shebang = file.readLines().firstOrNull()
            if (shebang != "#!/bin/bash" && shebang != "#!/bin/sh") continue
            assumeTrue("需要 bash 才能做语法检查", bashAvailable())
            val (code, output) = runProcess(mapOf(), "-n", file.absolutePath)
            assertEquals("${file.name} 语法错误：$output", 0, code)
        }
    }

    /** 终端里执行的 curl 下载都必须显示进度条，避免长时间静默让人误以为卡死。 */
    @Test
    fun `guest 脚本里的 curl 下载都带进度条`() {
        val dir = guestDir ?: return
        val offenders =
            (dir.listFiles() ?: emptyArray())
                .filter { it.isFile }
                .flatMap { file ->
                    file
                        .readLines()
                        .filter(::lacksProgressBar)
                        .map { "${file.name}: ${it.trim()}" }
                }
        org.junit.Assert.assertTrue("以下 curl 下载缺少 --progress-bar：$offenders", offenders.isEmpty())
    }

    /** 开源版 GitHub 下载统一走直连：guest 脚本不得再内置 ghproxy/gh-proxy 前缀。 */
    @Test
    fun `guest 脚本不内置 GitHub 代理前缀`() {
        val dir = guestDir ?: return
        val offenders =
            (dir.listFiles() ?: emptyArray())
                .filter { it.isFile }
                .flatMap { file ->
                    file
                        .readLines()
                        .filter { it.contains("gh-proxy") || it.contains("ghproxy") }
                        .map { "${file.name}: ${it.trim()}" }
                }
        org.junit.Assert.assertTrue("以下脚本仍内置 GitHub 代理：$offenders", offenders.isEmpty())
    }

    /** 源地址归一、去重追加，以及下载失败 / 校验失败时的回退语义。 */
    @Test
    fun `ubox-fetch 归一源地址并按源回退`() {
        assumeTrue("需要 bash 才能执行下载逻辑", bashAvailable())
        val dir = guestDir ?: return
        assumeTrue(
            "需要 curl 才能执行下载逻辑",
            runScript(mapOf(), "command -v curl").first == 0,
        )
        val script =
            listOf(
                "set -u",
                ". \"\$UBOX_FETCH\" || exit 9",
                "tmp=\$(mktemp -d)",
                "trap 'rm -rf \"\$tmp\"' EXIT",
                "printf 'good' > \"\$tmp/good.txt\"",
                "want=\$(sha256sum \"\$tmp/good.txt\" | cut -d' ' -f1)",
                "echo \"A1=\$(artifact_url https://m.example/node node-v22.tar.xz v22.24.0)\"",
                "echo \"A2=\$(artifact_url https://m.example/node/v22.24.0/node-v22.tar.xz node-v22.tar.xz v22.24.0)\"",
                "echo \"A3=\$(artifact_url https://m.example/dl/node.tar.xz node-v22.tar.xz v22.24.0)\"",
                "echo \"B1=\$(source_base https://m.example/sdk/)\"",
                "echo \"B2=\$(source_base https://m.example/sdk/p.zip)\"",
                "urls=()",
                "append_source urls \"https://x.example/a\"",
                "append_source urls \"https://x.example/a\"",
                "append_source urls \"\"",
                "append_source urls \"https://x.example/b\"",
                "echo \"C=\$(declare -p urls)\"",
                "download_verified \"\$tmp/out.txt\" \"\$want\" file://\$tmp/missing.txt file://\$tmp/good.txt || exit 3",
                "echo \"D=\$(cat \"\$tmp/out.txt\")\"",
                "if download_verified \"\$tmp/out2.txt\" deadbeef file://\$tmp/good.txt; then echo MISMATCH_ACCEPTED; exit 4; fi",
                "echo E=REJECTED",
                "sha1=\$(sha1sum \"\$tmp/good.txt\" | cut -d' ' -f1)",
                "download_verified_sha1 \"\$tmp/out3.txt\" \"\$sha1\" file://\$tmp/missing.txt file://\$tmp/good.txt || exit 5",
                "echo \"F=\$(cat \"\$tmp/out3.txt\")\"",
                "if download_verified_sha1 \"\$tmp/out4.txt\" deadbeef file://\$tmp/good.txt; then echo SHA1_MISMATCH_ACCEPTED; exit 6; fi",
                "echo G=REJECTED",
            ).joinToString("\n")
        val (code, output) =
            runScript(mapOf("UBOX_FETCH" to File(dir, "ubox-fetch").absolutePath), script)
        assertEquals("下载逻辑退出码应为 0，实际输出:\n$output", 0, code)
        assertOutput("目录基地址应补版本子目录", output, "A1=https://m.example/node/v22.24.0/node-v22.tar.xz")
        assertOutput("完整文件地址应原样返回", output, "A2=https://m.example/node/v22.24.0/node-v22.tar.xz")
        assertOutput("带扩展名的地址应原样返回", output, "A3=https://m.example/dl/node.tar.xz")
        assertOutput("基地址应去掉结尾斜杠", output, "B1=https://m.example/sdk")
        assertOutput("完整 zip 地址应回退成目录基地址", output, "B2=https://m.example/sdk")
        assertOutput("重复与空源应去重", output, "declare -a urls=")
        org.junit.Assert.assertFalse(
            "去重失败（重复元素仍保留）:\n$output",
            output.contains("https://x.example/a https://x.example/a"),
        )
        assertOutput("去重后应保留 b", output, "[1]=\"https://x.example/b\"")
        assertOutput("首个源下载失败后应回退到下一个源", output, "D=good")
        assertOutput("sha256 不匹配应拒绝并回退", output, "E=REJECTED")
        assertOutput("sha1 校验通过后应落盘", output, "F=good")
        assertOutput("sha1 不匹配应拒绝并回退", output, "G=REJECTED")
    }

    /** Node.js/Python 在菜单里选定下载源后只下载该源，失败不切内置兜底源。 */
    @Test
    fun `Node 与 Python 选定下载源只使用该源`() {
        assumeTrue("需要 bash 才能执行安装脚本", bashAvailable())
        val (nodeCode, nodeUrls) =
            downloadUrls("ubox-node", "24.24.0", "https://mirror.example/node")
        assertEquals("Node 安装脚本应成功走到下载阶段:\n$nodeUrls", 0, nodeCode)
        assertEquals(
            "https://mirror.example/node/v24.24.0/node-v24.24.0-linux-arm64.tar.xz\n",
            nodeUrls,
        )
        val (pythonCode, pythonUrls) =
            downloadUrls("ubox-python", "3.13.18", "https://mirror.example/python")
        assertEquals("Python 安装脚本应成功走到下载阶段:\n$pythonUrls", 0, pythonCode)
        assertEquals(
            "https://mirror.example/python/cpython-3.13.18%2B20261215-aarch64-unknown-linux-gnu-install_only.tar.gz\n",
            pythonUrls,
        )
    }

    /** 运行安装脚本到下载阶段：用桩 ubox-fetch 打印最终待下载 URL 列表，不访问网络。 */
    private fun downloadUrls(
        scriptName: String,
        vararg args: String,
    ): Pair<Int, String> {
        val dir = guestDir ?: return 0 to ""
        val tmp = Files.createTempDirectory("ubox-source-test").toFile()
        try {
            val bin = File(tmp, "bin").apply { mkdirs() }
            File(bin, "dpkg").apply {
                writeText("#!/bin/sh\nexit 0\n")
                setExecutable(true)
            }
            val realFetch = File(dir, "ubox-fetch").absolutePath
            val fetch =
                File(tmp, "ubox-fetch").apply {
                    writeText(
                        ". \"$realFetch\"\n" +
                            "download_verified() { shift 2; printf '%s\\n' \"\$@\"; exit 0; }\n",
                    )
                }
            val env =
                mapOf(
                    "PATH" to bin.absolutePath + ":" + System.getenv("PATH"),
                    "UBOX_FETCH" to fetch.absolutePath,
                )
            return runProcess(env, File(dir, scriptName).absolutePath, *args)
        } finally {
            tmp.deleteRecursively()
        }
    }

    private fun bashAvailable(): Boolean = File("/bin/bash").exists()

    private fun runScript(
        env: Map<String, String>,
        script: String,
    ): Pair<Int, String> = runProcess(env, "-c", script)

    private fun runProcess(
        env: Map<String, String>,
        vararg args: String,
    ): Pair<Int, String> {
        val builder = ProcessBuilder(listOf("bash") + args)
        builder.redirectErrorStream(true)
        builder.environment().putAll(env)
        val process = builder.start()
        val output = process.inputStream.bufferedReader().readText()
        return process.waitFor() to output
    }

    private fun assertOutput(
        message: String,
        output: String,
        line: String,
    ) {
        org.junit.Assert.assertTrue(
            "$message，实际输出:\n$output",
            output.contains(line),
        )
    }
}
