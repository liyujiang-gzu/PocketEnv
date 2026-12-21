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
 * 编辑器配色方案：与 Nemo 内置主题一一对应，隔离第三方类型。
 *
 * [themeName] 与 Nemo `EditorTheme.name` 完全一致，也是持久化键；顺序即菜单顺序（深色在前、浅色在后）。
 * 新增/调整主题时只需改这里，菜单与偏好映射会自动跟随。
 */
enum class EditorColorSchema(
    val themeName: String,
) {
    NEMO_DARK("Nemo Dark"),
    NEMO_SUNSET("Nemo Sunset"),
    VS_CODE_DARK("VS Code Dark"),
    MONOKAI("Monokai"),
    DRACULA("Dracula"),
    NIGHT_OWL("Night Owl"),
    SOLARIZED_DARK("Solarized Dark"),
    BREEZE("Breeze"),
    CANDY("Candy"),
    CRIMSON("Crimson"),
    FALCON("Falcon"),
    MEADOW("Meadow"),
    MIDNIGHT("Midnight"),
    RAINDROP("Raindrop"),
    SUNSET("Sunset"),
    NEMO_LIGHT("Nemo Light"),
    VS_CODE_LIGHT("VS Code Light"),
    GITHUB_LIGHT("GitHub Light"),
    SOLARIZED_LIGHT("Solarized Light"),
    ;

    companion object {
        /** 暗夜界面的默认配色：与 Nemo 常见的 Dracula 一致。 */
        val DEFAULT = DRACULA

        /** 明亮界面的默认配色：与浅色代码高亮配套。 */
        val DEFAULT_LIGHT = VS_CODE_LIGHT

        /** 按界面实际深浅取默认配色；用户已显式选择过时不会走到这里。 */
        fun defaultFor(dark: Boolean): EditorColorSchema = if (dark) DEFAULT else DEFAULT_LIGHT

        /** 按持久化的主题名还原；历史脏值或库改名一律回退 [DEFAULT]。 */
        fun fromThemeName(name: String): EditorColorSchema = entries.firstOrNull { it.themeName == name } ?: DEFAULT
    }
}
