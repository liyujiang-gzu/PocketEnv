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

import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.selects.select

/**
 * 全局瞬时反馈中枢：进程内唯一投递端。
 *
 * <p>任何层（ViewModel、Controller、Compose）都可直接投递，无需向宿主注入实例，
 * 因此不会出现「忘接线导致提示静默消失」；展示由根节点的 [SnackbarOverlay] 独占消费。
 *
 * <p>两条通道：普通消息排队，高优先级消息立即打断当前提示（排队中的消息仍按先来先到）。
 * 同一条消息正在展示时不重复入队；收起后再次投递会重新展示——否则重复操作就再也得不到反馈。
 */
object SnackbarManager {
    /** 全局唯一的展示状态，由 [SnackbarOverlay] 消费；外部只经 [show] 等方法投递。 */
    val snackbarHostState = SnackbarHostState()

    private val highPriorityChannel = Channel<SnackbarMessage>(Channel.BUFFERED)
    private val normalChannel = Channel<SnackbarMessage>(Channel.BUFFERED)

    /** 最近一次投递的提示，供单测断言（生产运行只读不依赖）。 */
    @Volatile
    internal var lastMessage: SnackbarMessage? = null

    /**
     * 投递一条提示。
     *
     * @param highPriority 立即打断当前提示并优先展示。
     */
    fun show(
        message: CharSequence,
        type: SnackbarType = SnackbarType.INFO,
        duration: SnackbarDuration = SnackbarDuration.MEDIUM,
        actionLabel: String? = null,
        onAction: Runnable? = null,
        highPriority: Boolean = false,
    ) {
        val snack =
            SnackbarMessage(
                message = message.toString(),
                type = type,
                duration = duration,
                actionLabel = actionLabel,
                onAction = onAction,
                highPriority = highPriority,
            )
        // 去重范围仅限「当前正在展示的同一条消息」：它收起后，用户再执行同一操作必须再次看到反馈，
        // 否则无法判断操作是否生效。不能拿 lastMessage 做跨次记忆。
        if (isShowing(snack)) return
        lastMessage = snack
        if (highPriority) {
            snackbarHostState.currentSnackbarData?.dismiss()
            highPriorityChannel.trySend(snack)
        } else {
            normalChannel.trySend(snack)
        }
    }

    /** 同一条消息是否正停留在屏幕上（去重只认这一条，不做跨次记忆）。 */
    private fun isShowing(snack: SnackbarMessage): Boolean = snackbarHostState.currentSnackbarData?.visuals?.message == snack.message

    /** 操作成功（短）。 */
    fun success(
        message: CharSequence,
        actionLabel: String? = null,
        onAction: Runnable? = null,
        duration: SnackbarDuration = SnackbarDuration.SHORT,
    ) {
        show(message, SnackbarType.SUCCESS, duration, actionLabel, onAction)
    }

    /** 操作失败（长，含原因需阅读）。 */
    fun error(
        message: CharSequence,
        actionLabel: String? = null,
        onAction: Runnable? = null,
        duration: SnackbarDuration = SnackbarDuration.LONG,
    ) {
        show(message, SnackbarType.ERROR, duration, actionLabel, onAction)
    }

    /** 前置条件不满足、需要用户处理（中）。 */
    fun warning(
        message: CharSequence,
        duration: SnackbarDuration = SnackbarDuration.MEDIUM,
    ) {
        show(message, SnackbarType.WARNING, duration)
    }

    /** 中性信息（中）。 */
    fun info(
        message: CharSequence,
        duration: SnackbarDuration = SnackbarDuration.MEDIUM,
    ) {
        show(message, SnackbarType.INFO, duration)
    }

    /** 收起正在展示的提示。 */
    fun dismissCurrent() {
        snackbarHostState.currentSnackbarData?.dismiss()
    }

    /** 丢弃排队中的提示并重置去重记忆（重启/退出前清场、单测隔离用）。 */
    fun clearQueue() {
        while (highPriorityChannel.tryReceive().isSuccess) {
            // 丢弃
        }
        while (normalChannel.tryReceive().isSuccess) {
            // 丢弃
        }
        lastMessage = null
    }

    /** 取下一条待展示提示：高优先级通道优先。仅供 [SnackbarOverlay] 消费。 */
    internal suspend fun next(): SnackbarMessage {
        highPriorityChannel.tryReceive().getOrNull()?.let { return it }
        return select {
            highPriorityChannel.onReceive { it }
            normalChannel.onReceive { it }
        }
    }
}
