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
 * 编辑器偏好：默认值、区间收敛与 sora 配置映射。
 *
 * <p>纯 JVM 测试（不依赖 Android）：收敛区间与 [toSoraConfig] 对齐 sora-editor 支持范围，
 * 否则持久化后的字号/Tab 会让编辑器重新打开时构造失败。
 */
class EditorPreferencesTest {
    @Test
    fun 未设置时保持原有外观() {
        val preferences = EditorPreferences()
        assertEquals(13, preferences.fontSize)
        assertEquals(4, preferences.tabSize)
        assertTrue(preferences.showLineNumbers)
        assertTrue(preferences.enableAutocomplete)
    }

    @Test
    fun 字号收敛到8_50() {
        // sora 双指缩放由 setScaleTextSizes(8sp, 50sp) clamp；偏好层再收敛兜底。
        assertEquals(50, EditorPreferences(fontSize = 60).normalized().fontSize)
        assertEquals(8, EditorPreferences(fontSize = 6).normalized().fontSize)
    }

    @Test
    fun Tab宽度收敛到编辑器构造区间() {
        // sora 支持 Tab 2..8；状态修改器允许更大值，构造前必须收敛
        assertEquals(8, EditorPreferences(tabSize = 16).normalized().tabSize)
        assertEquals(2, EditorPreferences(tabSize = 0).normalized().tabSize)
    }

    @Test
    fun 软换行默认开启() {
        assertTrue(EditorPreferences().wordWrap)
    }

    @Test
    fun 软换行关闭后映射到sora配置() {
        assertFalse(EditorPreferences(wordWrap = false).toSoraConfig().wordWrap)
    }

    @Test
    fun 回落默认配色随界面深浅() {
        // 偏好读取失败时的回落值也要跟随界面深浅：浅色 VS Code Light、深色 VS Code Dark
        assertEquals(EditorColorSchema.VS_CODE_LIGHT, defaultEditorPreferences(dark = false).colorSchema)
        assertEquals(EditorColorSchema.VS_CODE_DARK, defaultEditorPreferences(dark = true).colorSchema)
    }

    @Test
    fun 配色方案默认VSCodeDark() {
        assertEquals(EditorColorSchema.VS_CODE_DARK, EditorPreferences().colorSchema)
        assertEquals("VS Code Dark", EditorPreferences().colorSchema.themeName)
    }

    @Test
    fun 未知主题名回退默认深色() {
        // 库升级改名或手工写脏值都不能让编辑器无主题
        assertEquals(EditorColorSchema.VS_CODE_DARK, EditorColorSchema.fromThemeName("Not A Theme", dark = true))
    }

    @Test
    fun 旧主题名迁移到改名或合并后的配色() {
        // Darcula 改名 JetBrains Darcula；原 Github 与 Github Light 重复，统一并入后者
        assertEquals(EditorColorSchema.JETBRAINS_DARCULA, EditorColorSchema.fromThemeName("Darcula", dark = true))
        assertEquals(EditorColorSchema.GITHUB_LIGHT, EditorColorSchema.fromThemeName("Github", dark = false))
    }

    @Test
    fun 配色与界面深浅不匹配时回退对应默认() {
        assertEquals(EditorColorSchema.VS_CODE_LIGHT, EditorColorSchema.fromThemeName("VS Code Dark", dark = false))
        assertEquals(EditorColorSchema.VS_CODE_DARK, EditorColorSchema.fromThemeName("VS Code Light", dark = true))
        assertEquals(EditorColorSchema.DRACULA, EditorColorSchema.fromThemeName("Dracula", dark = true))
        assertEquals(EditorColorSchema.GITHUB_LIGHT, EditorColorSchema.fromThemeName("Github Light", dark = false))
    }

    @Test
    fun 旧主题名跨深浅时也回退对应默认() {
        // 旧名 Github 是浅色主题，深色界面应回退 VS Code Dark，而不是套用浅色
        assertEquals(EditorColorSchema.VS_CODE_DARK, EditorColorSchema.fromThemeName("Github", dark = true))
        assertEquals(EditorColorSchema.GITHUB_LIGHT, EditorColorSchema.fromThemeName("Github", dark = false))
    }
}
