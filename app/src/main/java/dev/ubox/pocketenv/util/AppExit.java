package dev.ubox.pocketenv.util;

import dev.ubox.pocketenv.R;
import dev.ubox.pocketenv.runtime.TerminalService;

import android.app.Activity;

import androidx.appcompat.app.AlertDialog;

/** 应用退出：项目启动页与终端页共用终端页原有的确认弹窗与结束流程。 */
public final class AppExit {
  private AppExit() {}

  /**
   * 复用终端页的退出确认弹窗；确认后结束服务并杀进程。
   *
   * @param service 终端页已绑定的服务；项目页未绑定时传 null
   */
  public static void confirm(Activity activity, TerminalService service) {
    new AlertDialog.Builder(activity)
        .setTitle(R.string.terminal_exit_title)
        .setMessage(R.string.terminal_exit_message)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.terminal_exit, (d, w) -> exit(activity, service))
        .show();
  }

  /** 不弹确认框直接退出应用（首次安装页「取消」使用）。 */
  public static void exitNow(Activity activity) {
    kill(activity);
  }

  private static void exit(Activity activity, TerminalService service) {
    // 项目页未绑定服务，取同进程实例；两条路径最终都走 service.exit() 的同一套收尾
    TerminalService target = service != null ? service : TerminalService.instance();
    if (target != null) {
      // onExit 在 service.exit() 末尾触发：先 finish 移除任务，再彻底结束进程
      target.setOnExit(() -> kill(activity));
      target.exit();
    } else {
      kill(activity);
    }
  }

  /** 从最近任务移除并杀掉当前进程，确保 JVM/ART 真正退出、不留后台残留。 */
  private static void kill(Activity activity) {
    activity.finishAndRemoveTask();
    android.os.Process.killProcess(android.os.Process.myPid());
    System.exit(0);
  }
}
