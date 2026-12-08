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
package dev.ubox.pocketenv.ui.compose.license

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.halilibo.richtext.commonmark.Markdown
import com.halilibo.richtext.ui.material3.RichText
import dev.ubox.pocketenv.ui.compose.components.ContentCard
import dev.ubox.pocketenv.ui.compose.components.PageScaffold
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme

/**
 * Markdown 文档全屏阅读页：标题 + 可滚动、随 Material3 主题渲染的 Markdown 正文。
 *
 * 用于隐私政策 / 用户协议等 Markdown 文档；许可正文（纯文本）仍走 [LicenseDetailScreen]。
 */
@Composable
fun MarkdownDocScreen(
    title: String,
    body: String,
    onBack: () -> Unit,
) {
    PageScaffold(title = title, onBack = onBack) { padding ->
        Column(
            modifier =
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            ContentCard {
                RichText(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                ) {
                    Markdown(body)
                }
            }
        }
    }
}

@Preview(name = "MarkdownDoc")
@Composable
private fun MarkdownDocPreview() {
    PocketEnvTheme(useDynamicColor = false) {
        MarkdownDocScreen(
            title = "隐私政策",
            body =
                """
                # 口袋环境（PocketEnv）隐私政策

                感谢您使用口袋环境。本政策向您说明本应用收集哪些信息、如何使用、如何存储。

                ## 一、收集范围

                本应用**无账号体系、无自有服务器、无第三方统计 SDK**。

                - **应用内配置**：如工作区路径、软件源选择、SSH 设置等。
                - **环境数据**：您在 Ubuntu 环境中创建的项目、代码、配置等。

                我们不收集您的姓名、联系方式、精确地理位置等与核心功能无关的信息。
                """.trimIndent(),
            onBack = {},
        )
    }
}
