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
package cn.qqtheme.pocketenv.project.repository

import android.content.Context
import cn.qqtheme.pocketenv.api.GuestScriptApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.function.Consumer

/** 项目台仓库经 [GuestScriptApi] 执行脚本，便于测试替换进程层。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectRepositoryTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `普通脚本经注入接口执行并换算秒级超时`() {
        val api = RecordingScriptApi()
        val repository = ProjectRepository(context, api)

        val output = repository.runScript("echo hi", 20)

        assertEquals("fake", output)
        assertSame(context, api.lastContext)
        assertEquals("echo hi", api.lastScript)
        assertEquals(20_000L, api.lastTimeoutMs)
        assertEquals(null, api.lastOnLine)
    }

    @Test
    fun `流式脚本经注入接口执行并转发逐行回调`() {
        val api = RecordingScriptApi()
        val repository = ProjectRepository(context, api)
        val lines = ArrayList<String>()

        val output = repository.runScript("echo lines", 30, Consumer { lines.add(it) })

        assertEquals("streamed", output)
        assertEquals("echo lines", api.lastScript)
        assertEquals(30_000L, api.lastTimeoutMs)
        assertEquals(listOf("line-1", "line-2"), lines)
    }

    @Test
    fun `工作区目录脚本只取一级子目录并按名排序`() {
        val api = RecordingScriptApi()
        val repository = ProjectRepository(context, api)

        repository.listWorkspaceDirs("/root/work")

        val script = api.lastScript.orEmpty()
        assertEquals("应在工作区内执行", true, script.startsWith("cd '/root/work'"))
        assertEquals("应只列一级目录", true, script.contains("-mindepth 1 -maxdepth 1 -type d"))
        assertEquals(20_000L, api.lastTimeoutMs)
    }

    @Test
    fun `拉取推送克隆强制打印进度`() {
        val api = RecordingScriptApi()
        val repository = ProjectRepository(context, api)
        val onLine = Consumer<String> { }

        repository.gitPull("/root/work/web", onLine)
        assertEquals("cd '/root/work/web' && git pull --progress", api.lastScript)

        repository.gitPush("/root/work/web", onLine)
        assertEquals("cd '/root/work/web' && git push --progress", api.lastScript)

        repository.clone("/root/work", "https://github.com/me/repo.git", onLine)
        assertEquals(
            "cd '/root/work' && git clone --progress 'https://github.com/me/repo.git'",
            api.lastScript,
        )
    }

    @Test
    fun `HyperFrames 状态检测与创建脚本`() {
        val api = RecordingScriptApi()
        val repository = ProjectRepository(context, api)

        repository.hyperframesStatus()
        val statusScript = api.lastScript.orEmpty()
        assertTrue("应检测 hyperframes 命令", statusScript.contains("command -v hyperframes"))
        assertTrue("应输出可解析的标记", statusScript.contains("echo hyperframes=1") && statusScript.contains("echo hyperframes=0"))

        repository.createHyperframes("~/work", "hello-video")
        assertTrue(
            "应在解析后的工作区执行 hyperframes init",
            api.lastScript.orEmpty().contains("mkdir -p '/root/work' && cd '/root/work' && hyperframes init 'hello-video'"),
        )
        assertEquals(300_000L, api.lastTimeoutMs)
    }

    private class RecordingScriptApi : GuestScriptApi {
        var lastContext: Context? = null
        var lastScript: String? = null
        var lastTimeoutMs: Long? = null
        var lastOnLine: Consumer<String>? = null

        override fun runScript(
            context: Context,
            script: String,
            timeoutMs: Long,
        ): String {
            lastContext = context
            lastScript = script
            lastTimeoutMs = timeoutMs
            return "fake"
        }

        override fun runScriptStreaming(
            context: Context,
            script: String,
            timeoutMs: Long,
            onLine: Consumer<String>,
        ): String {
            lastContext = context
            lastScript = script
            lastTimeoutMs = timeoutMs
            lastOnLine = onLine
            onLine.accept("line-1")
            onLine.accept("line-2")
            return "streamed"
        }
    }
}
