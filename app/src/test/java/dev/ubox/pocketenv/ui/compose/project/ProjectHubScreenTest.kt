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
package dev.ubox.pocketenv.ui.compose.project

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.model.Projects
import dev.ubox.pocketenv.ui.compose.components.TestTags
import dev.ubox.pocketenv.ui.compose.project.ProjectHubCallbacks
import dev.ubox.pocketenv.ui.compose.project.ProjectHubScreen
import dev.ubox.pocketenv.ui.compose.project.ProjectUiState
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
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
        var opened: Projects.Project? = null
        var longClicked: Projects.Project? = null
        var built: Projects.Project? = null

        override fun onEditWorkspace() {
            edited = true
        }

        override fun onCloneProject() {
            cloned = true
        }

        override fun onNewProject() {
            created = true
        }

        override fun onProjectClick(project: Projects.Project) {
            opened = project
        }

        override fun onProjectLongClick(project: Projects.Project) {
            longClicked = project
        }

        override fun onProjectRun(project: Projects.Project) {
            built = project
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
    fun 项目列表展示名称与类型并点击回调() {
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
        compose.onNodeWithTag(TestTags.project("web")).performClick()
        assertEquals(project, callbacks.opened)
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
    fun Android项目展示运行卡并触发回调() {
        val callbacks = RecordingCallbacks()
        val project = Projects.Project("app", "Android · Gradle")
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
                projects = listOf(project)
            }
        render(state, callbacks)

        compose.onNodeWithText(context.getString(R.string.project_action_run)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.projectRun("app")).performClick()
        assertEquals(project, callbacks.built)
    }

    @Test
    fun Vite项目展示运行卡并触发回调() {
        val callbacks = RecordingCallbacks()
        val project = Projects.Project("web", "Vite · Node.js · Git 仓库")
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
                projects = listOf(project)
            }
        render(state, callbacks)

        compose.onNodeWithText(context.getString(R.string.project_action_run)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.projectRun("web")).performClick()
        assertEquals(project, callbacks.built)
    }

    @Test
    fun 普通项目不展示运行卡() {
        val callbacks = RecordingCallbacks()
        val state =
            ProjectUiState().apply {
                workspace = "~/work/"
                loading = false
                projects = listOf(Projects.Project("web", "Git 仓库 · Node.js"))
            }
        render(state, callbacks)

        compose.onNodeWithText(context.getString(R.string.project_action_run)).assertDoesNotExist()
    }
}
