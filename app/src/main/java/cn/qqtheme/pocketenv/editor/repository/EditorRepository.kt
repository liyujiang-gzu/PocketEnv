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
package cn.qqtheme.pocketenv.editor.repository

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import cn.qqtheme.pocketenv.editor.model.EditorColorSchema
import cn.qqtheme.pocketenv.editor.model.EditorDocument
import cn.qqtheme.pocketenv.editor.model.EditorFiles
import cn.qqtheme.pocketenv.editor.model.EditorPreferences
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.shared.util.Prefs

/**
 * 编辑器数据访问：把 guest 绝对路径读写到 rootfs 内（不启动 proot），
 * 并集中维护编辑器偏好的存储键与读写。
 */
class EditorRepository(
    context: Context,
) {
    private val rootfs = Rootfs(context.applicationContext).rootfs
    private val prefs = Prefs(context.applicationContext)

    /** 打开文件；失败抛 [cn.qqtheme.pocketenv.editor.model.EditorFileException]。 */
    fun read(guestPath: String): EditorDocument = EditorFiles.read(rootfs, guestPath)

    /** 保存文件；保留读取时记录的 BOM 与换行风格。 */
    fun write(
        guestPath: String,
        text: String,
        document: EditorDocument,
    ) = EditorFiles.write(rootfs, guestPath, text, document.crlf, document.bom)

    /**
     * 读取编辑器偏好：一次快照取全部键，未保存项取默认值，脏值收敛到 [EditorPreferences] 允许的区间。
     *
     * [dark] 是界面实际深浅，只用于决定从未保存过的配色方案默认值；用户选过的配色原样返回。
     */
    suspend fun loadPreferences(dark: Boolean = true): EditorPreferences {
        val stored = prefs.snapshot()
        return EditorPreferences(
            fontSize = stored?.get(KEY_FONT_SIZE) ?: EditorPreferences.DEFAULT_FONT_SIZE,
            tabSize = stored?.get(KEY_TAB_SIZE) ?: EditorPreferences.DEFAULT_TAB_SIZE,
            useTabs = stored?.get(KEY_USE_TABS) ?: false,
            showLineNumbers = stored?.get(KEY_LINE_NUMBERS) ?: true,
            showIndentGuides = stored?.get(KEY_INDENT_GUIDES) ?: true,
            enableAutocomplete = stored?.get(KEY_AUTOCOMPLETE) ?: true,
            colorSchema = stored?.get(KEY_COLOR_SCHEMA)?.let { EditorColorSchema.fromThemeName(it, dark) } ?: EditorColorSchema.defaultFor(dark),
            wordWrap = stored?.get(KEY_WORD_WRAP) ?: true,
        ).normalized()
    }

    /**
     * 后台写入编辑器偏好：不随页面销毁取消，写入结果经 [onResult] 回调（IO 线程）。
     */
    fun savePreferences(
        preferences: EditorPreferences,
        onResult: (Boolean) -> Unit = {},
    ) {
        val safe = preferences.normalized()
        prefs.updateInBackground(
            {
                it[KEY_FONT_SIZE] = safe.fontSize
                it[KEY_TAB_SIZE] = safe.tabSize
                it[KEY_USE_TABS] = safe.useTabs
                it[KEY_LINE_NUMBERS] = safe.showLineNumbers
                it[KEY_INDENT_GUIDES] = safe.showIndentGuides
                it[KEY_AUTOCOMPLETE] = safe.enableAutocomplete
                it[KEY_COLOR_SCHEMA] = safe.colorSchema.themeName
                it[KEY_WORD_WRAP] = safe.wordWrap
            },
            onResult,
        )
    }

    private companion object {
        val KEY_FONT_SIZE: Preferences.Key<Int> = intPreferencesKey("editor_font_size")
        val KEY_TAB_SIZE: Preferences.Key<Int> = intPreferencesKey("editor_tab_size")
        val KEY_USE_TABS: Preferences.Key<Boolean> = booleanPreferencesKey("editor_use_tabs")
        val KEY_LINE_NUMBERS: Preferences.Key<Boolean> = booleanPreferencesKey("editor_line_numbers")
        val KEY_INDENT_GUIDES: Preferences.Key<Boolean> = booleanPreferencesKey("editor_indent_guides")
        val KEY_AUTOCOMPLETE: Preferences.Key<Boolean> = booleanPreferencesKey("editor_autocomplete")
        val KEY_COLOR_SCHEMA: Preferences.Key<String> = stringPreferencesKey("editor_color_schema")
        val KEY_WORD_WRAP: Preferences.Key<Boolean> = booleanPreferencesKey("editor_word_wrap")
    }
}
