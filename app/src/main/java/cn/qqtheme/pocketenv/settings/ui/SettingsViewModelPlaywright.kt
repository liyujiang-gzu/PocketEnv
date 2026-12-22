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
package cn.qqtheme.pocketenv.settings.ui

import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.launch

// Playwright 浏览器配置：上次下载组合的恢复与记录（配置菜单勾选用）。按域拆自 SettingsViewModel（扩展函数）。

/** 恢复 Playwright 上次下载的浏览器组合（进入设置页时恢复勾选）。 */
fun SettingsViewModel.restorePlaywrightChoice() {
    viewModelScope.launch {
        ui.playwrightBrowserChoice = Prefs(context).playwrightBrowserChoice()
    }
}

/** 记录 Playwright 上次下载的浏览器组合：会话内勾选 + 持久化。 */
fun SettingsViewModel.rememberPlaywrightChoice(key: String) {
    ui.playwrightBrowserChoice = key
    viewModelScope.launch { Prefs(context).putPlaywrightBrowserChoice(key) }
}
