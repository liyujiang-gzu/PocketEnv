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
package cn.qqtheme.pocketenv.shared.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/** 青蓝，主操作色。 */
val pocketCyan = Color(0xFF4DD0E1)
val PocketCyanContainer = Color(0xFF004E57)
val OnPocketCyanContainer = Color(0xFFB4E8F0)

/** 与 res/values/colors.xml 的 m3_* 令牌保持一致。 */
val PocketBackground = Color(0xFF000000)
val PocketSurface = Color(0xFF1C1B1F)
val PocketSurfaceContainer = Color(0xFF211F26)
val PocketSurfaceContainerHigh = Color(0xFF2B2930)

/** 临时浮层（Snackbar）专用：比卡片高一层，避免与页面/卡片背景混淆。 */
val PocketSnackbarSurface = Color(0xFF3A3740)
val PocketOnSurface = Color(0xFFE6E1E5)
val PocketOnSurfaceVariant = Color(0xFFCAC4D0)
val PocketOutline = Color(0xFF49454F)
val PocketOutlineVariant = Color(0xFF49454F)

/** 成功态绿色，用于 Toast/Snackbar 等成功反馈。 */
val PocketOk = Color(0xFF66BB6A)

/** 警告琥珀色，用于跳过/关闭/暂停等会中断当前流程但不破坏数据的操作。 */
val PocketWarning = Color(0xFFFFB74D)

/** 危险橙红色，用于删除等破坏性操作。 */
val PocketError = Color(0xFFEF5350)
val PocketOnError = Color(0xFFFFFFFF)

/** 提示语义容器色：靠色相而非亮度区分成功/警告/失败，比页面卡片高一层。 */
val PocketSnackbarSuccess = Color(0xFF17421B)
val PocketSnackbarWarning = Color(0xFF3E2A00)
val PocketSnackbarError = Color(0xFF4A1416)

/** 上述容器上的正文色：浅色高对比，保证多行文本可读。 */
val PocketOnSnackbarSuccess = Color(0xFFB9F6CA)
val PocketOnSnackbarWarning = Color(0xFFFFE0B2)
val PocketOnSnackbarError = Color(0xFFFFDAD6)

/** 淡靛蓝色，用于 section 标题与重要标题文字。 */
val PocketIndigoLight = Color(0xFFA5B4FC)

/** 增强对比度的主色深色版本，用于确保按钮文字可读性 */
val PocketCyanDark = Color(0xFF008394)
val OnPocketCyanDark = Color(0xFFFFFFFF)

/** 增强对比度的边框颜色，确保UI组件边框清晰可见 */
val PocketOutlineHigh = Color(0xFF7A737C)

/** 深色-only 品牌色板；Android 12+ 若开启动态色会被壁纸色覆盖。 */
val PocketDarkColors =
    darkColorScheme(
        primary = pocketCyan,
        onPrimary = Color(0xFF001E21),
        primaryContainer = PocketCyanContainer,
        onPrimaryContainer = OnPocketCyanContainer,
        background = PocketBackground,
        onBackground = PocketOnSurface,
        surface = PocketSurface,
        onSurface = PocketOnSurface,
        surfaceVariant = PocketSurfaceContainer,
        onSurfaceVariant = PocketOnSurfaceVariant,
        surfaceContainer = PocketSurfaceContainer,
        surfaceContainerHigh = PocketSurfaceContainerHigh,
        surfaceContainerHighest = PocketSurfaceContainerHigh,
        outline = PocketOutlineHigh,
        outlineVariant = PocketOutlineVariant,
        error = PocketError,
        onError = PocketOnError,
        tertiary = PocketOk,
        onTertiary = Color(0xFF0B1A0B),
        tertiaryContainer = Color(0xFF17421B),
        onTertiaryContainer = PocketOk,
        secondary = PocketIndigoLight,
        onSecondary = Color(0xFF0A0F2E),
        secondaryContainer = Color(0xFF1B1F3B),
        onSecondaryContainer = PocketIndigoLight,
    )
