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
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** 青蓝，主操作色。 */
val pocketCyan = Color(0xFF4DD0E1)
val PocketCyanContainer = Color(0xFF004E57)
val OnPocketCyanContainer = Color(0xFFB4E8F0)

/**
 * 品牌图标配色：深色界面浅底深图形、浅色界面黑底浅图形，两套互为反色。
 * 图标是固定品牌素材、不参与动态取色，故不入 colorScheme；取值与官网 logo-inverse.svg / logo.svg 一致。
 */
data class PocketLogoColors(
    val tile: Color,
    val glyph: Color,
    val wordmark: Color,
)

/** 浅底深图形版（用于暗色界面），对应官网 logo-inverse.svg。 */
val PocketLogoLightTile =
    PocketLogoColors(
        tile = Color(0xFFF4FAFB),
        glyph = Color(0xFF0A0B0C),
        wordmark = Color(0xFF00666E),
    )

/** 黑底浅图形版（用于浅色界面），对应官网 logo.svg。 */
val PocketLogoDarkTile =
    PocketLogoColors(
        tile = Color(0xFF000000),
        glyph = Color(0xFFFFFFFF),
        wordmark = pocketCyan,
    )

/** 按界面解析后的深浅取品牌图标配色（反色）。 */
fun pocketLogoColors(dark: Boolean): PocketLogoColors = if (dark) PocketLogoLightTile else PocketLogoDarkTile

/** 深色板中性角色；窗口/闪屏底色在 res/values(-night)/colors.xml 按深浅另配（浅色 #F4FAFB、深色 #000000）。 */
val PocketBackground = Color(0xFF000000)
val PocketSurface = Color(0xFF1C1B1F)
val PocketSurfaceContainer = Color(0xFF211F26)
val PocketSurfaceContainerHigh = Color(0xFF2B2930)

/** 比卡片更低一层：日志/代码等内嵌只读区用它，避免与页面卡片同色。 */
val PocketSurfaceContainerLow = Color(0xFF17161A)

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

/** 浅色语义警告色：琥珀加深，保证浅色表面上的可读性。 */
val PocketWarningLight = Color(0xFF7E5700)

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
        surfaceContainerLow = PocketSurfaceContainerLow,
        surfaceContainerHigh = PocketSurfaceContainerHigh,
        surfaceContainerHighest = PocketSurfaceContainerHigh,
        outline = PocketOutlineHigh,
        outlineVariant = PocketOutlineVariant,
        error = PocketError,
        errorContainer = Color(0xFF8C1D18),
        onErrorContainer = Color(0xFFF9DEDC),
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

/** 浅色品牌色板；由品牌青蓝（hue≈187°）按 M3 色调规则推导，槽位与 [PocketDarkColors] 一一对应。 */
val PocketLightColors =
    lightColorScheme(
        primary = Color(0xFF00666E),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFF9CF1F7),
        onPrimaryContainer = Color(0xFF002023),
        background = Color(0xFFF4FAFB),
        onBackground = Color(0xFF161D1E),
        surface = Color(0xFFF4FAFB),
        onSurface = Color(0xFF161D1E),
        surfaceVariant = Color(0xFFDAE4E5),
        onSurfaceVariant = Color(0xFF3F4849),
        surfaceContainer = Color(0xFFE9EFEF),
        surfaceContainerLow = Color(0xFFEEF4F5),
        surfaceContainerHigh = Color(0xFFE3E9EA),
        surfaceContainerHighest = Color(0xFFE3E9EA),
        outline = Color(0xFF6F797A),
        outlineVariant = Color(0xFFBFC8C9),
        error = Color(0xFFBA1A1A),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        onError = Color(0xFFFFFFFF),
        tertiary = Color(0xFF38693C),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFBCF0BB),
        onTertiaryContainer = Color(0xFF002205),
        secondary = Color(0xFF44549F),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFDCE1FF),
        onSecondaryContainer = Color(0xFF001159),
    )
