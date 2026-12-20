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
package cn.qqtheme.pocketenv.editor.ui

import android.util.Log
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags

private const val TAG = "EditorScroll"

/**
 * 编辑器右下角滚动捷径：回到顶部 / 回到底部，竖排悬浮在底部符号栏之上。
 *
 * <p>nemo 编辑器没有暴露内部 ScrollState，这里通过 Compose 语义树的 `ScrollBy`
 * 动作驱动它的垂直滚动容器（无障碍滚动走同一入口），只依赖公开语义 API。
 */
@Composable
internal fun EditorScrollActions(modifier: Modifier = Modifier) {
    val view = LocalView.current
    Column(
        modifier =
            modifier
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                .padding(4.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.Center,
    ) {
        IconButton(
            onClick = { scrollEditor(view, toEnd = false) },
            modifier = Modifier.testTag(TestTags.EDITOR_SCROLL_TOP),
        ) {
            Icon(
                imageVector = Icons.Default.VerticalAlignTop,
                contentDescription = stringResource(R.string.editor_scroll_top),
            )
        }
        IconButton(
            onClick = { scrollEditor(view, toEnd = true) },
            modifier = Modifier.testTag(TestTags.EDITOR_SCROLL_BOTTOM),
        ) {
            Icon(
                imageVector = Icons.Default.VerticalAlignBottom,
                contentDescription = stringResource(R.string.editor_scroll_bottom),
            )
        }
    }
}

/** 滚动增量：回顶为负当前值，回底为最大值减当前值。 */
internal fun scrollDeltaTo(
    current: Float,
    max: Float,
    toEnd: Boolean,
): Float = if (toEnd) max - current else -current

/** 找到编辑器内部的垂直滚动容器并下发一次滚动增量；失败时记录原因。 */
private fun scrollEditor(
    view: View,
    toEnd: Boolean,
) {
    val owner = findSemanticsOwner(view)
    if (owner == null) {
        Log.w(TAG, "未找到 Compose 语义树入口，回顶/回底不可用")
        return
    }
    val node = findVerticalScrollNode(owner.rootSemanticsNode)
    if (node == null) {
        Log.w(TAG, "未找到编辑器垂直滚动节点，回顶/回底不可用")
        return
    }
    val range = node.config[SemanticsProperties.VerticalScrollAxisRange]
    val delta = scrollDeltaTo(range.value(), range.maxValue(), toEnd)
    if (delta == 0f) return
    node.config[SemanticsActions.ScrollBy].action?.invoke(0f, delta)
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
