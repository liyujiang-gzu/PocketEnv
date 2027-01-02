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
import android.net.Uri
import cn.qqtheme.pocketenv.api.GuestScriptApi
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.shared.model.Shell
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.function.Consumer

/** 设置页仓库经 [GuestScriptApi] 执行 guest 脚本。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsRepositoryTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun clearRestoreDir() {
        StorageBridge(context).restoreDir.deleteRecursively()
    }

    @After
    fun cleanRestoreDir() {
        StorageBridge(context).restoreDir.deleteRecursively()
    }

    @Test
    fun `恢复命令仅在成功后清理归档与校验旁文件`() {
        val repo = SettingsRepository(context)
        val guestPath = "/tmp/pocketenv-restore/a 'b'.tar.gz"
        val quoted = Shell.quote(guestPath)

        assertEquals(
            "ubox-restore $quoted && rm -f $quoted ${Shell.quote(guestPath + ".sha256")}",
            repo.restoreCommand(guestPath),
        )
    }

    @Test
    fun `复制恢复归档落到 files restore 并使用原文件名`() {
        val repo = SettingsRepository(context)
        val uri = Uri.parse("content://cn.qqtheme.pocketenv.test/restore-copy")
        Shadows.shadowOf(context.contentResolver).registerInputStream(uri, "archive".byteInputStream())

        val archive = repo.copyRestoreArchive(uri, "ubuntu-delta.tar.gz")

        val dir = StorageBridge(context).restoreDir
        assertEquals(File(dir, "ubuntu-delta.tar.gz"), archive)
        assertEquals("archive", archive.readText())
    }

    @Test
    fun `扫描待恢复副本按时间倒序并读取校验旁文件`() {
        val repo = SettingsRepository(context)
        val dir = StorageBridge(context).restoreDir.apply { mkdirs() }
        val old = File(dir, "old.tar.gz").apply { writeText("old") }
        val latest = File(dir, "new.tgz").apply { writeText("newer") }
        File(dir, "new.tgz.sha256").writeText("abcdef0123456789  new.tgz\n")
        File(dir, "old.tar.gz.sha256").writeText("\n")
        File(dir, "ignore.tar.gz.part").writeText("part")
        File(dir, "notes.txt").writeText("note")
        old.setLastModified(1_000L)
        latest.setLastModified(2_000L)

        val copies = repo.listRestoreCopies()

        assertEquals(listOf("new.tgz", "old.tar.gz"), copies.map { it.name })
        assertEquals("abcdef0123456789", copies[0].sha256)
        assertEquals(5L, copies[0].size)
        assertEquals(2_000L, copies[0].modifiedAt)
        assertNull("空白校验旁文件视为未提供", copies[1].sha256)
    }

    @Test
    fun `删除恢复副本同时删除校验旁文件并拒绝越界名称`() {
        val repo = SettingsRepository(context)
        val dir = StorageBridge(context).restoreDir.apply { mkdirs() }
        val archive = File(dir, "ubuntu-delta.tar.gz").apply { writeText("archive") }
        val sidecar = File(dir, "ubuntu-delta.tar.gz.sha256").apply { writeText("hash") }
        val other = File(dir, "keep.tar.gz").apply { writeText("other") }

        assertFalse(repo.deleteRestoreCopy("../keep.tar.gz"))
        assertFalse(repo.deleteRestoreCopy("nested/keep.tar.gz"))
        assertTrue(repo.deleteRestoreCopy(archive.name))

        assertFalse(archive.exists())
        assertFalse(sidecar.exists())
        assertTrue("不得误删其他副本", other.exists())
    }

    @Test
    fun `状态检测脚本经注入接口执行`() {
        val api = RecordingScriptApi()
        val repository = SettingsRepository(context, api)

        val output = repository.statusScriptOutput()

        assertEquals("status=ok", output)
        assertSame(context, api.lastContext)
        val script = api.lastScript.orEmpty()
        assertTrue("应包含工具状态段", script.contains("kernel ") && script.contains("nodedefault "))
        assertTrue("应包含技能包状态段", script.contains("skill_superpowers"))
        assertTrue("应包含字体状态段", script.contains("font_"))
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
        assertFalse("状态输出不应粘连", lines.any { it.contains("=0[") || it.contains("sshpw=0[") })
        assertFalse("技能段与字体段不应粘连", lines.any { it.contains("skill_") && it.contains("font_") })
        assertTrue("技能段应独立成行", lines.any { it.contains(".agents/skills") })
        assertTrue("字体段应独立成行", lines.any { it.contains("fonts-noto-cjk") })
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
