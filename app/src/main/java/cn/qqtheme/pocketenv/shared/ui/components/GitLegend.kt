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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R

/** 文件列表说明弹层宽度：容纳字符、英文全称、中文含义三列，同时避免在抽屉里过宽。 */
internal val GitLegendPopupWidth = 220.dp

/** 文件列表说明弹层内容：标题 + 长按操作提示 + 已跟踪/未跟踪两组字母对照。 */
@Composable
internal fun GitLegend() {
    Text(
        text = stringResource(R.string.terminal_git_legend_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = stringResource(R.string.terminal_hint_long_press_menu),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    // 已跟踪文件状态：H 无变动，其余为暂存/工作区变动
    GitLegendRow('H')
    GitLegendRow('M')
    GitLegendRow('A')
    GitLegendRow('D')
    GitLegendRow('R')
    GitLegendRow('C')
    GitLegendRow('U')
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    // 未纳入版本管理的条目
    GitLegendRow('?')
    GitLegendRow('!')
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    // 目录行不用字母，改用同色圆点区分无变动与已修改
    GitLegendDirRow('H')
    GitLegendDirRow('M')
}

@Composable
private fun GitLegendRow(marker: Char) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = marker.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = fileStatusColor(marker),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(24.dp),
        )
        Spacer(Modifier.width(12.dp))
        // porcelain 字母的完整英文单词（词表固定，不随语言变化）+ 本地化含义；
        // 英文下两者相同（如 Modified），只显示一次避免重复。
        val word = fileStatusWord(marker)
        val label = fileStatusLabel(marker)
        Text(text = word, style = MaterialTheme.typography.bodyMedium)
        if (label != word) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 目录圆点图例行：圆点占字母列宽，与上方字母行左对齐。 */
@Composable
private fun GitLegendDirRow(marker: Char) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.width(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .testTag("git_legend_dir_${if (marker == 'H') "clean" else "modified"}")
                        .size(8.dp)
                        .background(fileStatusColor(marker), CircleShape),
            )
        }
        Spacer(Modifier.width(12.dp))
        // 目录与状态合成一行，避免英文下状态词与字母行重复
        Text(
            text = stringResource(R.string.terminal_git_legend_directories) + " · " + fileStatusLabel(marker),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 抽屉内提示文本。 */
@Composable
fun DrawerHint(textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
