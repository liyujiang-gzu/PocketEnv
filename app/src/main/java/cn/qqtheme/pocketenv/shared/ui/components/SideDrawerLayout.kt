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

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

/**
 * 统一侧抽屉外壳：抽屉状态、侧滑手势、遮罩点击与面板宽度收口在这里，
 * 项目台与终端页只提供各自的内容与回调。
 *
 * @param open 业务状态驱动的抽屉开合目标
 * @param onOpen 关闭态从左侧右滑时请求打开抽屉
 * @param onClose 打开态从面板左滑、点击遮罩或关闭入口时请求关闭抽屉
 * @param onDrawerChanged 抽屉物理开合状态变化时回写宿主状态
 * @param drawerContent 抽屉面板内容
 * @param scrimModifier 遮罩层附加修饰符（如测试标记）；不是根布局修饰符，故不命名为 modifier
 * @param overlay 抽屉之上的浮层（如弹窗）
 * @param content 主页面内容
 */
@Composable
@Suppress("ModifierParameter")
fun SideDrawerLayout(
    open: Boolean,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    onDrawerChanged: (Boolean) -> Unit,
    drawerContent: @Composable () -> Unit,
    scrimModifier: Modifier = Modifier,
    /** 内容层是否挂整屏侧滑手势：含横向滚动子组件（如终端快捷键行）的页面应置 false，自行在画布上挂 [drawerSwipe]。 */
    swipeEnabled: Boolean = true,
    overlay: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    // drawerState 为唯一真源：状态驱动 open/close 动画，返回键由官方抽屉重载处理
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    LaunchedEffect(open) {
        if (open) drawerState.open() else drawerState.close()
    }
    LaunchedEffect(drawerState) {
        // 丢弃新建抽屉的初始 false：它只是抽屉默认值而非用户关闭，否则返回本页会误关抽屉
        snapshotFlow { drawerState.isOpen }.drop(1).collectLatest { opened ->
            onDrawerChanged(opened)
        }
    }

    Box(Modifier.fillMaxSize()) {
        // 抽屉手势挂在包裹 ModalNavigationDrawer 的祖先 Box 上：抽屉打开时 scrim 与面板
        // 会覆盖内容层，挂在内容上收不到手势；作为祖先仍能在 Initial 阶段识别水平侧滑，
        // 从而支持「右滑打开、左滑关闭」。纵向/斜向/点击仍放行给内容与抽屉列表。
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    // 整屏层只管「右滑开」；打开态「左滑关」统一由 scrim 的 drawerSwipe 承接，
                    // 避免两层手势对同一左滑各关一次。
                    if (swipeEnabled) {
                        Modifier.drawerSwipe(open = false) { onOpen() }
                    } else {
                        Modifier
                    },
                ),
        ) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                // 打开态保留官方遮罩/返回关闭手势；关闭态由祖先 drawerSwipe 接管右滑打开
                gesturesEnabled = open,
                drawerContent = {
                    ModalDrawerSheet(drawerState = drawerState, modifier = Modifier.width(GitDrawerWidth)) {
                        drawerContent()
                    }
                },
            ) {
                content()
            }
            // 抽屉打开时覆盖面板外区域：点击即关闭；左滑关闭由 scrim 自带的 drawerSwipe 承接
            // （内容层未挂整屏手势的页面也保留该能力）。
            if (drawerState.isOpen) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(start = GitDrawerWidth)
                        .pointerInput(Unit) { detectTapGestures { onClose() } }
                        .drawerSwipe(drawerState.isOpen) { onClose() }
                        .then(scrimModifier),
                )
            }
        }
        overlay()
    }
}
