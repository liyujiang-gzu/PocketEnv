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
import dev.ubox.pocketenv.ui.ConsentSection
import dev.ubox.pocketenv.ui.compose.components.DialogState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConsentFlowTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun cleanConsent() {
        runBlocking { ConsentSection.setConsentGranted(context, false) }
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
    fun 同意未决时git提示不得覆盖同意弹窗() {
        fakeInstalled()
        val activity = Robolectric.buildActivity(ProjectActivity::class.java).setup().get()

        // rootfs 已装走 hub 路径，同意弹窗挂在 ui.dialog 上
        assertTrue(activity.ui.dialog is DialogState.Consent)

        // git 缺失提示不得覆盖未决的同意弹窗
        activity.showGitMissingDialog()
        assertTrue("git 提示不得覆盖同意弹窗，实际：${activity.ui.dialog}", activity.ui.dialog is DialogState.Consent)
    }

    @Test
    fun 首次启动弹同意弹窗() {
        val activity = Robolectric.buildActivity(ProjectActivity::class.java).setup().get()

        val dialog = activity.installUi.dialog
        assertTrue("应弹出同意弹窗，实际：$dialog", dialog is DialogState.Consent)
        assertFalse(activity.isFinishing)
    }

    @Test
    fun 同意后不再弹() {
        val first = Robolectric.buildActivity(ProjectActivity::class.java).setup().get()
        val consent = first.installUi.dialog as DialogState.Consent
        consent.onConfirm.accept(listOf("privacy", "agreement"))

        val second = Robolectric.buildActivity(ProjectActivity::class.java).setup().get()
        assertTrue(second.installUi.dialog !is DialogState.Consent)
    }

    @Test
    fun 仅显示不退出() {
        val activity = Robolectric.buildActivity(ProjectActivity::class.java).setup().get()

        assertTrue(activity.installUi.dialog is DialogState.Consent)
        assertFalse(activity.isFinishing)
    }

    @Test
    fun 点暂不使用会退出() {
        val activity = Robolectric.buildActivity(ProjectActivity::class.java).setup().get()
        val consent = activity.installUi.dialog as DialogState.Consent

        consent.onDismiss.run()

        assertTrue(activity.isFinishing)
    }
}
