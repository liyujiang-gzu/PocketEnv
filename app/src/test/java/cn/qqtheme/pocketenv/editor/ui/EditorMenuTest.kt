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

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import cn.qqtheme.pocketenv.editor.model.EditorPreferences
import cn.qqtheme.pocketenv.editor.model.toSettings
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import io.ma7moud3ly.nemo.model.EditorSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 编辑器菜单：开关类选项 + 带当前值的字号/缩进调节（工具栏见 [EditorToolbarTest]）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class EditorMenuTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    private fun render(settings: EditorSettings) {
        compose.setContent {
            PocketEnvTheme {
                EditorMenu(settings = settings)
            }
        }
    }

    @Test
    fun 切换缩进参考线() {
        val settings = EditorSettings()
        render(settings)

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_indent_guides)).performClick()

        assertFalse(settings.showIndentGuidesState.value)
    }

    @Test
    fun 字号调节显示当前值() {
        val settings = EditorSettings(fontSize = 13)
        render(settings)

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_font_size, 13)).assertExists()
        // 调节行只展示文案，点击语义应落在两侧图标按钮上
        compose
            .onNodeWithText(context.getString(R.string.editor_menu_font_size, 13))
            .assertHasNoClickAction()

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_FONT_INCREASE).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_FONT_INCREASE).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_FONT_DECREASE).performClick()

        assertEquals(14, settings.fontSizeState.value)
        compose.onNodeWithText(context.getString(R.string.editor_menu_font_size, 14)).assertExists()
    }

    @Test
    fun 缩进调节显示当前值() {
        val settings = EditorSettings(tabSize = 4)
        render(settings)

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_tab_size, 4)).assertExists()

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_TAB_INCREASE).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_TAB_DECREASE).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_TAB_DECREASE).performClick()

        assertEquals(3, settings.tabSizeState.value)
        compose.onNodeWithText(context.getString(R.string.editor_menu_tab_size, 3)).assertExists()
    }

    @Test
    fun 配色方案默认Dracula并可切换() {
        val settings = EditorPreferences().toSettings()
        render(settings)

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_color_schema)).performClick()
        compose.onNodeWithText("Dracula").assertExists()
        compose.onNodeWithText("Monokai").performClick()

        assertEquals("Monokai", settings.themeState.value.name)
        // 选中后菜单关闭，回到编辑器
        compose.onNodeWithTag(TestTags.EDITOR_MENU_THEME).assertDoesNotExist()
    }

    @Test
    fun 语法方案显示当前值并可切换() {
        var picked: EditorLanguage? = null
        compose.setContent {
            PocketEnvTheme {
                EditorMenu(
                    settings = EditorSettings(),
                    language = EditorLanguage.KOTLIN,
                    onLanguageChange = { picked = it },
                )
            }
        }

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText("Kotlin").assertExists()
        compose.onNodeWithTag(TestTags.EDITOR_MENU_LANGUAGE).performClick()
        // 选首屏可见的条目，避开限高菜单的翻页箭头覆盖区
        compose.onNodeWithText("Java").performClick()

        assertEquals(EditorLanguage.JAVA, picked)
    }

    @Test
    fun 二级列表可返回主菜单() {
        render(EditorSettings())

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_MENU_THEME).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_MENU_BACK).performClick()

        compose.onNodeWithTag(TestTags.EDITOR_MENU_THEME).assertExists()
    }

    @Test
    fun 菜单不含只读与撤销重做() {
        render(EditorSettings())

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()

        // 只读已移到工具栏第一位，菜单里不再重复
        compose
            .onAllNodesWithText(context.getString(R.string.editor_menu_read_only))
            .assertCountEquals(0)
        compose
            .onAllNodesWithText(context.getString(R.string.editor_tool_undo))
            .assertCountEquals(0)
        // 调节类动作收在菜单里
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_FONT_INCREASE).assertExists()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_TAB_INCREASE).assertExists()
    }
}
