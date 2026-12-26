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
package cn.qqtheme.pocketenv.settings.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SectionDisclosureTest {
    @get:Rule val compose = createComposeRule()

    private fun render(
        expanded: Boolean,
        onToggle: () -> Unit = {},
    ) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                SectionDisclosure(
                    title = "版本工具",
                    count = 3,
                    expanded = expanded,
                    names = "Git、Gitea、Forgejo",
                    tag = TestTags.settingsSection("section_vcs"),
                    onToggle = onToggle,
                )
            }
        }
    }

    @Test
    fun `收起时显示数量与条目名副标题并可点击`() {
        var toggled = 0
        render(expanded = false, onToggle = { toggled++ })

        val count = RuntimeEnvironment.getApplication().resources.getQuantityString(R.plurals.settings_section_count, 3, 3)
        compose.onNodeWithTag(TestTags.settingsSection("section_vcs")).assertIsDisplayed()
        compose.onNodeWithText("版本工具").assertExists()
        compose.onNodeWithText(count).assertExists()
        compose.onNodeWithText("Git、Gitea、Forgejo").assertExists()

        compose.onNodeWithTag(TestTags.settingsSection("section_vcs")).performClick()
        assertEquals(1, toggled)
    }

    @Test
    fun `收起态暴露收起状态且触控高度达标`() {
        render(expanded = false)

        val collapsed = RuntimeEnvironment.getApplication().getString(R.string.settings_section_collapsed)
        val node = compose.onNodeWithTag(TestTags.settingsSection("section_vcs"))
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, collapsed))
        node.assertHeightIsAtLeast(56.dp)
    }

    @Test
    fun `展开态暴露展开状态`() {
        render(expanded = true)

        val expandedDesc = RuntimeEnvironment.getApplication().getString(R.string.settings_section_expanded)
        compose
            .onNodeWithTag(TestTags.settingsSection("section_vcs"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expandedDesc))
            .assertHeightIsAtLeast(56.dp)
    }

    @Test
    fun `展开时不显示条目名副标题`() {
        render(expanded = true)

        val count = RuntimeEnvironment.getApplication().resources.getQuantityString(R.plurals.settings_section_count, 3, 3)
        compose.onNodeWithText("版本工具").assertExists()
        compose.onNodeWithText(count).assertExists()
        compose.onNodeWithText("Git、Gitea、Forgejo").assertDoesNotExist()
    }
}
