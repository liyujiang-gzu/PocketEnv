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
package cn.qqtheme.pocketenv

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import cn.qqtheme.pocketenv.runtime.service.TerminalService
import cn.qqtheme.pocketenv.shared.ui.components.TestTags
import cn.qqtheme.pocketenv.system.host.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** 快捷命令端到端流程：抽屉入口 → 输入弹窗 → 确认后立即显示并持久化。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TerminalQuickCommandTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    init {
        val context = RuntimeEnvironment.getApplication()
        TestRootfs.fakeInstalled(context)
        val service = Intent(context, TerminalService::class.java)
        Shadows.shadowOf(context as Application).setComponentNameAndServiceForBindServiceForIntent(
            service,
            ComponentName(context, TerminalService::class.java),
            TerminalService().LocalBinder(),
        )
    }

    @Test
    fun 新建快捷命令后立即显示并保存() {
        openTerminal()
        compose.runOnUiThread { compose.activity.terminalViewModel.mutate { it.copy(drawerOpen = true) } }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose
            .onNodeWithText(compose.activity.getString(R.string.terminal_action_new_command))
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.DIALOG_INPUT).performTextInput("echo hi")
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        compose.waitForIdle()

        assertTrue(
            terminal().ui.commands.contains("echo hi"),
        )
        compose.onNodeWithText("echo hi").assertIsDisplayed()
    }

    @Test
    fun 编辑快捷命令预填原命令并更新列表() {
        settle()
        // 同一 UI 线程内落列表并立即触发编辑，避免异步 load 覆盖种子数据
        compose.runOnUiThread {
            compose.activity.terminalViewModel.mutate { it.copy(commands = listOf("echo a", "echo b")) }
            terminal().onEditCommand(1)
        }
        compose.waitForIdle()

        // 编辑弹窗应预填被编辑的命令，而非空串
        compose.onNodeWithTag(TestTags.DIALOG_INPUT).assertTextContains("echo b")
        compose.onNodeWithTag(TestTags.DIALOG_INPUT).performTextReplacement("ls -l")
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        compose.waitForIdle()

        // 命中 index=1 且走 update 而非 add
        assertEquals(listOf("echo a", "ls -l"), terminal().ui.commands)
    }

    @Test
    fun 删除快捷命令确认后移除() {
        settle()
        compose.runOnUiThread {
            compose.activity.terminalViewModel.mutate { it.copy(commands = listOf("echo a", "echo b")) }
            terminal().onDeleteCommand(0)
        }
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).performClick()
        compose.waitForIdle()

        assertEquals(listOf("echo b"), terminal().ui.commands)
    }

    /** 单 Activity 下终端是导航目的地：先导航过去再断言/操作。 */
    private fun openTerminal() {
        compose.runOnUiThread { compose.activity.navigator.navigateToTerminal(null, null) }
        compose.waitForIdle()
    }

    private fun terminal() = compose.activity.terminalController

    /** 让终端目的地初始化（服务绑定 → 命令初始 load）彻底结算，之后种入数据才不被异步覆盖。 */
    private fun settle() {
        openTerminal()
        compose.runOnUiThread { compose.activity.terminalViewModel.mutate { it.copy(drawerOpen = true) } }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
    }
}
