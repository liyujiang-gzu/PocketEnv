package dev.ubox.pocketenv;

import android.app.Application;

import dev.ubox.pocketenv.util.CrashHandler;

/**
 * 应用进程入口：安装崩溃捕获。
 *
 * <p>崩溃日志与崩溃页跟随应用进程：进程被杀后由系统回收其子进程，
 * 无需额外清理。崩溃页运行在独立的 {@code :crash} 进程，主进程被结束时仍可展示。
 */
public class PocketEnvApp extends Application {
  @Override
  public void onCreate() {
    super.onCreate();
    CrashHandler.install(this);
  }
}
