package dev.ubox.pocketenv;

import dev.ubox.pocketenv.runtime.Rootfs;
import dev.ubox.pocketenv.runtime.RootfsDownloader;
import dev.ubox.pocketenv.util.Async;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.appcompat.widget.AppCompatRadioButton;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.splashscreen.SplashScreen;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioGroup;

import java.io.File;

/**
 * 启动页：品牌闪屏（SplashScreen API）+ 首次 rootfs 下载/安装宿主。
 *
 * <p>作为 launcher 入口。闪屏展示应用图标后检查 rootfs：已安装则直接进 {@link MainActivity}；
 * 未安装（首次使用，或重置后重装）则在本页完成「源选择 → 下载 → 解压安装」，成功后进主界面。
 * SplashScreen API 只支持图标 + 背景色，下载进度用本页内容（状态文本 + 进度条）展示。
 *
 * <p>lint 的 CustomSplashScreen 会把「launcher 且跳转下一屏」的页误判为自定义闪屏；本页是首启
 * 安装宿主（非冗余闪屏），属误报，予以抑制。
 */
@SuppressLint("CustomSplashScreen")
public class ProjectActivity extends AppCompatActivity {
  private AppCompatTextView status;
  private ProgressBar progress;
  private AppCompatButton retry;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    SplashScreen.installSplashScreen(this);
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_splash);
    status = findViewById(R.id.splash_status);
    progress = findViewById(R.id.splash_progress);
    retry = findViewById(R.id.splash_retry);
    retry.setOnClickListener(v -> ensureInstalled());
    status.setText(R.string.main_preparing_download);
    ensureInstalled();
  }

  /** 检查 rootfs：已安装进主界面，否则走首次安装流程。 */
  private void ensureInstalled() {
    if (new Rootfs(this).isInstalled()) {
      enterMain();
      return;
    }
    showSourcePicker();
  }

  /** 首次使用的下载源选择弹窗：内置镜像或自定义地址，选好后下载安装。 */
  private void showSourcePicker() {
    RootfsDownloader.Source[] sources = RootfsDownloader.SOURCES;
    final int[] selected = {0}; // 默认选第一个源

    LinearLayout panel = new LinearLayout(this);
    panel.setOrientation(LinearLayout.VERTICAL);
    int pad = (int) (16 * getResources().getDisplayMetrics().density);
    panel.setPadding(pad, pad, pad, 0);

    AppCompatTextView listTitle = new AppCompatTextView(this);
    listTitle.setText(R.string.mirror_pick_title);
    listTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
    panel.addView(listTitle);

    RadioGroup group = new RadioGroup(this);
    for (int i = 0; i < sources.length; i++) {
      AppCompatRadioButton button = new AppCompatRadioButton(this);
      button.setText(sources[i].name(this));
      button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
      button.setChecked(i == 0);
      final int index = i;
      button.setOnCheckedChangeListener((b, checked) -> {
        if (checked) selected[0] = index;
      });
      group.addView(button);
    }
    panel.addView(group);

    AppCompatTextView hint = new AppCompatTextView(this);
    hint.setText(R.string.mirror_custom_hint);
    hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
    panel.addView(hint);
    AppCompatEditText customInput = new AppCompatEditText(this);
    customInput.setHint("https://…/ubuntu-base-24.04-base-arm64.tar.gz");
    customInput.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
    panel.addView(customInput);

    new AlertDialog.Builder(this)
        .setTitle(R.string.main_install_title)
        .setView(panel)
        .setCancelable(false)
        .setPositiveButton(R.string.main_download_install, (d, w) ->
            onSourceSelected(selected[0], customInput.getText().toString().trim()))
        .show();
  }

  /** 选好下载源后：若存在旧版本数据，先提示备份再安装（旧目录不迁移、将被覆盖）。 */
  private void onSourceSelected(int sourceIndex, String customUrl) {
    File legacy = new File(new File(getFilesDir(), "ubox"), "rootfs");
    if (legacy.isDirectory()) {
      new AlertDialog.Builder(this)
          .setTitle(R.string.main_backup_first_title)
          .setMessage(R.string.main_backup_first_message)
          .setNegativeButton(R.string.dialog_cancel, (d, w) -> finish())
          .setPositiveButton(R.string.main_backup_done_continue, (d, w) -> install(sourceIndex, customUrl))
          .setCancelable(false)
          .show();
    } else {
      install(sourceIndex, customUrl);
    }
  }

  /** 下载并解压 Ubuntu rootfs。customUrl 非空时优先使用自定义地址，成功后进主界面。 */
  private void install(int sourceIndex, String customUrl) {
    showStatus(getString(R.string.main_preparing_download));
    Async.run(this, "rootfs-install", () -> {
          File tarball =
              new RootfsDownloader(this)
                  .download(sourceIndex, customUrl,
                      (done, total) -> runOnUiThread(() -> {
                        status.setText(R.string.rootfs_downloading);
                        progress.setProgress(total > 0 ? (int) (done * 1000 / total) : 0);
                      }));
          new Rootfs(this).install(this, tarball, (stage, done, total) ->
              runOnUiThread(() -> {
                status.setText(stage);
                progress.setProgress(total > 0 ? (int) (done * 1000 / total) : 0);
              }));
          return null;
        },
        ignored -> enterMain(),
        error -> {
          status.setText(getString(R.string.install_failed, error.getMessage()));
          retry.setVisibility(View.VISIBLE);
        });
  }

  private void showStatus(String text) {
    status.setText(text);
    progress.setProgress(0);
    retry.setVisibility(View.GONE);
  }

  private void enterMain() {
    startActivity(new Intent(this, MainActivity.class));
    finish();
  }
}
