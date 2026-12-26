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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.shared.ui.ansiLogString
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketDarkTheme

/**
 * 通用 CLI 执行日志视图：等宽字体、可滚动，内容追加时自动滚到底部。
 *
 * <p>命令等待弹窗与安装向导共用，避免各写一套日志样式与滚动逻辑。
 * 尺寸交由调用方约束（如固定高度），内部只负责渲染与跟随最新输出。
 */
@Composable
fun CliLogView(
    text: String,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    // 日志增长后跟随到底部，用户回看历史时下一次输出仍会拉回最新行
    LaunchedEffect(text) {
        if (scrollState.maxValue > 0) scrollState.scrollTo(scrollState.maxValue)
    }
    // ANSI 颜色仅在文本或主题深浅变化时重新解析，避免滚动/重组时重复处理
    val defaultColor = MaterialTheme.colorScheme.onSurfaceVariant
    val dark = LocalPocketDarkTheme.current
    val styled = remember(text, defaultColor, dark) { ansiLogString(text, defaultColor, dark) }
    LogSurface(styled, scrollState, modifier)
}

/**
 * 等宽、可滚动、可选择复制的文本容器：CLI 日志与差异视图共用同一套外观，
 * 滚动状态由调用方持有，以便决定是否跟随最新内容。
 */
@Composable
internal fun LogSurface(
    styled: AnnotatedString,
    scrollState: ScrollState,
    modifier: Modifier,
) {
    Box(
        modifier =
            modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        SelectionContainer {
            Text(
                text = styled,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(8.dp),
            )
        }
    }
}
