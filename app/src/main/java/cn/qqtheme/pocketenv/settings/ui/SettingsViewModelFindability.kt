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

/** 写入环境/智能页的页内搜索关键词；空串表示未搜索。 */
internal fun SettingsViewModel.setToolQuery(query: String) {
    ui.toolQuery = query
}

/** 展开/折叠环境/智能页的分区；key 为分区 titleKey。 */
internal fun SettingsViewModel.toggleSection(key: String) {
    ui.expandedSections =
        if (key in ui.expandedSections) {
            ui.expandedSections - key
        } else {
            ui.expandedSections + key
        }
}

/** 展开指定分区（深链进入时使用）。 */
internal fun SettingsViewModel.expandSection(key: String) {
    ui.expandedSections = ui.expandedSections + key
}

/** 离开设置页时清空页内搜索与折叠状态，下次进入回到全收起首屏。 */
internal fun SettingsViewModel.clearFindability() {
    ui.toolQuery = ""
    ui.expandedSections = emptySet()
    ui.expandedVersionGroups = emptySet()
}
