package dev.ubox.pocketenv.ui.compose.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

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
fun PocketEnvTheme(
    useDynamicColor: Boolean = false, // 默认关闭动态色，保证品牌色一致性
    content: @Composable () -> Unit,
) {
  val context = LocalContext.current
  val scheme = if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    dynamicDarkColorScheme(context)
  } else {
    PocketDarkColors
  }
  MaterialTheme(colorScheme = scheme, typography = PocketTypography, content = content)
}
