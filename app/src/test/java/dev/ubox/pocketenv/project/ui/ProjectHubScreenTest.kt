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
package dev.ubox.pocketenv.project.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.shared.model.Projects
import dev.ubox.pocketenv.shared.ui.components.TestTags
import dev.ubox.pocketenv.system.ui.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class ProjectHubScreenTest {
    @get:Rule val compose = createComposeRule()
    private val context = RuntimeEnvironment.getApplication()

    private class RecordingCallbacks : ProjectHubCallbacks {
        var edited = false
        var cloned = false
        var created = false
        var terminal = false
        var settings = false
        var restart = false
        var exit = false
        var longClicked: Projects.Project? = null

        override fun onEditWorkspace() {
            edited = true
        }

        override fun onCloneProject() {
            cloned = true
        }

        override fun onNewProject() {
            created = true
        }

        override fun onProjectLongClick(project: Projects.Project) {
            longClicked = project
        }

        override fun onOpenTerminal() {
            terminal = true
        }

        override fun onOpenSettings() {
            settings = true
        }

        override fun onRestartEnvironment() {
            restart = true
        }

        override fun onExit() {
            exit = true
        }

        override fun onDialogEvent(event: dev.ubox.pocketenv.shared.state.DialogEvent) {}
    }

    private fun render(
        state: ProjectUiState,
        callbacks: ProjectHubCallbacks,
    ) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                ProjectHubScreen(state = state, callbacks = callbacks)
            }
        }
    }

    @Test
    fun 顶栏菜单依次为设置终端重启退出() {
        val callbacks = RecordingCallbacks()
        render(ProjectUiState(), callbacks)
        compose.onNodeWithTag(TestTags.HUB_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.menu_settings)).performClick()
        assertTrue(callbacks.settings)

        compose.onNodeWithTag(TestTags.HUB_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.project_open_terminal)).performClick()
        assertTrue(callbacks.terminal)

        compose.onNodeWithTag(TestTags.HUB_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.terminal_menu_restart)).performClick()
        assertTrue(callbacks.restart)

        compose.onNodeWithTag(TestTags.HUB_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.terminal_menu_exit)).performClick()
        assertTrue(callbacks.exit)
    }

    @Test
    fun 工作区与新建克隆入口可点击() {
        val callbacks = RecordingCallbacks()
        val state = ProjectUiState().apply { workspace = "~/work/" }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.HUB_WORKSPACE).performClick()
        compose.onNodeWithTag(TestTags.HUB_CLONE).performClick()
        compose.onNodeWithTag(TestTags.HUB_NEW).performClick()
        assertTrue(callbacks.edited)
        assertTrue(callbacks.cloned)
        assertTrue(callbacks.created)
    }

    @Test
    fun 项目列表展示名称与类型仅长按或菜单触发打开() {
        val callbacks = RecordingCallbacks()
        val project = Projects.Project("web", "Git 仓库 · Node.js")
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
                projects = listOf(project)
            }
        render(state, callbacks)

        compose.onNodeWithText("web").assertIsDisplayed()
        compose.onNodeWithText("Git 仓库 · Node.js").assertIsDisplayed()

        // 单击不再进入终端：不触发打开回调
        compose.onNodeWithTag(TestTags.project("web")).performClick()
        assertNull(callbacks.longClicked)

        // 长按仍可打开「打开方式」
        compose.onNodeWithTag(TestTags.project("web")).performTouchInput { longClick() }
        assertEquals(project, callbacks.longClicked)

        // MoreVert 按钮同样打开「打开方式」
        callbacks.longClicked = null
        compose.onNodeWithTag(TestTags.projectMenu("web")).performClick()
        assertEquals(project, callbacks.longClicked)
    }

    @Test
    fun 空列表展示空态并可打开终端() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
            }
        render(state, callbacks)

        compose.onNodeWithTag(TestTags.HUB_EMPTY).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.project_open_terminal)).performClick()
        assertTrue(callbacks.terminal)
    }

    @Test
    fun 扫描失败展示错误文案() {
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
                scanError = "boom"
            }
        render(state, RecordingCallbacks())
        compose
            .onNodeWithText(
                context.getString(R.string.project_scan_failed, "boom"),
            ).assertIsDisplayed()
    }

    @Test
    fun 列表条目不再展示运行卡() {
        val callbacks = RecordingCallbacks()
        // Android / Vite 项目的「运行」入口已移到长按弹窗，列表条目一律不显示运行卡
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
                projects =
                    listOf(
                        Projects.Project("app", "Android · Gradle"),
                        Projects.Project("web", "Vite · Node.js · Git 仓库"),
                        Projects.Project("lib", "Git 仓库 · Node.js"),
                    )
            }
        render(state, callbacks)

        compose.onNodeWithText(context.getString(R.string.project_action_run)).assertDoesNotExist()
    }
}
