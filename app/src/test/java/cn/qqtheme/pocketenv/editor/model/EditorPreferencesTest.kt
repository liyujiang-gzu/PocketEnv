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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编辑器偏好：默认值、区间收敛与编辑器设置映射。
 *
 * <p>纯 JVM 测试（不依赖 Android）：收敛区间必须对齐 nemo `EditorSettings` 的构造契约，
 * 否则持久化后的字号/Tab 会让编辑器在重新打开时构造失败。
 */
class EditorPreferencesTest {
    @Test
    fun 未设置时保持原有外观() {
        val preferences = EditorPreferences()
        assertEquals(13, preferences.fontSize)
        assertEquals(4, preferences.tabSize)
        assertFalse(preferences.useTabs)
        assertTrue(preferences.showLineNumbers)
        assertTrue(preferences.showIndentGuides)
        assertTrue(preferences.enableAutocomplete)
    }

    @Test
    fun 字号收敛到编辑器构造区间() {
        // 双指缩放能把字号推到 50，nemo 构造只接受 8..32
        assertEquals(32, EditorPreferences(fontSize = 50).normalized().fontSize)
        assertEquals(8, EditorPreferences(fontSize = 1).normalized().fontSize)
    }

    @Test
    fun Tab宽度收敛到编辑器构造区间() {
        // nemo 状态修改器允许到 16，构造只接受 2..8
        assertEquals(8, EditorPreferences(tabSize = 16).normalized().tabSize)
        assertEquals(2, EditorPreferences(tabSize = 0).normalized().tabSize)
    }

    @Test
    fun 越界偏好也能构造出编辑器设置() {
        val settings = EditorPreferences(fontSize = 50, tabSize = 16).toSettings()
        assertEquals(32, settings.fontSizeState.value)
        assertEquals(8, settings.tabSizeState.value)
    }

    @Test
    fun 捏合缩放越界后转偏好仍落在区间内() {
        val settings = EditorPreferences().toSettings()
        settings.zoomIn(40)
        assertEquals(32, settings.toPreferences(dark = true).fontSize)
    }

    @Test
    fun 只读是会话级参数不进偏好() {
        // 编辑器页每次打开默认只读；默认参数保持可编辑，其他调用方不受影响
        assertTrue(EditorPreferences().toSettings(readOnly = true).readOnlyState.value)
        assertFalse(EditorPreferences().toSettings().readOnlyState.value)
    }

    @Test
    fun 回落默认配色随界面深浅() {
        // 偏好读取失败时的回落值也要跟随界面深浅，否则浅色模式会退回 Dracula
        assertEquals(EditorColorSchema.VS_CODE_LIGHT, defaultEditorPreferences(dark = false).colorSchema)
        assertEquals(EditorColorSchema.DRACULA, defaultEditorPreferences(dark = true).colorSchema)
    }

    @Test
    fun 配色方案默认Dracula() {
        assertEquals(EditorColorSchema.DRACULA, EditorPreferences().colorSchema)
        assertEquals(
            "Dracula",
            EditorPreferences()
                .toSettings()
                .themeState.value.name,
        )
    }

    @Test
    fun 未知主题名回退Dracula() {
        // 库升级改名或手工写脏值都不能让编辑器无主题
        assertEquals(EditorColorSchema.DRACULA, EditorColorSchema.fromThemeName("Not A Theme", dark = true))
    }

    @Test
    fun 设置与偏好互相映射() {
        val preferences =
            EditorPreferences(
                fontSize = 16,
                tabSize = 3,
                useTabs = true,
                showLineNumbers = false,
                showIndentGuides = false,
                enableAutocomplete = false,
                colorSchema = EditorColorSchema.MONOKAI,
            )
        val settings = preferences.toSettings()

        assertEquals("Monokai", settings.themeState.value.name)
        assertEquals(16, settings.fontSizeState.value)
        assertEquals(3, settings.tabSizeState.value)
        assertTrue(settings.useTabsState.value)
        assertFalse(settings.showLineNumbersState.value)
        assertEquals(preferences, settings.toPreferences(dark = true))
    }
}
