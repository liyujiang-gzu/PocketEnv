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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 本地语言枚举到 Monarch 语法库的映射回归。
 *
 * <p>sora-editor 的 Monarch 集成以 [io.github.dingyi222666.monarch.language.Language]
 * 为语法载体，经 [io.github.rosemoe.sora.langs.monarch.registry.MonarchGrammarRegistry]
 * 注册后才可分词。这里锁住「每门本地语言都有可用语法、注册表能取到 tokenizer」。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditorLanguagesTest {
    @Test
    fun `每门本地语言都映射到非空 Monarch Language`() {
        // TEXT/BLANK 语义上不参与高亮（grammarFor 返回 null），在另一测试单独断言。
        // JSON/TOML/GRADLE 为缺口语法，由任务 3 用 VS Code Monarch JSON 补齐后加入断言。
        val gapGrammars =
            setOf(
                EditorLanguage.JSON,
                EditorLanguage.TOML,
                EditorLanguage.GRADLE,
            )
        EditorLanguage.entries
            .filter { it != EditorLanguage.TEXT && it != EditorLanguage.BLANK }
            .filterNot { it in gapGrammars }
            .forEach { lang ->
                assertNotNull("缺映射：$lang", EditorLanguages.grammarFor(lang))
            }
    }

    @Test
    fun `空白与纯文本不构造语法`() {
        assertNull(EditorLanguages.grammarFor(EditorLanguage.BLANK))
        assertNull(EditorLanguages.grammarFor(EditorLanguage.TEXT))
    }

    @Test
    fun `注册表可按语言取出 tokenizer`() {
        val lang = EditorLanguages.grammarFor(EditorLanguage.KOTLIN)!!
        assertNotNull(
            "Kotlin 语法应已在注册表注册 tokenizer",
            EditorLanguages.languageRegistry.getTokenizer(lang.languageId),
        )
    }
}
