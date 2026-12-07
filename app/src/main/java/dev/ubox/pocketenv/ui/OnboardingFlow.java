package dev.ubox.pocketenv.ui;

import dev.ubox.pocketenv.R;
import dev.ubox.pocketenv.activity.ProjectActivity;
import dev.ubox.pocketenv.model.Toolbox;
import dev.ubox.pocketenv.runtime.UbuntuProcess;
import dev.ubox.pocketenv.ui.compose.components.DialogState;
import dev.ubox.pocketenv.ui.compose.project.InstallPhase;
import dev.ubox.pocketenv.ui.compose.project.InstallUiState;
import dev.ubox.pocketenv.ui.compose.project.ProjectComposeHostKt;
import dev.ubox.pocketenv.util.AppExit;
import dev.ubox.pocketenv.util.Async;
import dev.ubox.pocketenv.util.SafAccess;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.provider.Settings;

import java.io.File;

/**
 * 首次安装与初始化（rootfs 未就绪）的宿主流程。
 *
 * <p>从 {@link ProjectActivity} 抽出的引导向导：源选择 → 下载/解压 → 权限设置 → APT 源 →
 * 常用工具 → OpenCode → 项目台。持有所需状态与回调逻辑，Activity 只留状态字段与转发。
 *
 * <p>不实现 {@code InstallCallbacks}：由 {@link ProjectActivity} 实现该接口并转发到这里，
 * 使 Compose 与既有测试的调用面保持不变；本类仅承载实际逻辑，便于独立维护与测试。
 */
public final class OnboardingFlow {

  /** rootfs 下载执行的入口（指向 {@link ProjectActivity#install}，测试可覆写以拦截联网）。 */
  public interface InstallLauncher {
    void install(int sourceIndex, String customUrl, String customSha256);
  }

  /**
   * 把 apt/安装的流式输出节流后写入 {@code installUi.logTail}。
   *
   * <p>apt 可能每秒吐出数十行，逐行 {@code runOnUiThread} 会淹满主线程并引发大量重组。
   * 这里只在距上次刷新 ≥100ms 时提交一次（仍每行追加到缓冲区），并附带 {@link Runnable}
   * 供结束时 flush 最后一段，保证收尾日志完整。回调来自后台线程，副本在锁内取出。
   */
  private java.util.function.Consumer<String> logSink() {
    final StringBuilder buf = new StringBuilder();
    final long[] lastPost = {0};
    return line -> {
      final String snapshot;
      boolean post;
      synchronized (buf) {
        buf.append(line).append('\n');
        while (buf.length() > 2000) buf.delete(0, 1000);
        long now = System.currentTimeMillis();
        post = now - lastPost[0] >= 100;
        if (post) lastPost[0] = now;
        snapshot = post ? buf.toString() : null;
      }
      if (post) {
        activity.runOnUiThread(() -> {
          if (activity.isFinishing() || activity.isDestroyed()) return;
          installUi.setLogTail(snapshot);
        });
      }
    };
  }

  private final ProjectActivity activity;
  private final InstallUiState installUi;
  private final Runnable onSetupDone;
  private final InstallLauncher installLauncher;

  public OnboardingFlow(ProjectActivity activity, InstallUiState installUi,
      Runnable onSetupDone, InstallLauncher installLauncher) {
    this.activity = activity;
    this.installUi = installUi;
    this.onSetupDone = onSetupDone;
    this.installLauncher = installLauncher;
  }

  /** 挂载 Compose 安装向导，默认停在选源阶段。 */
  public void showInstall() {
    ProjectComposeHostKt.showInstallCompose(
        activity, installUi, activity, activity.snackbarHost, activity.snacker.flow());
    installUi.setPhase(InstallPhase.SOURCE);
  }

  /** rootfs 已解压但初始化未完成（应用被杀/重启）：从权限步骤继续。 */
  public void showSetup() {
    ProjectComposeHostKt.showInstallCompose(
        activity, installUi, activity, activity.snackbarHost, activity.snacker.flow());
    installUi.setPhase(InstallPhase.PERMISSIONS);
    installUi.setStatus("");
    installUi.setProgress(0f);
    installUi.setIndeterminate(false);
    refreshPermissions();
  }

