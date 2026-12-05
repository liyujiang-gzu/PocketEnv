package dev.ubox.pocketenv.util;

import android.app.Activity;
import android.util.Log;

import dev.ubox.pocketenv.R;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** 后台任务的统一入口：共享线程池 + 主线程回调，避免散落各处的裸 new Thread。 */
public final class Async {
  private static final String TAG = "PocketEnv";
  private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(task -> {
    Thread thread = new Thread(task, "ubox-background");
    thread.setDaemon(true);
    return thread;
  });

  private Async() {}

  /**
   * 在共享线程池执行后台任务，返回可用于取消的 Future。
   * 任务运行期间线程名改为 threadName，便于日志定位。
   */
  public static Future<?> background(String threadName, Runnable task) {
    return EXECUTOR.submit(() -> {
      Thread current = Thread.currentThread();
      String previous = current.getName();
      current.setName(threadName);
      try {
        task.run();
      } catch (RuntimeException error) {
        Log.e(TAG, threadName + " failed", error);
      } finally {
        current.setName(previous);
      }
    });
  }

  /**
   * 在后台执行任务，结束后在 UI 线程回调。
   * 异常不会静默：记录日志并交给 onError（默认经 Snackbar 提示，非 Snackable 环境回退 Toast）。
   * Activity 已销毁或正在结束时丢弃回调，避免悬空引用。
   *
   * @param task      后台任务，返回结果
   * @param onDone    UI 线程回调，成功时执行
   * @param onError   UI 线程回调，失败时执行；null 时默认 Snackbar「操作失败」
   */
  public static <T> Future<?> run(Activity activity, String threadName, Task<T> task,
      Callback<T> onDone, Callback<Exception> onError) {
    return background(
        threadName,
        () -> {
          T result;
          try {
            result = task.run();
          } catch (Exception error) {
            Log.e(TAG, threadName + " failed", error);
            Callback<Exception> handler =
                onError != null ? onError : e -> {
                  String message = activity.getString(R.string.async_operation_failed, e.getMessage());
                  if (activity instanceof Snackable) {
                    ((Snackable) activity).snackbar().show(message, true);
                  } else {
                    android.widget.Toast.makeText(activity, message, android.widget.Toast.LENGTH_LONG)
                        .show();
                  }
                };
            post(activity, () -> handler.run(error));
            return;
          }
          post(activity, () -> onDone.run(result));
        });
  }

  /** 无返回值的便捷重载。 */
  public static Future<?> run(Activity activity, String threadName, BlockingTask task,
      Runnable onDone, Callback<Exception> onError) {
    return run(activity, threadName,
        () -> {
          task.run();
          return null;
        },
        ignored -> onDone.run(),
        onError);
  }

  /** 回主线程执行；Activity 已销毁或正在结束时直接丢弃。 */
  private static void post(Activity activity, Runnable action) {
    if (activity.isFinishing() || activity.isDestroyed()) return;
    activity.runOnUiThread(() -> {
      if (activity.isFinishing() || activity.isDestroyed()) return;
      action.run();
    });
  }

  @FunctionalInterface
  public interface Task<T> {
    T run() throws Exception;
  }

  @FunctionalInterface
  public interface BlockingTask {
    void run() throws Exception;
  }

  @FunctionalInterface
  public interface Callback<T> {
    void run(T value);
  }
}
