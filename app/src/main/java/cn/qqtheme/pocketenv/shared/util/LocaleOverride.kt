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

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import cn.qqtheme.pocketenv.shared.model.AppLanguage
import java.util.Locale

/**
 * 界面语言覆盖：偏好镜像存 SharedPreferences（同步可读），在 Application / Activity
 * [android.app.Activity.attachBaseContext] 时按应用内选择覆盖 locale，让 `values-en`
 * 等资源按用户选择解析；运行时切换后更新 Application 资源配置并重建 Activity 立即生效。
 *
 * <p>跟随系统（[AppLanguage.SYSTEM]）或镜像缺失时不覆盖，行为与系统默认一致。
 * 镜像写入点见 [Prefs.putLanguage] 与 [Prefs.mirrorLanguageToSp]。
 */
object LocaleOverride {
    /** 读取镜像中的语言选择；缺失或非法值视为跟随系统。 */
    fun mirroredLanguage(context: Context): AppLanguage {
        val name =
            context
                .getSharedPreferences(AppLanguage.MIRROR_SP, Context.MODE_PRIVATE)
                .getString(AppLanguage.MIRROR_KEY, null)
        return AppLanguage.fromName(name)
    }

    /** 基于镜像偏好生成 attachBaseContext 用的 base context；跟随系统时直接返回原 context。 */
    fun newBaseContext(base: Context): Context {
        val locale = mirroredLanguage(base).locale ?: return base
        return base.createConfigurationContext(configured(base.resources.configuration, locale))
    }

    /** 运行时切换：更新 Application 资源配置，使 applicationContext 读取的文案同步新语言。 */
    @Suppress("DEPRECATION")
    fun applyToApplication(
        application: Context,
        language: AppLanguage,
    ) {
        val config = Configuration(application.resources.configuration)
        val locale = language.locale
        if (locale != null) {
            config.setLocales(LocaleList(locale))
        } else {
            config.setLocales(Resources.getSystem().configuration.locales)
        }
        application.resources.updateConfiguration(config, application.resources.displayMetrics)
    }

    private fun configured(
        base: Configuration,
        locale: Locale,
    ): Configuration = Configuration(base).apply { setLocales(LocaleList(locale)) }
}