  /** 从系统权限页返回后同步授权状态。 */
  public void refreshPermissions() {
    PowerManager power =
        (PowerManager) activity.getSystemService(android.content.Context.POWER_SERVICE);
    installUi.setBatteryGranted(
        power != null && power.isIgnoringBatteryOptimizations(activity.getPackageName()));
    installUi.setNotificationGranted(isNotificationPermissionGranted());
    installUi.setStorageGranted(allFilesAccessGranted());
    installUi.setUbuntuGranted(SafAccess.granted(activity));
  }

  // ---------------------------------------------------------------- 源选择与备份

  public void onStartInstall(int sourceIndex, String customUrl, String customSha256) {
    onSourceSelected(sourceIndex, customUrl, customSha256);
  }

  /** 选好下载源后：若存在旧版本数据，先提示备份再安装（旧目录不迁移、将被覆盖）。 */
  private void onSourceSelected(int sourceIndex, String customUrl, String customSha256) {
    File legacy = new File(new File(activity.getFilesDir(), "ubox"), "rootfs");
    if (legacy.isDirectory()) {
      installUi.setPhase(InstallPhase.BACKUP);
      installUi.setDialog(new DialogState.Confirm(
          activity.getString(R.string.project_backup_first_title),
          activity.getString(R.string.project_backup_first_message),
          activity.getString(R.string.project_backup_done_continue),
          false,
          activity.getString(R.string.dialog_cancel),
          activity::finish,
          () -> {
            installUi.setDialog(null);
            installLauncher.install(sourceIndex, customUrl, customSha256);
          }));
    } else {
      installLauncher.install(sourceIndex, customUrl, customSha256);
    }
  }

  public void onCancelInstall() {
    // 显示取消确认对话框
    installUi.setDialog(new DialogState.Confirm(
        activity.getString(R.string.project_install_cancel_title),
        activity.getString(R.string.project_install_cancel_message),
        activity.getString(R.string.project_install_cancel_confirm),
        true,
        activity.getString(R.string.dialog_cancel),
        this::closeDialog,
        () -> {
          closeDialog();
          AppExit.exitNow(activity);
        }));
  }
  
  private void closeDialog() {
    installUi.setDialog(null);
  }

  public void onRetryInstall() {
    installUi.setDialog(null);
    switch (installUi.getFailedFrom()) {
      case TOOLS -> installUi.setPhase(InstallPhase.TOOLS);
      case OPENCODE -> installUi.setPhase(InstallPhase.OPENCODE);
      case APT_SOURCE -> installUi.setPhase(InstallPhase.APT_SOURCE);
      default -> installUi.setPhase(InstallPhase.SOURCE);
    }
    installUi.setIndeterminate(false);
    installUi.setProgress(0f);
    installUi.setStatus("");
  }

  // ---------------------------------------------------------------- 权限设置步骤

  // 终端类应用的会话必须绕过系统电池优化，否则后台长连接会被杀，属有意设计。
  @SuppressLint("BatteryLife")
  public void onRequestBattery() {
    try {
      activity.startActivity(
          new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
              .setData(Uri.parse("package:" + activity.getPackageName())));
    } catch (Exception error) {
      activity.snacker.show(activity.getString(R.string.project_permissions_open_failed));
    }
  }

  public void onRequestStorage() {
    if (Build.VERSION.SDK_INT < 30) {
      activity.snacker.show(activity.getString(R.string.settings_storage_not_needed));
      installUi.setStorageGranted(false);
      return;
    }
    try {
      activity.startActivity(
          new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
              .setData(Uri.parse("package:" + activity.getPackageName())));
    } catch (Exception error) {
      activity.snacker.show(activity.getString(R.string.project_permissions_open_failed));
    }
  }

  public void onGrantUbuntu() {
    SafAccess.setGranted(activity, true);
    refreshPermissions();
  }

