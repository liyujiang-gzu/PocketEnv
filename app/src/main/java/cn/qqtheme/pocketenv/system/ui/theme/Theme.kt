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
package cn.qqtheme.pocketenv.system.ui.theme

import android.annotation.SuppressLint
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import cn.qqtheme.pocketenv.shared.util.AndroidCompat

/**
 * 应用主题：深色-only；Android 12+ 默认关闭动态色以保证品牌色一致性，可在设置中开启。
 * 测试与需要固定品牌的场景传 useDynamicColor = false。
 *
 * 注意：启用动态色（`useDynamicColor = true` 且 SDK >= 31）时，
 * `dynamicDarkColorScheme` 需要包含壁纸信息的 `Context`（通常是 `ComponentActivity` 或 `Activity`）。
 * 在非 Activity Context（如 Application Context）下调用会导致动态色获取失败并静默回退。
 * 请确保在 `ComponentActivity.setContent { PocketEnvTheme { ... } }` 等 Activity 作用域下使用。
 */
@Composable
@SuppressLint("NewApi, InlinedApi")
fun PocketEnvTheme(
    useDynamicColor: Boolean = false, // 默认关闭动态色，保证品牌色一致性
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scheme =
        if (useDynamicColor && AndroidCompat.supportsDynamicColor(Build.VERSION.SDK_INT)) {
            dynamicDarkColorScheme(context)
        } else {
            PocketDarkColors
        }
    MaterialTheme(colorScheme = scheme, typography = PocketTypography, content = content)
}
