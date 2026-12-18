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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R

/** 抽屉里的一条会话快照；索引对应点击时的服务会话列表。 */
data class SessionItem(
    val label: String,
    val running: Boolean,
    val current: Boolean,
)

/**
 * 单条会话行：运行状态圆点 + 名称，非当前会话整行可点切换并在行尾给出箭头。
 *
 * <p>终端页与项目台共用；项目台没有挂载 TerminalView，[SessionItem.current] 恒为 false。
 */
@Composable
internal fun SessionRow(
    index: Int,
    session: SessionItem,
    onSwitchSession: (index: Int) -> Unit,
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
    val switchLabel = stringResource(R.string.terminal_switch)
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
                    .then(if (session.current) Modifier else Modifier.clickable(onClickLabel = switchLabel) { onSwitchSession(index) })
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
            } else {
                // 行尾箭头提示整行可点切换
                Icon(
                    Icons.Default.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp).size(20.dp),
                )
            }
        }
    }
}
