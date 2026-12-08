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
package dev.ubox.pocketenv

import android.content.Context
import dev.ubox.pocketenv.activity.ProjectActivity
import dev.ubox.pocketenv.runtime.TerminalService
import dev.ubox.pocketenv.ui.ConsentSection
import dev.ubox.pocketenv.ui.compose.components.DialogState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 项目台「重启环境」菜单：服务实例缺失时也允许重启（彻底重启应用不依赖前台服务）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectRestartTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun clean() {
        runBlocking { ConsentSection.setConsentGranted(context, true) }
        deleteRecursively(java.io.File(context.filesDir, "ubox/rootfs"))
    }

    private fun deleteRecursively(file: java.io.File) {
        file.listFiles()?.forEach { deleteRecursively(it) }
        file.delete()
    }

    private fun fakeInstalled() {
        val rootfs = java.io.File(context.filesDir, "ubox/rootfs")
        val bin = java.io.File(rootfs, "bin")
        bin.mkdirs()
        java.io.File(rootfs, ".ubox-installed").createNewFile()
        java.io.File(bin, "bash").createNewFile()
    }

    @Test
    fun 服务未运行时重启菜单仍应弹出确认弹窗() {
        fakeInstalled()
        // 前置：项目页未绑定前台服务时的常态（无活动终端会话）
        assertNull(TerminalService.instance())

        val activity = Robolectric.buildActivity(ProjectActivity::class.java).setup().get()
        activity.onRestartEnvironment()

        assertTrue(
            "服务未运行时重启应弹确认弹窗，实际：${activity.ui.dialog}",
            activity.ui.dialog is DialogState.Confirm,
        )
    }
}
