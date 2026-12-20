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

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme

/** 独立条目卡片：标题 + 可选副标题 + 左右插槽 + 文字描述下方的右侧操作区，点击目标不小于 56dp。
 *  可点击且未传 [trailing] 时，右侧重居中显示箭头指示。 */
@Composable
fun ItemCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = Color.Unspecified,
    actions: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** 为 true 时标题与 [trailing] 同行顶部对齐，[subtitle] 独立占满整行置于其下（而非与标题同列堆叠、跨列垂直居中）。 */
    topAlignTrailing: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val showChevron = onClick != null && trailing == null
    val moreLabel = stringResource(R.string.menu_more)
    val cardModifier = modifier.fillMaxWidth()
    val shape = RoundedCornerShape(16.dp)
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = if (topAlignTrailing) Alignment.Top else Alignment.CenterVertically,
            ) {
                if (leading != null) {
                    leading()
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!topAlignTrailing) {
                        SubtitleText(subtitle)
                    }
                }
                when {
                    trailing != null -> trailing()
                    showChevron ->
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                }
            }
            if (topAlignTrailing) {
                SubtitleText(subtitle, Modifier.padding(top = 4.dp))
            }
            actions?.let {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    it()
                }
            }
        }
    }
    if (onLongClick != null) {
        // 长按动作独立于点击：无 onClick 时单击不响应（去掉「点卡进终端」的隐式进入），长按与内嵌按钮仍可用。
        Card(
            modifier =
                cardModifier
                    .semantics {
                        role = Role.Button
                        customActions =
                            listOf(
                                CustomAccessibilityAction(moreLabel) {
                                    onLongClick()
                                    true
                                },
                            )
                    }.pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { onClick?.invoke() },
                            onLongPress = { onLongClick() },
                        )
                    },
            shape = shape,
            colors = colors,
        ) { content() }
    } else if (onClick != null) {
        Card(onClick = onClick, modifier = cardModifier, shape = shape, colors = colors) { content() }
    } else {
        Card(modifier = cardModifier, shape = shape, colors = colors) { content() }
    }
}

/** 描述文本：subtitle 为空时不渲染。 */
@Composable
private fun SubtitleText(
    subtitle: String?,
    modifier: Modifier = Modifier,
) {
    if (subtitle != null) {
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier.fillMaxWidth(),
        )
    }
}

@Preview(name = "ItemCard with subtitle")
@Composable
private fun ItemCardPreview() {
    PocketEnvTheme(useDynamicColor = false) {
        ItemCard(
            title = "my-project",
            subtitle = "Android · 2 files",
            onClick = {},
        )
    }
}
