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
package cn.qqtheme.pocketenv.shared.model

import java.util.Locale

/** 应用界面语言：跟随系统 / 中文 / English。持久化到 DataStore（键 `app_language`）。 */
enum class AppLanguage(
    val locale: Locale?,
) {
    SYSTEM(null),
    ZH(Locale.SIMPLIFIED_CHINESE),
    EN(Locale.ENGLISH),
    ;

    companion object {
        /**
         * 偏好镜像约定（shared 层所有方）：语言选择写 SharedPreferences 供
         * attachBaseContext 同步读（DataStore 异步），读取方为 shared/util 的 LocaleOverride。
         */
        const val MIRROR_SP = "language"
        const val MIRROR_KEY = "language"

        /** 按持久化名称解析；缺失或非法值回退跟随系统，不抛异常。 */
        fun fromName(name: String?): AppLanguage = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}
