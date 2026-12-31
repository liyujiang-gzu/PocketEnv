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
package cn.qqtheme.pocketenv.shared.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import cn.qqtheme.pocketenv.shared.state.Pro

/**
 * Pro 功能入口卡：右侧 PRO 徽标、整卡可点弹专业版引导（免费版占位，专业版能力入口）。
 *
 * <p>[feature] 为弹窗中的功能名，由调用方在组合期取好文案；[title]/[subtitle] 为卡片
 * 文案，缺省复用 [feature]。[badgeTag] 供测试定位，同页存在多枚徽标时传唯一值。
 * 收敛自 ToolCard proOnly、SystemTab GitHub 加速节点、AgenticTab 模型供应商卡与
 * 软著材料整理卡、SideDrawer 人工审查台五处同构实现，引导行为变化只需改这里。
 */
@Composable
fun ProEntryCard(
    feature: String,
    modifier: Modifier = Modifier,
    title: String = feature,
    subtitle: String? = null,
    subtitleBelow: Boolean = true,
    badgeTag: String = "settings_badge_pro",
    onDownload: () -> Unit,
) {
    val activated = Pro.isActivated()
    var showGuide by remember { mutableStateOf(false) }
    ItemCard(
        title = title,
        subtitle = subtitle,
        trailing =
            if (activated) {
                null
            } else {
                { ProBadge(Modifier.testTag(badgeTag)) }
            },
        subtitleBelow = subtitleBelow,
        modifier = modifier,
        onClick =
            if (activated) {
                null
            } else {
                { showGuide = true }
            },
    )
    if (showGuide && !activated) {
        ProGuideDialog(
            feature = feature,
            onDismiss = { showGuide = false },
            onDownload = {
                showGuide = false
                onDownload()
            },
        )
    }
}