  public void onRequestNotification() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      if (activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
          != android.content.pm.PackageManager.PERMISSION_GRANTED) {
        activity.requestPermissions(
            new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
            0xFF02);
        return;
      }
    }
    refreshPermissions();
  }

  public void onContinuePermissions() {
    installUi.setPhase(InstallPhase.APT_SOURCE);
    installUi.setStatus("");
  }

  /** 所有文件访问状态：Robolectric 下该 API 会抛越界异常，测试环境按未授权处理。 */
  private boolean allFilesAccessGranted() {
    if (Build.VERSION.SDK_INT < 30) return false;
    try {
      return Environment.isExternalStorageManager();
    } catch (RuntimeException error) {
      return false;
    }
  }

  private boolean isNotificationPermissionGranted() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      return activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
          == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }
    return true; // 低版本默认已授权
  }

  // ---------------------------------------------------------------- APT 源与常用工具

  public void onAptSourceSelected(String mirrorId) {
    installUi.setAptMirror(mirrorId);
    installUi.setPhase(InstallPhase.TOOLS);
    installUi.setStatus("");
  }

  public void onInstallTools() {
    startToolsInstall();
  }

  public void onSkipTools() {
    completeSetup();
  }

  public void onChangeAptSource() {
    installUi.setPhase(InstallPhase.APT_SOURCE);
  }

  /** 切换 APT 源并安装常用工具；apt 安装耗时不定，使用不确定进度条 + 实时日志。 */
  private void startToolsInstall() {
    String mirrorId = installUi.getAptMirror();
    installUi.setRunningFrom(InstallPhase.TOOLS);
    installUi.setPhase(InstallPhase.RUNNING);
    installUi.setIndeterminate(true);
    installUi.setProgress(0f);
    installUi.setLogTail("");
    installUi.setStatus(activity.getString(R.string.project_setup_switching_apt));
    java.util.function.Consumer<String> onLine = logSink();
    Async.run(activity, "onboarding-tools", () -> {
          UbuntuProcess.runScriptStreaming(activity, "ubox-mirror " + mirrorId,
              UbuntuProcess.timeoutMs(30), onLine);
          activity.runOnUiThread(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            installUi.setStatus(activity.getString(R.string.project_setup_installing_tools));
          });
          return UbuntuProcess.runScriptStreaming(activity, Toolbox.onboardingInstallCommand(),
              UbuntuProcess.timeoutMs(1800), onLine);
        },
        ignored -> {
          if (activity.isFinishing() || activity.isDestroyed()) return;
          installUi.setIndeterminate(false);
          installUi.setProgress(0f);
          installUi.setStatus("");
          installUi.setLogTail("");
          installUi.setPhase(InstallPhase.OPENCODE);
        },
        error -> {
          if (activity.isFinishing() || activity.isDestroyed()) return;
          installUi.setFailedFrom(InstallPhase.TOOLS);
          installUi.setPhase(InstallPhase.FAILED);
          installUi.setIndeterminate(false);
          installUi.setStatus(activity.getString(R.string.project_setup_failed,
              error.getMessage()));
        });
  }

  // ---------------------------------------------------------------- OpenCode 引导

  public void onInstallOpencode() {
    startOpencodeInstall();
  }

  public void onSkipOpencode() {
    completeSetup();
  }

  /** 常用工具装完后，引导安装推荐的 AI 编程助手 OpenCode。 */
  private void startOpencodeInstall() {
    Toolbox.Tool opencode = Toolbox.find("opencode");
    if (opencode == null) {
      installUi.setFailedFrom(InstallPhase.OPENCODE);
      installUi.setPhase(InstallPhase.FAILED);
      installUi.setStatus(activity.getString(R.string.project_setup_opencode_missing));
      return;
    }
    installUi.setRunningFrom(InstallPhase.OPENCODE);
    installUi.setPhase(InstallPhase.RUNNING);
    installUi.setIndeterminate(true);
    installUi.setProgress(0f);
    installUi.setLogTail("");
    installUi.setStatus(activity.getString(R.string.project_setup_installing_opencode));
    java.util.function.Consumer<String> onLine = logSink();
    Async.run(activity, "onboarding-opencode",
        () -> UbuntuProcess.runScriptStreaming(activity, opencode.installCommand(),
            UbuntuProcess.timeoutMs(1800), onLine),
        ignored -> {
          if (activity.isFinishing() || activity.isDestroyed()) return;
          installUi.setLogTail("");
          completeSetup();
        },
        error -> {
          if (activity.isFinishing() || activity.isDestroyed()) return;
          installUi.setFailedFrom(InstallPhase.OPENCODE);
          installUi.setPhase(InstallPhase.FAILED);
          installUi.setIndeterminate(false);
          installUi.setLogTail("");
          installUi.setStatus(activity.getString(R.string.project_setup_opencode_failed,
              error.getMessage()));
        });
  }

  /** 初始化完成或跳过后：清掉待完成标记，进入项目台。 */
  private void completeSetup() {
    activity.rootfs().clearSetupPending();
    installUi.setDialog(null);
    installUi.setIndeterminate(false);
    installUi.setProgress(0f);
    onSetupDone.run();
  }
}
