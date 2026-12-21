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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 输出弹窗（命令日志与 git diff 共用）为半屏底部形态：无关闭按钮，busy 禁关、停止入口保留。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class DialogOutputSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `输出弹窗为底部形态且无关闭按钮`() {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(DialogState.Output("差异标题", "diff 内容", true, diff = true), onEvent = {})
            }
        }

        compose.onNodeWithText("差异标题").assertExists()
        compose.onNodeWithTag(TestTags.DIALOG_OUTPUT_LOG).assertExists()
        compose.onNodeWithTag(TestTags.DIALOG_CONFIRM).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.DIALOG_CANCEL).assertDoesNotExist()
    }

    @Test
    fun `busy且stoppable显示停止按钮且不响应关闭请求`() {
        var dismissed = false
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                PocketDialog(
                    DialogState.Output("任务标题", "输出中…", true, busy = true, stoppable = true),
                    onEvent = { dismissed = true },
                )
            }
        }

        compose.onNodeWithTag(TestTags.DIALOG_STOP).assertIsDisplayed()
        assertFalse(dismissed)
    }
}
