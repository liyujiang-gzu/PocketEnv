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
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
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
class EditorScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun 打开文件默认处于只读模式() {
        val rootfs = Rootfs(context).rootfs
        val file = File(rootfs, "root/project/a.txt")
        file.parentFile.mkdirs()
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
    fun 底部按钮快速回到顶部与底部() {
        val rootfs = Rootfs(context).rootfs
        val file = File(rootfs, "root/project/long.txt")
        file.parentFile.mkdirs()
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

        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_BOTTOM).performClick()
        compose.waitForIdle()
        assertTrue("应回到底部", range.value() > 0f)

        compose.onNodeWithTag(TestTags.EDITOR_SCROLL_TOP).performClick()
        compose.waitForIdle()
        assertEquals("应回到顶部", 0f, range.value(), 0.5f)
    }
}
