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
package cn.qqtheme.pocketenv.host

import android.app.Activity
import android.content.Context
import android.content.Intent
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.shared.state.DialogState

/**
 * 彻底重启应用：项目启动页与终端页的「重启环境」菜单共用。
 *
 * <p>先经 [TerminalSessionApi.exit] 结束全部会话、SSH、唤醒锁与前台服务，再用
 * [Intent.FLAG_ACTIVITY_CLEAR_TASK] `startActivity` 拉起全新目标页，最后 `finishAffinity()`
 * 清掉本任务栈上残留的 Activity。
 *
 * <p>刻意不用闹钟拉起：进程一死 [android.app.AlarmManager.setAndAllowWhileIdle] 常被批处理合并
 * 而丢失，且目标页是 `singleTask`，闹钟触发时容易复用旧实例。也刻意不先 `finishAffinity` 再延迟
 * 拉起：那时应用已退到后台，延迟的 `startActivity` 会命中 Android 10+ 的后台启动限制被直接拦截，
 * 表现为「点了重启没反应」；先启动后清理则启动时当前页仍在前台，天然豁免。
 */
object AppRestart {
    /** 启动意图携带的设置页分区 tab 键；宿主 MainActivity 据此落对应分区。 */
    const val EXTRA_TAB = "extra_tab"

    /**
     * 纯数据「重启环境确认」弹窗；确认后真正重启（[restart]）的副作用由调用方在收到
     * [cn.qqtheme.pocketenv.shared.state.DialogEvent.ConfirmPressed] 后自行执行。
     *
     * @param context 任意 Context（Activity/Application 皆可），用于取文案
     */
    @JvmStatic
    fun confirmDialog(context: Context): DialogState.Confirm =
        DialogState.Confirm(
            context.getString(R.string.terminal_restart_title),
            context.getString(R.string.terminal_restart_message),
            context.getString(R.string.terminal_restart),
            danger = false,
            dismissLabel = context.getString(R.string.dialog_cancel),
            warning = true,
        )

    /**
     * 彻底重启应用。经 [TerminalSessionApi] 停止会话/SSH/前台服务；无可用服务时直接重启。
     *
     * @param activity 当前 Activity，用于收尾任务栈
     * @param service  当前进程终端服务接口；服务未运行时传 null
     * @param target   重启后落回的目标 Activity（由调用方传入，避免 util 反向依赖 activity 包）
     */
    @JvmStatic
    fun restart(
        activity: Activity,
        service: TerminalSessionApi?,
        target: Class<out Activity>,
    ) {
        if (service != null) {
            // onExit 在 service.exit() 末尾触发：此时会话/SSH/前台服务已清理，再收尾任务栈并重新拉起
            service.setOnExit(Runnable { relaunch(activity, target) })
            service.exit()
        } else {
            relaunch(activity, target)
        }
    }

    /** 重启入口意图：新建任务、清空旧任务、无动画；[tab] 非空时携带设置页分区。抽成静态方法便于单测。 */
    @JvmStatic
    fun restartIntent(
        context: Context,
        target: Class<out Activity>,
        tab: Int? = null,
    ): Intent =
        Intent(context, target)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                    or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    or Intent.FLAG_ACTIVITY_NO_ANIMATION,
            ).also { intent ->
                if (tab != null) intent.putExtra(EXTRA_TAB, tab)
            }

    /**
     * 用 [restartIntent] 拉起全新目标页，再关掉当前页所在任务栈。
     *
     * <p>顺序不可颠倒：先 `startActivity` 时当前页仍在前台（豁免 Android 10+ 后台启动限制），
     * 若先关页再延迟拉起，那时应用已在后台，会被后台启动限制直接拦截，表现为「点了重启没反应」。
     *
     * <p>跨类型时（终端页重启到项目页）需显式 `finish()`：`finishAffinity()` 只结束本 Activity
     * **之下**的同 affinity Activity，不结束调用者自身；而终端页是 `singleTask`、独占任务栈根，
     * 其下没有 Activity，单靠 `finishAffinity()` 会是空操作、终端页原样残留。
     * 同类型时（项目页重启项目页）跳过收尾——`CLEAR_TASK` 已重建该任务栈，再 finish 属多余。
     */
    private fun relaunch(
        activity: Activity,
        target: Class<out Activity>,
    ) {
        activity.startActivity(restartIntent(activity, target))
        if (target != activity.javaClass) {
            activity.finishAffinity()
            activity.finish()
        }
    }
}
