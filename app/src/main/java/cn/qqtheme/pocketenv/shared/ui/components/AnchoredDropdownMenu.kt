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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 锚定触发元素的上下文菜单：宽度收敛在 [ContextMenuMinWidth]–[ContextMenuMaxWidth]，
 * 菜单**右缘对齐触发元素右缘**（触发元素多在屏幕右侧，视觉上即贴屏幕右缘展示），
 * 超出窗口时夹回窗口内。垂直沿用 M3 默认（向下优先，放不下向上）。
 *
 * 指定 [maxHeight] 时菜单限高滚动，并在上下边缘提供翻页箭头：内容多于一屏的菜单
 * （如新建项目模板）不需要在每个屏幕里各自实现滚动与提示。
 *
 * 因 M3 [DropdownMenu] 不暴露定位接口，这里用公开的 [Popup] + 自定义
 * [PopupPositionProvider] 复刻下拉外观，保留 `MenuDefaults` 样式与条目点击交互。
 */
@Composable
fun AnchoredDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    maxHeight: Dp = Dp.Unspecified,
    anchor: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier) {
        anchor()
        AnchoredPopup(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            minWidth = ContextMenuMinWidth,
            maxWidth = ContextMenuMaxWidth,
            testTag = TestTags.CONTEXT_MENU,
            maxHeight = maxHeight,
            content = content,
        )
    }
}

/**
 * 锚定触发元素的信息弹层：与上下文菜单共用定位、描边与投影，固定宽度 [width]，
 * 内容自带内边距；点击外部或返回键关闭，默认展示 [autoDismissMillis] 后在右上角
 * 倒计时归零并自动收起（传 0 可关闭自动收起）。
 */
@Composable
fun AnchoredInfoPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = ContextMenuMaxWidth,
    autoDismissMillis: Long = INFO_POPUP_AUTO_DISMISS_MILLIS,
    anchor: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val remaining = rememberAutoDismissSeconds(expanded, autoDismissMillis, onDismissRequest)
    Box(modifier) {
        anchor()
        AnchoredPopup(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            minWidth = width,
            maxWidth = width,
            testTag = TestTags.INFO_POPUP,
            dismissActionLabel = stringResource(R.string.dialog_close),
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (remaining > 0) InfoPopupCountdown(remaining)
                content()
            }
        }
    }
}

/** 信息弹层默认展示时长：到点自动收起，右上角同步展示剩余秒数。 */
private const val INFO_POPUP_AUTO_DISMISS_MILLIS = 5_000L

/**
 * 自动收起倒计时：展开时从整秒开始逐秒递减，归零后回调关闭。
 *
 * <p>[onDismissRequest] 经 [rememberUpdatedState] 读取，调用方传入新的 lambda 不会重启计时；
 * 收起后计数归零，再次展开重新计时。
 */
@Composable
private fun rememberAutoDismissSeconds(
    expanded: Boolean,
    totalMillis: Long,
    onDismissRequest: () -> Unit,
): Int {
    val dismiss by rememberUpdatedState(onDismissRequest)
    var remaining by remember(expanded, totalMillis) { mutableIntStateOf(0) }
    LaunchedEffect(expanded, totalMillis) {
        if (!expanded || totalMillis <= 0L) return@LaunchedEffect
        val seconds = ((totalMillis + 999L) / 1_000L).toInt()
        remaining = seconds
        repeat(seconds) {
            delay(1_000L)
            remaining = seconds - it - 1
        }
        dismiss()
    }
    return remaining
}

/** 右上角倒计时：与内容同列右对齐，只做视觉提示，关闭动作由无障碍关闭动作承担。 */
@Composable
private fun InfoPopupCountdown(seconds: Int) {
    Text(
        text = stringResource(R.string.info_popup_countdown, seconds),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.End,
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(TestTags.INFO_POPUP_COUNTDOWN),
    )
}

