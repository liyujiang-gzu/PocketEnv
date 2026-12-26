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
package cn.qqtheme.pocketenv.shared.ui.snackbar

import android.content.ClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 全局覆盖层行为：带操作按钮的提示仅在用户点击时执行动作，自动消失不执行；
 * 关闭按钮可主动收起。
 *
 * <p>管理器是进程单例，故每例前后清空队列并收起残留提示。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SnackbarOverlayTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun reset() {
        SnackbarManager.clearQueue()
        SnackbarManager.dismissCurrent()
    }

    @After
    fun cleanup() {
        SnackbarManager.clearQueue()
        SnackbarManager.dismissCurrent()
    }

    @Test
    fun 点击操作按钮才执行动作() {
        var ran = false
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarOverlay()
            }
        }
        SnackbarManager.show(
            message = "清屏",
            actionLabel = "确认",
            onAction = Runnable { ran = true },
        )
        compose.onNodeWithText("确认").performClick()
        compose.waitUntil(5_000) { ran }
        assertTrue("点击确认后应执行动作", ran)
    }

    @Test
    fun 未点击操作则不执行动作() {
        var ran = false
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarOverlay()
            }
        }
        SnackbarManager.show(
            message = "清屏",
            actionLabel = "确认",
            onAction = Runnable { ran = true },
        )
        compose.onNodeWithText("确认").assertIsDisplayed()
        // 不点击确认按钮：动作不应被触发（若门控被误改为无条件执行，此断言将失败）
        assertFalse("未点击确认不应执行动作", ran)
    }

    @Test
    fun 正在展示的相同提示不重复入队() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarOverlay()
            }
        }
        SnackbarManager.info("消息")
        compose.onNodeWithText("消息").assertIsDisplayed()
        // 仍在展示：同一条消息不应再入队，否则收起后会立刻又冒出一条
        SnackbarManager.info("消息")
        compose.runOnIdle { SnackbarManager.dismissCurrent() }
        compose.waitUntil(5_000) { SnackbarManager.snackbarHostState.currentSnackbarData == null }
        compose.waitForIdle()
        compose.onNodeWithText("消息").assertDoesNotExist()
    }

    @Test
    fun 停留时长到点后自动收起() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarOverlay()
            }
        }
        // 短档 4s：倒计时走真实 1s 步进（Robolectric 下 delay 不随 mainClock 前进），故放宽到 8s 等待。
        SnackbarManager.show("定时消息", duration = SnackbarDuration.SHORT)
        compose.onNodeWithText("定时消息").assertIsDisplayed()
        compose.waitUntil(8_000) { SnackbarManager.snackbarHostState.currentSnackbarData == null }
    }

    @Test
    fun 点击遮罩收起消息() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarOverlay()
            }
        }
        SnackbarManager.info("消息")
        compose.onNodeWithText("消息").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SNACKBAR_SCRIM).performClick()
        compose.waitUntil(5_000) { SnackbarManager.snackbarHostState.currentSnackbarData == null }
    }

    @Test
    fun 点击右侧关闭按钮主动收起消息() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarOverlay()
            }
        }
        SnackbarManager.info("消息")
        compose.onNodeWithText("消息").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SNACKBAR_CLOSE).performClick()
        // dismiss 后还有淡出动画，等 currentSnackbarData 真正清空
        compose.waitUntil(5_000) { SnackbarManager.snackbarHostState.currentSnackbarData == null }
    }

    @Test
    fun 长按消息复制全文到剪贴板() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarOverlay()
            }
        }
        // 超过 maxLines=3 的长文案：复制应为完整消息而非显示截断
        val message = "第一行\n第二行\n第三行\n第四行超出显示范围仍应完整复制"
        SnackbarManager.info(message)
        compose.onNodeWithTag(TestTags.SNACKBAR_MESSAGE).performTouchInput { longClick() }

        val clipboard =
            RuntimeEnvironment.getApplication().getSystemService(ClipboardManager::class.java)
        assertEquals(
            message,
            clipboard.primaryClip
                ?.getItemAt(0)
                ?.text
                ?.toString(),
        )
    }

    @Test
    fun 等待模式显示文案且没有关闭入口() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarOverlay()
            }
        }
        SnackbarManager.loading("加载中")
        compose.onNodeWithText("加载中").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SNACKBAR_LOADING).assertIsDisplayed()
        // 等待模式不可手动关闭：既没有关闭按钮，也没有可点的遮罩层
        compose.onNodeWithTag(TestTags.SNACKBAR_CLOSE).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.SNACKBAR_SCRIM).assertDoesNotExist()
        compose.runOnIdle { SnackbarManager.hideLoading() }
        compose.waitUntil(5_000) { SnackbarManager.loadingState.value == null }
        compose.onNodeWithText("加载中").assertDoesNotExist()
    }

    @Test
    fun 等待模式期间普通提示排队到结束后展示() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarOverlay()
            }
        }
        SnackbarManager.loading("加载中")
        SnackbarManager.info("完成")
        compose.onNodeWithText("加载中").assertIsDisplayed()
        compose.onNodeWithText("完成").assertDoesNotExist()
        compose.runOnIdle { SnackbarManager.hideLoading() }
        compose.waitUntil(5_000) { SnackbarManager.loadingState.value == null }
        compose.onNodeWithText("完成").assertIsDisplayed()
    }

    @Test
    fun 错误提示以打断级实时区域播报() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarOverlay()
            }
        }
        SnackbarManager.error("安装失败")
        compose.onNodeWithTag(TestTags.SNACKBAR_MESSAGE).assertIsDisplayed()
        assertEquals(
            "错误提示应打断当前朗读",
            LiveRegionMode.Assertive,
            liveRegionOfMessage(),
        )
    }

    @Test
    fun 普通提示以排队级实时区域播报() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SnackbarOverlay()
            }
        }
        SnackbarManager.success("安装完成")
        compose.onNodeWithTag(TestTags.SNACKBAR_MESSAGE).assertIsDisplayed()
        assertEquals(
            "普通提示应排队播报而非打断",
            LiveRegionMode.Polite,
            liveRegionOfMessage(),
        )
    }

    /** 读屏只在实时区域节点变化时播报，故正文必须携带该语义。 */
    private fun liveRegionOfMessage(): LiveRegionMode? =
        compose
            .onNodeWithTag(TestTags.SNACKBAR_MESSAGE)
            .fetchSemanticsNode()
            .config[SemanticsProperties.LiveRegion]
}
