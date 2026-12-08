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
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 项目页「生成发布包」：未检测到签名时弹「配置签名」占位提示。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectGenerateReleaseTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun clean() {
        runBlocking { ConsentSection.setConsentGranted(context, true) }
        TestRootfs.fakeInstalled(context)
    }

    @Test
    fun 未签名弹配置签名提示_点配置签名提示开发中() {
        val activity = Robolectric.buildActivity(ProjectActivity::class.java).setup().get()
        activity.showNoSigningDialog()
        val dialog = activity.ui.dialog as DialogState.Confirm
        assertEquals(context.getString(R.string.project_generate_release_no_signing), dialog.message)
        assertEquals(context.getString(R.string.project_generate_release_configure_signing), dialog.confirmLabel)
        dialog.onConfirm.run()
        assertEquals(context.getString(R.string.project_coming_soon), activity.snackbar().lastSnack()?.message)
    }
}
