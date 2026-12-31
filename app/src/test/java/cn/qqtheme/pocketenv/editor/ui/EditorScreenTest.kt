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

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.editor.awaitSoraLayoutIdle
import cn.qqtheme.pocketenv.editor.model.EditorColorSchema
import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import cn.qqtheme.pocketenv.editor.model.EditorPreferences
import cn.qqtheme.pocketenv.editor.repository.EditorRepository
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import cn.qqtheme.pocketenv.shared.util.Prefs
import io.github.rosemoe.sora.langs.monarch.MonarchLanguage
import io.github.rosemoe.sora.text.UndoManager
import io.github.rosemoe.sora.widget.CodeEditor
import kotlinx.coroutines.runBlocking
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
import java.io.File

/**
 * 编辑器页面级行为：只读默认、保存、符号插入、sora 原生回底、语法/配色切换
 * （带脏保留正文）与软换行持久化。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class EditorScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = RuntimeEnvironment.getApplication()
    private var savedUndoMergeTimeLimit = 0L

    @Before
    fun clearPreferences() {
        runBlocking { Prefs(context).clear() }
        savedUndoMergeTimeLimit = UndoManager.getMergeTimeLimit()
    }

    /** 撤销合并窗口是进程级静态设置：用例改过后必须还原，避免影响同 JVM 内其他用例。 */
    @After
    fun restoreUndoMergeTimeLimit() {
        UndoManager.setMergeTimeLimit(savedUndoMergeTimeLimit)
    }

    private fun newFile(
        name: String,
        content: String,
    ): String {
        val rootfs = Rootfs(context).rootfs
        val file = File(rootfs, "root/project/$name")
        file.parentFile?.mkdirs()
        file.writeText(content)
        return "/root/project/$name"
    }

    private fun render(
        route: EditorRoute,
        dark: Boolean = true,
    ) {
        compose.setContent {
            PocketEnvTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                EditorScreen(route = route, context = context, onBack = {})
            }
        }
    }

    private fun waitForTag(tag: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** 从视图树找 sora 编辑器：AndroidView 是原生 View，不走 Compose 语义节点。 */
    private fun findEditor(): CodeEditor {
        val queue = ArrayDeque<View>()
        queue.add(compose.activity.window.decorView)
        while (queue.isNotEmpty()) {
            val view = queue.removeFirst()
            if (view is CodeEditor) {
                // 等 sora 后台行测量完成后再让测试 commitText，避免异步布局竞态越界。
                awaitSoraLayoutIdle()
                return view
            }
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) queue.add(view.getChildAt(index))
            }
        }
        error("CodeEditor 未挂载")
    }

    @Test
    fun 打开文件默认处于只读模式() {
        render(EditorRoute(newFile("a.txt", "val a = 1\n"), "project/a.txt"))

        waitForTag(TestTags.EDITOR_TOOL_READ_ONLY)
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).assertIsSelected()
        compose.onNodeWithText(context.getString(R.string.editor_tool_read_only)).assertExists()
    }

    @Test
    fun 浅色主题下编辑器默认配色为VSCodeLight() {
        render(
            EditorRoute(newFile("light.txt", "val light = 1\n"), "project/light.txt"),
            dark = false,
        )

        waitForTag(TestTags.EDITOR_MENU)
        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(EditorColorSchema.VS_CODE_LIGHT.themeName).assertExists()
    }

    @Test
    fun 语法方案可在当前文件上切换() {
        render(EditorRoute(newFile("plain.txt", "val a = 1\n"), "project/plain.txt"))

        waitForTag(TestTags.EDITOR_MENU)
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
    fun 打开JSON文件时缺口语法已加载而非回退纯文本() {
        render(EditorRoute(newFile("data.json", "{\"a\": 1}\n"), "project/data.json"))
        waitForTag(TestTags.EDITOR_MENU)

        // MonarchLanguage 继承自 EmptyLanguage；用 is MonarchLanguage 区分「真实高亮」与「基类空语言」
        assertTrue(
            "JSON 应使用 Monarch 语法而非基类空语言",
            findEditor().editorLanguage is MonarchLanguage,
        )
    }

    @Test
    fun 带脏切换语法保留正文() {
        render(EditorRoute(newFile("dirty.txt", "val a = 1\n"), "project/dirty.txt"))
        waitForTag(TestTags.EDITOR_MENU)

        // 切到编辑模式并写入，制造脏标记
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).performClick()
        compose.waitForIdle()
        compose.runOnIdle { findEditor().commitText("// ") }
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsEnabled()
        val before = findEditor().text.toString()

        // 带脏切换语法：正文保留、不弹拦截框
        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_MENU_LANGUAGE).performClick()
        compose.onNodeWithText(EditorLanguage.JAVA.label).performClick()
        compose.waitForIdle()

        assertEquals("切换语法不应丢正文", before, findEditor().text.toString())
        assertEquals("切换语法后仍保持脏", "// val a = 1\n", findEditor().text.toString())
        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsEnabled()
    }

    @Test
    fun 底部快捷符号只读时禁用编辑后可插入() {
        render(EditorRoute(newFile("symbols.txt", "val a = 1"), "project/symbols.txt"))
        waitForTag(TestTags.EDITOR_SYMBOL_BAR)

        compose.onNodeWithTag(TestTags.editorSymbol(0)).assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.editorSymbol(0)).assertIsEnabled().performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsEnabled()
        compose.onNodeWithText(context.getString(R.string.editor_unsaved)).assertExists()
        assertEquals("符号应插入光标处", "/val a = 1", findEditor().text.toString())
    }

    @Test
    fun 底部按钮快速回到顶部与底部() {
        val content = (1..300).joinToString("\n") { "line $it" }
        render(EditorRoute(newFile("long.txt", content), "project/long.txt"))
        waitForTag(TestTags.EDITOR_SCROLL_BOTTOM)
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        val editor = findEditor()
        // Robolectric 下滚动偏移不随动画更新，按钮显隐钉在初始（顶部：回顶隐藏、回底显示）。
        // 回底按钮点击应把光标带到末行（sora jumpToLine 原生导航）。
        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_BOTTOM).performClick()
        compose.waitForIdle()
        assertEquals("回底应跳到末行", editor.lineCount - 1, editor.cursor.leftLine)
    }

    @Test
    fun 软换行开关持久化() {
        render(EditorRoute(newFile("wrap.txt", "val a = 1\n"), "project/wrap.txt"))
        waitForTag(TestTags.EDITOR_MENU)

        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithText(context.getString(R.string.editor_menu_word_wrap)).performClick()
        compose.waitForIdle()

        // 屏幕内保存经进程级作用域异步落盘，轮询直到写回
        val repository = EditorRepository(context)
        val deadline = System.currentTimeMillis() + 5_000
        var loaded: EditorPreferences? = null
        while (System.currentTimeMillis() < deadline) {
            loaded = runBlocking { repository.loadPreferences() }
            if (loaded?.wordWrap == false) break
            Thread.sleep(50)
        }
        assertFalse("软换行应持久化为关", loaded!!.wordWrap)
    }

    @Test
    fun 保存后编辑再撤销回保存点应干净() {
        // 撤销默认按时间窗合并连续编辑，禁用后每次插入为独立撤销单元，单步撤销可回到保存点。
        UndoManager.setMergeTimeLimit(0L)
        render(EditorRoute(newFile("undo.txt", "val a = 1\n"), "project/undo.txt"))
        waitForTag(TestTags.EDITOR_MENU)
        val editor = findEditor()

        // 切到编辑模式并写入 → 脏
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).performClick()
        compose.waitForIdle()
        compose.runOnIdle { editor.commitText("// ") }
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsEnabled()

        // 保存：等异步落盘完成后「未保存」标记消失
        compose.onNodeWithTag(TestTags.EDITOR_SAVE).performClick()
        compose.waitUntil(5_000) {
            compose
                .onAllNodesWithText(context.getString(R.string.editor_unsaved))
                .fetchSemanticsNodes()
                .isEmpty()
        }

        // 再编辑 → 脏
        compose.runOnIdle { editor.commitText("z") }
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsEnabled()

        // 撤销回保存点 → 工具栏 onContentEdited 重算脏标记 → 干净
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_UNDO).assertIsEnabled().performClick()
        compose.waitForIdle()
        val afterUndo = editor.text.toString()
        assertEquals("撤销后应回到保存点", "// val a = 1\n", afterUndo)
        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsNotEnabled()
    }

    @Test
    fun 带脏切换配色保留正文() {
        render(EditorRoute(newFile("dirtyc.txt", "val a = 1\n"), "project/dirtyc.txt"))
        waitForTag(TestTags.EDITOR_MENU)

        // 切到编辑模式并写入，制造脏标记
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).performClick()
        compose.waitForIdle()
        compose.runOnIdle { findEditor().commitText("// ") }
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsEnabled()
        val before = findEditor().text.toString()

        // 带脏切换配色：正文保留、不弹拦截框
        compose.onNodeWithTag(TestTags.EDITOR_MENU).performClick()
        compose.onNodeWithTag(TestTags.EDITOR_MENU_THEME).performClick()
        compose.onNodeWithText(EditorColorSchema.MONOKAI.themeName).performClick()
        compose.waitForIdle()

        assertEquals("切换配色不应丢正文", before, findEditor().text.toString())
        assertEquals("切换配色后仍保持脏", "// val a = 1\n", findEditor().text.toString())
        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsEnabled()
    }

    @Test
    fun 有未保存修改时返回弹确认框() {
        var backCalled = false
        compose.setContent {
            PocketEnvTheme(themeMode = ThemeMode.DARK) {
                EditorScreen(
                    route = EditorRoute(newFile("back.txt", "val a = 1\n"), "project/back.txt"),
                    context = context,
                    onBack = { backCalled = true },
                )
            }
        }
        waitForTag(TestTags.EDITOR_TOOL_READ_ONLY)

        // 编辑 → 脏
        compose.onNodeWithTag(TestTags.EDITOR_TOOL_READ_ONLY).performClick()
        compose.waitForIdle()
        compose.runOnIdle { findEditor().commitText("// ") }
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.EDITOR_SAVE).assertIsEnabled()

        // 返回：有脏应弹确认框，不直接退出
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(R.string.editor_discard_title)).assertExists()
        assertFalse("有脏返回不应直接退出", backCalled)

        // 确认放弃 → 返回
        compose.onNodeWithText(context.getString(R.string.editor_discard_confirm)).performClick()
        compose.waitForIdle()
        assertTrue("确认后应返回", backCalled)
    }
}
