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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.NoScrollablePolicy
import cn.qqtheme.pocketenv.shared.ui.components.ScrollShortcutTags

/** 弹窗展开高度上限：窗口高的 80%，到顶即锚点尽头拉不动，避免过度遮挡上下文。 */
private const val SHEET_MAX_HEIGHT_RATIO = 0.80f

/**
 * M3 默认拖动把手的总高度：4dp 圆条 + 上下各 22dp padding（material3 1.4.0 内部值）。
 * 用于从内容高度上限中扣减，使「把手 + 内容」恰好不超过 [SHEET_MAX_HEIGHT_RATIO]；
 * 若后续 M3 版本调整把手尺寸，仅影响顶部空隙比例，底对齐行为不变。
 */
internal val DRAG_HANDLE_HEIGHT = 48.dp

/**
 * 可复用半屏底部弹窗：M3 [ModalBottomSheet] 封装，原生两档——初始约半屏，
 * 上拉最大 [SHEET_MAX_HEIGHT_RATIO] 窗口高（到顶拉不动），下拽（或点遮罩、系统返回）关闭；
 * 无文字关闭按钮。弹窗**底对齐**：拉到顶底端贴屏幕底（内容经 [WindowInsets.navigationBars]
 * 避让系统导航栏），高度不足 80% 的空隙全部留在顶部。
 * 长内容请由调用方在 [content] 内自带滚动。
 *
 * [dismissEnabled] 为 false 时（如输出弹窗执行中）同时拒绝下滑收起、遮罩点击与返回键：
 * M3 的关闭路径是先把 sheet 动画到 Hidden 再回调 [onDismissRequest]，仅拦截回调会让
 * 弹窗「视觉消失」而任务仍在执行，「停止」入口随之不可达，故必须从锚点层拒绝 Hidden
 * （遮罩点击另由属性层禁用）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheetDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** false：禁用下滑/遮罩/返回三条关闭路径（busy 中的输出弹窗用）。 */
    dismissEnabled: Boolean = true,
    /** 行尾动作位（如输出弹窗执行中的「停止」）；无动作时该行高度为 0。 */
    actions: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    // 窗口容器尺寸替代 Configuration.screenHeightDp：后者按 target SDK 有 insets 差异且取整失真（lint: ConfigurationScreenWidthHeight）
    val windowHeightDp =
        with(LocalDensity.current) {
            LocalWindowInfo.current.containerSize.height
                .toDp()
        }
    val sheetState =
        rememberModalBottomSheetState(
            skipPartiallyExpanded = false,
            confirmValueChange = { dismissEnabled || it != SheetValue.Hidden },
        )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // 弃用 M3 默认 safeDrawing(Top+Bottom) insets：它会把状态栏/导航栏高度计入 sheet 高度，
        // 真机上导致拉满逼近全屏；导航栏避让改由下方内容层精确控制
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        // 返回键始终交给 M3 回调：M3 1.4.0 在对话框构造时就把 shouldDismissOnBackPress
        // 固化进返回回调，busy 期间设为 false 后即使状态解除也无法恢复；busy 禁关改由
        // sheetState 的 confirmValueChange 拒绝 Hidden 兜住，返回键同样走该拦截。
        properties =
            ModalBottomSheetProperties(
                shouldDismissOnBackPress = true,
                shouldDismissOnClickOutside = dismissEnabled,
            ),
        // 注意：不可在此处用 heightIn 夹 sheet 本体——user modifier 在 M3 内部 modifier 之前，
        // 会把传给 M3 的 constraints.maxHeight（即它计算锚点用的 fullHeight）一并夹小，
        // sheet 恰好填满「假窗口」导致 Expanded 锚点=0、顶端贴屏顶（底对齐失效）。
        // 限高改由下方内容层精确控制。
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = windowHeightDp * SHEET_MAX_HEIGHT_RATIO - DRAG_HANDLE_HEIGHT)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .testTag(TestTags.BOTTOM_SHEET_CONTENT)
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions()
            }
            // fill=false：80% 是上限不是定高，短内容按内容自然高 wrap
            Box(Modifier.weight(1f, fill = false)) {
                content()
                ScrollShortcutsButtons(
                    modifier = Modifier.align(Alignment.BottomEnd),
                    backgroundColor = MaterialTheme.colorScheme.surface.copy(alpha = BUTTON_ALPHA),
                    tags = ScrollShortcutTags(TestTags.SHEET_SCROLL_TOP, TestTags.SHEET_SCROLL_BOTTOM),
                    noScrollablePolicy = NoScrollablePolicy.HIDE,
                )
            }
        }
    }
}
