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
import cn.qqtheme.pocketenv.shared.model.DEFAULT_PLAYWRIGHT_DEVICE
import cn.qqtheme.pocketenv.shared.model.PLAYWRIGHT_DEVICES
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.launch

// Playwright 浏览器配置：上次选择浏览器与设备的恢复与记录。按域拆自 SettingsViewModel（扩展函数）。

/** 恢复 Playwright 上次选择的浏览器与设备（进入设置页时恢复弹窗默认项）。 */
fun SettingsViewModel.restorePlaywrightChoice() {
    viewModelScope.launch {
        val prefs = Prefs(context)
        ui.playwrightBrowserChoice = prefs.playwrightBrowserChoice()
        ui.playwrightDeviceChoice =
            prefs
                .playwrightDeviceChoice()
                .takeIf { it in PLAYWRIGHT_DEVICES }
                ?: DEFAULT_PLAYWRIGHT_DEVICE
    }
}

/** 记录 Playwright 上次选择的浏览器与设备：会话内状态 + 持久化。 */
fun SettingsViewModel.rememberPlaywrightChoice(
    browser: String,
    device: String,
) {
    ui.playwrightBrowserChoice = browser
    ui.playwrightDeviceChoice = device
    viewModelScope.launch {
        val prefs = Prefs(context)
        prefs.putPlaywrightBrowserChoice(browser)
        prefs.putPlaywrightDeviceChoice(device)
    }
}
