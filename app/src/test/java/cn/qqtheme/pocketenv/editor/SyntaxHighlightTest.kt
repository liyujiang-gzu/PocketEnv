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

import io.ma7moud3ly.nemo.model.EditorThemes
import io.ma7moud3ly.nemo.syntax.highlighting.SyntaxHighlighter
import io.ma7moud3ly.nemo.syntax.tokenizer.KotlinTokenizer
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 编辑器语法高亮的崩溃回归。
 *
 * <p>nemo-editor 1.0.2 的 KotlinTokenizer 对落单反引号（`` ` ``、`` `` ``）取
 * `text.substring(...).trim('`')` 后直接取 `word[0]`，空串会抛
 * `StringIndexOutOfBoundsException: length=0; index=0`。TokenizerFactory 除 Python 外
 * 全部回退 KotlinTokenizer，所以任何语言输入落单反引号都会命中。2.0.1 改为
 * `word.firstOrNull()`，这里用真实高亮路径锁住该行为。
 */
class SyntaxHighlightTest {
    private val highlighter =
        SyntaxHighlighter(KotlinTokenizer(), null, EditorThemes.VS_CODE_DARK)

    @Test
    fun `落单反引号不会让高亮崩溃`() {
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
            val result = highlighter.highlight(text)
            // 高亮只负责着色，不能改写文本：锚定输出的可见文本与输入一致
            assertEquals("输入 " + text + " 的高亮文本应保持原样", text, result.text)
        }
    }

    @Test
    fun `空文本与纯空白不会崩溃`() {
        for (text in listOf("", " ", "\n", "  \n\t")) {
            assertEquals(text, highlighter.highlight(text).text)
        }
    }
}
