package dev.ubox.pocketenv.activity;

import android.content.Intent;
import android.os.Bundle;
import android.os.Process;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import dev.ubox.pocketenv.ui.EdgeToEdgeKt;
import dev.ubox.pocketenv.ui.compose.crash.CrashComposeHostKt;
import dev.ubox.pocketenv.util.CrashHandler;
import dev.ubox.pocketenv.util.Io;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

/**
 * 崩溃展示页：运行在独立的 {@code :crash} 进程，主进程崩溃结束后仍可展示日志。
 *
 * <p>提供「重启应用」与「退出」；返回键等同退出。日志由 {@link CrashHandler} 写入。
 */
public class CrashActivity extends AppCompatActivity {
  @Override
  protected void onCreate(Bundle savedInstanceState) {
    EdgeToEdgeKt.enablePocketEdgeToEdge(this);
    super.onCreate(savedInstanceState);
    getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
      @Override
      public void handleOnBackPressed() {
        leave();
      }
    });
    CrashComposeHostKt.showCrashCompose(this, readLog(), this::restart, this::leave);
  }

  private String readLog() {
    File file = CrashHandler.logFile(this);
    try (FileInputStream in = new FileInputStream(file)) {
      return Io.decodeUtf8(Io.readAllBytes(in));
    } catch (IOException e) {
      return "无法读取崩溃日志：" + e;
    }
  }

  private void restart() {
    Intent intent = new Intent(this, ProjectActivity.class);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    startActivity(intent);
    leave();
  }

  /** 结束崩溃页进程；主进程已在捕获时结束。 */
  private void leave() {
    finishAndRemoveTask();
    Process.killProcess(Process.myPid());
    System.exit(0);
  }
}
