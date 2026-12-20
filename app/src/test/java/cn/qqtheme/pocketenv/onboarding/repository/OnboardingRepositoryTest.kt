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
package cn.qqtheme.pocketenv.onboarding.repository

import android.content.Context
import cn.qqtheme.pocketenv.api.GuestScriptApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.function.Consumer

/** 首次安装仓库经 [GuestScriptApi] 流式执行脚本。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnboardingRepositoryTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `流式安装脚本经注入接口执行并转发输出`() {
        val api = RecordingScriptApi()
        val repository = OnboardingRepository(context, api)
        val lines = ArrayList<String>()

        val output = repository.runStreaming("install tools", 1800, Consumer { lines.add(it) })

        assertEquals("installed", output)
        assertSame(context, api.lastContext)
        assertEquals("install tools", api.lastScript)
        assertEquals(1_800L, api.lastTimeoutMs)
        assertEquals(listOf("apt update", "done"), lines)
    }

    private class RecordingScriptApi : GuestScriptApi {
        var lastContext: Context? = null
        var lastScript: String? = null
        var lastTimeoutMs: Long? = null

        override fun runScript(
            context: Context,
            script: String,
            timeoutMs: Long,
        ): String = error("首次安装不应走普通脚本接口")

        override fun runScriptStreaming(
            context: Context,
            script: String,
            timeoutMs: Long,
            onLine: Consumer<String>,
        ): String {
            lastContext = context
            lastScript = script
            lastTimeoutMs = timeoutMs
            onLine.accept("apt update")
            onLine.accept("done")
            return "installed"
        }
    }
}
