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
package dev.ubox.pocketenv.ui

import android.content.Context
import dev.ubox.pocketenv.util.Prefs

/**
 * 隐私政策与用户协议的同意状态与正文读取。
 *
 * <p>同意状态存 DataStore（[Prefs]），键 [Prefs.consentGranted]；
 * 正文随 APK 打包在 assets/privacy/ 下，离线可读。供首次启动
 * （ProjectActivity）与设置页「关于」入口（SettingsActivity）共用。
 *
 * <p>同意状态被 ProjectActivity 多处同步读取（是否弹窗、Git 检测保护），
 * ContentProvider/ViewModel 无法 suspend，故用内存缓存 [cached]；
 * 启动时从 DataStore 加载，写入时同步更新。加载前缓存为 [DEFAULT]。
 */
object ConsentSection {
    private const val PRIVACY_ASSET = "privacy/privacy.md"
    private const val AGREEMENT_ASSET = "privacy/agreement.md"

    /** 默认未同意（首次启动须弹窗）。 */
    const val DEFAULT = false

    @Volatile
    private var cached: Boolean = DEFAULT

    /** 启动时从 DataStore 加载同意状态到缓存。应在 Activity 早期调用。 */
    suspend fun load(context: Context) {
        val prefs = Prefs(context)
        cached = prefs.boolean(prefs.consentGranted)
    }

    /** 是否已同意隐私政策与用户协议。加载前返回 [DEFAULT]。 */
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

    /** 隐私政策正文；读取失败返回带错误信息的提示文本。 */
    @JvmStatic
    fun privacyBody(context: Context): String = readAssetOr(context, PRIVACY_ASSET, "隐私政策")

    /** 用户协议正文；读取失败返回带错误信息的提示文本。 */
    @JvmStatic
    fun agreementBody(context: Context): String = readAssetOr(context, AGREEMENT_ASSET, "用户协议")

    private fun readAssetOr(
        context: Context,
        path: String,
        label: String,
    ): String =
        try {
            context.assets
                .open(path)
                .bufferedReader()
                .use { it.readText() }
        } catch (error: Exception) {
            "无法加载$label：${error.message ?: error.toString()}"
        }
}
