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

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 校验 MarkdownText 的 Compose 渲染结果可见（解析逻辑见 MarkdownParserTest）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class MarkdownTextTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun 无标记段落可渲染() {
        compose.setContent {
            PocketEnvTheme { MarkdownText(body = "无标记段落。") }
        }
        compose.onNodeWithText("无标记段落。").assertExists()
    }

    @Test
    fun 手写粗体AnnotatedString可渲染() {
        compose.setContent {
            PocketEnvTheme {
                Text(
                    text =
                        buildAnnotatedString {
                            pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                            append("手写加粗")
                            pop()
                        },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        compose.onNodeWithText("手写加粗").assertExists()
    }

    @Test
    fun 粗体经渲染器可渲染() {
        compose.setContent {
            PocketEnvTheme { MarkdownText(body = "**加粗**") }
        }
        compose.onNodeWithText("加粗").assertExists()
    }

    @Test
    fun 渲染出标题段落与列表文本() {
        compose.setContent {
            PocketEnvTheme {
                MarkdownText(
                    body =
                        """
                        # 标题

                        正文**加粗**与`代码`。

                        - 第一项
                        """.trimIndent(),
                )
            }
        }

        // 无标记块的文本可按子串定位
        compose.onNodeWithText("标题").assertExists()
        compose.onNodeWithText("• 第一项").assertExists()
        // 含粗体/代码样式的段落：语义文本为解析后的完整串，按完整串定位
        compose.onNodeWithText("正文加粗与代码。").assertExists()
        // 原始 Markdown 标记不应作为文本出现
        compose.onNodeWithText("正文**加粗**与`代码`。").assertDoesNotExist()
    }
}
