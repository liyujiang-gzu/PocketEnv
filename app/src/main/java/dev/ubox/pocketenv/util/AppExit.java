package dev.ubox.pocketenv.util;

import dev.ubox.pocketenv.runtime.TerminalService;

import android.app.Activity;

/** 应用退出：项目启动页与终端页共用同一套结束流程。 */
public final class AppExit {
  private AppExit() {}

  /** 不弹确认框直接退出应用（首次安装页「取消」使用）。 */
  public static void exitNow(Activity activity) {
    kill(activity);
  }

  /** 结束服务并杀进程；由调用方先用 Compose 弹窗确认。 */
  public static void exit(Activity activity, TerminalService service) {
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
