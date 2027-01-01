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
package cn.qqtheme.pocketenv.project.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.DispatchWorktree
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.acpLaunchCommand
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.PocketTextField
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.title

/** 折叠状态下默认展示的项目 chip 数量。 */
private const val COLLAPSED_PROJECT_CHIPS = 4

/** 底部摘要栏预留高度，避免列表最后内容被遮挡。 */
private val DispatchSummaryBarReserve = 96.dp

/**
 * 派活页：三步折叠卡片（项目 → 智能体 → 任务）+ 固定底部摘要栏。
 * 对齐 PADE 派活原型：选项目后进入智能体，选智能体后进入任务。
 */
@Composable
internal fun DispatchWorkbench(
    state: ProjectUiState,
    callbacks: WorkbenchCallbacks,
) {
    val dispatch = state.dispatch
    val agents = state.installedAgents
    val supportedAgents = agents.filter { it.acpLaunchCommand() != null }
    val project =
        state.projects.firstOrNull { it.name() == dispatch.projectName }
            ?: state.projects.firstOrNull()
    val agentId =
        dispatch.agentId.takeIf { id -> supportedAgents.any { it.id() == id } }
            ?: supportedAgents.firstOrNull()?.id()
            ?: ""
    val baseBranch = dispatch.baseBranch.ifBlank { dispatch.branches.firstOrNull().orEmpty() }
    val selectedAgent = agents.firstOrNull { it.id() == agentId }
    val taskTitle = DispatchWorktree.taskTitle(dispatch.task)
    val canStart =
        !dispatch.running &&
            !dispatch.preparing &&
            dispatch.task.isNotBlank() &&
            project != null &&
            baseBranch.isNotBlank() &&
            agentId.isNotBlank()
    var openStep by rememberSaveable { mutableIntStateOf(1) }
    var projectsExpanded by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = DispatchSummaryBarReserve),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                DispatchStepCard(
                    step = 1,
                    title = stringResource(R.string.pade_dispatch_step_project),
                    summary = project?.let { "${it.name()} @ $baseBranch" } ?: stringResource(R.string.pade_dispatch_no_projects),
                    open = openStep == 1,
                    onToggle = { openStep = if (openStep == 1) 0 else 1 },
                    testTag = TestTags.HUB_PADE_STEP_PREFIX + "1",
                ) {
                    DispatchProjectStep(
                        state = state,
                        selectedProject = project?.name().orEmpty(),
                        baseBranch = baseBranch,
                        projectsExpanded = projectsExpanded,
                        onToggleExpanded = { projectsExpanded = !projectsExpanded },
                        callbacks = callbacks,
                        onProjectSelected = { openStep = 2 },
                        onBranchSelected = { callbacks.onDispatchBaseBranch(it) },
                    )
                }
            }
            item {
                DispatchStepCard(
                    step = 2,
                    title = stringResource(R.string.pade_dispatch_step_agent),
                    summary = selectedAgent?.title(context) ?: stringResource(R.string.pade_dispatch_no_agents),
                    open = openStep == 2,
                    onToggle = { openStep = if (openStep == 2) 0 else 2 },
                    testTag = TestTags.HUB_PADE_STEP_PREFIX + "2",
                ) {
                    DispatchAgentStep(
                        agents = agents,
                        selectedId = agentId,
                        callbacks = callbacks,
                        onAgentSelected = { openStep = 3 },
                    )
                }
            }
            item {
                DispatchStepCard(
                    step = 3,
                    title = stringResource(R.string.pade_dispatch_step_task),
                    summary = taskTitle.ifBlank { stringResource(R.string.pade_dispatch_task_not_set) },
                    open = openStep == 3,
                    onToggle = { openStep = if (openStep == 3) 0 else 3 },
                    testTag = TestTags.HUB_PADE_STEP_PREFIX + "3",
                ) {
                    DispatchTaskStep(state = state, callbacks = callbacks)
                }
            }
            item {
                Text(
                    text = stringResource(R.string.pade_dispatch_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
        }

        DispatchSummaryBar(
            meta =
                stringResource(
                    R.string.pade_dispatch_summary_meta,
                    project?.name().orEmpty().ifBlank { "—" },
                    baseBranch.ifBlank { "—" },
                    selectedAgent?.title(context) ?: "—",
                ),
            taskLine =
                when {
                    dispatch.preparing -> stringResource(R.string.pade_dispatch_preparing)
                    dispatch.running -> stringResource(R.string.pade_dispatch_running)
                    taskTitle.isNotBlank() -> taskTitle
                    else -> stringResource(R.string.pade_dispatch_task_missing)
                },
            taskMissing = taskTitle.isBlank() && !dispatch.preparing && !dispatch.running,
            dispatch = dispatch,
            canStart = canStart,
            callbacks = callbacks,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** 单个步骤卡片：编号圆点 + 标题 + 右侧摘要 + 展开箭头；展开时边框高亮。 */
@Composable
private fun DispatchStepCard(
    step: Int,
    title: String,
    summary: String,
    open: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, if (open) colors.primary else colors.outlineVariant),
    ) {
        Column {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag(testTag)
                        .clickable(onClick = onToggle)
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Surface(
                    modifier = Modifier.size(22.dp),
                    shape = CircleShape,
                    color = if (open) colors.primary else colors.surfaceContainerHigh,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = step.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (open) colors.onPrimary else colors.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp).rotate(if (open) 90f else 0f),
                )
            }
            if (open) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    content()
                }
            }
        }
    }
}

