package dev.ubox.pocketenv.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * 终端菜单「采集日志」（logcat）逻辑：按本应用进程号启动 logcat 子进程，
 * 后台线程把输出读入定容环形缓冲，供「查看日志」弹出展示。
 *
 * <p>Android 4.1+ 应用免 root 只能读到本应用自身的日志，故用 {@code --pid} 过滤。
 * 开关状态持久化到 {@code ubox} prefs（沿用 {@code SafAccess} 的集中 prefs），
 * 进程重建后自动恢复采集；缓冲在内存，进程死亡即清空。
 *
 * <p>UI 由 Compose 渲染；本类只负责子进程与缓冲，运行状态由调用方（TerminalActivity）写入
 * {@link dev.ubox.pocketenv.ui.compose.terminal.TerminalUiState}。
 */
public final class LogcatSection {
  private static final String TAG = "PocketEnv";
  static final String PREFS = "ubox";
  static final String PREF_LOGCAT = "logcat_collect";
  /** 缓冲字符上限：超出即丢最旧的，避免长跑撑爆内存。 */
  static final int MAX_CHARS = 128 * 1024;

  private final Context context;
  private Process process;
  private Thread reader;
  private final StringBuilder buffer = new StringBuilder();
  /** 因超出容量被丢弃的字符数，供界面提示「早期日志已截断」。 */
  private long dropped = 0;

  /**
   * 追加一行到环形缓冲，超出容量丢最旧的并累计丢弃量。
   * 返回新的累计丢弃字符数。抽成纯静态便于单测（不依赖子进程）。
   */
  static long append(StringBuilder buffer, long dropped, String text) {
    buffer.append(text);
    if (buffer.length() > MAX_CHARS) {
      int cut = buffer.length() - MAX_CHARS;
      dropped += cut;
      buffer.delete(0, cut);
    }
    return dropped;
  }

  public LogcatSection(Context context) {
    this.context = context.getApplicationContext();
  }

  /** 开关真实状态（跨进程重建持久化）。 */
  public boolean isEnabled() {
    return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(PREF_LOGCAT, false);
  }

  /** 是否正在采集（子进程存活）。 */
  public synchronized boolean isRunning() {
    return process != null;
  }

  /**
   * 切换采集；返回切换后的运行状态。开启时清空旧缓冲，从当前时刻重新采集。
   * 子进程启动失败时回退为未运行并抛出，由调用方提示。
   */
  public synchronized boolean toggle() throws Exception {
    if (process != null) {
      stop();
      setEnabled(false);
      return false;
    }
    buffer.setLength(0);
    dropped = 0;
    int pid = android.os.Process.myPid();
    // -v time 带时间戳便于定位；--pid 只取本应用日志
    process = new ProcessBuilder("logcat", "--pid=" + pid, "-v", "time").start();
    setEnabled(true);
    Thread thread = new Thread(this::readLoop, "logcat-reader");
    thread.setDaemon(true);
    thread.start();
    reader = thread;
    return true;
  }

  /** 进程重建后若开关仍为开，则恢复采集；失败不阻塞启动。 */
  public void restoreIfNeeded() {
    if (isEnabled() && !isRunning()) {
      try {
        toggle();
      } catch (Exception error) {
        Log.e(TAG, "logcat restore failed", error);
      }
    }
  }

  /** 读取子进程输出直到流关闭（停止或进程退出）。 */
  private void readLoop() {
    try (BufferedReader in = new BufferedReader(
        new InputStreamReader(process.getInputStream()), 8192)) {
      // readLine 阻塞，停止时靠 destroy 让流关闭从而返回 null 退出循环
      for (String line; (line = in.readLine()) != null; ) {
        append(line + "\n");
      }
    } catch (Exception ignored) {
      // 进程被销毁时流关闭，readLine 可能抛异常，属正常停止路径
    }
  }

  /** 追加一行到环形缓冲，超出容量丢最旧的并累计丢弃量。 */
  private void append(String text) {
    synchronized (buffer) {
      dropped = append(buffer, dropped, text);
    }
  }

  /** 结束采集：销毁子进程、等待读线程退出。 */
  private void stop() {
    Process proc = process;
    process = null;
    if (proc != null) proc.destroy();
    Thread thread = reader;
    reader = null;
    if (thread != null) {
      thread.interrupt();
      try {
        thread.join(1000);
      } catch (InterruptedException ignored) {
        Thread.currentThread().interrupt();
      }
    }
  }

  private void setEnabled(boolean enabled) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putBoolean(PREF_LOGCAT, enabled).apply();
  }

  /** 销毁时调用，结束子进程（开关状态保留，进程重建后自动恢复）。 */
  public void shutdown() {
    synchronized (this) {
      stop();
    }
  }

  /** 当前缓冲内容快照，供弹窗展示。 */
  public String snapshot() {
    synchronized (buffer) {
      return buffer.toString();
    }
  }

  /** 因容量被丢弃的字符数。 */
  public long dropped() {
    synchronized (buffer) {
      return dropped;
    }
  }
}
