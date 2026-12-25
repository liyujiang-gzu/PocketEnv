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
