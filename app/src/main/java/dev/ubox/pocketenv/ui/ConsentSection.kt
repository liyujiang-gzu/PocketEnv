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

/**
 * 隐私政策与用户协议的同意状态与正文读取。
 *
 * <p>同意状态存私有 SharedPreferences("privacy")，键 privacy_consent_v1；
 * 正文随 APK 打包在 assets/privacy/ 下，离线可读。供首次启动
 * （ProjectActivity）与设置页「关于」入口（SettingsActivity）共用。
 */
object ConsentSection {
    private const val PREFS = "privacy"
    private const val KEY_CONSENT = "privacy_consent_v1"
    private const val PRIVACY_ASSET = "privacy/privacy.md"
    private const val AGREEMENT_ASSET = "privacy/agreement.md"

    /** 是否已同意隐私政策与用户协议。 */
    @JvmStatic
    fun consentGranted(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_CONSENT, false)

    /** 写入同意状态。 */
    @JvmStatic
    fun setConsentGranted(
        context: Context,
        granted: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CONSENT, granted)
            .apply()
    }

    /** 是否需要弹出首次启动同意弹窗（未同意时需要）。 */
    @JvmStatic
    fun needsConsent(context: Context): Boolean = !consentGranted(context)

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
