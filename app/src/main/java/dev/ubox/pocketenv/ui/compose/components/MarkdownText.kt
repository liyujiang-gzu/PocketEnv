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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * 极简 Markdown 渲染，零第三方依赖。
 *
 * 仅覆盖本应用内置文档（隐私政策 / 用户协议）实际用到的语法：
 * H1–H6 标题、段落、无序列表、`**粗体**`、`` `行内代码` ``。
 * 文档为应用内置资产、语法受限，无需完整 CommonMark 解析。
 */
@Composable
fun MarkdownText(
    body: String,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(body) { parseMarkdown(body) }
    val codeColor = MaterialTheme.colorScheme.tertiary
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier = modifier) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading ->
                    Text(
                        text = annotated(block.inlines, codeColor, codeBackground),
                        style = headingStyle(block.level),
                        modifier = Modifier.padding(top = if (block.level <= 2) 12.dp else 4.dp),
                    )
                is MarkdownBlock.Paragraph ->
                    Text(
                        text = annotated(block.inlines, codeColor, codeBackground),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                is MarkdownBlock.Bullet ->
                    Text(
                        text = annotated(block.inlines, codeColor, codeBackground, "• "),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = (block.depth * 16).dp),
                    )
            }
        }
    }
}

@Composable
private fun headingStyle(level: Int) =
    when (level) {
        1 -> MaterialTheme.typography.headlineSmall
        2 -> MaterialTheme.typography.titleLarge
        else -> MaterialTheme.typography.titleMedium
    }

private fun annotated(
    inlines: List<Inline>,
    codeColor: Color,
    codeBackground: Color,
    prefix: String = "",
): AnnotatedString =
    buildAnnotatedString {
        if (prefix.isNotEmpty()) append(prefix)
        inlines.forEach { it.append(this, codeColor, codeBackground) }
    }

private fun Inline.append(
    builder: AnnotatedString.Builder,
    codeColor: Color,
    codeBackground: Color,
) {
    when (this) {
        is Inline.Text -> builder.append(value)
        is Inline.Code -> {
            builder.pushStyle(
                SpanStyle(
                    fontFamily = FontFamily.Monospace,
                    color = codeColor,
                    background = codeBackground,
                ),
            )
            builder.append(value)
            builder.pop()
        }
        is Inline.Bold -> {
            builder.pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
            value.forEach { it.append(builder, codeColor, codeBackground) }
            builder.pop()
        }
    }
}

/** 行内节点：粗体可嵌套，Code 内文本按字面处理。 */
@Stable
sealed interface Inline {
    data class Text(
        val value: String,
    ) : Inline

    data class Code(
        val value: String,
    ) : Inline

    data class Bold(
        val value: List<Inline>,
    ) : Inline
}

/** 块节点：标题 / 段落 / 无序列表项。 */
@Stable
sealed interface MarkdownBlock {
    data class Heading(
        val level: Int,
        val inlines: List<Inline>,
    ) : MarkdownBlock

    data class Paragraph(
        val inlines: List<Inline>,
    ) : MarkdownBlock

    data class Bullet(
        val depth: Int,
        val inlines: List<Inline>,
    ) : MarkdownBlock
}

private val BULLET_RE = Regex("(\\s*)[-*+]\\s+(.*)")
private val HEADING_RE = Regex("(#{1,6})\\s+(.*)")

/** 把 Markdown 文本解析为块序列；连续非空行合并为同一段落。 */
fun parseMarkdown(source: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraph = mutableListOf<Inline>()

    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            blocks += MarkdownBlock.Paragraph(paragraph.toList())
            paragraph.clear()
        }
    }

    source.lineSequence().forEach { line ->
        val bullet = BULLET_RE.find(line)
        val heading = HEADING_RE.find(line)
        when {
            line.isBlank() -> flushParagraph()
            heading != null -> {
                flushParagraph()
                blocks += MarkdownBlock.Heading(heading.groupValues[1].length, inlineOf(heading.groupValues[2]))
            }
            bullet != null -> {
                flushParagraph()
                val depth = bullet.groupValues[1].length / 2
                blocks += MarkdownBlock.Bullet(depth, inlineOf(bullet.groupValues[2]))
            }
            else -> {
                // 段内多行以换行连接，末行不留尾换行，避免渲染文本带多余 "\n"
                if (paragraph.isNotEmpty()) paragraph += Inline.Text("\n")
                paragraph += inlineOf(line)
            }
        }
    }
    flushParagraph()
    return blocks
}

private fun inlineOf(text: String): List<Inline> {
    val out = mutableListOf<Inline>()
    var buf = StringBuilder()
    var i = 0
    while (i < text.length) {
        val isBold = text.startsWith("**", i)
        val isCode = text[i] == '`'
        when {
            isBold -> {
                val end = text.indexOf("**", i + 2)
                if (end < 0) {
                    buf.append("**")
                    i += 2
                } else {
                    pushText(out, buf)
                    buf = StringBuilder()
                    out += Inline.Bold(inlineOf(text.substring(i + 2, end)))
                    i = end + 2
                }
            }
            isCode -> {
                val end = text.indexOf('`', i + 1)
                if (end < 0) {
                    buf.append('`')
                    i++
                } else {
                    pushText(out, buf)
                    buf = StringBuilder()
                    out += Inline.Code(text.substring(i + 1, end))
                    i = end + 1
                }
            }
            else -> {
                buf.append(text[i])
                i++
            }
        }
    }
    pushText(out, buf)
    return out
}

private fun pushText(
    out: MutableList<Inline>,
    buf: StringBuilder,
) {
    if (buf.isNotEmpty()) {
        out += Inline.Text(buf.toString())
        buf.clear()
    }
}
