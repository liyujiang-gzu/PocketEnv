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

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import kotlin.math.abs

/** 侧边栏抽屉的页签：会话列表与 Git 源码管理共用同一抽屉面板。 */
enum class SideDrawerTab { SESSIONS, GIT }

/**
 * 侧边栏统一抽屉：顶部页签（会话列表 / Git 源码管理）+ 关闭按钮，下方为当前页签内容。
 *
 * @param selectedTab 当前选中的页签
 * @param onSelectTab 点击页签切换
 * @param onClose 点击关闭按钮
 * @param sessions 会话列表页签内容
 * @param git Git 源码管理页签内容
 */
@Composable
fun SideDrawerContent(
    selectedTab: SideDrawerTab,
    onSelectTab: (SideDrawerTab) -> Unit,
    onClose: () -> Unit,
    sessions: @Composable () -> Unit,
    git: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab.ordinal,
                modifier = Modifier.weight(1f),
                containerColor = Color.Transparent,
            ) {
                Tab(
                    selected = selectedTab == SideDrawerTab.SESSIONS,
                    onClick = { onSelectTab(SideDrawerTab.SESSIONS) },
                    text = {
                        Text(
                            text = stringResource(R.string.terminal_drawer_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    modifier = Modifier.testTag(TestTags.DRAWER_TAB_SESSIONS),
                )
                Tab(
                    selected = selectedTab == SideDrawerTab.GIT,
                    onClick = { onSelectTab(SideDrawerTab.GIT) },
                    text = {
                        Text(
                            text = stringResource(R.string.terminal_menu_git),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    modifier = Modifier.testTag(TestTags.DRAWER_TAB_GIT),
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag(TestTags.TERMINAL_DRAWER_CLOSE),
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.terminal_drawer_close),
                )
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (selectedTab) {
                SideDrawerTab.SESSIONS -> sessions()
                SideDrawerTab.GIT -> git()
            }
        }
    }
}

/**
 * 只识别水平侧滑的抽屉手势：纵向或明显斜向的滑动交给内容处理，避免误触抽屉。
 * 在 Initial 阶段判断，能在终端视图消费事件前决定是否接管。
 */
fun Modifier.drawerSwipe(
    open: Boolean,
    onToggle: () -> Unit,
): Modifier =
    pointerInput(open) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var totalX = 0f
            var totalY = 0f
            var horizontal = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                totalX = change.position.x - down.position.x
                totalY = change.position.y - down.position.y
                if (!horizontal) {
                    // 纵向或斜向先越界：放弃本次手势，不拦截内容滚动/选择。
                    if (abs(totalY) > slop && abs(totalY) >= abs(totalX)) break
                    if (abs(totalX) > slop) {
                        if (abs(totalX) <= abs(totalY) * 1.5f) break
                        horizontal = true
                    }
                }
                if (horizontal) change.consume()
            }
            if (horizontal && abs(totalX) > slop) {
                if (open) {
                    if (totalX < 0) onToggle()
                } else if (totalX > 0) {
                    onToggle()
                }
            }
        }
    }
