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

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import cn.qqtheme.pocketenv.editor.model.EditorPreferences
import cn.qqtheme.pocketenv.shared.ui.TestTags
import io.github.rosemoe.sora.widget.CodeEditor

/**
 * 标题栏下方的编辑工具栏：只读切换、保存、撤销/重做与末尾菜单。
 *
 * <p>只读切换固定在第一位；字号/缩进调节收在 [EditorMenu] 里，菜单固定在最后一位并贴右边缘，
 * 其余动作靠左、中间用权重留白。撤销/重做直接驱动 sora [CodeEditor]，可用性由 [revision]
 * 触发重组后查询（sora 撤销栈非 Compose 状态，需在内容变化时自增修订号）。
 * sora 的 undo/redo 也会触发 ContentListener（内部 Content 增删派发）；[onContentEdited]
 * 是页面在撤销/重做后的防御性兜底：重算脏标记并刷新撤销栈可用性，双重触发无副作用。
 */
@Composable
internal fun EditorToolbar(
    editor: CodeEditor?,
    readOnly: Boolean,
    onReadOnlyChange: (Boolean) -> Unit,
    canSave: Boolean,
    onSave: () -> Unit,
    revision: Int,
    preferences: EditorPreferences,
    onPreferencesChange: (EditorPreferences) -> Unit,
    modifier: Modifier = Modifier,
    language: EditorLanguage = EditorLanguage.TEXT,
    onLanguageChange: (EditorLanguage) -> Unit = {},
    onContentEdited: () -> Unit = {},
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .padding(horizontal = 4.dp)
                .testTag(TestTags.EDITOR_TOOLBAR),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReadOnlyToggle(readOnly = readOnly, onReadOnlyChange = onReadOnlyChange)
        SaveAction(canSave = canSave, onSave = onSave)
        // 读取修订号即订阅重组：编辑与撤销/重做后 sora 的 canUndo/canRedo 才会即时刷新。
        @Suppress("UNUSED_VARIABLE")
        val textRevision = revision
        ToolAction(
            tag = TestTags.EDITOR_TOOL_UNDO,
            icon = Icons.AutoMirrored.Filled.Undo,
            label = stringResource(R.string.editor_tool_undo),
            enabled = editor?.canUndo() == true,
            onClick = {
                editor?.undo()
                onContentEdited()
            },
        )
        ToolAction(
            tag = TestTags.EDITOR_TOOL_REDO,
            icon = Icons.AutoMirrored.Filled.Redo,
            label = stringResource(R.string.editor_tool_redo),
            enabled = editor?.canRedo() == true,
            onClick = {
                editor?.redo()
                onContentEdited()
            },
        )
        Spacer(Modifier.weight(1f))
        EditorMenu(
            preferences = preferences,
            onPreferencesChange = onPreferencesChange,
            language = language,
            onLanguageChange = onLanguageChange,
        )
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

/** 保存入口：图标+文字按钮，按 dirty/saving 状态置灰。 */
@Composable
private fun SaveAction(
    canSave: Boolean,
    onSave: () -> Unit,
) {
    ToolAction(
        tag = TestTags.EDITOR_SAVE,
        icon = Icons.Default.Save,
        label = stringResource(R.string.editor_save),
        enabled = canSave,
        onClick = onSave,
    )
}

/**
 * 只读切换：高亮（primary）+ 锁图标表示只读保护激活；编辑态显示编辑图标并以次要色弱化。
 * 点击在「只读 ↔ 编辑」间往返，[selected] 供无障碍与测试识别当前模式。
 */
@Composable
private fun ReadOnlyToggle(
    readOnly: Boolean,
    onReadOnlyChange: (Boolean) -> Unit,
) {
    TextButton(
        onClick = { onReadOnlyChange(!readOnly) },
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
