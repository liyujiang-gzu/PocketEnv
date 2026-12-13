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
package dev.ubox.pocketenv.system.host

import android.app.Activity
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.runtime.service.TerminalService
import dev.ubox.pocketenv.shared.state.DialogState

/**
 * 应用退出：项目启动页与终端页共用同一套确认弹窗与结束流程。
 * 弹窗统一走 Compose 的 [DialogState.Confirm]，由调用方设置到 ui 状态上。
 */
object AppExit {
    /** 不弹确认框直接退出应用（首次安装页「取消」使用）。 */
    @JvmStatic
    fun exitNow(activity: Activity) {
        kill(activity)
    }

    /**
     * 构造退出确认弹窗状态，调用方负责 `ui.setDialog(…)`。
     * 收敛文案与「确认后收尾」的编排，避免两个 Activity 各写一份。
     *
     * @param activity    当前 Activity，用于取文案
     * @param closeDialog 关闭弹窗的回调（Activity 各自的 ui.setDialog(null)）
     * @param service     终端页已绑定的服务；项目页未绑定传 null
     */
    @JvmStatic
    fun confirmState(
        activity: Activity,
        closeDialog: Runnable,
        service: TerminalService?,
    ): DialogState.Confirm =
        DialogState.Confirm(
            activity.getString(R.string.terminal_exit_title),
            activity.getString(R.string.terminal_exit_message),
            activity.getString(R.string.terminal_exit),
            true,
            activity.getString(R.string.dialog_cancel),
            closeDialog,
            Runnable {
                closeDialog.run()
                exit(activity, service)
            },
        )

    /** 结束服务并杀进程；由调用方先用 Compose 弹窗确认。 */
    @JvmStatic
    fun exit(
        activity: Activity,
        service: TerminalService?,
    ) {
        // 始终优先查同进程实例；参数 service 只作兜底（弹窗打开期间 service 可能已被 unbind）
        var target = TerminalService.instance()
        if (target == null) target = service
        if (target != null) {
            // onExit 在 service.exit() 末尾触发：先 finish 移除任务，再彻底结束进程
            target.setOnExit(Runnable { kill(activity) })
            target.exit()
        } else {
            kill(activity)
        }
    }

    /** 从最近任务移除并杀掉当前进程，确保 JVM/ART 真正退出、不留后台残留。退出与重启共用。 */
    @JvmStatic
    fun kill(activity: Activity) {
        activity.finishAndRemoveTask()
        android.os.Process.killProcess(android.os.Process.myPid())
        System.exit(0)
    }
}
