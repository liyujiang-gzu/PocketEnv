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

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.editor.model.EditorColorSchema
import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import cn.qqtheme.pocketenv.shared.util.Prefs
import io.ma7moud3ly.nemo.InternalNemoApi
import io.ma7moud3ly.nemo.model.CodeState
import io.ma7moud3ly.nemo.model.Language
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * 编辑器页面级行为：「每次打开默认只读」的接线在 [EditorScreen]，映射层测试
 * （EditorPreferencesTest）无法发现该实参被移除，此用例钉住端上默认值。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
// handleTextChange 是 nemo 的内部输入入口，用来模拟「编辑后保存」再切换语法。
@OptIn(InternalNemoApi::class)
class EditorScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun 打开文件默认处于只读模式() {
        val rootfs = Rootfs(context).rootfs
        val file = File(rootfs, "root/project/a.txt")
        file.parentFile?.mkdirs()
        file.writeText("val a = 1\n")

        compose.setContent {
            PocketEnvTheme {
                EditorScreen(
                    route = EditorRoute("/root/project/a.txt", "project/a.txt"),
                    context = context,
                    onBack = {},
                )
            }
        }
        // 文件装载走 IO 线程，等工具栏出现再断言
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithTag(TestTags.EDITOR_TOOL_READ_ONLY)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).assertIsSelected()
        compose.onNodeWithText(context.getString(R.string.editor_tool_read_only)).assertExists()
    }

    @Test
    fun 明亮主题下编辑器默认配色为VSCodeLight() {
        runBlocking { Prefs(context).clear() }
        val rootfs = Rootfs(context).rootfs
        val file = File(rootfs, "root/project/light.txt")
        file.parentFile?.mkdirs()
        file.writeText("val light = 1\n")

        compose.setContent {
            PocketEnvTheme(themeMode = ThemeMode.LIGHT) {
                EditorScreen(
                    route = EditorRoute("/root/project/light.txt", "project/light.txt"),
                    context = context,
                    onBack = {},
                )
            }
        }
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithTag(TestTags.EDITOR_MENU)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(EditorColorSchema.VS_CODE_LIGHT.themeName).assertExists()
    }

    @Test
    fun 切换语法以当前正文为基线() {
        val state = CodeState(initialCode = "old", language = Language.TEXT)
        state.handleTextChange(TextFieldValue("saved"))
        state.commitChanges()

        val switched = state.switchedTo(Language.KOTLIN)

        // 保存后正文已前进，重建必须取当前正文而不是打开文件时的旧正文
        assertEquals("saved", switched.code)
        assertEquals(Language.KOTLIN, switched.language)
        assertFalse("已保存状态不应因换语法变脏", switched.contentChanged)
    }

    @Test
    fun 语法切换结果区分忽略阻止与应用() {
        assertEquals(LanguageSwitch.IGNORE, languageSwitchOutcome(EditorLanguage.KOTLIN, EditorLanguage.KOTLIN, dirty = true))
        assertEquals(LanguageSwitch.BLOCKED, languageSwitchOutcome(EditorLanguage.KOTLIN, EditorLanguage.JSON, dirty = true))
        assertEquals(LanguageSwitch.APPLY, languageSwitchOutcome(EditorLanguage.KOTLIN, EditorLanguage.JSON, dirty = false))
    }

    @Test
    fun 语法方案可在当前文件上切换() {
        val rootfs = Rootfs(context).rootfs
        val file = File(rootfs, "root/project/plain.txt")
        file.parentFile?.mkdirs()
        file.writeText("val a = 1\n")

        compose.setContent {
            PocketEnvTheme {
                EditorScreen(
                    route = EditorRoute("/root/project/plain.txt", "project/plain.txt"),
                    context = context,
                    onBack = {},
                )
            }
        }
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithTag(TestTags.EDITOR_MENU)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        // .txt 未匹配任何语法方案，默认回退 Text
        compose.onNodeWithText(EditorLanguage.TEXT.label).assertExists()
        compose.onNodeWithTag(TestTags.EDITOR_MENU_LANGUAGE).performClick()
        compose.onNodeWithText(EditorLanguage.KOTLIN.label).performClick()

        // 重新打开菜单应显示已选语法
        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(EditorLanguage.KOTLIN.label).assertExists()
    }

    @Test
    fun 底部快捷符号只读时禁用编辑后可插入() {
        val rootfs = Rootfs(context).rootfs
        val file = File(rootfs, "root/project/symbols.txt")
        file.parentFile?.mkdirs()
        file.writeText("val a = 1")

        compose.setContent {
            PocketEnvTheme {
                EditorScreen(
                    route = EditorRoute("/root/project/symbols.txt", "project/symbols.txt"),
                    context = context,
                    onBack = {},
                )
            }
        }
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithTag(TestTags.EDITOR_SYMBOL_BAR)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        compose.onNodeWithTag(TestTags.editorSymbol(0)).assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).performClick()
        compose.onNodeWithTag(TestTags.editorSymbol(0)).assertIsEnabled().performClick()

        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsEnabled()
        compose.onNodeWithText(context.getString(R.string.editor_unsaved)).assertExists()
    }

    @Test
    fun 底部按钮快速回到顶部与底部() {
        val rootfs = Rootfs(context).rootfs
        val file = File(rootfs, "root/project/long.txt")
        file.parentFile?.mkdirs()
        file.writeText((1..300).joinToString("\n") { "line $it" })

        compose.setContent {
            PocketEnvTheme {
                EditorScreen(
                    route = EditorRoute("/root/project/long.txt", "project/long.txt"),
                    context = context,
                    onBack = {},
                )
            }
        }
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithTag(TestTags.EDITOR_SCROLL_BOTTOM)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        val range =
            compose
                .onAllNodes(
                    hasScrollAction() and
                        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
                ).onFirst()
                .fetchSemanticsNode()
                .config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue("长文件应可滚动", range.maxValue() > 0f)

        val top = compose.onNodeWithTag(TestTags.EDITOR_SCROLL_TOP).getBoundsInRoot()
        val bottom = compose.onNodeWithTag(TestTags.EDITOR_SCROLL_BOTTOM).getBoundsInRoot()
        val bar = compose.onNodeWithTag(TestTags.EDITOR_SYMBOL_BAR).getBoundsInRoot()
        assertEquals("回顶与回底应竖排对齐", top.left.value, bottom.left.value, 0.5f)
        assertTrue("回顶应在回底上方", top.bottom <= bottom.top)
        assertTrue("滚动按钮应在底部符号栏之上", bottom.bottom <= bar.top)
        assertTrue("滚动按钮应贴右侧", bar.right - bottom.right <= 8.dp)

        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_BOTTOM).performClick()
        compose.waitForIdle()
        assertTrue("应回到底部", range.value() > 0f)

        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_TOP).performClick()
        compose.waitForIdle()
        assertEquals("应回到顶部", 0f, range.value(), 0.5f)
    }
}
