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
import androidx.lifecycle.ViewModelProvider
import dev.ubox.pocketenv.activity.ProjectActivity
import dev.ubox.pocketenv.activity.ProjectViewModel
import dev.ubox.pocketenv.model.Projects
import dev.ubox.pocketenv.ui.ConsentSection
import dev.ubox.pocketenv.ui.compose.components.DialogState
import dev.ubox.pocketenv.ui.compose.project.AgentLoadState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    private val app = RuntimeEnvironment.getApplication()

    @Before
    fun clean() {
        runBlocking { ConsentSection.setConsentGranted(context, true) }
        TestRootfs.fakeInstalled(context)
    }

    @Test
    fun 未签名弹配置签名提示_点配置签名提示开发中() {
        val viewModel = ProjectViewModel(app)
        viewModel.showNoSigningDialog()
        val dialog = viewModel.ui.dialog as DialogState.Confirm
        assertEquals(context.getString(R.string.project_generate_release_no_signing), dialog.message)
        assertEquals(context.getString(R.string.project_generate_release_configure_signing), dialog.confirmLabel)
        dialog.onConfirm.run()
        assertEquals(context.getString(R.string.project_coming_soon), viewModel.lastSnack?.message)
    }

    @Test
    fun android项目菜单生成发布包紧跟运行() {
        val activity = Robolectric.buildActivity(ProjectActivity::class.java).setup().get()
        val vm = ViewModelProvider(activity)[ProjectViewModel::class.java]
        vm.agentLoadState = AgentLoadState.DONE
        vm.installedAgents.clear()
        val menu = activity.showOpenWith(Projects.Project("app", "Android · Gradle")) as DialogState.Menu
        val keys = menu.items.map { it.key }
        assertEquals(keys.indexOf("run") + 1, keys.indexOf("generate-release"))
    }

    @Test
    fun vite项目菜单不含生成发布包() {
        val activity = Robolectric.buildActivity(ProjectActivity::class.java).setup().get()
        val vm = ViewModelProvider(activity)[ProjectViewModel::class.java]
        vm.agentLoadState = AgentLoadState.DONE
        vm.installedAgents.clear()
        val menu = activity.showOpenWith(Projects.Project("web", "Vite · Node.js · Git 仓库")) as DialogState.Menu
        assertFalse(menu.items.map { it.key }.contains("generate-release"))
    }

    @Test
    fun 未签名检测结果走占位弹窗_不构建() {
        val viewModel = ProjectViewModel(app)
        var built: Projects.Project? = null
        viewModel.onReleaseSigningChecked(Projects.Project("app", "Android · Gradle"), "unsigned") { built = it }
        val dialog = viewModel.ui.dialog
        assertTrue("未签名应走配置签名弹窗，实际：$dialog", dialog is DialogState.Confirm)
        assertEquals(
            context.getString(R.string.project_generate_release_no_signing),
            (dialog as DialogState.Confirm).message,
        )
        assertNull("未签名不应构建，实际：$built", built)
    }
}
