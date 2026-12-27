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
package cn.qqtheme.pocketenv.editor.theme

import android.content.Context
import cn.qqtheme.pocketenv.editor.model.EditorColorSchema
import io.github.rosemoe.sora.langs.monarch.MonarchColorScheme
import io.github.rosemoe.sora.langs.monarch.registry.model.ThemeSource

/**
 * 本地 [EditorColorSchema] 到 sora-editor Monarch 主题的适配层。
 *
 * <p>13 套 VS Code 主题 JSON 位于 `assets/editor/themes/`，经 [MonarchColorScheme] 解析。
 * [colorSchemeFor] 结果缓存（同配色复用同一实例），首次调用需先 [init]。
 * 主题只读，跨编辑器共享实例安全。
 */
object SoraThemes {
    private var appContext: Context? = null
    private val cache = mutableMapOf<EditorColorSchema, MonarchColorScheme>()

    /** 注入应用上下文（幂等）；通常在应用或编辑页初始化时调用一次。 */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** 取配色方案；首次读取对应 assets 主题并缓存。 */
    fun colorSchemeFor(schema: EditorColorSchema): MonarchColorScheme =
        cache.getOrPut(schema) {
            val context = appContext ?: error("SoraThemes.init(context) 未调用")
            val path = "editor/themes/${assetNameOf(schema)}"
            val text =
                context.assets
                    .open(path)
                    .bufferedReader()
                    .use { it.readText() }
            MonarchColorScheme.create(
                ThemeSource(path = path, name = schema.themeName, rawSource = text),
            )
        }

    /** 配色 → assets 主题文件名。 */
    private fun assetNameOf(schema: EditorColorSchema): String =
        when (schema) {
            EditorColorSchema.DRACULA -> "dracula.json"
            EditorColorSchema.MONOKAI -> "monokai.json"
            EditorColorSchema.VS_CODE_DARK -> "vs-code-dark.json"
            EditorColorSchema.SOLARIZED_DARK -> "solarized-dark.json"
            EditorColorSchema.NIGHT_OWL -> "night-owl.json"
            EditorColorSchema.VS_CODE_LIGHT -> "vs-code-light.json"
            EditorColorSchema.GITHUB_LIGHT -> "github-light.json"
            EditorColorSchema.SOLARIZED_LIGHT -> "solarized-light.json"
            EditorColorSchema.DARCULA -> "darcula.json"
            EditorColorSchema.ECLIPSE -> "eclipse.json"
            EditorColorSchema.GITHUB -> "github.json"
            EditorColorSchema.NOTEPADXX -> "notepadxx.json"
            EditorColorSchema.VS2019 -> "vs2019.json"
        }
}
