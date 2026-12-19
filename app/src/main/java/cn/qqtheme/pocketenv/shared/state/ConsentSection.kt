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
package cn.qqtheme.pocketenv.shared.state

import android.content.Context
import cn.qqtheme.pocketenv.shared.util.Prefs

/**
 * 隐私政策与用户服务协议的同意状态与内置页面地址。
 *
 * <p>同意状态存 DataStore（[Prefs]），键 [Prefs.consentGranted]；
 * 正文为官网页面（[PRIVACY_URL] / [AGREEMENT_URL]），由 WebPageScreen 在 App 内加载，
 * APK 不再内置 `assets/privacy/`。供首次启动
 * （MainActivity/ProjectController）与设置页「关于」入口（SettingsController）共用。
 *
 * <p>同意状态被 ProjectController 多处同步读取（是否弹窗、Git 检测保护），
 * ContentProvider/ViewModel 无法 suspend，故用内存缓存 [cached]；
 * 启动时从 DataStore 加载，写入时同步更新。加载前缓存为 [DEFAULT]。
 */
object ConsentSection {
    /** 隐私政策官网页面（App 内加载）。`?app=1` 为纯净阅读标记：WebPageScreen 据此不显示浏览器导航，站点据此隐藏顶部导航。 */
    const val PRIVACY_URL = "https://pocketenv.qqtheme.cn/privacy.html?app=1"

    /** 用户服务协议官网页面（App 内加载）。`?app=1` 为纯净阅读标记，与站点约定一致。 */
    const val AGREEMENT_URL = "https://pocketenv.qqtheme.cn/agreement.html?app=1"

    /** 默认未同意（首次启动须弹窗）。 */
    const val DEFAULT = false

    @Volatile
    private var cached: Boolean = DEFAULT

    /** 启动时从 DataStore 加载同意状态到缓存。应在 Activity 早期调用。 */
    suspend fun load(context: Context) {
        val prefs = Prefs(context)
        cached = prefs.boolean(prefs.consentGranted)
    }

    /** 是否已同意隐私政策与用户服务协议。加载前返回 [DEFAULT]。 */
    @JvmStatic
    fun consentGranted(): Boolean = cached

    /** 写入同意状态到 DataStore 并同步更新缓存（调用方需在协程中执行）。 */
    suspend fun setConsentGranted(
        context: Context,
        granted: Boolean,
    ) {
        cached = granted
        val prefs = Prefs(context)
        prefs.putBoolean(prefs.consentGranted, granted)
    }

    /** 是否需要弹出首次启动同意弹窗（未同意时需要）。 */
    @JvmStatic
    fun needsConsent(): Boolean = !consentGranted()
}
