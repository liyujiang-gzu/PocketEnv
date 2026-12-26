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

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import com.termux.view.TerminalView
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

/** 终端溢出菜单「切换输入法」入口。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h891dp")
class TerminalScreenSwitchImeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `溢出菜单显示切换输入法并触发回调`() {
        var switched = 0
        lateinit var callbacks: TerminalCallbacks
        callbacks =
            Proxy
                .newProxyInstance(
                    javaClass.classLoader,
                    arrayOf(TerminalCallbacks::class.java),
                ) { _, method, args ->
                    when (method.name) {
                        "onSwitchIme" -> {
                            switched++
                            null
                        }
                        "equals" -> args?.firstOrNull() === callbacks
                        "hashCode" -> System.identityHashCode(callbacks)
                        "toString" -> "TerminalCallbacksProxy"
                        else -> null
                    }
                } as TerminalCallbacks
        val app = RuntimeEnvironment.getApplication()
        val view = TerminalView(app, null)
        compose.setContent {
            PocketEnvTheme {
                TerminalScreen(state = TerminalUiState(), callbacks = callbacks, terminalView = view)
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.TERMINAL_MENU).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(app.getString(R.string.terminal_menu_switch_ime)).performClick()
        compose.waitForIdle()

        assertEquals(1, switched)
    }
}
