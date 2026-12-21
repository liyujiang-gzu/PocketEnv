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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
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

/** 弹窗展开高度上限：屏高的 85%，避免全屏遮挡上下文。 */
private const val SHEET_MAX_HEIGHT_RATIO = 0.85f

/** 弹窗内滚动捷径按钮的背景不透明度：半透明可透出下方内容。 */
private const val SHEET_BUTTON_ALPHA = 0.7f

/**
 * 可复用半屏底部弹窗：M3 [ModalBottomSheet] 封装，原生两档——初始约半屏、上拉近全屏，
 * 下拽（或点遮罩、系统返回）关闭；无文字关闭按钮。
 * 长内容请由调用方在 [content] 内自带滚动。
 *
 * [dismissEnabled] 为 false 时（如输出弹窗执行中）同时拒绝下滑收起、遮罩点击与返回键：
 * M3 的关闭路径是先把 sheet 动画到 Hidden 再回调 [onDismissRequest]，仅拦截回调会让
 * 弹窗「视觉消失」而任务仍在执行，「停止」入口随之不可达，故必须从锚点与属性层禁关。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheetDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** false：禁用下滑/遮罩/返回三条关闭路径（busy 中的输出弹窗用）。 */
    dismissEnabled: Boolean = true,
    /** 标题行行尾的动作位（如输出弹窗执行中的「停止」）。 */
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
        properties =
            if (dismissEnabled) {
                ModalBottomSheetProperties()
            } else {
                ModalBottomSheetProperties(shouldDismissOnBackPress = false, shouldDismissOnClickOutside = false)
            },
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = windowHeightDp * SHEET_MAX_HEIGHT_RATIO)
                    .testTag(TestTags.BOTTOM_SHEET_CONTENT)
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                actions()
            }
            // fill=false：85% 是上限不是定高，短内容按内容自然高 wrap
            Box(Modifier.weight(1f, fill = false)) {
                content()
                ScrollShortcutsButtons(
                    modifier = Modifier.align(Alignment.BottomEnd),
                    backgroundColor = MaterialTheme.colorScheme.surface.copy(alpha = SHEET_BUTTON_ALPHA),
                    tags = ScrollShortcutTags(TestTags.SHEET_SCROLL_TOP, TestTags.SHEET_SCROLL_BOTTOM),
                    noScrollablePolicy = NoScrollablePolicy.HIDE,
                )
            }
        }
    }
}