/** 弹层外壳：M3 菜单外观 + 右缘对齐锚点；[maxHeight] 指定时限高滚动，[dismissActionLabel] 非空时挂无障碍关闭动作。 */
@Composable
private fun AnchoredPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    minWidth: Dp,
    maxWidth: Dp,
    testTag: String,
    maxHeight: Dp = Dp.Unspecified,
    dismissActionLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    Popup(
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
        popupPositionProvider = AnchorRightPositionProvider,
    ) {
        Surface(
            modifier =
                Modifier
                    .testTag(testTag)
                    .widthIn(min = minWidth, max = maxWidth)
                    .let { base ->
                        if (dismissActionLabel == null) {
                            base
                        } else {
                            base.semantics {
                                customActions =
                                    listOf(
                                        CustomAccessibilityAction(dismissActionLabel) {
                                            onDismissRequest()
                                            true
                                        },
                                    )
                            }
                        }
                    },
            shape = MenuDefaults.shape,
            color = MenuDefaults.containerColor,
            tonalElevation = MenuDefaults.TonalElevation,
            shadowElevation = ContextMenuShadowElevation,
            border = contextMenuBorder(),
        ) {
            if (maxHeight.isSpecified) {
                ScrollableMenuContent(maxHeight, content)
            } else {
                Column(content = content)
            }
        }
    }
}

/** 超出一屏的菜单：限高滚动，上下边缘给翻页箭头（视觉条贴边，命中区更高）。 */
@Composable
private fun ScrollableMenuContent(
    maxHeight: Dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    Box(Modifier.heightIn(max = maxHeight)) {
        Column(Modifier.verticalScroll(scroll), content = content)
        MenuScrollUpArrow(
            visible = scroll.canScrollBackward,
            onClick = { scope.launch { scroll.animateScrollBy(-scroll.viewportSize.toFloat()) } },
            modifier = Modifier.align(Alignment.TopCenter),
        )
        MenuScrollDownArrow(
            visible = scroll.canScrollForward,
            onClick = { scope.launch { scroll.animateScrollBy(scroll.viewportSize.toFloat()) } },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** 向上翻页箭头：还有内容在可视区上方时出现。 */
@Composable
private fun MenuScrollUpArrow(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = MenuScrollArrow(
    icon = Icons.Default.KeyboardArrowUp,
    descriptionRes = R.string.menu_scroll_up,
    tag = TestTags.MENU_SCROLL_UP,
    edge = Alignment.TopCenter,
    visible = visible,
    onClick = onClick,
    modifier = modifier,
)

/** 向下翻页箭头：还有内容在可视区下方时出现。 */
@Composable
private fun MenuScrollDownArrow(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = MenuScrollArrow(
    icon = Icons.Default.KeyboardArrowDown,
    descriptionRes = R.string.menu_scroll_down,
    tag = TestTags.MENU_SCROLL_DOWN,
    edge = Alignment.BottomCenter,
    visible = visible,
    onClick = onClick,
    modifier = modifier,
)

/**
 * 翻页箭头：视觉条 [MenuScrollBandHeight] 贴边铺菜单底色，命中区 [MenuScrollHitHeight]，
 * 多出的高度压在条目边缘上，保证触控目标不小于 48dp。
 */
@Composable
private fun MenuScrollArrow(
    icon: ImageVector,
    descriptionRes: Int,
    tag: String,
    edge: Alignment,
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    Box(
        modifier
            .fillMaxWidth()
            .height(MenuScrollHitHeight)
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(MenuScrollBandHeight)
                    .align(edge)
                    .background(MenuDefaults.containerColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = stringResource(descriptionRes),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(MenuScrollBandHeight),
            )
        }
    }
}

/** 翻页箭头视觉条高度：只占一小条，不遮挡条目文字。 */
private val MenuScrollBandHeight = 20.dp

/** 翻页箭头命中区高度：视觉条之外向条目侧延伸，保证 48dp 触控目标。 */
private val MenuScrollHitHeight = 48.dp

/** 上下文菜单固定宽度档：窄保障可读，宽避免撑满屏幕。 */
internal val ContextMenuMinWidth = 140.dp
internal val ContextMenuMaxWidth = 200.dp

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
