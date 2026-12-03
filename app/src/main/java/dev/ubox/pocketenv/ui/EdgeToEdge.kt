package dev.ubox.pocketenv.ui

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge

/**
 * 统一启用 edge-to-edge：应用只有深色主题，状态栏与导航栏一律透明，
 * 由页面内容绘制到系统栏区域；系统图标固定为浅色。
 */
fun ComponentActivity.enablePocketEdgeToEdge() {
  enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
  )
}
