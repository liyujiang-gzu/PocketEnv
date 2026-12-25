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
    /** 软换行（单词级换行而非水平滚动）；默认开启，菜单可关。 */
    val wordWrap: Boolean = true,
) {
    /** 收敛到 sora-editor 支持的区间，任何来源的脏数据都不会让它抛异常。 */
    internal fun normalized(): EditorPreferences =
        copy(
            fontSize = fontSize.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE),
            tabSize = tabSize.coerceIn(MIN_TAB_SIZE, MAX_TAB_SIZE),
        )

    companion object {
        const val DEFAULT_FONT_SIZE = 13
        const val DEFAULT_TAB_SIZE = 4

        // sora-editor 支持字号 8..50（双指缩放可达上限 50）；Tab 保持 2..8 与既有行为一致。
        // 注意：nemo `EditorSettings` 的构造区间是 8..32 / 2..8，[toSettings] 负责收敛，
        // 以免偏好存了 50 后在 nemo 兼容层构造失败（nemo 依赖任务 7 移除）。
        const val MIN_FONT_SIZE = 8
        const val MAX_FONT_SIZE = 50
        const val MIN_TAB_SIZE = 2
        const val MAX_TAB_SIZE = 8
    }
}

/** sora-editor 需要的展示/编辑配置；由 [EditorPreferences.toSoraConfig] 映射。 */
data class SoraEditorConfig(
    val fontSizeSp: Float,
    val tabSize: Int,
    val useTabs: Boolean,
    val showLineNumbers: Boolean,
    val showIndentGuides: Boolean,
    val enableAutocomplete: Boolean,
    val colorSchema: EditorColorSchema,
    val wordWrap: Boolean,
)

/** 偏好 → sora-editor 配置；任何来源的脏值都先收敛再映射。 */
fun EditorPreferences.toSoraConfig(): SoraEditorConfig {
    val safe = normalized()
    return SoraEditorConfig(
        fontSizeSp = safe.fontSize.toFloat(),
        tabSize = safe.tabSize,
        useTabs = safe.useTabs,
        showLineNumbers = safe.showLineNumbers,
        showIndentGuides = safe.showIndentGuides,
        enableAutocomplete = safe.enableAutocomplete,
        colorSchema = safe.colorSchema,
        wordWrap = safe.wordWrap,
    )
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
 * 用偏好初始化 nemo 编辑器设置；再次收敛，任何调用路径都构造不出非法 [EditorSettings]。
 *
 * <p>nemo 依赖在任务 7 移除，此函数是过渡兼容层。sora 侧用 [toSoraConfig]。
 * [readOnly] 是会话级临时态（刻意不进 [EditorPreferences]，见类注释）：
 * 编辑器页每次打开默认只读，其余调用方保持可编辑。
 */
fun EditorPreferences.toSettings(readOnly: Boolean = false): EditorSettings {
    val safe = normalized()
    return EditorSettings(
        fontSize = safe.fontSize.coerceIn(EditorPreferences.MIN_FONT_SIZE, 32),
        tabSize = safe.tabSize.coerceIn(EditorPreferences.MIN_TAB_SIZE, EditorPreferences.MAX_TAB_SIZE),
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
