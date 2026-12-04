package dev.ubox.pocketenv.ui.compose.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/** Ubuntu 橙，主操作色。 */
val PocketOrange = Color(0xFFE95420)
val PocketOrangeContainer = Color(0xFFFFDBC8)
val OnPocketOrangeContainer = Color(0xFF341200)

/** 与 res/values/colors.xml 的 m3_* 令牌保持一致。 */
val PocketBackground = Color(0xFF000000)
val PocketSurface = Color(0xFF1C1B1F)
val PocketSurfaceContainer = Color(0xFF211F26)
val PocketSurfaceContainerHigh = Color(0xFF2B2930)
val PocketOnSurface = Color(0xFFE6E1E5)
val PocketOnSurfaceVariant = Color(0xFFCAC4D0)
val PocketOutline = Color(0xFF49454F)
val PocketOutlineVariant = Color(0xFF49454F)
/** 成功态绿色，预留给后续 Toast/Snackbar 等成功反馈使用。 */
val PocketOk = Color(0xFF81C784)
val PocketError = Color(0xFFF2B8B5)
val PocketOnError = Color(0xFF601410)

/** 增强对比度的主色深色版本，用于确保按钮文字可读性 */
val PocketOrangeDark = Color(0xFFB83800)
val OnPocketOrangeDark = Color(0xFFFFFFFF)

/** 增强对比度的边框颜色，确保UI组件边框清晰可见 */
val PocketOutlineHigh = Color(0xFF7A737C)

/** 深色-only 品牌色板；Android 12+ 若开启动态色会被壁纸色覆盖。 */
val PocketDarkColors = darkColorScheme(
    primary = PocketOrange,
    onPrimary = Color.White,
    primaryContainer = PocketOrangeContainer,
    onPrimaryContainer = OnPocketOrangeContainer,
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
    onTertiary = Color.White,
    tertiaryContainer = PocketOk.copy(alpha = 0.12f),
    onTertiaryContainer = PocketOk,
)
