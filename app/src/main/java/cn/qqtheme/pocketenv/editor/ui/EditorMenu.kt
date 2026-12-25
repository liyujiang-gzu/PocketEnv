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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.editor.model.EditorColorSchema
import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import cn.qqtheme.pocketenv.editor.model.nemoThemeOf
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.AnchoredDropdownMenu
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketDarkTheme
import io.ma7moud3ly.nemo.model.EditorSettings

/** 菜单页：主菜单与两个二级列表共用同一个锚定弹层，避免嵌套 Popup 互相取消。 */
private enum class EditorMenuPage { MAIN, COLOR_SCHEMAS, LANGUAGES }

/** 二级列表（主题/语言）限高：条目多于一屏时由 AnchoredDropdownMenu 提供滚动与翻页箭头。 */
private val ListMenuMaxHeight = 360.dp

/**
 * 编辑器菜单（工具栏最后一位）：开关类选项 + 字号/缩进调节 + 配色方案/语法方案二级列表。
 *
 * <p>只读切换固定在工具栏第一位，菜单不再重复；调节直接改 [settings]，
 * 由调用方观察设置变化后落盘（与开关同一落盘规则）。
 * 配色方案写入 [settings] 并随偏好持久化；语法方案只作用于当前文件，经 [onLanguageChange] 交给页面处理。
 */
@Composable
internal fun EditorMenu(
    settings: EditorSettings,
    modifier: Modifier = Modifier,
    language: EditorLanguage = EditorLanguage.TEXT,
    onLanguageChange: (EditorLanguage) -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf(EditorMenuPage.MAIN) }
    val close = {
        expanded = false
        page = EditorMenuPage.MAIN
    }
    AnchoredDropdownMenu(
        expanded = expanded,
        onDismissRequest = close,
        modifier = modifier,
        maxHeight = if (page == EditorMenuPage.MAIN) Dp.Unspecified else ListMenuMaxHeight,
        anchor = {
            TextButton(
                onClick = {
                    page = EditorMenuPage.MAIN
                    expanded = true
                },
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.testTag(TestTags.EDITOR_MENU),
            ) {
                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.editor_menu),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    ) {
        when (page) {
            EditorMenuPage.MAIN -> MainPage(settings, language, close, onOpenColorSchemas = { page = EditorMenuPage.COLOR_SCHEMAS }, onOpenLanguages = { page = EditorMenuPage.LANGUAGES })
            EditorMenuPage.COLOR_SCHEMAS -> ColorSchemasPage(settings, close, onBack = { page = EditorMenuPage.MAIN })
            EditorMenuPage.LANGUAGES -> LanguagesPage(language, onLanguageChange, close, onBack = { page = EditorMenuPage.MAIN })
        }
    }
}

@Composable
private fun MainPage(
    settings: EditorSettings,
    language: EditorLanguage,
    close: () -> Unit,
    onOpenColorSchemas: () -> Unit,
    onOpenLanguages: () -> Unit,
) {
    ToggleItem(
        label = stringResource(R.string.editor_menu_line_numbers),
        checked = settings.showLineNumbersState.value,
        onToggle = {
            settings.toggleLinesNumber()
            close()
        },
    )
    ToggleItem(
        label = stringResource(R.string.editor_menu_indent_guides),
        checked = settings.showIndentGuidesState.value,
        onToggle = {
            settings.toggleIndentGuides()
            close()
        },
    )
    ToggleItem(
        label = stringResource(R.string.editor_menu_autocomplete),
        checked = settings.enableAutocompleteState.value,
        onToggle = {
            settings.enableAutocompleteState.value = !settings.enableAutocompleteState.value
            close()
        },
    )
    ToggleItem(
        label = stringResource(R.string.editor_menu_spaces),
        checked = !settings.useTabsState.value,
        onToggle = {
            settings.useTabsState.value = !settings.useTabsState.value
            close()
        },
    )
    HorizontalDivider()
    AdjustItem(
        label = stringResource(R.string.editor_menu_font_size, settings.fontSizeState.value),
        decrease =
            AdjustButton(
                tag = TestTags.EDITOR_TOOL_FONT_DECREASE,
                icon = Icons.Default.TextDecrease,
                label = stringResource(R.string.editor_tool_font_decrease),
            ) { settings.zoomOut(1) },
        increase =
            AdjustButton(
                tag = TestTags.EDITOR_TOOL_FONT_INCREASE,
                icon = Icons.Default.TextIncrease,
                label = stringResource(R.string.editor_tool_font_increase),
            ) { settings.zoomIn(1) },
    )
    AdjustItem(
        label = stringResource(R.string.editor_menu_tab_size, settings.tabSizeState.value),
        decrease =
            AdjustButton(
                tag = TestTags.EDITOR_TOOL_TAB_DECREASE,
                icon = Icons.AutoMirrored.Filled.FormatIndentDecrease,
                label = stringResource(R.string.editor_tool_tab_decrease),
            ) { settings.decreaseTabSize() },
        increase =
            AdjustButton(
                tag = TestTags.EDITOR_TOOL_TAB_INCREASE,
                icon = Icons.AutoMirrored.Filled.FormatIndentIncrease,
                label = stringResource(R.string.editor_tool_tab_increase),
            ) { settings.increaseTabSize() },
    )
    HorizontalDivider()
    ValueItem(
        tag = TestTags.EDITOR_MENU_THEME,
        label = stringResource(R.string.editor_menu_color_schema),
        value = currentSchema(settings, LocalPocketDarkTheme.current).themeName,
        onClick = onOpenColorSchemas,
    )
    ValueItem(
        tag = TestTags.EDITOR_MENU_LANGUAGE,
        label = stringResource(R.string.editor_menu_language),
        value = language.label,
        onClick = onOpenLanguages,
    )
}

