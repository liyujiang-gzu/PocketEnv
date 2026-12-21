/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDER BE
 * LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION
 * OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION
 * WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */
package cn.qqtheme.pocketenv.shared.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height as layoutHeight
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class BottomSheetDialogTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `渲染标题内容且高度受半屏上限约束`() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                BottomSheetDialog(
                    title = "标题",
                    onDismiss = {},
                    content = {
                        Text("正文", modifier = Modifier.fillMaxWidth().layoutHeight(2000.dp))
                    },
                )
            }
        }

        compose.onNodeWithText("标题").assertExists()
        compose.onNodeWithText("正文").assertExists()
        // v2 测试 API 的 DpRect 仅暴露四坐标，高度自行相减（均为 Dp）；
        // ModalBottomSheet 会引入多个语义根，屏高从 Activity 配置取。
        val sheet = compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).getBoundsInRoot()
        val sheetHeight = sheet.bottom - sheet.top
        val rootHeight = compose.activity.resources.configuration.screenHeightDp
        assertTrue("内容高度($sheetHeight)应受半屏上限约束(屏高${rootHeight}dp)", sheetHeight.value <= rootHeight * 0.65f)
    }

    @Test
    fun `把手下滑收起触发关闭`() {
        var dismissed = false
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                BottomSheetDialog("标题", onDismiss = { dismissed = true }, content = {})
            }
        }

        // 空内容时 sheet 很矮，默认 swipeDown 行程不足，拖到节点外下方确保超过收起阈值
        compose.onNodeWithTag(TestTags.BOTTOM_SHEET_CONTENT).performTouchInput {
            swipe(center, Offset(center.x, bottom + 800f))
        }
        compose.waitForIdle()
        assertTrue(dismissed)
    }
}
