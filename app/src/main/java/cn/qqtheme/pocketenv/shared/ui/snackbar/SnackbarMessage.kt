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
package cn.qqtheme.pocketenv.shared.ui.snackbar

/** 提示语义：决定图标与配色。 */
enum class SnackbarType {
    INFO,
    SUCCESS,
    WARNING,
    ERROR,

    /** 等待模式：显示转圈，不自动消失、不可手动关闭，只能由代码收起。 */
    LOADING,
}

/**
 * 停留时长三档。
 *
 * <p>Material 3 只有 Short/Long、没有 Medium，故 [SnackbarOverlay] 统一用
 * Indefinite 展示，并按这里的毫秒数倒计时主动关闭。
 */
enum class SnackbarDuration(
    val millis: Long,
) {
    /** 短：操作成功的确认，扫一眼即可。 */
    SHORT(4_000L),

    /** 中：需要读一句的提示（默认）。 */
    MEDIUM(7_000L),

    /** 长：失败原因等需要细看的内容。 */
    LONG(10_000L),
}

/**
 * 一条待展示的提示。
 *
 * @param actionLabel 操作按钮文案；为 null 时只展示文案。
 * @param onAction 用户点击 [actionLabel] 时执行；自动消失不触发。
 * @param highPriority 高优先级：立即打断当前提示并优先展示（用于必须作答的确认，如终端中断键）。
 */
data class SnackbarMessage(
    val message: String,
    val type: SnackbarType = SnackbarType.INFO,
    val duration: SnackbarDuration = SnackbarDuration.MEDIUM,
    val actionLabel: String? = null,
    val onAction: Runnable? = null,
    val highPriority: Boolean = false,
)
