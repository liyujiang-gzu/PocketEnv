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
package cn.qqtheme.pocketenv.editor.language

import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import io.github.dingyi222666.monarch.language.Language
import io.github.dingyi222666.monarch.types.TokenizeState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 缺口语法（JSON/TOML/Gradle）加载与词法回归。
 *
 * <p>monarch-language-pack 缺这 3 门语言，由 `assets/editor/monarch/` 的 VS Code
 * Monarch JSON 经 [EditorLanguages.loadGapGrammars] 注册。C 复用 C++ 语法（设计决策）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GapGrammarTest {
    @Before
    fun loadGapGrammars() {
        runBlocking { EditorLanguages.loadGapGrammars(RuntimeEnvironment.getApplication()) }
    }

    private fun scopesOf(
        lang: Language,
        text: String,
    ): List<String> {
        val tokenizer = EditorLanguages.languageRegistry.getTokenizer(lang.languageId)!!
        val scopes = mutableListOf<String>()
        var state: TokenizeState = tokenizer.getInitialState()
        text.split('\n').forEachIndexed { index, line ->
            val result = tokenizer.tokenize(line, index == 0, state)
            scopes += result.tokens.map { it.type }
            state = result.endState
        }
        return scopes
    }

    @Test
    fun `JSON 文件被真实 tokenize 而非回退纯文本`() {
        val lang = EditorLanguages.grammarFor(EditorLanguage.JSON)!!
        val scopes = scopesOf(lang, "{\"a\": 1}")
        assertTrue("JSON 应产出 string token，实际：$scopes", scopes.any { it.contains("string") })
    }

    @Test
    fun `JSON 支持行注释与块注释高亮`() {
        val lang = EditorLanguages.grammarFor(EditorLanguage.JSON)!!
        assertTrue(
            "行注释应产出 comment token",
            scopesOf(lang, "// 行注释").any { it.contains("comment") },
        )
        assertTrue(
            "块注释应产出 comment token",
            scopesOf(lang, "/* 块注释 */").any { it.contains("comment") },
        )
    }

    @Test
    fun `C# 使用专用 C# 语法`() {
        assertEquals("csharp", EditorLanguages.grammarFor(EditorLanguage.CSHARP)?.languageId)
    }

    @Test
    fun `TOML 文件被真实 tokenize 而非回退纯文本`() {
        val lang = EditorLanguages.grammarFor(EditorLanguage.TOML_LIKE)!!
        val scopes = scopesOf(lang, "# 注释\nkey = \"value\"")
        assertTrue("TOML 应产出 comment token，实际：$scopes", scopes.any { it.contains("comment") })
    }

    @Test
    fun `Gradle 文件被 Groovy 语法 tokenize`() {
        val lang = EditorLanguages.grammarFor(EditorLanguage.GRADLE)!!
        val scopes = scopesOf(lang, "plugins { id 'java' }")
        assertTrue(
            "Gradle 应产出 keyword/string token，实际：$scopes",
            scopes.any { it.contains("keyword") || it.contains("string") },
        )
    }

    @Test
    fun `C 文件复用 C++ 语法 tokenize`() {
        val lang = EditorLanguages.grammarFor(EditorLanguage.C)!!
        val scopes = scopesOf(lang, "int main() { /* 注释 */ return 0; }")
        assertTrue("C 应产出 comment token，实际：$scopes", scopes.any { it.contains("comment") })
    }

    @Test
    fun `缺口语言在加载后映射到非空语法`() {
        listOf(EditorLanguage.JSON, EditorLanguage.TOML_LIKE, EditorLanguage.GRADLE).forEach {
            assertNotNull("缺映射：$it", EditorLanguages.grammarFor(it))
        }
    }
}
