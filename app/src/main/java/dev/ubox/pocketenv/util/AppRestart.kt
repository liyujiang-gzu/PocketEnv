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
package dev.ubox.pocketenv.util

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.runtime.TerminalService
import dev.ubox.pocketenv.ui.compose.components.DialogState

/**
 * 彻底重启应用：项目启动页与终端页的「重启环境」菜单共用。
 *
 * <p>先经 [TerminalService.exit] 结束全部会话、SSH、唤醒锁与前台服务，再用系统闹钟在
 * 进程外延迟拉起目标页并结束当前进程。刻意不用 `startActivity` 直接拉起：目标页多为
 * `singleTask` 且常驻任务栈，那样会复用现有实例，进程被杀后再无人重启；改由系统闹钟在
 * 进程死后触发，保证新建进程承载目标页，得到真正干净的运行状态。
 */
object AppRestart {
    /** 闹钟触发延迟：留出结束进程的时间，再由系统在进程外拉起新入口。 */
    private const val RELAUNCH_DELAY_MS = 200L

    private const val REQUEST_CODE = 1

    /**
     * 构造「重启环境」确认弹窗状态，调用方负责 `ui.setDialog(…)`。
     * 收敛文案与「确认后收尾」的编排，避免项目页与终端页各写一份。
     *
     * @param activity    当前 Activity，用于取文案
     * @param closeDialog 关闭弹窗的回调（Activity 各自的 ui.setDialog(null)）
     * @param service     终端页已绑定的服务；项目页未绑定传 null
     * @param target      重启后落回的目标 Activity（调用方传入，避免 util 反向依赖 activity 包）
     */
    @JvmStatic
    fun confirmState(
        activity: Activity,
        closeDialog: Runnable,
        service: TerminalService?,
        target: Class<out Activity>,
    ): DialogState.Confirm =
        DialogState.Confirm(
            activity.getString(R.string.terminal_restart_title),
            activity.getString(R.string.terminal_restart_message),
            activity.getString(R.string.terminal_restart),
            true,
            activity.getString(R.string.dialog_cancel),
            closeDialog,
            Runnable {
                closeDialog.run()
                restart(activity, service, target)
            },
        )

    /**
     * 彻底重启应用。优先查同进程服务实例；参数 service 只作兜底
     * （弹窗打开期间 service 可能已被 unbind）。
     *
     * @param activity 当前 Activity，用于结束进程
     * @param service  终端页已绑定的服务；项目页未绑定传 null
     * @param target   重启后落回的目标 Activity（由调用方传入，避免 util 反向依赖 activity 包）
     */
    @JvmStatic
    fun restart(
        activity: Activity,
        service: TerminalService?,
        target: Class<out Activity>,
    ) {
        var instance = TerminalService.instance()
        if (instance == null) instance = service
        if (instance != null) {
            // onExit 在 service.exit() 末尾触发：此时会话/SSH 已清理，再调度重启并结束进程
            instance.setOnExit(Runnable { relaunch(activity, target) })
            instance.exit()
        } else {
            relaunch(activity, target)
        }
    }

    /** 重启入口意图：新建任务、清空旧任务、无动画。抽成静态方法便于单测。 */
    @JvmStatic
    fun restartIntent(
        context: Context,
        target: Class<out Activity>,
    ): Intent =
        Intent(context, target).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK
                or Intent.FLAG_ACTIVITY_CLEAR_TASK
                or Intent.FLAG_ACTIVITY_NO_ANIMATION,
        )

    /** 用系统闹钟在进程外延迟拉起目标页，再结束进程；闹钟由系统持有，进程死后仍会触发。 */
    private fun relaunch(
        activity: Activity,
        target: Class<out Activity>,
    ) {
        val pending =
            PendingIntent.getActivity(
                activity,
                REQUEST_CODE,
                restartIntent(activity, target),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_CANCEL_CURRENT,
            )
        activity
            .getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + RELAUNCH_DELAY_MS, pending)
        AppExit.kill(activity)
    }
}
