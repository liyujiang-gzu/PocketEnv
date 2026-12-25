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
package cn.qqtheme.pocketenv.editor

import cn.qqtheme.pocketenv.editor.language.EditorLanguages
import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import io.github.dingyi222666.monarch.types.ITokenizationSupport
import io.github.dingyi222666.monarch.types.TokenizeState
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 编辑器语法高亮的崩溃回归（Monarch Kotlin 词法）。
 *
 * <p>旧 nemo-editor 的 KotlinTokenizer 对落单反引号（`` ` ``、`` `` ``）会取
 * `text.substring(...).trim('`')` 后直接取 `word[0]`，空串抛
 * `StringIndexOutOfBoundsException`；sora-editor Monarch 无此问题。
 * 这里用真实 Monarch Kotlin tokenizer 逐行分词锁住「不崩溃且产出 token」。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyntaxHighlightTest {
    private val tokenizer: ITokenizationSupport =
        EditorLanguages.languageRegistry
            .getTokenizer(EditorLanguages.grammarFor(EditorLanguage.KOTLIN)!!.languageId)!!

    @Test
    fun `落单反引号不会让 Monarch Kotlin 分词崩溃`() {
        val cases =
            listOf(
                "`",
                "``",
                "```",
                "val a = `",
                "// 末尾落单 `",
                "fun `",
                "`` ``",
                "val `name` = 1",
                "a\nb\n`\nc",
            )
        for (text in cases) {
            var state: TokenizeState = tokenizer.getInitialState()
            text.split('\n').forEachIndexed { index, line ->
                val result = tokenizer.tokenize(line, index == 0, state)
                // 分词只负责着色，必须产出 token 且不抛异常。
                assertNotNull("输入 $text 的分词结果不应为空", result.tokens)
                state = result.endState
            }
        }
    }

    @Test
    fun `空文本与纯空白不会崩溃`() {
        for (text in listOf("", " ", "\n", "  \n\t")) {
            var state: TokenizeState = tokenizer.getInitialState()
            text.split('\n').forEachIndexed { index, line ->
                val result = tokenizer.tokenize(line, index == 0, state)
                assertNotNull(result.tokens)
                state = result.endState
            }
        }
    }

    @Test
    fun `极长单行不会让 Monarch Kotlin 分词崩溃`() {
        // 压缩/超长字符串的单行（10k 字符）不得使分词抛异常或产出空结果（软换行下逐行分词仍要稳定）。
        val longLine = "val a = " + "x".repeat(10_000) + " // tail"
        var state: TokenizeState = tokenizer.getInitialState()
        val result = tokenizer.tokenize(longLine, true, state)
        assertNotNull("极长单行分词结果不应为空", result.tokens)
    }
}
