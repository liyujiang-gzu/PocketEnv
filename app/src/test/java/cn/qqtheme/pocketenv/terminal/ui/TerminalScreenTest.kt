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
package cn.qqtheme.pocketenv.terminal.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.GitOps
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.ui.components.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import com.termux.view.TerminalView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TerminalScreenTest {
    @get:Rule val compose = createComposeRule()

    private class RecordingCallbacks : TerminalCallbacks {
        var back = false
        var drawerChanged: Boolean? = null
        var settings = false
        var extraKey: String? = null
        var switched = -1
        var ran = -1
        var stopped = -1
        var edited = -1
        var deleted = -1
        var toggles = 0
        var newSession = false

        override fun onBack() {
            back = true
        }

        override fun onDrawerChanged(open: Boolean) {
            drawerChanged = open
        }

        override fun onToggleDrawer() {
            toggles++
        }

        override fun onOpenSettings() {
            settings = true
        }

        var gitManagement = false

        override fun onGitManagement() {
            gitManagement = true
        }

        var gitAction: String? = null

        override fun onGitAction(key: String) {
            gitAction = key
        }

        var openedFile: String? = null

        override fun onOpenGitFile(path: String) {
            openedFile = path
        }

        override fun onShowKeyboard() {}

        override fun onToggleWakeLock() {}

        override fun onRestartEnvironment() {}

        override fun onExit() {}

        override fun onExtraKey(label: String) {
            extraKey = label
        }

        override fun onNewCommand() {}

        override fun onNewSession() {
            newSession = true
        }

        override fun onRunCommand(index: Int) {
            ran = index
        }

        override fun onEditCommand(index: Int) {
            edited = index
        }

        override fun onDeleteCommand(index: Int) {
            deleted = index
        }

        override fun onSwitchSession(index: Int) {
            switched = index
        }

        override fun onStopSession(index: Int) {
            stopped = index
        }

        var dialogEvent: DialogEvent? = null

        override fun onDialogEvent(event: DialogEvent) {
            dialogEvent = event
        }
    }

    private fun render(
        state: TerminalUiState,
        callbacks: TerminalCallbacks = RecordingCallbacks(),
    ) {
        val terminalView = TerminalView(RuntimeEnvironment.getApplication(), null)
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                TerminalScreen(state = state, callbacks = callbacks, terminalView = terminalView)
            }
        }
    }

    @Test
    fun 标题与终端视图展示() {
        val state = TerminalUiState(title = "1. bash · ~")
        render(state)

        compose.onNodeWithText("1. bash · ~").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.TERMINAL_VIEW).assertIsDisplayed()
    }

    @Test
    fun 额外按键平分宽度() {
        render(TerminalUiState())
        val labels = listOf("ESC", "SHIFT", "CLEAR", "SIGINT")
        val widths =
            labels.map {
                compose
                    .onNodeWithTag(TestTags.extraKey(it))
                    .fetchSemanticsNode()
                    .size.width
            }
        widths.forEach { assertEquals(widths.first(), it) }
    }

    @Test
    fun 额外按键触发回调() {
        val callbacks = RecordingCallbacks()
        render(TerminalUiState(), callbacks)

        compose.onNodeWithTag(TestTags.extraKey("ESC")).performClick()
        assertEquals("ESC", callbacks.extraKey)
    }

    @Test
    fun 溢出菜单入口存在() {
        render(TerminalUiState())

        compose.onNodeWithTag(TestTags.TERMINAL_MENU).assertIsDisplayed()
    }

    @Test
    fun Git管理菜单始终显示并触发回调() {
        val callbacks = RecordingCallbacks()
        render(TerminalUiState(), callbacks)
        compose.onNodeWithTag(TestTags.TERMINAL_MENU).performClick()
        compose.waitForIdle()

        val label = RuntimeEnvironment.getApplication().getString(R.string.terminal_menu_git)
        compose.onNodeWithText(label).performClick()
        assertTrue(callbacks.gitManagement)
    }

    @Test
    fun 非Git项目时Git管理菜单仍显示() {
        render(TerminalUiState(isGitProject = false))
        compose.onNodeWithTag(TestTags.TERMINAL_MENU).performClick()
        compose.waitForIdle()

        val label = RuntimeEnvironment.getApplication().getString(R.string.terminal_menu_git)
        compose.onNodeWithText(label).assertExists()
    }

    @Test
    fun Git抽屉展开时显示工具栏与文件树() {
        val state =
            TerminalUiState(
                gitDrawerOpen = true,
                repoRoot = "/root/work/demo",
                repoFiles = GitOps.buildTree(listOf("src/main.kt", "README.md")),
            )
        render(state, RecordingCallbacks())
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.TERMINAL_GIT_DRAWER_CLOSE).assertIsDisplayed()
        for (key in listOf("pull", "commit", "push", "log")) {
            compose.onNodeWithTag("git_action_$key").assertExists()
        }
        compose.onNodeWithTag("git_file_src").assertIsDisplayed()
        compose.onNodeWithTag("git_file_README.md").assertIsDisplayed()
    }

    @Test
    fun 点击Git文件树文件触发打开() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                gitDrawerOpen = true,
                repoRoot = "/root/work/demo",
                repoFiles = GitOps.buildTree(listOf("src/main.kt", "README.md")),
            )
        render(state, callbacks)
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_README.md").performClick()
        assertEquals("README.md", callbacks.openedFile)
    }

    @Test
    fun 点击Git文件树目录只展开不打开() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                gitDrawerOpen = true,
                repoRoot = "/root/work/demo",
                repoFiles = GitOps.buildTree(listOf("src/main.kt")),
            )
        render(state, callbacks)
        compose.waitForIdle()

        compose.onNodeWithTag("git_file_src").performClick()
        assertEquals(null, callbacks.openedFile)
        compose.onNodeWithTag("git_file_src/main.kt").assertIsDisplayed()
    }

    @Test
    fun 唤醒锁开启时菜单项标记为选中() {
        render(TerminalUiState(wakeLock = true))
        compose.onNodeWithTag(TestTags.TERMINAL_MENU).performClick()
        compose.waitForIdle()

        val label =
            RuntimeEnvironment
                .getApplication()
                .getString(R.string.terminal_menu_keep_awake)
        compose.onNodeWithText(label).assertIsSelected()
    }

    @Test
    fun 抽屉命令状态更新后展示新命令() {
        var state by mutableStateOf<TerminalUiState>(TerminalUiState(drawerOpen = true))
        val terminalView = TerminalView(RuntimeEnvironment.getApplication(), null)
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                TerminalScreen(state = state, callbacks = RecordingCallbacks(), terminalView = terminalView)
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithText("echo hi").assertDoesNotExist()
        compose.runOnUiThread { state = state.copy(commands = listOf("echo hi")) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithText("echo hi").assertIsDisplayed()
    }

    @Test
    fun 水平侧滑打开抽屉() {
        var toggles = 0
        val callbacks =
            object : TerminalCallbacks by RecordingCallbacks() {
                override fun onToggleDrawer() {
                    toggles++
                }
            }
        render(TerminalUiState(), callbacks)
        compose.waitForIdle()

        compose.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.05f, height * 0.5f),
                end = Offset(width * 0.8f, height * 0.5f),
            )
        }
        compose.waitForIdle()
        assertEquals(1, toggles)
    }

    @Test
    fun 斜向滑动不打开抽屉() {
        var toggles = 0
        val callbacks =
            object : TerminalCallbacks by RecordingCallbacks() {
                override fun onToggleDrawer() {
                    toggles++
                }
            }
        render(TerminalUiState(), callbacks)
        compose.waitForIdle()

        compose.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.05f, height * 0.3f),
                end = Offset(width * 0.8f, height * 0.9f),
            )
        }
        compose.waitForIdle()
        assertEquals(0, toggles)
    }

    @Test
    fun 左滑关闭已展开的抽屉() {
        var toggles = 0
        val callbacks =
            object : TerminalCallbacks by RecordingCallbacks() {
                override fun onToggleDrawer() {
                    toggles++
                }
            }
        val state = TerminalUiState(drawerOpen = true)
        render(state, callbacks)
        compose.waitForIdle()

        compose.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.8f, height * 0.5f),
                end = Offset(width * 0.05f, height * 0.5f),
            )
        }
        compose.waitForIdle()
        assertEquals(1, toggles)
    }

    @Test
    fun 点击抽屉外侧区域关闭抽屉() {
        var toggles = 0
        val callbacks =
            object : TerminalCallbacks by RecordingCallbacks() {
                override fun onToggleDrawer() {
                    toggles++
                }
            }
        val state = TerminalUiState(drawerOpen = true)
        render(state, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.TERMINAL_DRAWER_OUTSIDE).performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(1, toggles)
    }

    @Test
    fun 抽屉展开展示命令与会话并标记当前会话() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                commands = listOf("ls -la"),
                sessions =
                    listOf(
                        SessionItem("1. bash", running = true, current = true),
                        SessionItem("2. node", running = true, current = false),
                    ),
            )
        render(state, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithText("ls -la").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText("2. node").assertIsDisplayed().assertHasNoClickAction()
        val app = RuntimeEnvironment.getApplication()
        compose
            .onNodeWithText("1. bash")
            .assertIsDisplayed()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    app.getString(R.string.terminal_session_running),
                ),
            )
        val current = app.getString(R.string.terminal_current)
        compose.onNodeWithText(current).assertIsDisplayed()
        compose
            .onNodeWithContentDescription(app.getString(R.string.terminal_more_named, "ls -la"))
            .assertIsDisplayed()
        compose
            .onNodeWithContentDescription(app.getString(R.string.terminal_more_named, "2. node"))
            .assertIsDisplayed()
        // ▶ 已收进 ⋮：当前会话菜单无「切换」，其他会话展开菜单后首项为「切换」
        compose.onNodeWithTag(TestTags.sessionSwitch(0)).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.sessionMenu(1)).performClick()
        compose.waitForIdle()
        val switch = RuntimeEnvironment.getApplication().getString(R.string.terminal_switch)
        compose.onNodeWithText(switch).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.sessionSwitch(1)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.sessionSwitch(1)).assertDoesNotExist()
        assertEquals(1, callbacks.switched)
    }

    @Test
    fun 点击命令执行按钮只触发执行() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                commands = listOf("echo hi"),
            )
        render(state, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.commandMenu(0)).performClick()
        compose.waitForIdle()
        val run = RuntimeEnvironment.getApplication().getString(R.string.terminal_run)
        compose.onNodeWithText(run).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.commandRun(0)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.commandRun(0)).assertDoesNotExist()
        assertEquals(0, callbacks.ran)
        assertEquals(-1, callbacks.edited)
        assertEquals(-1, callbacks.deleted)
    }

    @Test
    fun 命令更多菜单可编辑和删除() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                commands = listOf("echo hi"),
            )
        render(state, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.commandMenu(0)).performClick()
        compose.waitForIdle()
        val edit =
            RuntimeEnvironment
                .getApplication()
                .getString(R.string.terminal_edit)
        compose.onNodeWithText(edit).performClick()
        assertEquals(0, callbacks.edited)

        compose.onNodeWithTag(TestTags.commandMenu(0)).performClick()
        compose.waitForIdle()
        val delete =
            RuntimeEnvironment
                .getApplication()
                .getString(R.string.terminal_delete)
        compose.onNodeWithText(delete).performClick()
        assertEquals(0, callbacks.deleted)
    }

    @Test
    fun 会话更多菜单可结束会话() {
        val callbacks = RecordingCallbacks()
        val state =
            TerminalUiState(
                drawerOpen = true,
                sessions = listOf(SessionItem("1. bash", running = true, current = false)),
            )
        render(state, callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.sessionMenu(0)).performClick()
        compose.waitForIdle()
        val stop =
            RuntimeEnvironment
                .getApplication()
                .getString(R.string.terminal_stop)
        compose.onNodeWithText(stop).performClick()
        assertEquals(0, callbacks.stopped)
    }

    @Test
    fun 抽屉关闭按钮触发收起() {
        val callbacks = RecordingCallbacks()
        render(TerminalUiState(drawerOpen = true), callbacks)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.TERMINAL_DRAWER_CLOSE).performClick()
        assertEquals(1, callbacks.toggles)
    }

    @Test
    fun 无会话时抽屉展示空态() {
        render(TerminalUiState(drawerOpen = true))
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        val empty =
            RuntimeEnvironment
                .getApplication()
                .getString(R.string.terminal_no_sessions)
        compose.onNodeWithText(empty).assertIsDisplayed()
    }

    @Test
    fun 已退出会话标记退出状态语义() {
        val state =
            TerminalUiState(
                drawerOpen = true,
                sessions = listOf(SessionItem("1. bash", running = false, current = false)),
            )
        render(state)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        val app = RuntimeEnvironment.getApplication()
        compose
            .onNodeWithText(app.getString(R.string.terminal_session_exited, "1. bash"))
            .assertIsDisplayed()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    app.getString(R.string.terminal_session_exited_state),
                ),
            )
    }
}
