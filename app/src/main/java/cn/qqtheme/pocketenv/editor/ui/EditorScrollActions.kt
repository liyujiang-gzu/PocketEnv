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

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.BUTTON_ALPHA
import cn.qqtheme.pocketenv.shared.ui.components.ScrollShortcutTags
import cn.qqtheme.pocketenv.shared.ui.components.ScrollShortcutsButtons
import io.github.rosemoe.sora.widget.CodeEditor

/**
 * 编辑器右下角滚动捷径：回到顶部 / 回到底部，竖排悬浮在底部符号栏之上。
 *
 * <p>直接驱动 sora [CodeEditor] 原生导航（[CodeEditor.jumpToLine] 跳到首/末行并滚到可见），
 * 不再走 Compose 语义树反射（sora 是原生 View，无 Compose 滚动语义节点）。
 * 当前位置取 [CodeEditor.offsetY]（sora 内部滚动偏移，View.scrollY 恒为 0），
 * 到位隐藏逻辑复用共享组件 [ScrollShortcutsButtons]。
 */
@Composable
internal fun EditorScrollActions(
    editor: CodeEditor?,
    modifier: Modifier = Modifier,
) {
    ScrollShortcutsButtons(
        modifier = modifier,
        backgroundColor = MaterialTheme.colorScheme.surface.copy(alpha = BUTTON_ALPHA),
        tags = ScrollShortcutTags(TestTags.EDITOR_SCROLL_TOP, TestTags.EDITOR_SCROLL_BOTTOM),
        positionProvider =
            editor?.let { e -> { e.offsetY.toFloat() to e.scrollMaxY.toFloat() } },
        onScrollTo = editor?.let { e -> { toEnd -> scrollEditorTo(e, toEnd) } },
    )
}

/** sora 原生导航到首行 / 末行（[CodeEditor.jumpToLine] 内部走 setSelection 并滚到可见）。 */
internal fun scrollEditorTo(
    editor: CodeEditor,
    toEnd: Boolean,
) {
    editor.jumpToLine(if (toEnd) editor.lineCount - 1 else 0)
}
