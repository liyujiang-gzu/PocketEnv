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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import cn.qqtheme.pocketenv.shared.ui.TestTags

/**
 * 锚定触发元素的上下文菜单：宽度收敛在 [ContextMenuMinWidth]–[ContextMenuMaxWidth]，
 * 菜单**右缘对齐触发元素右缘**（触发元素多在屏幕右侧，视觉上即贴屏幕右缘展示），
 * 超出窗口时夹回窗口内。垂直沿用 M3 默认（向下优先，放不下向上）。
 *
 * 因 M3 [DropdownMenu] 不暴露定位接口，这里用公开的 [Popup] + 自定义
 * [PopupPositionProvider] 复刻下拉外观，保留 `MenuDefaults` 样式与条目点击交互。
 */
@Composable
fun AnchoredDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier) {
        anchor()
        if (expanded) {
            Popup(
                onDismissRequest = onDismissRequest,
                properties = PopupProperties(focusable = true),
                popupPositionProvider = AnchorRightPositionProvider,
            ) {
                Surface(
                    modifier = Modifier.testTag(TestTags.CONTEXT_MENU).widthIn(min = ContextMenuMinWidth, max = ContextMenuMaxWidth),
                    shape = MenuDefaults.shape,
                    color = MenuDefaults.containerColor,
                    tonalElevation = MenuDefaults.TonalElevation,
                    shadowElevation = ContextMenuShadowElevation,
                    border = contextMenuBorder(),
                ) {
                    Column(content = content)
                }
            }
        }
    }
}

/** 上下文菜单固定宽度档：窄保障可读，宽避免撑满屏幕；取整到 dp，约为原 200–280dp 的三分之二。 */
internal val ContextMenuMinWidth = 133.dp
internal val ContextMenuMaxWidth = 186.dp

/** 上下文菜单统一描边：深色终端画布上给出明确边界，取低对比边界色（outlineVariant）。 */
@Composable
internal fun contextMenuBorder(): BorderStroke = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

/** 上下文菜单统一投影：tonal 之上叠加真实投影，避免菜单与底层内容粘连。 */
internal val ContextMenuShadowElevation = 8.dp

/** 菜单右缘对齐锚点右缘，并夹在窗口内：固定宽度下稳定贴屏幕右缘展示。 */
internal object AnchorRightPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val y =
            if (anchorBounds.top + popupContentSize.height <= windowSize.height) {
                anchorBounds.top
            } else {
                (windowSize.height - popupContentSize.height).coerceAtLeast(0)
            }
        val x =
            (anchorBounds.right - popupContentSize.width)
                .coerceAtLeast(0)
                .coerceAtMost(windowSize.width - popupContentSize.width)
        return IntOffset(x, y)
    }
}
