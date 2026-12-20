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
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/** diff 着色所需的颜色，由调用方按主题解析后传入，保持着色逻辑为可单测的纯函数。 */
internal data class DiffColors(
    val plain: Color,
    val header: Color,
    val hunk: Color,
    val added: Color,
    val removed: Color,
)

/** 差异中的文件头与提交元信息前缀：整行加粗并使用标题色。 */
private val DIFF_HEADER_PREFIXES =
    listOf(
        "diff --git ",
        "index ",
        "new file mode ",
        "deleted file mode ",
        "old mode ",
        "new mode ",
        "similarity index ",
        "dissimilarity index ",
        "rename from ",
        "rename to ",
        "copy from ",
        "copy to ",
        "Binary files ",
        "--- ",
        "+++ ",
        "commit ",
        "Author:",
        "Date:",
        "Merge:",
    )

/**
 * 把 `git diff` / `git show` 输出按行着色：
 * 文件头与提交元信息加粗、`@@` hunk 头用靛色、新增行用绿色、删除行用红色，
 * 其余（上下文行、`\ No newline at end of file`）保持默认色。
 */
internal fun diffLogString(
    text: String,
    colors: DiffColors,
): AnnotatedString =
    buildAnnotatedString {
        // split 保留末尾空段，确保与原文逐字节一致（含结尾换行）
        text.split('\n').forEachIndexed { index, line ->
            if (index > 0) append('\n')
            // 空行不套样式，避免产生零长度区间
            if (line.isEmpty()) append(line) else withStyle(diffLineStyle(line, colors)) { append(line) }
        }
    }

private fun diffLineStyle(
    line: String,
    colors: DiffColors,
): SpanStyle =
    when {
        DIFF_HEADER_PREFIXES.any { line.startsWith(it) } ->
            SpanStyle(color = colors.header, fontWeight = FontWeight.Bold)
        line.startsWith("@@") -> SpanStyle(color = colors.hunk)
        line.startsWith("+") -> SpanStyle(color = colors.added)
        line.startsWith("-") -> SpanStyle(color = colors.removed)
        else -> SpanStyle(color = colors.plain)
    }
