package dev.ubox.pocketenv.util;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;
import android.util.Log;

import dev.ubox.pocketenv.activity.CrashActivity;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 未捕获异常处理器：把崩溃现场写入应用私有目录，再拉起独立进程的崩溃页展示。
 *
 * <p>只接管主进程；崩溃页所在 {@code :crash} 进程不安装，避免崩溃页自身出错时递归。
 * 日志写在 {@code files/crash/last_crash.log}，崩溃页读取后可选重启或退出。
 */
public final class CrashHandler implements Thread.UncaughtExceptionHandler {
  private static final String TAG = "PocketEnvCrash";
  private static final String CRASH_DIR = "crash";
  private static final String CRASH_FILE = "last_crash.log";
  private static final String CRASH_PROCESS_SUFFIX = ":crash";

  private final Context appContext;
  private final Thread.UncaughtExceptionHandler previous;

  private CrashHandler(Context appContext, Thread.UncaughtExceptionHandler previous) {
    this.appContext = appContext;
    this.previous = previous;
  }

  /** 安装到当前进程；重复安装或位于崩溃页进程时直接跳过。 */
  public static void install(Context context) {
    Context app = context.getApplicationContext();
    if (isCrashProcess(app)) return;

    Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
    String pkg = app.getPackageName();
    if (old != null && old.getClass().getName().startsWith(pkg)) {
      Log.e(TAG, "已经安装过崩溃捕获，跳过");
      return;
    }
    if (old != null && !old.getClass().getName().startsWith("com.android.internal.os")) {
      Log.w(TAG, "检测到其他 UncaughtExceptionHandler，本处理器将接管，原处理器不再被调用");
    }
    Thread.setDefaultUncaughtExceptionHandler(new CrashHandler(app, old));
    Log.i(TAG, "崩溃捕获已安装");
  }

  /** 崩溃日志文件；崩溃页用同一路径读取。 */
  public static File logFile(Context context) {
    return new File(new File(context.getFilesDir(), CRASH_DIR), CRASH_FILE);
  }

  @Override
  public void uncaughtException(Thread thread, Throwable ex) {
    boolean launched = false;
    try {
      write(thread, ex);
      launchCrashActivity();
      launched = true;
    } catch (Throwable t) {
      Log.e(TAG, "崩溃处理失败，交回原处理器", t);
    }
    if (!launched && previous != null) {
      previous.uncaughtException(thread, ex);
      return;
    }
    // 崩溃页在 :crash 进程，主进程可安全结束；不结束会留下半死状态
    Process.killProcess(Process.myPid());
    System.exit(10);
  }

  private void write(Thread thread, Throwable ex) throws IOException {
    File file = logFile(appContext);
    File dir = file.getParentFile();
    if (dir != null && !dir.exists() && !dir.mkdirs()) {
      throw new IOException("无法创建崩溃日志目录: " + dir);
    }
    byte[] bytes = (header() + format(thread, ex)).getBytes(StandardCharsets.UTF_8);
    try (FileOutputStream out = new FileOutputStream(file)) {
      out.write(bytes);
      out.flush();
    }
  }

  private void launchCrashActivity() {
    Intent intent = new Intent(appContext, CrashActivity.class);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
        | Intent.FLAG_ACTIVITY_CLEAR_TASK
        | Intent.FLAG_ACTIVITY_NO_ANIMATION);
    appContext.startActivity(intent);
  }

  /** 设备、系统与应用版本等环境信息，便于定位非代码问题。 */
  @SuppressWarnings("deprecation")
  private String header() {
    String version = "unknown";
    long code = 0;
    try {
      PackageInfo info = appContext.getPackageManager()
          .getPackageInfo(appContext.getPackageName(), 0);
      version = info.versionName;
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        code = info.getLongVersionCode();
      } else {
        code = info.versionCode;
      }
    } catch (PackageManager.NameNotFoundException ignored) {
      // 读取版本失败不影响崩溃信息主体
    }
    return "时间: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()) + "\n"
        + "设备: " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
        + "系统: Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
        + "应用: " + appContext.getPackageName() + " " + version + " (" + code + ")\n"
        + "进程: " + processName(appContext) + "\n";
  }

  /** 线程与堆栈信息；抽成包内静态方法便于单测。 */
  static String format(Thread thread, Throwable ex) {
    StringWriter sw = new StringWriter();
    PrintWriter pw = new PrintWriter(sw);
    pw.println("线程: " + thread.getName());
    pw.println("异常: " + ex);
    pw.println();
    ex.printStackTrace(pw);
    pw.flush();
    return sw.toString();
  }

  private static boolean isCrashProcess(Context context) {
    return processName(context).endsWith(CRASH_PROCESS_SUFFIX);
  }

  /**
   * 当前进程名。API 28+ 用系统 API；更低版本读 {@code /proc/self/cmdline}，
   * 避免依赖隐藏 API。
   */
  private static String processName(Context context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      return Application.getProcessName();
    }
    try (FileInputStream in = new FileInputStream("/proc/self/cmdline")) {
      byte[] buf = new byte[256];
      int n = in.read(buf);
      if (n > 0) {
        int end = 0;
        while (end < n && buf[end] != 0) end++;
        return new String(buf, 0, end, StandardCharsets.UTF_8);
      }
    } catch (IOException ignored) {
      // 读取失败时回退到包名，仅影响日志中的进程字段
    }
    return context.getPackageName();
  }
}
