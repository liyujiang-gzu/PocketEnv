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
package cn.qqtheme.pocketenv.shared.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class SideDrawerLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun 侧滑开关抽屉并同步状态() {
        val changes = mutableListOf<Boolean>()
        compose.setContent {
            var open by remember { mutableStateOf(false) }
            PocketEnvTheme(useDynamicColor = false) {
                SideDrawerLayout(
                    open = open,
                    onOpen = { open = true },
                    onClose = { open = false },
                    onDrawerChanged = { changes += it },
                    drawerContent = { Text("抽屉内容") },
                ) {
                    Text("页面内容")
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("页面内容").assertIsDisplayed()

        compose.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.05f, height * 0.5f),
                end = Offset(width * 0.8f, height * 0.5f),
            )
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        compose.onNodeWithText("抽屉内容").assertIsDisplayed()
        assertTrue(changes.contains(true))

        compose.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.8f, height * 0.5f),
                end = Offset(width * 0.05f, height * 0.5f),
            )
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        assertTrue(changes.contains(false))
    }

    @Test
    fun 点击遮罩触发关闭回调() {
        var closes = 0
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SideDrawerLayout(
                    open = true,
                    onOpen = {},
                    onClose = { closes++ },
                    onDrawerChanged = {},
                    scrimModifier = Modifier.testTag("side_drawer_scrim"),
                    drawerContent = { Text("抽屉内容") },
                ) {
                    Text("页面内容")
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onNodeWithTag("side_drawer_scrim").performTouchInput { click() }
        assertEquals(1, closes)
    }

    @Test
    fun 打开态左滑触发关闭且斜向滑动忽略() {
        var closes = 0
        var opens = 0
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SideDrawerLayout(
                    open = true,
                    onOpen = { opens++ },
                    onClose = { closes++ },
                    onDrawerChanged = {},
                    drawerContent = { Text("抽屉内容") },
                ) {
                    Text("页面内容")
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()

        compose.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.05f, height * 0.3f),
                end = Offset(width * 0.8f, height * 0.9f),
            )
        }
        compose.waitForIdle()
        assertEquals(0, closes)

        compose.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.8f, height * 0.5f),
                end = Offset(width * 0.05f, height * 0.5f),
            )
        }
        compose.waitForIdle()
        assertEquals(1, closes)
        assertEquals(0, opens)
    }
}
