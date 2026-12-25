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

/**
 * 页内搜索的卡片行：UI 层按当前语言解析文字后填入，纯函数只做匹配。
 *
 * <p>[key] 是卡片稳定标识（工具 id / 版本分组 titleKey / 技能包 id），渲染与折叠记忆都靠它。
 */
internal data class FilterCard(
    val key: String,
    val title: String,
    val summary: String = "",
    /** 额外可匹配词：工具 id、版本组成员 id、技能包目录名等。 */
    val matchKeys: List<String> = emptyList(),
)

/** 设置页页内搜索匹配：条目名 / 简介 / 分区名 / 额外 id，大小写不敏感。 */
internal object SettingsFilter {
    fun matches(
        query: String,
        card: FilterCard,
        sectionTitle: String,
    ): Boolean {
        val keyword = query.trim()
        if (keyword.isEmpty()) return true
        val fields = listOf(card.title, card.summary, sectionTitle) + card.matchKeys
        return fields.any { it.contains(keyword, ignoreCase = true) }
    }
}
