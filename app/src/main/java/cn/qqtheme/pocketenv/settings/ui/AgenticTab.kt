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

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.EmptyState
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.components.ProBadge
import cn.qqtheme.pocketenv.shared.ui.components.ProEntryCard
import cn.qqtheme.pocketenv.shared.ui.summary
import cn.qqtheme.pocketenv.shared.ui.title
import cn.qqtheme.pocketenv.shared.ui.toolboxLanguage

/** 工作流分区 key：与工具分区 titleKey 同一命名空间，折叠集合按它记忆。 */
internal const val WORKFLOWS_SECTION_KEY = "settings_section_workflows"

/** 技能包分区 key：与工具分区 titleKey 同一命名空间，折叠集合按它记忆。 */
internal const val SKILLS_SECTION_KEY = "settings_section_agent_skills"

/** 智能页分区 key（渲染顺序）：智能体运行时/编程智能体/业务智能体、工作流分区、技能包分区、MCP Server 分区；渲染与手风琴互斥共用同一来源。 */
internal val SMART_SECTION_KEYS: List<String> =
    buildList {
        Toolbox.AGENT_SECTIONS.forEach { add(it.titleKey()) }
        add(WORKFLOWS_SECTION_KEY)
        add(SKILLS_SECTION_KEY)
        add(Toolbox.MCP_SECTION.titleKey())
    }

/** 模型供应商分组 key：Pro 专属的可折叠介绍分组，置于编程智能体之前。 */
internal const val MODEL_PROVIDERS_KEY = "settings_section_model_providers"

/** 智能页卡片行：工具卡、技能包卡或工作流占位卡，搜索按卡片粒度匹配。 */
private sealed interface AgenticRow {
    val card: FilterCard

    data class Tool(
        val tool: Toolbox.Tool,
        override val card: FilterCard,
    ) : AgenticRow

    data class Skill(
        val pack: SkillPacks.Pack,
        override val card: FilterCard,
    ) : AgenticRow

    data class Workflow(
        val slot: WorkflowSlot,
        override val card: FilterCard,
    ) : AgenticRow

    data class ProFeature(
        val slot: ProSkillSlot,
        override val card: FilterCard,
    ) : AgenticRow
}

/** 智能页分区：标题、折叠 key 与卡片行。 */
private data class AgenticSection(
    val key: String,
    val title: String,
    val rows: List<AgenticRow>,
)

private fun agenticToolRow(
    tool: Toolbox.Tool,
    context: Context,
): AgenticRow.Tool = AgenticRow.Tool(tool, FilterCard(tool.id(), tool.title(context), tool.summary(context), listOf(tool.id())))

private fun agenticSkillRow(
    pack: SkillPacks.Pack,
    context: Context,
): AgenticRow.Skill = AgenticRow.Skill(pack, FilterCard(pack.id(), skillTitle(context, pack.id()), skillSummary(context, pack.id()), listOf(pack.id())))

private fun agenticWorkflowRow(
    slot: WorkflowSlot,
    context: Context,
): AgenticRow.Workflow =
    AgenticRow.Workflow(
        slot,
        FilterCard(slot.id, context.getString(slot.titleRes), context.getString(slot.summaryRes), listOf(slot.id)),
    )

private fun agenticProSkillRow(
    slot: ProSkillSlot,
    context: Context,
): AgenticRow.ProFeature =
    AgenticRow.ProFeature(
        slot,
        FilterCard(slot.id, context.getString(slot.titleRes), context.getString(slot.summaryRes), listOf(slot.id)),
    )

