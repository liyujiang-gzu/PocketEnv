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

import android.util.Log
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val TAG = "ScrollShortcuts"

/** 轮询节奏：到位检测无需逐帧，250ms 足够跟手。 */
internal const val POLL_MILLIS = 250L

/** 滚动捷径按钮背景不透明度：半透明可透出底下内容（编辑器与底部弹窗共用）。 */
internal const val BUTTON_ALPHA = 0.7f

/** 到位判定容差：滚动值为浮点，半像素内视为到位。 */
private const val EPSILON = 0.5f

/** 滚动增量：回顶为负当前值，回底为最大值减当前值。 */
internal fun scrollDeltaTo(
    current: Float,
    max: Float,
    toEnd: Boolean,
): Float = if (toEnd) max - current else -current

/** 是否显示回顶/回底：顶部隐藏回顶，底部隐藏回底，内容不满一屏全部隐藏。 */
internal fun scrollButtonsVisible(
    current: Float,
    max: Float,
): Pair<Boolean, Boolean> =
    when {
        max <= 0f -> false to false
        current <= EPSILON -> false to true
        current >= max - EPSILON -> true to false
        else -> true to true
    }

/** 读取调用方 View 所在窗口的第一个垂直滚动容器位置（当前值, 最大值）；找不到返回 null。 */
internal fun readScrollPosition(view: View): Pair<Float, Float>? {
    val node = findScrollNode(view) ?: return null
    val range = node.config[SemanticsProperties.VerticalScrollAxisRange]
    return range.value() to range.maxValue()
}

/** 定位垂直滚动容器并下发一次滚动增量；失败时记录原因并返回 false。 */
internal fun scrollVertically(
    view: View,
    toEnd: Boolean,
): Boolean {
    val node = findScrollNode(view)
    if (node == null) {
        Log.w(TAG, "未找到垂直滚动语义节点，回顶/回底不可用")
        return false
    }
    val range = node.config[SemanticsProperties.VerticalScrollAxisRange]
    val delta = scrollDeltaTo(range.value(), range.maxValue(), toEnd)
    if (delta == 0f) return false
    node.config[SemanticsActions.ScrollBy].action?.invoke(0f, delta)
    return true
}

/** 回顶/回底按钮的 testTag 对。 */
data class ScrollShortcutTags(
    val top: String,
    val bottom: String,
)

/** 找不到滚动节点时的显隐策略。 */
enum class NoScrollablePolicy {
    /** 安全降级：保持两按钮可见（编辑器——滚动节点可能暂未挂载）。 */
    KEEP_VISIBLE,

    /** 确定无滚动内容：两按钮隐藏（底部弹窗短内容）。 */
    HIDE,
}

/**
 * 通用回顶/回底悬浮捷径：右下角竖排、到位即隐藏（顶部无回顶、底部无回底、
 * 内容不满一屏不显示）。
 *
 * <p>通过 Compose 语义树的 [SemanticsActions.ScrollBy] 驱动调用方内部的垂直滚动容器
 * （无障碍滚动走同一入口），只依赖公开语义 API，不依赖 ScrollState。
 * [backgroundColor] 由调用方给定，通常取主题色并按 [BUTTON_ALPHA] 半透明以透出底下内容；
 * 两按钮各自独立、各配半透明圆背景（非共用圆角矩形），到位隐藏时互不影响。
 */
@Composable
fun ScrollShortcutsButtons(
    modifier: Modifier = Modifier,
    backgroundColor: Color,
    tags: ScrollShortcutTags,
    noScrollablePolicy: NoScrollablePolicy = NoScrollablePolicy.KEEP_VISIBLE,
    positionProvider: (() -> Pair<Float, Float>?)? = null,
    onScrollTo: ((Boolean) -> Unit)? = null,
) {
    val view = LocalView.current
    var showTop by remember { mutableStateOf(true) }
    var showBottom by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (isActive) {
            val pos = positionProvider?.invoke() ?: readScrollPosition(view)
            if (pos == null) {
                // 位置未知：按调用方策略降级（编辑器保持可见，弹窗隐藏）
                val keep = noScrollablePolicy == NoScrollablePolicy.KEEP_VISIBLE
                showTop = keep
                showBottom = keep
            } else {
                val visible = scrollButtonsVisible(pos.first, pos.second)
                showTop = visible.first
                showBottom = visible.second
            }
            delay(POLL_MILLIS)
        }
    }
    if (showTop || showBottom) {
        // 两按钮各自独立：半透明圆背景贴按钮（而非共用一块圆角矩形），竖排留 4dp 间隙
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (showTop) {
                IconButton(
                    onClick = {
                        if (onScrollTo != null) {
                            onScrollTo(false)
                        } else {
                            scrollVertically(view, toEnd = false)
                        }
                    },
                    modifier = Modifier.background(backgroundColor, CircleShape).testTag(tags.top),
                ) {
                    Icon(
                        imageVector = Icons.Default.VerticalAlignTop,
                        contentDescription = stringResource(R.string.editor_scroll_top),
                    )
                }
            }
            if (showBottom) {
                IconButton(
                    onClick = {
                        if (onScrollTo != null) {
                            onScrollTo(true)
                        } else {
                            scrollVertically(view, toEnd = true)
                        }
                    },
                    modifier = Modifier.background(backgroundColor, CircleShape).testTag(tags.bottom),
                ) {
                    Icon(
                        imageVector = Icons.Default.VerticalAlignBottom,
                        contentDescription = stringResource(R.string.editor_scroll_bottom),
                    )
                }
            }
        }
    }
}

/** 静默查找调用方窗口内的垂直滚动容器节点；找不到时返回 null（轮询用，避免刷日志）。 */
private fun findScrollNode(view: View): SemanticsNode? {
    val owner = findSemanticsOwner(view) ?: return null
    return findVerticalScrollNode(owner.rootSemanticsNode)
}

/**
 * 取 Compose 宿主 View 的语义树入口。
 *
 * <p>`AndroidComposeView` 在 Kotlin 层是 internal，但 `getSemanticsOwner()` 来自公开的
 * `RootForTest` 接口，这里按方法名取用，取不到时按钮保持无操作而不是崩溃。
 */
private fun findSemanticsOwner(view: View): SemanticsOwner? {
    var current: View? = view
    while (current != null) {
        val owner =
            runCatching {
                current.javaClass.getMethod("getSemanticsOwner").invoke(current) as? SemanticsOwner
            }.getOrNull()
        if (owner != null) return owner
        current = current.parent as? View
    }
    return null
}

private fun findVerticalScrollNode(node: SemanticsNode): SemanticsNode? {
    val config = node.config
    if (config.contains(SemanticsActions.ScrollBy) &&
        config.contains(SemanticsProperties.VerticalScrollAxisRange)
    ) {
        return node
    }
    for (child in node.children) {
        findVerticalScrollNode(child)?.let { return it }
    }
    return null
}
