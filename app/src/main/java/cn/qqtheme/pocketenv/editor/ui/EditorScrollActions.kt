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
package cn.qqtheme.pocketenv.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.ScrollShortcutsButtons

/**
 * 编辑器右下角滚动捷径：回到顶部 / 回到底部，竖排悬浮在底部符号栏之上。
 * 语义树滚动与到位隐藏逻辑在共享组件 [ScrollShortcutsButtons]，此处仅定外观与 testTag。
 */
@Composable
internal fun EditorScrollActions(modifier: Modifier = Modifier) {
    ScrollShortcutsButtons(
        modifier = modifier,
        backgroundColor = MaterialTheme.colorScheme.surface,
        topTag = TestTags.EDITOR_SCROLL_TOP,
        bottomTag = TestTags.EDITOR_SCROLL_BOTTOM,
    )
}