@Composable
internal fun AgenticTab(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    val context = LocalContext.current
    val language = context.toolboxLanguage()
    val separator = stringResource(R.string.settings_group_separator)
    val workflowsTitle = stringResource(R.string.settings_section_workflows)
    val skillsTitle = stringResource(R.string.settings_section_agent_skills)
    // 分区归属由 SkillPacks.Pack.workflow 声明（分类原则见其 KDoc），UI 只按归属拆分渲染
    val (workflowPacks, plainSkillPacks) = state.skillPacks.partition { it.workflow() }
    // 合规审查排在 Pro 占位卡之后
    val (regularSkillPacks, trailingSkillPacks) =
        plainSkillPacks.partition { it.id() != SkillPacks.COMPLIANCE_REVIEW_ID }
    val sections =
        buildList {
            SMART_SECTION_KEYS.forEach { key ->
                add(
                    when (key) {
                        WORKFLOWS_SECTION_KEY ->
                            AgenticSection(
                                key,
                                workflowsTitle,
                                workflowPacks.map { agenticSkillRow(it, context) } +
                                    WORKFLOW_SLOTS.map { agenticWorkflowRow(it, context) },
                            )
                        SKILLS_SECTION_KEY ->
                            AgenticSection(
                                key,
                                skillsTitle,
                                regularSkillPacks.map { agenticSkillRow(it, context) } +
                                    PRO_SKILL_SLOTS.map { agenticProSkillRow(it, context) } +
                                    trailingSkillPacks.map { agenticSkillRow(it, context) },
                            )
                        Toolbox.MCP_SECTION.titleKey() ->
                            AgenticSection(
                                key,
                                Toolbox.MCP_SECTION.title(context),
                                Toolbox.MCP_SECTION
                                    .tools()
                                    .filter { it.visibleForLanguage(language) }
                                    .map { agenticToolRow(it, context) },
                            )
                        else ->
                            Toolbox.AGENT_SECTIONS
                                .first { it.titleKey() == key }
                                .let {
                                    AgenticSection(
                                        key,
                                        it.title(context),
                                        it.tools().filter { tool -> tool.visibleForLanguage(language) }.map { tool -> agenticToolRow(tool, context) },
                                    )
                                }
                    },
                )
            }
        }
    var hitSections = 0
    // 模型供应商：Pro 专属分组，置于编程智能体之前；展开显示能力介绍与升级入口，
    // 折叠状态并入智能页手风琴（同页互斥）
    CollapsibleServiceRow(
        title = stringResource(R.string.settings_section_model_providers),
        subtitle = stringResource(R.string.model_providers_teaser),
        rowTag = TestTags.settingsSection(MODEL_PROVIDERS_KEY),
        action = { ProBadge() },
        expanded = MODEL_PROVIDERS_KEY in state.expandedSections,
        onToggleExpand = { callbacks.onSectionToggle(MODEL_PROVIDERS_KEY) },
    ) {
        Text(
            text = stringResource(R.string.model_providers_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        ProEntryCard(
            feature = stringResource(R.string.model_providers_pro_row),
            subtitle = stringResource(R.string.model_providers_pro_note),
            modifier = Modifier.testTag(TestTags.settingsRow("model_providers_openai")),
            onDownload = { callbacks.onDownloadPro() },
        )
    }
    sections.forEach { section ->
        // 手风琴切换会增删不同分区的子卡；显式按分区 key 绑定组合，避免 Compose 重排节点时越界
        key(section.key) {
            val hits =
                if (state.toolQuery.isBlank()) {
                    section.rows
                } else {
                    section.rows.filter { SettingsFilter.matches(state.toolQuery, it.card, section.title) }
                }
            if (hits.isEmpty()) return@forEach
            hitSections++
            // 搜索态强制展开：命中项直接可操作，不必再点一次
            val searching = state.toolQuery.isNotBlank()
            val expanded = searching || section.key in state.expandedSections
            SectionDisclosure(
                title = section.title,
                count = hits.size,
                expanded = expanded,
                names = hits.joinToString(separator) { it.card.title },
                tag = TestTags.settingsSection(section.key),
                // 搜索态强制展开，点击不改写折叠集合
                onToggle = if (searching) null else ({ callbacks.onSectionToggle(section.key) }),
            )
            if (!expanded) return@forEach
            // 子卡与「模型供应商」等可折叠卡保持一致：展开后左缩进并按 8dp 分隔
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val hintRes =
                    when (section.key) {
                        WORKFLOWS_SECTION_KEY -> R.string.settings_workflow_hint
                        SKILLS_SECTION_KEY -> R.string.settings_skill_hint
                        Toolbox.MCP_SECTION.titleKey() -> R.string.settings_mcp_hint
                        else -> null
                    }
                if (hintRes != null && !searching) {
                    Text(
                        text = stringResource(hintRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                hits.forEach { row ->
                    when (row) {
                        is AgenticRow.Tool ->
                            ToolCard(
                                tool = row.tool,
                                installed = state.installed[row.tool.id()] == true,
                                state = state,
                                callbacks = callbacks,
                            )
                        is AgenticRow.Skill ->
                            SkillCard(
                                title = row.card.title,
                                summary = row.card.summary,
                                packId = row.pack.id(),
                                installed = state.skillInstalled[row.pack.id()] == true,
                                callbacks = callbacks,
                            )
                        is AgenticRow.Workflow ->
                            // 规划中的内置工作流：纯展示占位，无安装/卸载操作
                            ItemCard(
                                title = row.card.title,
                                subtitle = row.card.summary,
                                subtitleBelow = true,
                                modifier = Modifier.testTag(TestTags.skillCard(row.slot.id)),
                            )
                        is AgenticRow.ProFeature ->
                            ProEntryCard(
                                feature = row.card.title,
                                subtitle = row.card.summary,
                                badgeTag = "skill_badge_" + row.slot.id,
                                modifier = Modifier.testTag(TestTags.skillCard(row.slot.id)),
                                onDownload = { callbacks.onDownloadPro() },
                            )
                    }
                }
            }
        }
    }
    if (state.toolQuery.isNotBlank() && hitSections == 0) {
        EmptyState(
            text = stringResource(R.string.settings_search_empty, state.toolQuery),
            actionLabel = stringResource(R.string.settings_search_clear),
            onAction = { callbacks.onToolQueryChange("") },
        )
    }
}

/** 技能包卡：已安装显示重装/更新 + 卸载，未安装显示安装。 */
@Composable
private fun SkillCard(
    title: String,
    summary: String,
    packId: String,
    installed: Boolean,
    callbacks: SettingsCallbacks,
) {
    ItemCard(
        title = title,
        subtitle = summary,
        trailing = {
            if (installed) {
                // 与工具卡同构：重装/更新在左，卸载在右
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ToolAction(R.string.settings_reinstall, TestTags.skillUpdate(packId)) {
                        callbacks.onSkillUpdate(packId, title)
                    }
                    ToolAction(
                        R.string.settings_uninstall,
                        TestTags.skillUninstall(packId),
                        MaterialTheme.colorScheme.error,
                    ) {
                        callbacks.onSkillUninstall(packId, title)
                    }
                }
            } else {
                ToolAction(R.string.settings_install, TestTags.skill(packId)) {
                    callbacks.onSkillInstall(packId, title)
                }
            }
        },
        subtitleBelow = true,
        modifier = Modifier.testTag(TestTags.skillCard(packId)),
    )
}

/** 工作流分区内置占位项：规划中的分阶段工作流，仅展示不提供安装操作。 */
private data class WorkflowSlot(
    val id: String,
    val titleRes: Int,
    val summaryRes: Int,
)

private val WORKFLOW_SLOTS =
    listOf(
        WorkflowSlot("tech_feasibility", R.string.settings_workflow_tech_feasibility_title, R.string.settings_workflow_tech_feasibility_summary),
        WorkflowSlot("column_planning", R.string.settings_workflow_column_planning_title, R.string.settings_workflow_column_planning_summary),
    )

/**
 * 技能包分区 Pro 功能占位卡：专业版能力入口（同 ToolCard 的 proOnly 模式），
 * 右侧 Pro 徽标、整卡可点弹专业版引导，不进 SkillPacks（无安装命令）。
 */
private data class ProSkillSlot(
    val id: String,
    val titleRes: Int,
    val summaryRes: Int,
)

private val PRO_SKILL_SLOTS =
    listOf(
        ProSkillSlot("copyright_kit", R.string.settings_skill_copyright_title, R.string.settings_skill_copyright_summary),
    )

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
        "hyperframes" to
            SkillText(
                R.string.settings_skill_hyperframes_title,
                R.string.settings_skill_hyperframes_summary,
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
        "grilling" to
            SkillText(
                R.string.settings_skill_grilling_title,
                R.string.settings_skill_grilling_summary,
            ),
        SkillPacks.COMPLIANCE_REVIEW_ID to
            SkillText(
                R.string.settings_skill_compliance_title,
                R.string.settings_skill_compliance_summary,
            ),
    )

private val FALLBACK_SKILL_TEXT =
    SkillText(R.string.settings_skill_jscpd_title, R.string.settings_skill_jscpd_summary)

private fun skillTitle(
    context: Context,
    id: String,
): String = context.getString((SKILL_TEXTS[id] ?: FALLBACK_SKILL_TEXT).title)

private fun skillSummary(
    context: Context,
    id: String,
): String = context.getString((SKILL_TEXTS[id] ?: FALLBACK_SKILL_TEXT).summary)
