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

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.editor.model.EditorColorSchema
import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import cn.qqtheme.pocketenv.editor.model.EditorPreferences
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

/** 编辑器菜单：开关类选项（含软换行）+ 带当前值的字号/缩进调节 + 配色/语法二级列表。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class EditorMenuTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    /** 渲染并返回偏好状态：点击菜单项后 [state].value 更新，菜单随之重组。 */
    private fun render(
        initial: EditorPreferences = EditorPreferences(),
        language: EditorLanguage = EditorLanguage.KOTLIN,
        onLanguageChange: (EditorLanguage) -> Unit = {},
    ): MutableState<EditorPreferences> {
        val state = mutableStateOf(initial)
        compose.setContent {
            PocketEnvTheme {
                EditorMenu(
                    preferences = state.value,
                    onPreferencesChange = { state.value = it },
                    language = language,
                    onLanguageChange = onLanguageChange,
                )
            }
        }
        return state
    }

    @Test
    fun 切换缩进参考线() {
        val state = render()
        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_indent_guides)).performClick()
        assertFalse(state.value.showIndentGuides)
    }

    @Test
    fun 软换行默认开并可关闭() {
        val state = render()
        assertTrue("软换行应默认开启", state.value.wordWrap)

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_word_wrap)).performClick()
        assertFalse("切换后软换行应关闭", state.value.wordWrap)
    }

    @Test
    fun 字号调节显示当前值() {
        val state = render(initial = EditorPreferences(fontSize = 13))
        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_font_size, 13)).assertExists()
        // 调节行只展示文案，点击语义应落在两侧图标按钮上
        compose
            .onNodeWithText(context.getString(R.string.editor_menu_font_size, 13))
            .assertHasNoClickAction()

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_FONT_INCREASE).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_FONT_INCREASE).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_FONT_DECREASE).performClick()

        assertEquals(14, state.value.fontSize)
        compose.onNodeWithText(context.getString(R.string.editor_menu_font_size, 14)).assertExists()
    }

    @Test
    fun 缩进调节显示当前值() {
        val state = render(initial = EditorPreferences(tabSize = 4))
        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_tab_size, 4)).assertExists()

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_TAB_INCREASE).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_TAB_DECREASE).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_TAB_DECREASE).performClick()

        assertEquals(3, state.value.tabSize)
        compose.onNodeWithText(context.getString(R.string.editor_menu_tab_size, 3)).assertExists()
    }

    @Test
    fun 配色方案默认Dracula并可切换() {
        val state = render()
        assertEquals(EditorColorSchema.DRACULA, state.value.colorSchema)

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_color_schema)).performClick()
        compose.onNodeWithText("Dracula").assertExists()
        compose.onNodeWithText("Monokai").performClick()

        assertEquals(EditorColorSchema.MONOKAI, state.value.colorSchema)
        // 选中后菜单关闭，回到编辑器
        compose.onNodeWithTag(TestTags.EDITOR_MENU_THEME).assertDoesNotExist()
    }

    @Test
    fun 语法方案显示当前值并可切换() {
        var picked: EditorLanguage? = null
        render(language = EditorLanguage.KOTLIN, onLanguageChange = { picked = it })

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText("Kotlin").assertExists()
        compose.onNodeWithTag(TestTags.EDITOR_MENU_LANGUAGE).performClick()
        // 选首屏可见的条目，避开限高菜单的翻页箭头覆盖区
        compose.onNodeWithText("Java").performClick()

        assertEquals(EditorLanguage.JAVA, picked)
    }

    @Test
    fun 二级列表可返回主菜单() {
        render()

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_MENU_THEME).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_MENU_BACK).performClick()

        compose.onNodeWithTag(TestTags.EDITOR_MENU_THEME).assertExists()
    }

    @Test
    fun 菜单不含只读与撤销重做() {
        render()

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()

        // 只读已移到工具栏第一位，菜单里不再重复
        compose
            .onAllNodesWithText(context.getString(R.string.editor_tool_read_only))
            .assertCountEquals(0)
        compose
            .onAllNodesWithText(context.getString(R.string.editor_tool_undo))
            .assertCountEquals(0)
        // 调节类动作收在菜单里
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_FONT_INCREASE).assertExists()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_TAB_INCREASE).assertExists()
    }
}
