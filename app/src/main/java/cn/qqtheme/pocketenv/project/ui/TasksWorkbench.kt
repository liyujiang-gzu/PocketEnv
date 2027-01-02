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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.acp.AgentTurnEvent
import cn.qqtheme.pocketenv.project.model.DispatchTask
import cn.qqtheme.pocketenv.project.model.TaskGroup
import cn.qqtheme.pocketenv.shared.ui.TestTags

/**
 * 任务页：筛选 chips + 分组折叠 + 任务卡片；点击卡片打开全屏事件详情层。
 * 对齐 PADE 任务页原型，但本期不做 diff 与合并。
 */
@Composable
internal fun TasksWorkbench(
    state: ProjectUiState,
    callbacks: WorkbenchCallbacks,
) {
    val tasks = state.tasks
    var folded by remember { mutableStateOf(emptySet<TaskGroup>()) }
    Column(Modifier.fillMaxSize()) {
        TaskFilterRow(
            selected = state.taskFilter,
            onSelect = callbacks::onTaskFilter,
        )
        if (tasks.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Text(
                    text = stringResource(R.string.pade_task_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp).testTag(TestTags.HUB_PADE_TASKS),
                )
            }
            return@Column
        }
        val filtered =
            if (state.taskFilter == TaskFilter.ALL) {
                tasks
            } else {
                tasks.filter { it.group == state.taskFilter.group() }
            }
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Text(
                    text = stringResource(R.string.pade_task_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            return@Column
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (state.taskFilter == TaskFilter.ALL) {
                TaskGroup.entries.forEach { group ->
                    val groupTasks = tasks.filter { it.group == group }
                    if (groupTasks.isEmpty()) return@forEach
                    item(key = "group-" + group.name) {
                        TaskGroupHeader(
                            group = group,
                            count = groupTasks.size,
                            folded = group in folded,
                            onToggle = {
                                folded = if (group in folded) folded - group else folded + group
                            },
                        )
                    }
                    if (group !in folded) {
                        items(groupTasks, key = { it.id }) { task ->
                            TaskCard(task = task, onClick = { callbacks.onTaskOpen(task.id) })
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { task ->
                    TaskCard(task = task, onClick = { callbacks.onTaskOpen(task.id) })
                }
            }
        }
    }
}

/** 任务详情全屏层：展示事件流、任务元信息与停止入口。 */
@Composable
internal fun TaskDetailOverlay(
    task: DispatchTask,
    callbacks: WorkbenchCallbacks,
) {
    Surface(
        modifier = Modifier.fillMaxSize().testTag(TestTags.HUB_PADE_TASK_DETAIL),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = callbacks::onTaskClose,
                    modifier = Modifier.testTag(TestTags.HUB_PADE_TASK_DETAIL_CLOSE),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.pade_task_detail_close),
                    )
                }
                Text(
                    text = task.title.ifBlank { stringResource(R.string.pade_task_detail_title) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TaskStatusBadge(task)
            }
            HorizontalDivider()
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { DetailSectionTitle(stringResource(R.string.pade_task_detail_events)) }
                if (task.events.isEmpty() && task.error == null) {
                    item {
                        Text(
                            text = stringResource(R.string.pade_task_waiting_output),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(task.events) { event ->
                    TaskEventLine(event = event, detailed = true)
                }
                task.error?.let { error ->
                    item {
                        Text(
                            text = stringResource(R.string.pade_task_event_error, error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                item { DetailSectionTitle(stringResource(R.string.pade_task_detail_meta)) }
                item { TaskMetaCard(task) }
                if (task.group == TaskGroup.RUN) {
                    item {
                        OutlinedButton(
                            onClick = callbacks::onDispatchStop,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .testTag(TestTags.HUB_PADE_TASK_DETAIL_STOP),
                        ) { Text(stringResource(R.string.pade_task_detail_stop)) }
                    }
                }
            }
        }
    }
}

/** 筛选 chips 行：全部 / 待拍板 / 待审查 / 进行中 / 已完成。 */
@Composable
private fun TaskFilterRow(
    selected: TaskFilter,
    onSelect: (TaskFilter) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TaskFilter.entries.forEach { filter ->
            val active = filter == selected
            Surface(
                modifier =
                    Modifier
                        .testTag(TestTags.HUB_PADE_TASK_FILTER_PREFIX + filter.name)
                        .clickable { onSelect(filter) },
                shape = RoundedCornerShape(50),
                color = if (active) colors.primary else colors.surface,
                border = BorderStroke(1.dp, if (active) colors.primary else colors.outlineVariant),
            ) {
                Text(
                    text = stringResource(filter.labelRes()),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) colors.onPrimary else colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
        }
    }
}

/** 分组头：标题 + 数量 + 说明 + 折叠箭头。 */
@Composable
private fun TaskGroupHeader(
    group: TaskGroup,
    count: Int,
    folded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(TestTags.HUB_PADE_TASK_GROUP_PREFIX + group.name)
                .clickable(onClick = onToggle)
                .padding(horizontal = 2.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(group.labelRes()),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
        Text(
            text = stringResource(group.whyRes()),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp).rotate(if (folded) -90f else 90f),
        )
    }
}

/** 任务卡片：左侧状态色条 + 标题/状态 + 事件摘要 + 元信息。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskCard(
    task: DispatchTask,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val stripe =
        when {
            task.group == TaskGroup.WAIT -> colors.error
            task.group == TaskGroup.REVIEW -> colors.primary
            task.group == TaskGroup.RUN -> colors.outline
            else -> colors.outlineVariant
        }
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(TestTags.HUB_PADE_TASK_CARD_PREFIX + task.id)
                .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(stripe))
            Column(
                modifier = Modifier.weight(1f).padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (task.group == TaskGroup.RUN) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                        )
                    }
                    TaskStatusBadge(task)
                }
                val lines =
                    task.events
                        .takeLast(2)
                        .toMutableList()
                if (lines.isEmpty() && task.error == null && task.group == TaskGroup.RUN) {
                    Text(
                        text = stringResource(R.string.pade_task_waiting_output),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    lines.forEach { event ->
                        TaskEventLine(event = event, detailed = false)
                    }
                    task.error?.let { error ->
                        Text(
                            text = stringResource(R.string.pade_task_event_error, error),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error,
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    MetaText(task.workflow)
                    MetaText(task.projectName)
                    MetaText(stringResource(R.string.pade_task_meta_branch, task.branch))
                    MetaText(stringResource(R.string.pade_task_meta_base, task.baseBranch))
                    MetaText(stringResource(R.string.pade_task_meta_agent, task.agentName))
                }
            }
        }
    }
}

/** 状态徽标：按分组取容器色，已停止单独显示。 */
@Composable
private fun TaskStatusBadge(task: DispatchTask) {
    val colors = MaterialTheme.colorScheme
    val (background, content) =
        when (task.group) {
            TaskGroup.WAIT -> colors.errorContainer to colors.onErrorContainer
            TaskGroup.REVIEW -> colors.primaryContainer to colors.onPrimaryContainer
            TaskGroup.RUN -> colors.surfaceContainerHigh to colors.onSurfaceVariant
            TaskGroup.DONE -> colors.surfaceContainerHigh to colors.onSurfaceVariant
        }
    val textRes = if (task.stopped) R.string.pade_task_status_stopped else task.group.statusRes()
    Surface(shape = RoundedCornerShape(4.dp), color = background) {
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = content,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** 事件行：思考 / 文本 / 工具调用 / 完成 / 错误。 */
@Composable
private fun TaskEventLine(
    event: AgentTurnEvent,
    detailed: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val text =
        when (event) {
            is AgentTurnEvent.Reasoning -> stringResource(R.string.pade_dispatch_reasoning, event.content)
            is AgentTurnEvent.Text -> event.content
            is AgentTurnEvent.ToolCall -> stringResource(R.string.pade_dispatch_tool, event.name)
            AgentTurnEvent.Finished -> stringResource(R.string.pade_dispatch_finished)
            is AgentTurnEvent.Error -> stringResource(R.string.pade_task_event_error, event.message)
        }
    val color =
        when (event) {
            is AgentTurnEvent.Error -> colors.error
            is AgentTurnEvent.Text -> colors.onSurface
            else -> colors.onSurfaceVariant
        }
    Text(
        text = text,
        style =
            if (detailed) {
                MaterialTheme.typography.bodyMedium
            } else {
                MaterialTheme.typography.bodySmall
            },
        color = color,
        maxLines = if (detailed) Int.MAX_VALUE else 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 卡片底部等宽字体元信息。 */
@Composable
private fun MetaText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 详情层分区标题。 */
@Composable
private fun DetailSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** 详情层任务元信息卡。 */
@Composable
private fun TaskMetaCard(task: DispatchTask) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DetailMetaRow(stringResource(R.string.pade_task_meta_project, task.projectName))
            DetailMetaRow(stringResource(R.string.pade_task_meta_workflow, task.workflow))
            DetailMetaRow(stringResource(R.string.pade_task_meta_agent, task.agentName))
            DetailMetaRow(stringResource(R.string.pade_task_meta_branch, task.branch))
            DetailMetaRow(stringResource(R.string.pade_task_meta_base, task.baseBranch))
            DetailMetaRow(stringResource(R.string.pade_task_detail_worktree) + " " + task.worktreeDir)
        }
    }
}

@Composable
private fun DetailMetaRow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun TaskFilter.group(): TaskGroup =
    when (this) {
        TaskFilter.WAIT -> TaskGroup.WAIT
        TaskFilter.REVIEW -> TaskGroup.REVIEW
        TaskFilter.RUN -> TaskGroup.RUN
        TaskFilter.DONE -> TaskGroup.DONE
        TaskFilter.ALL -> TaskGroup.DONE
    }

private fun TaskFilter.labelRes(): Int =
    when (this) {
        TaskFilter.ALL -> R.string.pade_task_filter_all
        TaskFilter.WAIT -> R.string.pade_task_filter_wait
        TaskFilter.REVIEW -> R.string.pade_task_filter_review
        TaskFilter.RUN -> R.string.pade_task_filter_run
        TaskFilter.DONE -> R.string.pade_task_filter_done
    }

private fun TaskGroup.labelRes(): Int =
    when (this) {
        TaskGroup.WAIT -> R.string.pade_task_group_wait
        TaskGroup.REVIEW -> R.string.pade_task_group_review
        TaskGroup.RUN -> R.string.pade_task_group_run
        TaskGroup.DONE -> R.string.pade_task_group_done
    }

private fun TaskGroup.whyRes(): Int =
    when (this) {
        TaskGroup.WAIT -> R.string.pade_task_why_wait
        TaskGroup.REVIEW -> R.string.pade_task_why_review
        TaskGroup.RUN -> R.string.pade_task_why_run
        TaskGroup.DONE -> R.string.pade_task_why_done
    }

private fun TaskGroup.statusRes(): Int =
    when (this) {
        TaskGroup.WAIT -> R.string.pade_task_status_wait
        TaskGroup.REVIEW -> R.string.pade_task_status_review
        TaskGroup.RUN -> R.string.pade_task_status_run
        TaskGroup.DONE -> R.string.pade_task_status_done
    }
