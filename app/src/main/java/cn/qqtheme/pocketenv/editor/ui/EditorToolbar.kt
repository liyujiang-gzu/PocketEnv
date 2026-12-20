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

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import io.ma7moud3ly.nemo.model.CodeState
import io.ma7moud3ly.nemo.model.EditorSettings

/**
 * 标题栏下方的编辑工具栏：只读切换、保存、撤销/重做与末尾菜单。
 *
 * <p>只读切换固定在第一位；字号/缩进调节收在 [EditorMenu] 里，菜单固定在最后一位。
 * 窄屏放不下时横向滚动。
 */
@Composable
internal fun EditorToolbar(
    codeState: CodeState,
    settings: EditorSettings,
    canSave: Boolean,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .heightIn(min = 44.dp)
                .padding(horizontal = 4.dp)
                .testTag(TestTags.EDITOR_TOOLBAR),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReadOnlyToggle(settings)
        SaveAction(canSave = canSave, onSave = onSave)
        // nemo 的 canUndo/canRedo 基于普通列表而非快照状态，常驻工具栏不会因子身变化重组；
        // 组合期读取一次 code（快照状态）即订阅文本变化，编辑与撤销/重做后置灰才会实时刷新。
        // 读取本身即目的，不参与可用性判定——空文档同样可能有可撤销历史（见回归用例）。
        @Suppress("UNUSED_VARIABLE")
        val textRevision = codeState.code
        ToolAction(
            tag = TestTags.EDITOR_TOOL_UNDO,
            icon = Icons.AutoMirrored.Filled.Undo,
            label = stringResource(R.string.editor_tool_undo),
            enabled = codeState.canUndo(),
            onClick = { codeState.undo() },
        )
        ToolAction(
            tag = TestTags.EDITOR_TOOL_REDO,
            icon = Icons.AutoMirrored.Filled.Redo,
            label = stringResource(R.string.editor_tool_redo),
            enabled = codeState.canRedo(),
            onClick = { codeState.redo() },
        )
        EditorMenu(settings = settings)
    }
}

/** 工具栏单个动作：图标+文字的紧凑文字按钮。 */
@Composable
private fun ToolAction(
    tag: String,
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = Modifier.testTag(tag),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

/** 保存入口：图标按钮，内容描述沿用「保存」，按 dirty/saving 状态置灰。 */
@Composable
private fun SaveAction(
    canSave: Boolean,
    onSave: () -> Unit,
) {
    IconButton(
        onClick = onSave,
        enabled = canSave,
        modifier = Modifier.testTag(TestTags.EDITOR_SAVE),
    ) {
        Icon(
            imageVector = Icons.Default.Save,
            contentDescription = stringResource(R.string.editor_save),
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * 只读切换：高亮（primary）+ 锁图标表示只读保护激活；编辑态显示编辑图标并以次要色弱化。
 * 点击在「只读 ↔ 编辑」间往返，[selected] 供无障碍与测试识别当前模式。
 */
@Composable
private fun ReadOnlyToggle(settings: EditorSettings) {
    val readOnly = settings.readOnlyState.value
    TextButton(
        onClick = { settings.toggleReadOnly() },
        contentPadding = PaddingValues(horizontal = 8.dp),
        colors =
            ButtonDefaults.textButtonColors(
                contentColor =
                    if (readOnly) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            ),
        modifier =
            Modifier
                .testTag(TestTags.EDITOR_TOOL_READ_ONLY)
                .semantics { selected = readOnly },
    ) {
        Icon(
            imageVector = if (readOnly) Icons.Default.Lock else Icons.Default.Edit,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text =
                stringResource(
                    if (readOnly) R.string.editor_tool_read_only else R.string.editor_tool_edit,
                ),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
