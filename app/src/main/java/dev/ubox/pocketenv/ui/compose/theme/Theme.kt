package dev.ubox.pocketenv.ui.compose.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * 应用主题：深色-only；Android 12+ 默认跟随系统动态色，低版本回退品牌色板。
 * 测试与需要固定品牌的场景传 useDynamicColor = false。
 */
@Composable
fun PocketEnvTheme(
    useDynamicColor: Boolean = true,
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