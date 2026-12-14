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
package cn.qqtheme.pocketenv.shared.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/** SGR（ANSI 颜色/样式）转义序列，如 ESC[31m、ESC[1;32m、ESC[0m。 */
private val SGR = Regex("\u001B\\[([0-9;]*)m")

/** 常规 8 色，按深色背景调过对比度（黑色映射为灰，避免不可见）。 */
internal val ANSI_COLORS =
    arrayOf(
        Color(0xFF9E9E9E),
        Color(0xFFEF5350),
        Color(0xFF66BB6A),
        Color(0xFFFFCA28),
        Color(0xFF42A5F5),
        Color(0xFFAB47BC),
        Color(0xFF26C6DA),
        Color(0xFFECEFF1),
    )

/** 高亮 8 色（SGR 90-97）。 */
internal val ANSI_BRIGHT_COLORS =
    arrayOf(
        Color(0xFFBDBDBD),
        Color(0xFFFF8A80),
        Color(0xFFA5D6A7),
        Color(0xFFFFE082),
        Color(0xFF90CAF9),
        Color(0xFFCE93D8),
        Color(0xFF80DEEA),
        Color(0xFFFFFFFF),
    )

/**
 * 把带 ANSI SGR 序列的 CLI 输出转成 [AnnotatedString]：
 * 支持 30-37/90-97 前景色、1 加粗、0/39 复位；其余序列忽略，
 * 38/48 的 256 色与 truecolor 参数会被整体跳过，避免把参数误当样式码。
 */
internal fun ansiLogString(
    text: String,
    defaultColor: Color,
): AnnotatedString =
    buildAnnotatedString {
        var last = 0
        var color: Color? = null
        var bold = false

        fun appendPlain(segment: String) {
            if (segment.isEmpty()) return
            withStyle(
                SpanStyle(
                    color = color ?: defaultColor,
                    fontWeight = if (bold) FontWeight.Bold else null,
                ),
            ) { append(segment) }
        }
        for (match in SGR.findAll(text)) {
            appendPlain(text.substring(last, match.range.first))
            val codes =
                match.groupValues[1]
                    .split(';')
                    .filter { it.isNotEmpty() }
                    .mapNotNull { it.toIntOrNull() }
            if (codes.isEmpty()) {
                // ESC[m 等价于复位
                color = null
                bold = false
            } else {
                var i = 0
                while (i < codes.size) {
                    when (val code = codes[i]) {
                        0 -> {
                            color = null
                            bold = false
                        }
                        1 -> bold = true
                        22 -> bold = false
                        39 -> color = null
                        in 30..37 -> color = ANSI_COLORS[code - 30]
                        in 90..97 -> color = ANSI_BRIGHT_COLORS[code - 90]
                        38, 48 -> {
                            // 跳过 38;5;n / 38;2;r;g;b 的扩展参数
                            i +=
                                when {
                                    i + 1 >= codes.size -> 0
                                    codes[i + 1] == 5 -> 2
                                    codes[i + 1] == 2 -> 4
                                    else -> 1
                                }
                        }
                    }
                    i++
                }
            }
            last = match.range.last + 1
        }
        appendPlain(text.substring(last))
    }
