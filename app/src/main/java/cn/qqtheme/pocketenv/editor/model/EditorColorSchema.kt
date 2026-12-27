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
 * 编辑器配色方案：4 套复刻自 sora 官方 EditorColorScheme 的配色 + 8 套内置 Monarch 主题（共 12 套），隔离第三方类型。
 *
 * [themeName] 是持久化键，也是 [SoraThemes][cn.qqtheme.pocketenv.editor.theme.SoraThemes]
 * 匹配 assets 主题文件的关键；顺序即菜单顺序（官方复刻 4 套在前，其后内置主题）。
 * 旧 Nemo 主题名未收录，[fromThemeName] 按界面深浅回退默认。
 */
enum class EditorColorSchema(
    val themeName: String,
    /** 是否为深色配色（按主题背景明暗划分），用于按界面深浅禁用不匹配项。 */
    val dark: Boolean,
) {
    JETBRAINS_DARCULA("JetBrains Darcula", true),
    ECLIPSE("Eclipse", false),
    NOTEPADXX("Notepad++", false),
    VS2019("VS 2019", true),
    DRACULA("Dracula", true),
    MONOKAI("Monokai", true),
    VS_CODE_DARK("VS Code Dark", true),
    SOLARIZED_DARK("Solarized Dark", true),
    NIGHT_OWL("Night Owl", true),
    VS_CODE_LIGHT("VS Code Light", false),
    GITHUB_LIGHT("GitHub Light", false),
    SOLARIZED_LIGHT("Solarized Light", false),
    ;

    companion object {
        /** 深色界面的默认配色：VS Code Dark。 */
        val DEFAULT = VS_CODE_DARK

        /** 浅色界面的默认配色：与浅色代码高亮配套。 */
        val DEFAULT_LIGHT = VS_CODE_LIGHT

        /** 按界面实际深浅取默认配色；未选择或所选配色与深浅不匹配时使用。 */
        fun defaultFor(dark: Boolean): EditorColorSchema = if (dark) DEFAULT else DEFAULT_LIGHT

        /** 已移除/改名的旧主题名 → 现用配色，保证升级后用户选择不跳变。 */
        private val LEGACY_THEME_NAMES =
            mapOf(
                "Darcula" to JETBRAINS_DARCULA,
                // 原 GitHub 主题实为浅色，与 GitHub Light 重复，统一并入
                "GitHub" to GITHUB_LIGHT,
            )

        /**
         * 按持久化的主题名还原。
         *
         * <p>12 套主题名精确命中，改名/移除的旧名经 [LEGACY_THEME_NAMES] 迁移；
         * 与界面实际深浅 [dark] 不匹配（深色界面选了浅色主题，或反之）同样回退默认，
         * 历史旧 Nemo 主题名（Nemo Dark、Candy 等）未收录也回退默认。
         */
        fun fromThemeName(
            name: String,
            dark: Boolean,
        ): EditorColorSchema =
            entries.firstOrNull { it.themeName == name && it.dark == dark }
                ?: LEGACY_THEME_NAMES[name]?.takeIf { it.dark == dark }
                ?: defaultFor(dark)
    }
}