@Composable
private fun ColorSchemasPage(
    settings: EditorSettings,
    close: () -> Unit,
    onBack: () -> Unit,
) {
    BackItem(onBack)
    HorizontalDivider()
    EditorColorSchema.entries.forEach { schema ->
        ChoiceItem(
            label = schema.themeName,
            selected = schema == currentSchema(settings, LocalPocketDarkTheme.current),
            onClick = {
                settings.themeState.value = nemoThemeOf(schema)
                close()
            },
        )
    }
}

@Composable
private fun LanguagesPage(
    language: EditorLanguage,
    onLanguageChange: (EditorLanguage) -> Unit,
    close: () -> Unit,
    onBack: () -> Unit,
) {
    BackItem(onBack)
    HorizontalDivider()
    EditorLanguage.entries.forEach { option ->
        ChoiceItem(
            label = option.label,
            selected = option == language,
            onClick = {
                onLanguageChange(option)
                close()
            },
        )
    }
}

/** 当前主题对应的配色方案：库里的主题名是唯一匹配键；未知旧名按界面深浅 [dark] 回退默认。 */
private fun currentSchema(
    settings: EditorSettings,
    dark: Boolean,
): EditorColorSchema = EditorColorSchema.fromThemeName(settings.themeState.value.name, dark)

/** 二级列表的返回项：回到主菜单而不是直接关闭。 */
@Composable
private fun BackItem(onBack: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(R.string.editor_menu_back)) },
        leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) },
        onClick = onBack,
        modifier = Modifier.testTag(TestTags.EDITOR_MENU_BACK),
    )
}

/** 主菜单里带当前值的入口：点击进入二级列表。 */
@Composable
private fun ValueItem(
    tag: String,
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        trailingIcon = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        onClick = onClick,
        modifier = Modifier.testTag(tag),
    )
}

/** 带勾选标记的开关项；[selected] 供无障碍与测试识别当前状态。 */
@Composable
private fun ToggleItem(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        trailingIcon = { if (checked) Icon(Icons.Default.Check, contentDescription = null) },
        onClick = onToggle,
        modifier = Modifier.semantics { selected = checked },
    )
}

/** 主题/语言单选项：当前项显示勾选。 */
@Composable
private fun ChoiceItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        trailingIcon = { if (selected) Icon(Icons.Default.Check, contentDescription = null) },
        onClick = onClick,
        modifier = Modifier.semantics { this.selected = selected },
    )
}

/** 调节行里的单个方向按钮：图标按钮 + 内容描述，点击不关闭菜单，便于连续调节。 */
private class AdjustButton(
    val tag: String,
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
)

/** 带当前值的调节行：左侧文案只作展示，右侧减/加两个图标按钮。 */
@Composable
private fun AdjustItem(
    label: String,
    decrease: AdjustButton,
    increase: AdjustButton,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        AdjustIconButton(decrease)
        AdjustIconButton(increase)
    }
}

@Composable
private fun AdjustIconButton(button: AdjustButton) {
    IconButton(
        onClick = button.onClick,
        modifier = Modifier.testTag(button.tag),
    ) {
        Icon(
            imageVector = button.icon,
            contentDescription = button.label,
            modifier = Modifier.size(20.dp),
        )
    }
}
