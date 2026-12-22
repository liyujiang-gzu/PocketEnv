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

/** 应用主题模式：跟随系统 / 明亮 / 暗夜。持久化到 DataStore（键 `theme_mode`）。 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    ;

    companion object {
        /**
         * 偏好镜像约定（shared 层所有方）：深浅选择写 SharedPreferences 供
         * attachBaseContext 同步读（DataStore 异步，闪屏资源在其加载前解析），
         * 读取方为 system/host 的 ThemeOverride。
         */
        const val MIRROR_SP = "theme"
        const val MIRROR_KEY = "theme_mode"
    }
}
