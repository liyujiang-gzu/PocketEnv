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
package cn.qqtheme.pocketenv.editor.model

import io.ma7moud3ly.nemo.model.EditorSettings
import io.ma7moud3ly.nemo.model.EditorTheme
import io.ma7moud3ly.nemo.model.EditorThemes

/**
 * 编辑器偏好：跨文件、跨会话保留的展示与编辑选项。
 *
 * <p>纯数据 + 纯映射，读写由 `editor/repository/EditorRepository` 负责。
 * 只读模式（readOnly）刻意不在这里：它属于「本次编辑」的临时状态，
 * 持久化会让下次打开的文件无法编辑。
 */
data class EditorPreferences(
    val fontSize: Int = DEFAULT_FONT_SIZE,
    val tabSize: Int = DEFAULT_TAB_SIZE,
    val useTabs: Boolean = false,
    val showLineNumbers: Boolean = true,
    val showIndentGuides: Boolean = true,
    val enableAutocomplete: Boolean = true,
    /** 配色方案；持久化只存 [EditorColorSchema.themeName]，未知值回退 [EditorColorSchema.DEFAULT]。 */
    val colorSchema: EditorColorSchema = EditorColorSchema.DEFAULT,
) {
    /** 收敛到 [EditorSettings] 的构造区间，任何来源的脏数据都不会让它抛异常。 */
    internal fun normalized(): EditorPreferences =
        copy(
            fontSize = fontSize.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE),
            tabSize = tabSize.coerceIn(MIN_TAB_SIZE, MAX_TAB_SIZE),
        )

    companion object {
        const val DEFAULT_FONT_SIZE = 13
        const val DEFAULT_TAB_SIZE = 4

        // 以 nemo `EditorSettings.init` 的 require 区间为准（8..32 / 2..8）。
        // 它的状态修改器另有一套更宽的区间（8..50 / 2..16，双指缩放可达上限），
        // 照着状态修改器抄会让重新打开文件时构造失败，故此处必须用构造区间。
        const val MIN_FONT_SIZE = 8
        const val MAX_FONT_SIZE = 32
        const val MIN_TAB_SIZE = 2
        const val MAX_TAB_SIZE = 8
    }
}

/** 偏好读取失败时的回落值：配色仍按界面深浅取默认，避免浅色模式退回 Dracula。 */
fun defaultEditorPreferences(dark: Boolean): EditorPreferences = EditorPreferences(colorSchema = EditorColorSchema.defaultFor(dark))

/** 当前编辑器设置转为偏好快照；越界值（如双指缩放后的字号）在此收敛。 */
fun EditorSettings.toPreferences(dark: Boolean): EditorPreferences =
    EditorPreferences(
        fontSize = fontSizeState.value,
        tabSize = tabSizeState.value,
        useTabs = useTabsState.value,
        showLineNumbers = showLineNumbersState.value,
        showIndentGuides = showIndentGuidesState.value,
        enableAutocomplete = enableAutocompleteState.value,
        colorSchema = EditorColorSchema.fromThemeName(themeState.value.name, dark),
    ).normalized()

/**
 * 用偏好初始化编辑器设置；再次收敛，任何调用路径都构造不出非法 [EditorSettings]。
 *
 * [readOnly] 是会话级临时态（刻意不进 [EditorPreferences]，见类注释）：
 * 编辑器页每次打开默认只读，其余调用方保持可编辑。
 */
fun EditorPreferences.toSettings(readOnly: Boolean = false): EditorSettings {
    val safe = normalized()
    return EditorSettings(
        fontSize = safe.fontSize,
        tabSize = safe.tabSize,
        useTabs = safe.useTabs,
        showLineNumbers = safe.showLineNumbers,
        showIndentGuides = safe.showIndentGuides,
        enableAutocomplete = safe.enableAutocomplete,
        theme = nemoThemeOf(safe.colorSchema),
        readOnly = readOnly,
    )
}

/** 按配色方案还原 Nemo 主题；库改名时回退 Dracula。 */
internal fun nemoThemeOf(schema: EditorColorSchema): EditorTheme = EditorThemes.ALL_THEMES.firstOrNull { it.name == schema.themeName } ?: EditorThemes.DRACULA
