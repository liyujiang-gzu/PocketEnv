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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.components.SectionHeader
import cn.qqtheme.pocketenv.shared.ui.summary
import cn.qqtheme.pocketenv.shared.ui.title

@Composable
internal fun SmartTab(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    Toolbox.AGENT_SECTIONS.forEach { section ->
        SectionHeader(section.title(LocalContext.current))
        section.tools().forEach { tool ->
            ToolCard(
                tool = tool,
                installed = state.installed[tool.id()] == true,
                state = state,
                callbacks = callbacks,
            )
        }
    }

    SectionHeader(stringResource(R.string.settings_section_agent_skills))
    Text(
        text = stringResource(R.string.settings_skill_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    state.skillPacks.forEach { pack ->
        val title = skillTitle(pack.id())
        val installed = state.skillInstalled[pack.id()] == true
        ItemCard(
            title = title,
            subtitle = skillSummary(pack.id()),
            trailing = {
                if (installed) {
                    // 与工具卡同构：重装/更新在左，卸载在右
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ToolAction(R.string.settings_reinstall, TestTags.skillUpdate(pack.id())) {
                            callbacks.onSkillUpdate(pack.id(), title)
                        }
                        ToolAction(
                            R.string.settings_uninstall,
                            TestTags.skillUninstall(pack.id()),
                            MaterialTheme.colorScheme.error,
                        ) {
                            callbacks.onSkillUninstall(pack.id(), title)
                        }
                    }
                } else {
                    ToolAction(R.string.settings_install, TestTags.skill(pack.id())) {
                        callbacks.onSkillInstall(pack.id(), title)
                    }
                }
            },
            subtitleBelow = true,
            modifier = Modifier.testTag(TestTags.skillCard(pack.id())),
        )
    }

    SectionHeader(Toolbox.MCP_SECTION.title(LocalContext.current))
    Toolbox.MCP_SECTION.tools().forEach { tool ->
        ToolCard(
            tool = tool,
            installed = state.installed[tool.id()] == true,
            state = state,
            callbacks = callbacks,
        )
    }
}

/** 技能包标题与简介的资源 id 映射，未列出的按 jscpd 兜底。 */
private data class SkillText(
    val title: Int,
    val summary: Int,
)

private val SKILL_TEXTS =
    mapOf(
        "superpowers" to
            SkillText(
                R.string.settings_skill_superpowers_title,
                R.string.settings_skill_superpowers_summary,
            ),
        "superpowers_zh" to
            SkillText(
                R.string.settings_skill_superpowers_zh_title,
                R.string.settings_skill_superpowers_zh_summary,
            ),
        "brooks" to
            SkillText(
                R.string.settings_skill_brooks_title,
                R.string.settings_skill_brooks_summary,
            ),
        "impeccable" to
            SkillText(
                R.string.settings_skill_impeccable_title,
                R.string.settings_skill_impeccable_summary,
            ),
    )

private val FALLBACK_SKILL_TEXT =
    SkillText(R.string.settings_skill_jscpd_title, R.string.settings_skill_jscpd_summary)

@Composable
private fun skillTitle(id: String): String = stringResource((SKILL_TEXTS[id] ?: FALLBACK_SKILL_TEXT).title)

@Composable
private fun skillSummary(id: String): String = stringResource((SKILL_TEXTS[id] ?: FALLBACK_SKILL_TEXT).summary)
