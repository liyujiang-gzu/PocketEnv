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
package cn.qqtheme.pocketenv.system.host

import android.content.Context
import android.content.res.Configuration
import cn.qqtheme.pocketenv.shared.model.ThemeMode

/**
 * 闪屏主题偏好覆盖：应用内的深浅选择存于 DataStore（异步），而闪屏/窗口背景资源在
 * [android.app.Activity.attachBaseContext] 时就按 configuration 解析——此时 DataStore
 * 未必加载完，资源只能取到系统深浅。这里把偏好镜像到 SharedPreferences（同步可读），
 * attach 时覆盖 `uiMode`，让 `values-night` / `drawable-night` 按用户选择解析。
 *
 * <p>跟随系统（[ThemeMode.SYSTEM]）或镜像缺失时不覆盖，行为与未引入本机制前一致。
 * 镜像的写入点见 [Prefs.putThemeMode]（切换即时写）与 restorePersistedTheme（老用户
 * 首次加载后回填，从下次启动起生效）。
 *
 * <p>Android 12+ 的系统启动窗口在进程创建前由系统按应用级夜间模式绘制，
 * 另由 [applyApplicationNightMode] 把偏好同步给 [android.app.UiModeManager] 持久化，
 * 使下一轮冷启动的系统闪屏同样符合应用内选择。
 */
object ThemeOverride {
    /**
     * 返回应覆盖的夜间模式位（[Configuration.UI_MODE_NIGHT_YES]/[_NO]）；
     * 跟随系统或镜像缺失/非法时返回 null 表示不覆盖。
     */
    internal fun nightMaskFor(persisted: String?): Int? =
        when (persisted) {
            ThemeMode.DARK.name -> Configuration.UI_MODE_NIGHT_YES
            ThemeMode.LIGHT.name -> Configuration.UI_MODE_NIGHT_NO
            else -> null
        }

    /** 基于镜像偏好生成 attachBaseContext 用的 base context。 */
    fun newBaseContext(base: Context): Context {
        val persisted =
            base
                .getSharedPreferences(ThemeMode.MIRROR_SP, Context.MODE_PRIVATE)
                .getString(ThemeMode.MIRROR_KEY, null)
        val mask = nightMaskFor(persisted) ?: return base
        val config = Configuration(base.resources.configuration)
        // 只改夜间位，保留 uiMode 其余字段（如 car/ui 类型）
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mask
        return base.createConfigurationContext(config)
    }
}
