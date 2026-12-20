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

import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import cn.qqtheme.pocketenv.shared.ui.DiffColors
import cn.qqtheme.pocketenv.shared.ui.diffLogString

/**
 * Git 差异文本视图：与 [CliLogView] 同款等宽滚动容器，按行着色。
 *
 * <p>文件头与提交元信息加粗、`@@` hunk 头用靛色、新增行绿色、删除行红色；
 * 差异从顶部开始阅读，因此不跟随滚动到底部。尺寸由调用方约束。
 */
@Composable
fun DiffLogView(
    text: String,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val colors =
        remember(scheme) {
            DiffColors(
                plain = scheme.onSurfaceVariant,
                header = scheme.onSurface,
                hunk = scheme.secondary,
                added = scheme.tertiary,
                removed = scheme.error,
            )
        }
    val styled = remember(text, colors) { diffLogString(text, colors) }
    LogSurface(styled, rememberScrollState(), modifier)
}
