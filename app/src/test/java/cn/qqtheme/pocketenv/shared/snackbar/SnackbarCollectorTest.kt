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
package cn.qqtheme.pocketenv.shared.snackbar

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.components.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Snackbar 确认门控：带确认按钮的消息仅在用户点击「确认」时执行动作，
 * 自动消失（未点击）不执行。锁定高危操作「确认才生效」的核心契约。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SnackbarCollectorTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun 点击确认按钮才执行动作() {
        var ran = false
        val host = SnackbarHostState()
        val messages = MutableSharedFlow<Snack>(0, 1, BufferOverflow.DROP_OLDEST)
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarCollector(host = host, messages = messages)
                SnackbarHost(host)
            }
        }
        messages.tryEmit(Snack("清屏", actionLabel = "确认", onAction = Runnable { ran = true }))
        compose.onNodeWithText("确认").performClick()
        assertTrue(ran)
    }

    @Test
    fun 未点击确认则不执行动作() {
        var ran = false
        val host = SnackbarHostState()
        val messages = MutableSharedFlow<Snack>(0, 1, BufferOverflow.DROP_OLDEST)
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarCollector(host = host, messages = messages)
                SnackbarHost(host)
            }
        }
        messages.tryEmit(Snack("清屏", actionLabel = "确认", onAction = Runnable { ran = true }))
        compose.onNodeWithText("确认").assertIsDisplayed()
        // 不点击确认按钮：动作不应被触发（若门控被误改为无条件执行，此断言将失败）
        assertFalse(ran)
    }

    @Test
    fun 点击右侧关闭按钮主动收起消息() {
        val host = SnackbarHostState()
        val messages = MutableSharedFlow<Snack>(0, 1, BufferOverflow.DROP_OLDEST)
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarCollector(host = host, messages = messages)
                PageScaffold(title = "Test", snackbarHostState = host) { }
            }
        }
        messages.tryEmit(Snack("消息"))
        compose.onNodeWithText("消息").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SNACKBAR_CLOSE).performClick()
        // dismiss 后还有淡出动画，等 currentSnackbarData 真正清空
        compose.waitUntil(5_000) { host.currentSnackbarData == null }
        assertNull("点击关闭后应没有正在展示的 Snackbar", host.currentSnackbarData)
    }
}
