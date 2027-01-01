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
    fun `agentsStatus 检测全部智能体分组`() {
        val api = RecordingScriptApi()
        val repository = ProjectRepository(context, api)

        repository.agentsStatus()

        val script = api.lastScript.orEmpty()
        assertTrue("应检测智能体基底 dsh", script.contains("echo dsh=1"))
        assertTrue("应检测编程智能体 opencode", script.contains("echo opencode=1"))
        assertTrue("应检测业务智能体 open-code-review", script.contains("echo open-code-review=1"))
        assertEquals(30_000L, api.lastTimeoutMs)
    }

    @Test
    fun `工作区目录脚本只取一级子目录并按名排序`() {
        val api = RecordingScriptApi()
        val repository = ProjectRepository(context, api)

        repository.listWorkspaceDirs("/root/work")

        val script = api.lastScript.orEmpty()
        assertTrue("应在目标工作区内执行", script.contains("/root/work"))
        assertTrue("应列出目录", script.contains("-type d"))
        assertEquals(20_000L, api.lastTimeoutMs)
    }

    @Test
    fun `拉取推送克隆强制打印进度且给足网络超时`() {
        val api = RecordingScriptApi()
        val repository = ProjectRepository(context, api)
        val onLine = Consumer<String> { }

        repository.gitPull("/root/work/web", onLine)
        val pull = api.lastScript.orEmpty()
        assertTrue("应在目标仓库执行 git pull", pull.contains("/root/work/web") && pull.contains("git pull"))
        assertTrue("拉取应显示进度", pull.contains("--progress"))
        assertEquals("拉取应给足网络耗时", 300_000L, api.lastTimeoutMs)

        repository.gitPush("/root/work/web", onLine)
        val push = api.lastScript.orEmpty()
        assertTrue("应在目标仓库执行 git push", push.contains("/root/work/web") && push.contains("git push"))
        assertTrue("推送应显示进度", push.contains("--progress"))
        assertEquals("推送需容纳 pre-push 钩子与慢网上传", 300_000L, api.lastTimeoutMs)

        repository.gitPushToRemote("/root/work/web", "https://github.com/me/repo.git", onLine)
        assertEquals("首次推送同样给足超时", 300_000L, api.lastTimeoutMs)

        repository.clone("/root/work", "https://github.com/me/repo.git", onLine)
        val clone = api.lastScript.orEmpty()
        assertTrue(
            "应在目标工作区克隆指定仓库",
            clone.contains("/root/work") && clone.contains("git clone") && clone.contains("https://github.com/me/repo.git"),
        )
        assertTrue("克隆应显示进度", clone.contains("--progress"))
        assertEquals("克隆应给足网络耗时", 300_000L, api.lastTimeoutMs)
    }

    @Test
    fun `HyperFrames 状态检测与创建脚本`() {
        val api = RecordingScriptApi()
        val repository = ProjectRepository(context, api)

        repository.hyperframesStatus()
        val statusScript = api.lastScript.orEmpty()
        assertTrue("应检测 hyperframes 命令", statusScript.contains("hyperframes"))
        assertTrue(
            "应输出可解析的标记",
            statusScript.contains("hyperframes=1") && statusScript.contains("hyperframes=0"),
        )

        repository.createHyperframes("~/work", "hello-video")
        val create = api.lastScript.orEmpty()
        assertTrue(
            "应在解析后的工作区创建指定项目",
            create.contains("/root/work") && create.contains("hyperframes init") && create.contains("hello-video"),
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
