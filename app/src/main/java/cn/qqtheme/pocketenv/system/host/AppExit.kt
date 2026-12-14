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
package cn.qqtheme.pocketenv.system.host

import android.app.Activity
import android.content.Context
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.runtime.service.TerminalService
import cn.qqtheme.pocketenv.shared.state.DialogState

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
     * 纯数据「退出确认」弹窗；确认后真正结束进程（[exit]）的副作用由调用方在收到
     * [cn.qqtheme.pocketenv.shared.state.DialogEvent.ConfirmPressed] 后自行执行。
     *
     * @param context 任意 Context（Activity/Application 皆可），用于取文案
     */
    @JvmStatic
    fun confirmDialog(context: Context): DialogState.Confirm =
        DialogState.Confirm(
            context.getString(R.string.terminal_exit_title),
            context.getString(R.string.terminal_exit_message),
            context.getString(R.string.terminal_exit),
            true,
            context.getString(R.string.dialog_cancel),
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
