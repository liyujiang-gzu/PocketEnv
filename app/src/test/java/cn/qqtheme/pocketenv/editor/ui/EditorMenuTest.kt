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
package cn.qqtheme.pocketenv.editor.ui

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import io.ma7moud3ly.nemo.model.CodeState
import io.ma7moud3ly.nemo.model.EditorSettings
import io.ma7moud3ly.nemo.model.Language
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 编辑器顶栏菜单：开关、步进与撤销/重做可用性。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class EditorMenuTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val state = CodeState(initialCode = "val a = 1", language = Language.KOTLIN)

    private fun render(
        settings: EditorSettings,
        onChanged: () -> Unit = {},
    ): EditorSettings {
        compose.setContent {
            PocketEnvTheme {
                EditorMenu(codeState = state, settings = settings, onChanged = onChanged)
            }
        }
        return settings
    }

    @Test
    fun 切换缩进参考线并通知持久化() {
        var changes = 0
        val settings = render(EditorSettings(), onChanged = { changes++ })

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_indent_guides)).performClick()

        assertFalse(settings.showIndentGuidesState.value)
        assertEquals(1, changes)
    }

    @Test
    fun 未编辑时撤销与重做不可用() {
        render(EditorSettings())

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_undo)).assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.editor_menu_redo)).assertIsNotEnabled()
    }

    @Test
    fun 增大字号按一步更新并持久化() {
        var changes = 0
        val settings = render(EditorSettings(fontSize = 13), onChanged = { changes++ })

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_font_increase, 13)).performClick()

        assertEquals(14, settings.fontSizeState.value)
        assertEquals(1, changes)
    }
}
