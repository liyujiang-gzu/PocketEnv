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
package cn.qqtheme.pocketenv.settings.repository

import android.content.Context
import cn.qqtheme.pocketenv.api.GuestScriptApi
import cn.qqtheme.pocketenv.shared.model.CjkFonts
import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.Toolbox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.function.Consumer

/** 设置页仓库经 [GuestScriptApi] 执行 guest 脚本。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsRepositoryTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `状态检测脚本经注入接口执行`() {
        val api = RecordingScriptApi()
        val repository = SettingsRepository(context, api)

        val output = repository.statusScriptOutput()

        assertEquals("status=ok", output)
        assertSame(context, api.lastContext)
        assertEquals(
            listOf(Toolbox.statusScript(), SkillPacks.statusScript(), CjkFonts.statusScript()).joinToString("\n"),
            api.lastScript,
        )
        assertEquals(30_000L, api.lastTimeoutMs)
    }

    /** 各段生成器结尾未必有换行：拼接后不得把下一段首行粘到上一行末尾。 */
    @Test
    fun `状态检测脚本分段不粘连`() {
        val api = RecordingScriptApi()
        SettingsRepository(context, api).statusScriptOutput()

        val script = api.lastScript.orEmpty()
        assertTrue("脚本不应为空", script.isNotEmpty())
        val lines = script.split("\n")
        for (line in lines) {
            val glued =
                line.contains("sshpw=0[") ||
                    line.contains("=0[") ||
                    (line.contains("echo sshpw=") && line.contains("skill_")) ||
                    (line.contains("skill_") && line.contains("font_"))
            assertFalse("脚本存在粘连行：$line", glued)
        }
        // 每段首行都应独占一行（不依赖具体技能包顺序）
        assertTrue("技能段首行应独占一行", lines.any { it.startsWith("[ -d \"\$HOME/.agents/skills/") })
        assertTrue("字体段首行应独占一行", lines.any { it.startsWith("n=\$(dpkg-query") && it.contains("fonts-noto-cjk") })
    }

    @Test
    fun `连接器脚本经注入接口执行`() {
        val api = RecordingScriptApi()
        val repository = SettingsRepository(context, api)

        val output = repository.runConnectorScript("echo connector")

        assertEquals("status=ok", output)
        assertEquals("echo connector", api.lastScript)
        assertEquals(120_000L, api.lastTimeoutMs)
    }

    private class RecordingScriptApi : GuestScriptApi {
        var lastContext: Context? = null
        var lastScript: String? = null
        var lastTimeoutMs: Long? = null

        override fun runScript(
            context: Context,
            script: String,
            timeoutMs: Long,
        ): String {
            lastContext = context
            lastScript = script
            lastTimeoutMs = timeoutMs
            return "status=ok"
        }

        override fun runScriptStreaming(
            context: Context,
            script: String,
            timeoutMs: Long,
            onLine: Consumer<String>,
        ): String = error("设置页仓库不应走流式接口")
    }
}
