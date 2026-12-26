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

import cn.qqtheme.pocketenv.shared.model.Toolbox

/** 智能页分区 key 集合：用于判断分区归属页，保证手风琴只在同页内互斥。 */
private val SMART_SECTION_KEYS: Set<String> =
    Toolbox.AGENT_SECTIONS.map { it.titleKey() }.toSet() +
        setOf(SKILLS_SECTION_KEY, Toolbox.MCP_SECTION.titleKey())

/** 写入环境/智能页的页内搜索关键词；空串表示未搜索。 */
internal fun SettingsViewModel.setToolQuery(query: String) {
    ui.toolQuery = query
}

/** 展开/折叠环境/智能页的分区；key 为分区 titleKey。 */
internal fun SettingsViewModel.toggleSection(key: String) {
    val current = ui.expandedSections
    ui.expandedSections =
        if (key in current) {
            current - key
        } else {
            current - samePageSections(current, key) + key
        }
}

/** 展开指定分区（深链进入时使用）。 */
internal fun SettingsViewModel.expandSection(key: String) {
    val current = ui.expandedSections
    ui.expandedSections = current - samePageSections(current, key) + key
}

/** 离开设置页时清空页内搜索与折叠状态，下次进入回到全收起首屏。 */
internal fun SettingsViewModel.clearFindability() {
    ui.toolQuery = ""
    ui.expandedSections = emptySet()
    ui.expandedVersionGroups = emptySet()
}

/** 同页其他已展开分区：环境页与智能页各自最多保留一个展开分区。 */
private fun samePageSections(
    expanded: Set<String>,
    key: String,
): Set<String> {
    val smartPage = key in SMART_SECTION_KEYS
    return expanded.filterTo(mutableSetOf()) { it != key && (it in SMART_SECTION_KEYS) == smartPage }
}
