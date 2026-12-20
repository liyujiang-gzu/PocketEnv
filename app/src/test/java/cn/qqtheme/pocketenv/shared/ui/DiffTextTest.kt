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
package cn.qqtheme.pocketenv.shared.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** git diff 文本按行着色：文件头、hunk、增删行与原文保真。 */
class DiffTextTest {
    private val colors =
        DiffColors(
            plain = Color(0xFF111111),
            header = Color(0xFF222222),
            hunk = Color(0xFF333333),
            added = Color(0xFF444444),
            removed = Color(0xFF555555),
        )

    @Test
    fun `文件头与提交元信息加粗并使用标题色`() {
        val text =
            """
            diff --git a/A.kt b/A.kt
            index 123..456 100644
            --- a/A.kt
            +++ b/A.kt
            commit abcdef
            Author: dev
            Date: now
            """.trimIndent()
        val styled = diffLogString(text, colors)

        listOf("diff --git", "index 123", "--- a/A.kt", "+++ b/A.kt", "commit abcdef", "Author: dev", "Date: now")
            .forEach { line ->
                val span = spanOf(styled, line)
                assertEquals("$line 应为标题色", colors.header, span.item.color)
                assertEquals("$line 应加粗", FontWeight.Bold, span.item.fontWeight)
            }
    }

    @Test
    fun `hunk与增删行分别着色_上下文保持默认色`() {
        val text =
            """
            @@ -1,2 +1,2 @@
            -old
            +new
             context
            \ No newline at end of file
            """.trimIndent()
        val styled = diffLogString(text, colors)

        assertEquals(colors.hunk, spanOf(styled, "@@ -1,2 +1,2 @@").item.color)
        assertEquals(colors.removed, spanOf(styled, "-old").item.color)
        assertEquals(colors.added, spanOf(styled, "+new").item.color)
        assertEquals(colors.plain, spanOf(styled, " context").item.color)
        assertEquals(colors.plain, spanOf(styled, "\\ No newline").item.color)
        assertNull(spanOf(styled, "+new").item.fontWeight)
    }

    @Test
    fun `着色不改变原文_含结尾换行与空行`() {
        val text = "a\n\n+b\n-c\n"
        val styled = diffLogString(text, colors)

        assertEquals(text, styled.text)
    }

    @Test
    fun `空文本保持为空`() {
        val styled = diffLogString("", colors)

        assertEquals("", styled.text)
        assertTrue(styled.spanStyles.isEmpty())
    }

    /** 取覆盖指定子串的样式区间；文本里每处片段只出现一次。 */
    private fun spanOf(
        styled: AnnotatedString,
        needle: String,
    ): AnnotatedString.Range<SpanStyle> {
        val start = styled.text.indexOf(needle)
        check(start >= 0) { "缺少文本片段：$needle" }
        val end = start + needle.length
        return styled.spanStyles.first { it.start <= start && it.end >= end }
    }
}