/** 步骤一：项目 chips + 展开全部 + 分支基线。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DispatchProjectStep(
    state: ProjectUiState,
    selectedProject: String,
    baseBranch: String,
    projectsExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    callbacks: WorkbenchCallbacks,
    onProjectSelected: () -> Unit,
    onBranchSelected: (String) -> Unit,
) {
    Text(
        text = stringResource(R.string.pade_dispatch_choose_project),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (state.projects.isEmpty()) {
        Text(
            text = stringResource(R.string.pade_dispatch_no_projects),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        val visible = if (projectsExpanded) state.projects else state.projects.take(COLLAPSED_PROJECT_CHIPS)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            visible.forEach { project ->
                val selected = project.name() == selectedProject
                PillChip(
                    label = project.name(),
                    detail = project.type(),
                    selected = selected,
                    testTag = TestTags.HUB_PADE_PROJECT + "_" + project.name(),
                    onClick = {
                        callbacks.onDispatchProject(project.name())
                        onProjectSelected()
                    },
                )
            }
        }
        if (state.projects.size > COLLAPSED_PROJECT_CHIPS) {
            Text(
                text =
                    stringResource(
                        if (projectsExpanded) R.string.pade_dispatch_collapse else R.string.pade_dispatch_show_all,
                        state.projects.size,
                    ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(onClick = onToggleExpanded).padding(vertical = 2.dp),
            )
        }
    }

    Text(
        text = stringResource(R.string.pade_dispatch_branch_base),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    when {
        state.dispatch.branchesLoading ->
            Text(
                text = stringResource(R.string.pade_dispatch_branches_loading),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        state.dispatch.branches.isEmpty() ->
            Text(
                text = stringResource(R.string.pade_dispatch_no_branches),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        else ->
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                state.dispatch.branches.forEach { branch ->
                    PillChip(
                        label = branch,
                        selected = branch == baseBranch,
                        testTag = TestTags.HUB_PADE_BASE_PREFIX + branch,
                        onClick = { onBranchSelected(branch) },
                    )
                }
            }
    }
}

/** 步骤二：已安装智能体全集（ACP 可用项可选，其余提示开发中）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DispatchAgentStep(
    agents: List<Toolbox.Tool>,
    selectedId: String,
    callbacks: WorkbenchCallbacks,
    onAgentSelected: () -> Unit,
) {
    val context = LocalContext.current
    val comingSoon = stringResource(R.string.project_coming_soon)
    Text(
        text = stringResource(R.string.pade_dispatch_choose_agent),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (agents.isEmpty()) {
        Text(
            text = stringResource(R.string.pade_dispatch_no_agents),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            agents.forEach { agent ->
                PillChip(
                    label = agent.title(context),
                    selected = agent.id() == selectedId,
                    testTag = TestTags.HUB_PADE_AGENT + "_" + agent.id(),
                    onClick = {
                        if (agent.acpLaunchCommand() != null) {
                            callbacks.onDispatchAgent(agent.id())
                            onAgentSelected()
                        } else {
                            SnackbarManager.info(comingSoon)
                        }
                    },
                )
            }
        }
    }
}

/** 步骤三：任务模式分段 + 任务描述输入。 */
@Composable
private fun DispatchTaskStep(
    state: ProjectUiState,
    callbacks: WorkbenchCallbacks,
) {
    val comingSoon = stringResource(R.string.project_coming_soon)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SegmentChip(
            label = stringResource(R.string.pade_dispatch_mode_free),
            selected = true,
            modifier = Modifier.weight(1f),
            onClick = {},
        )
        SegmentChip(
            label = stringResource(R.string.pade_dispatch_mode_template),
            selected = false,
            modifier = Modifier.weight(1f),
            onClick = { SnackbarManager.info(comingSoon) },
        )
    }
    PocketTextField(
        value = state.dispatch.task,
        onValueChange = callbacks::onDispatchTaskChange,
        label = stringResource(R.string.pade_dispatch_task_label),
        placeholder = stringResource(R.string.pade_dispatch_task_hint),
        singleLine = false,
        minLines = 3,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth().testTag(TestTags.HUB_PADE_TASK),
    )
}

/** 固定底部摘要栏：项目 @ 基线 · 智能体 + 任务摘要 + 派活/停止按钮。 */
@Composable
private fun DispatchSummaryBar(
    meta: String,
    taskLine: String,
    taskMissing: Boolean,
    dispatch: DispatchUiState,
    canStart: Boolean,
    callbacks: WorkbenchCallbacks,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag(TestTags.HUB_PADE_SUMMARY),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = taskLine,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (taskMissing) FontWeight.Normal else FontWeight.SemiBold,
                    color =
                        if (taskMissing) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (dispatch.running || dispatch.preparing) {
                OutlinedButton(
                    onClick = callbacks::onDispatchStop,
                    enabled = dispatch.running,
                    modifier = Modifier.testTag(TestTags.HUB_PADE_STOP),
                ) { Text(stringResource(R.string.pade_dispatch_stop)) }
            } else {
                Button(
                    onClick = callbacks::onDispatchStart,
                    enabled = canStart,
                    modifier = Modifier.testTag(TestTags.HUB_PADE_START),
                ) { Text(stringResource(R.string.pade_dispatch_start)) }
            }
        }
    }
}

/** 胶囊 chip：主标题 + 可选副标题；选中态用主色容器高亮。 */
@Composable
private fun PillChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    detail: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.testTag(testTag).clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = if (selected) colors.primaryContainer else colors.surfaceContainerLow,
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                maxLines = 1,
            )
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) colors.primary else colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 分段按钮（写任务 / 按约定）。 */
@Composable
private fun SegmentChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceContainerLow,
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
            )
        }
    }
}
