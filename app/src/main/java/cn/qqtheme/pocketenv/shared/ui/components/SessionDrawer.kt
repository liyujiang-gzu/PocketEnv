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
package cn.qqtheme.pocketenv.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning

/** 抽屉里的一条会话快照；索引对应点击时的服务会话列表。 */
data class SessionItem(
    val label: String,
    val running: Boolean,
    val current: Boolean,
)

/**
 * 会话列表抽屉：标题 + 活跃会话（可切换/结束）+ 底部「新建会话」。
 *
 * <p>终端页与项目台共用本组件，差异只在上层的抽屉容器与回调实现；
 * 项目台没有挂载 TerminalView，会话快照的 [SessionItem.current] 恒为 false。
 *
 * @param onClose 点击标题栏关闭按钮
 * @param onSwitchSession 点击会话行「切换」
 * @param onStopSession 点击会话行「结束」
 * @param onNewSession 点击底部「新建会话」
 */
@Composable
fun SessionDrawerContent(
    sessions: List<SessionItem>,
    onClose: () -> Unit,
    onSwitchSession: (index: Int) -> Unit,
    onStopSession: (index: Int) -> Unit,
    onNewSession: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        SessionDrawerHeader(onClose)
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
        ) {
            SessionSectionLabel(sessions.size)
            if (sessions.isEmpty()) {
                DrawerHint(R.string.terminal_no_sessions)
            } else {
                sessions.forEachIndexed { index, session ->
                    SessionRow(index, session, onSwitchSession, onStopSession)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onNewSession,
                modifier = Modifier.weight(1f).testTag(TestTags.SESSION_NEW),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = LocalContentColor.current)
                Text(
                    text = stringResource(R.string.terminal_action_new_session),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SessionDrawerHeader(onClose: () -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.terminal_drawer_title),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier.testTag(TestTags.TERMINAL_DRAWER_CLOSE),
        ) {
            Icon(
                Icons.Default.Close,
                contentDescription = stringResource(R.string.terminal_drawer_close),
            )
        }
    }
}

@Composable
private fun SessionSectionLabel(count: Int) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.terminal_section_sessions),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SessionRow(
    index: Int,
    session: SessionItem,
    onSwitchSession: (index: Int) -> Unit,
    onStopSession: (index: Int) -> Unit,
) {
    val foreground =
        if (session.current) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    val label =
        if (session.running) {
            session.label
        } else {
            stringResource(R.string.terminal_session_exited, session.label)
        }
    val state =
        stringResource(
            if (session.running) R.string.terminal_session_running else R.string.terminal_session_exited_state,
        )
    Surface(
        color =
            if (session.current) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .heightIn(min = 56.dp)
                    .semantics(mergeDescendants = true) { stateDescription = state }
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (session.running) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    ),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (session.current) {
                Text(
                    text = stringResource(R.string.terminal_current),
                    style = MaterialTheme.typography.labelMedium,
                    color = foreground,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            SessionMoreMenu(
                label = session.label,
                tint = if (session.current) foreground else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(TestTags.sessionMenu(index)),
            ) { dismiss ->
                if (!session.current) {
                    SessionMenuItem(
                        R.string.terminal_switch,
                        Icons.Default.SwapHoriz,
                        color = MaterialTheme.colorScheme.primary,
                        onClick = {
                            dismiss()
                            onSwitchSession(index)
                        },
                        modifier = Modifier.testTag(TestTags.sessionSwitch(index)),
                    )
                }
                SessionMenuItem(
                    R.string.terminal_stop,
                    Icons.Default.Stop,
                    color = LocalPocketWarning.current,
                ) {
                    dismiss()
                    onStopSession(index)
                }
            }
        }
    }
}

@Composable
private fun SessionIconAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun SessionMoreMenu(
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    content: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        SessionIconAction(
            icon = Icons.Default.MoreVert,
            label = stringResource(R.string.terminal_more_named, label),
            tint = tint,
            modifier = modifier,
        ) { menuOpen = true }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            content { menuOpen = false }
        }
    }
}

@Composable
private fun SessionMenuItem(
    labelRes: Int,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(labelRes), color = color) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = color) },
        onClick = onClick,
        modifier = modifier,
    )
}
