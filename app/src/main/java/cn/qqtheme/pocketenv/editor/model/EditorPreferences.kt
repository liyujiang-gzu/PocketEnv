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

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import cn.qqtheme.pocketenv.shared.util.Prefs
import io.ma7moud3ly.nemo.model.EditorSettings

/**
 * 编辑器偏好：跨文件、跨会话保留的展示与编辑选项。
 *
 * <p>取值范围与 [EditorSettings] 一致（字号 8..50，Tab 宽度 2..16）；读取时统一收敛，
 * 避免历史脏数据让编辑器构造抛异常。
 */
data class EditorPreferences(
    val fontSize: Int = DEFAULT_FONT_SIZE,
    val tabSize: Int = DEFAULT_TAB_SIZE,
    val useTabs: Boolean = false,
    val showLineNumbers: Boolean = true,
    val showIndentGuides: Boolean = true,
    val enableAutocomplete: Boolean = true,
) {
    /** 收敛到编辑器允许的区间，脏数据不会让编辑器构造抛异常。 */
    internal fun normalized(): EditorPreferences =
        copy(
            fontSize = fontSize.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE),
            tabSize = tabSize.coerceIn(MIN_TAB_SIZE, MAX_TAB_SIZE),
        )

    companion object {
        const val DEFAULT_FONT_SIZE = 13
        const val DEFAULT_TAB_SIZE = 4
        private const val MIN_FONT_SIZE = 8
        private const val MAX_FONT_SIZE = 50
        private const val MIN_TAB_SIZE = 2
        private const val MAX_TAB_SIZE = 16

        private val KEY_FONT_SIZE = intPreferencesKey("editor_font_size")
        private val KEY_TAB_SIZE = intPreferencesKey("editor_tab_size")
        private val KEY_USE_TABS = booleanPreferencesKey("editor_use_tabs")
        private val KEY_LINE_NUMBERS = booleanPreferencesKey("editor_line_numbers")
        private val KEY_INDENT_GUIDES = booleanPreferencesKey("editor_indent_guides")
        private val KEY_AUTOCOMPLETE = booleanPreferencesKey("editor_autocomplete")

        /** 读取已保存的偏好；缺省项回落到默认值。 */
        suspend fun load(context: Context): EditorPreferences {
            val prefs = Prefs(context)
            return EditorPreferences(
                fontSize = (prefs.intOrNull(KEY_FONT_SIZE) ?: DEFAULT_FONT_SIZE).coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE),
                tabSize = (prefs.intOrNull(KEY_TAB_SIZE) ?: DEFAULT_TAB_SIZE).coerceIn(MIN_TAB_SIZE, MAX_TAB_SIZE),
                useTabs = prefs.booleanOrNull(KEY_USE_TABS) ?: false,
                showLineNumbers = prefs.booleanOrNull(KEY_LINE_NUMBERS) ?: true,
                showIndentGuides = prefs.booleanOrNull(KEY_INDENT_GUIDES) ?: true,
                enableAutocomplete = prefs.booleanOrNull(KEY_AUTOCOMPLETE) ?: true,
            ).normalized()
        }

        /** 单事务写入全部偏好。 */
        suspend fun save(
            context: Context,
            preferences: EditorPreferences,
        ) = Prefs(context).update {
            it[KEY_FONT_SIZE] = preferences.fontSize
            it[KEY_TAB_SIZE] = preferences.tabSize
            it[KEY_USE_TABS] = preferences.useTabs
            it[KEY_LINE_NUMBERS] = preferences.showLineNumbers
            it[KEY_INDENT_GUIDES] = preferences.showIndentGuides
            it[KEY_AUTOCOMPLETE] = preferences.enableAutocomplete
        }
    }
}

/** 当前编辑器设置转为偏好快照。 */
fun EditorSettings.toPreferences(): EditorPreferences =
    EditorPreferences(
        fontSize = fontSizeState.value,
        tabSize = tabSizeState.value,
        useTabs = useTabsState.value,
        showLineNumbers = showLineNumbersState.value,
        showIndentGuides = showIndentGuidesState.value,
        enableAutocomplete = enableAutocompleteState.value,
    )

/** 用偏好初始化编辑器设置。 */
fun EditorPreferences.toSettings(): EditorSettings =
    EditorSettings(
        fontSize = fontSize,
        tabSize = tabSize,
        useTabs = useTabs,
        showLineNumbers = showLineNumbers,
        showIndentGuides = showIndentGuides,
        enableAutocomplete = enableAutocomplete,
    )
