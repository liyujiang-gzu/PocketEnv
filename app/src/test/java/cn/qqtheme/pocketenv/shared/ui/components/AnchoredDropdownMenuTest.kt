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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 锚定触发元素的上下文菜单：展开/折叠、分发选择、锚点右边缘定位。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class AnchoredDropdownMenuTest {
    @get:Rule val compose = createComposeRule()

    private fun render(
        expanded: Boolean,
        onDismiss: () -> Unit,
        onSelect: (String) -> Unit,
    ) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                AnchoredDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = onDismiss,
                    anchor = {
                        Box(
                            Modifier
                                .size(48.dp)
                                .testTag("anchor_box"),
                        )
                    },
                ) {
                    DropdownMenuItem(text = { Text("项甲") }, onClick = { onSelect("a") })
                    DropdownMenuItem(text = { Text("项乙") }, onClick = { onSelect("b") })
                }
            }
        }
    }

    @Test
    fun 说明弹层固定宽度并展示内容() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                AnchoredInfoPopup(
                    expanded = true,
                    onDismissRequest = {},
                    width = 260.dp,
                    anchor = { Box(Modifier.size(48.dp).testTag("info_anchor")) },
                ) {
                    Text("说明内容")
                }
            }
        }
        compose.onNodeWithText("说明内容").assertIsDisplayed()
        val width =
            compose
                .onNodeWithTag(TestTags.INFO_POPUP)
                .fetchSemanticsNode()
                .size
                .width
        val expected = with(compose.density) { 260.dp.toPx() }.toInt()
        assertEquals(expected, width)
    }

    @Test
    fun 说明弹层随展开状态显示与收起() {
        var expanded by mutableStateOf(true)
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                AnchoredInfoPopup(
                    expanded = expanded,
                    onDismissRequest = {},
                    anchor = { Box(Modifier.size(48.dp).testTag("info_anchor")) },
                ) {
                    Text("说明内容")
                }
            }
        }
        compose.onNodeWithText("说明内容").assertIsDisplayed()
        expanded = false
        compose.waitForIdle()
        compose.onNodeWithText("说明内容").assertDoesNotExist()
        compose.onNodeWithTag(TestTags.INFO_POPUP).assertDoesNotExist()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun 说明弹层关闭动作触发回调() {
        var dismissed = 0
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                AnchoredInfoPopup(
                    expanded = true,
                    onDismissRequest = { dismissed++ },
                    anchor = { Box(Modifier.size(48.dp).testTag("info_anchor")) },
                ) {
                    Text("说明内容")
                }
            }
        }
        val closeLabel = RuntimeEnvironment.getApplication().getString(R.string.dialog_close)
        compose.onNodeWithTag(TestTags.INFO_POPUP).performCustomAccessibilityActionWithLabel(closeLabel)
        compose.waitForIdle()
        assertEquals(1, dismissed)
    }

    @Test
    fun 信息弹层默认五秒后自动收起并展示倒计时() {
        var dismissed = 0
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                AnchoredInfoPopup(
                    expanded = true,
                    onDismissRequest = { dismissed++ },
                    anchor = { Box(Modifier.size(48.dp).testTag("info_anchor")) },
                ) {
                    Text("说明内容")
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.INFO_POPUP_COUNTDOWN).assertIsDisplayed()
        compose.onNodeWithText("5s").assertIsDisplayed()

        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithText("4s").assertIsDisplayed()

        compose.mainClock.advanceTimeBy(4_100)
        compose.waitForIdle()
        assertEquals(1, dismissed)
    }

    @Test
    fun 信息弹层再次展开重新计时() {
        var expanded by mutableStateOf(false)
        var dismissed = 0
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                AnchoredInfoPopup(
                    expanded = expanded,
                    onDismissRequest = {
                        expanded = false
                        dismissed++
                    },
                    anchor = { Box(Modifier.size(48.dp).testTag("info_anchor")) },
                ) {
                    Text("说明内容")
                }
            }
        }

        compose.runOnIdle { expanded = true }
        compose.waitForIdle()
        compose.onNodeWithText("5s").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(5_100)
        compose.waitForIdle()
        assertEquals(1, dismissed)
        compose.onNodeWithTag(TestTags.INFO_POPUP).assertDoesNotExist()

        compose.runOnIdle { expanded = true }
        compose.waitForIdle()
        compose.onNodeWithText("5s").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(5_100)
        compose.waitForIdle()
        assertEquals(2, dismissed)
    }

    @Test
    fun 菜单宽度收敛在固定档位内() {
        render(expanded = true, onDismiss = {}, onSelect = {})
        compose.waitForIdle()
        val density = compose.density
        val minWidth = with(density) { ContextMenuMinWidth.toPx() }
        val maxWidth = with(density) { ContextMenuMaxWidth.toPx() }
        val width =
            compose
                .onNodeWithTag(TestTags.CONTEXT_MENU)
                .fetchSemanticsNode()
                .size.width
        assertTrue("菜单宽度 $width 应在 ${minWidth.toInt()}–${maxWidth.toInt()}px", width >= minWidth && width <= maxWidth)
    }

    @Test
    fun 折叠时不显示菜单项() {
        var dismissed = false
        render(expanded = false, onDismiss = { dismissed = true }, onSelect = {})
        compose.onNodeWithText("项甲").assertDoesNotExist()
        compose.onNodeWithText("项乙").assertDoesNotExist()
        assertFalse(dismissed)
    }

    @Test
    fun 展开时显示菜单项并分发选择() {
        var selected: String? = null
        var dismissed = false
        render(expanded = true, onDismiss = { dismissed = true }, onSelect = { selected = it })

        compose.onNodeWithText("项甲").assertIsDisplayed()
        compose.onNodeWithText("项乙").assertIsDisplayed()
        compose.onNodeWithText("项甲").performClick()
        assertEquals("a", selected)
    }

    @Test
    fun 菜单右缘对齐锚点右缘并夹在窗口内() {
        val window = IntSize(400, 800)
        val popup = IntSize(100, 50)

        // 常规：菜单右缘 = 锚点右缘
        var anchor = IntRect(200, 100, 260, 148)
        var pos = AnchorRightPositionProvider.calculatePosition(anchor, window, LayoutDirection.Ltr, popup)
        assertEquals(IntOffset(160, 100), pos)

        // 锚点贴屏幕右缘：菜单右缘仍对齐锚点右缘（居屏幕右边）
        anchor = IntRect(330, 100, 390, 148)
        pos = AnchorRightPositionProvider.calculatePosition(anchor, window, LayoutDirection.Ltr, popup)
        assertEquals(IntOffset(290, 100), pos)

        // 锚点靠左且菜单放不下：夹到窗口内（x ≥ 0）
        anchor = IntRect(50, 100, 120, 148)
        pos = AnchorRightPositionProvider.calculatePosition(anchor, window, LayoutDirection.Ltr, popup)
        assertEquals(IntOffset(20, 100), pos)

        // 下方放不下：y 上移贴底
        anchor = IntRect(50, 780, 120, 828)
        pos = AnchorRightPositionProvider.calculatePosition(anchor, window, LayoutDirection.Ltr, popup)
        assertEquals(IntOffset(20, 750), pos)
    }

    @Test
    fun 展开后置折叠时菜单消失() {
        var dismissed = false
        val expandedState = mutableStateOf(true)
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                AnchoredDropdownMenu(
                    expanded = expandedState.value,
                    onDismissRequest = { dismissed = true },
                    anchor = {
                        Box(
                            Modifier
                                .size(48.dp)
                                .testTag("anchor_box"),
                        )
                    },
                ) {
                    DropdownMenuItem(text = { Text("项甲") }, onClick = {})
                }
            }
        }
        compose.onNodeWithText("项甲").assertIsDisplayed()
        compose.runOnIdle { expandedState.value = false }
        compose.waitForIdle()
        compose.onNodeWithText("项甲").assertDoesNotExist()
    }
}
