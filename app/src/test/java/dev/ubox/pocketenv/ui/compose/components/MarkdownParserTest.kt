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
package dev.ubox.pocketenv.ui.compose.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** parseMarkdown 为纯函数，以 JVM 断言覆盖块/行内结构与字面回退。 */
class MarkdownParserTest {
    @Test
    fun 解析标题段落与列表() {
        val blocks = parseMarkdown("# 标题\n\n正文**加粗**与`代码`。\n\n- 第一项\n- 第二项\n")
        assertEquals(4, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals(1, (blocks[0] as MarkdownBlock.Heading).level)
        assertTrue(blocks[1] is MarkdownBlock.Paragraph)
        assertTrue(blocks[2] is MarkdownBlock.Bullet)
        assertTrue(blocks[3] is MarkdownBlock.Bullet)
    }

    @Test
    fun 解析行内粗体与行内代码() {
        val inlines = parseMarkdown("这是**加粗**和`代码`。").single() as MarkdownBlock.Paragraph
        assertEquals(5, inlines.inlines.size)
        assertTrue(inlines.inlines[0] is Inline.Text)
        assertTrue(inlines.inlines[1] is Inline.Bold)
        assertTrue(inlines.inlines[3] is Inline.Code)
    }

    @Test
    fun 未闭合标记按字面保留() {
        val inlines = parseMarkdown("未闭合**加粗与`代码。").single() as MarkdownBlock.Paragraph
        assertEquals(listOf<Inline>(Inline.Text("未闭合**加粗与`代码。")), inlines.inlines)
    }

    @Test
    fun 段内多行以换行连接且末行无尾换行() {
        val inlines = parseMarkdown("第一行\n第二行").single() as MarkdownBlock.Paragraph
        assertEquals(listOf<Inline>(Inline.Text("第一行"), Inline.Text("\n"), Inline.Text("第二行")), inlines.inlines)
    }
}
