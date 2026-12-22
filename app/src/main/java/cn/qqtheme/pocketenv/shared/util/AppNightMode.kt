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
package cn.qqtheme.pocketenv.shared.util

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import cn.qqtheme.pocketenv.shared.model.ThemeMode

/**
 * 把应用主题偏好同步给系统（API 31+）：让系统启动窗口/闪屏按应用选择而非系统深浅解析，
 * 并持久化到系统侧，下次冷启动生效。跟随系统（[ThemeMode.SYSTEM]）交还系统决定。
 */
fun applyApplicationNightMode(
    context: Context,
    mode: ThemeMode,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val manager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager ?: return
    val nightMode =
        when (mode) {
            ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
            ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
            // 服务端对 AUTO/CUSTOM 映射为 UI_MODE_NIGHT_UNDEFINED，即跟随系统配置
            ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
        }
    manager.setApplicationNightMode(nightMode)
}

/** 从偏好镜像值同步系统夜间模式；缺失或非法值不动作。 */
fun syncApplicationNightMode(
    context: Context,
    persisted: String?,
) {
    val mode =
        when (persisted) {
            ThemeMode.DARK.name -> ThemeMode.DARK
            ThemeMode.LIGHT.name -> ThemeMode.LIGHT
            ThemeMode.SYSTEM.name -> ThemeMode.SYSTEM
            else -> return
        }
    applyApplicationNightMode(context, mode)
}
