package dev.ubox.pocketenv.ui;

import dev.ubox.pocketenv.R;
import dev.ubox.pocketenv.SettingsActivity;
import dev.ubox.pocketenv.runtime.Rootfs;
import dev.ubox.pocketenv.runtime.TerminalService;
import dev.ubox.pocketenv.runtime.UbuntuProcess;
import dev.ubox.pocketenv.util.Async;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.AppCompatButton;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.appcompat.widget.AppCompatTextView;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 设置页「局域网访问」（SSH）分区：UI 构建 + 启停 + 公钥/密码管理。
 *
 * <p>SSH 状态数据（是否安装、公钥数、是否有密码）由 SettingsActivity 检测后
 * 通过 {@link #updateStatus} 推入；服务绑定对象通过 {@link #bind} 注入。
 */
public final class SshSection {
  private final SettingsActivity host;

  private AppCompatButton sshButton;
  private AppCompatTextView sshState, sshCommand, sshKeys, sshPassword;
  private TerminalService service;
  private boolean installed;
  private int keyCount;
  private boolean hasPassword;

  public SshSection(SettingsActivity host) {
    this.host = host;
  }

  /** 注入 TerminalService 绑定（连接/断开时调用）。 */
  public void bind(TerminalService service) {
    this.service = service;
    updateUi();
  }

  /** 设置页状态检测完成后推入 SSH 相关状态。 */
  public void updateStatus(boolean installed, int keyCount, boolean hasPassword) {
    this.installed = installed;
    this.keyCount = keyCount;
    this.hasPassword = hasPassword;
    updateUi();
  }

  /** 向 list 追加本分区的全部视图。 */
  public void build(LinearLayout list) {
    list.addView(header(R.string.ssh_section_title));

    sshButton = actionButton();
    sshButton.setOnClickListener(v -> toggle());
    LinearLayout stateRow = row(host.getString(R.string.ssh_service_row, TerminalService.SSH_PORT), sshButton);
    sshState = subtitle(stateRow);
    stateRow.setOnClickListener(v -> toggle());
    list.addView(stateRow);

    AppCompatButton copy = actionButton();
    copy.setText(R.string.ssh_copy);
    copy.setTextColor(Theme.ACCENT);
    copy.setOnClickListener(v -> copyCommand());
    LinearLayout commandRow = row(R.string.ssh_command_row, copy);
    sshCommand = subtitle(commandRow);
    sshCommand.setTypeface(Typeface.MONOSPACE);
    sshCommand.setTextIsSelectable(true);
    commandRow.setOnClickListener(v -> copyCommand());
    list.addView(commandRow);

    LinearLayout keysRow = row(R.string.ssh_add_key_row, null);
    sshKeys = subtitle(keysRow);
    keysRow.setOnClickListener(v -> addPublicKey());
    list.addView(keysRow);

    LinearLayout passwordRow = row(R.string.ssh_password_row, null);
    sshPassword = subtitle(passwordRow);
    passwordRow.setOnClickListener(v -> setRootPassword());
    list.addView(passwordRow);

    LinearLayout logRow = row(R.string.ssh_log_row, null);
    subtitle(logRow).setText(R.string.ssh_log_desc);
    logRow.setOnClickListener(v -> showLog());
    list.addView(logRow);

    AppCompatTextView note = text(host.getString(R.string.ssh_vpn_note), 12, Theme.TEXT_DIM);
    note.setPadding(0, dp(4), 0, 0);
    list.addView(note);
    updateUi();
  }

  private void updateUi() {
    if (sshButton == null) return;
    boolean running = service != null && service.isSshRunning();
    if (!installed) {
      sshState.setText(R.string.ssh_not_installed);
      sshButton.setText(R.string.ssh_install);
      sshButton.setTextColor(Theme.ACCENT);
    } else if (running) {
      sshState.setText(R.string.ssh_running);
      sshButton.setText(R.string.ssh_stop);
      sshButton.setTextColor(Theme.DANGER);
    } else {
      sshState.setText(R.string.ssh_stopped);
      sshButton.setText(R.string.ssh_start);
      sshButton.setTextColor(Theme.ACCENT);
    }
    List<String> addresses = lanAddresses();
    StringBuilder commands = new StringBuilder();
    for (String address : addresses) {
      if (commands.length() > 0) commands.append('\n');
      commands.append(commandFor(address));
    }
    if (addresses.isEmpty()) sshCommand.setText(R.string.ssh_no_wifi);
    else sshCommand.setText(commands);
    sshKeys.setText(keyCount > 0
        ? host.getString(R.string.ssh_keys_count, keyCount)
        : host.getString(R.string.ssh_keys_hint));
    sshPassword.setText(hasPassword ? R.string.ssh_password_set : R.string.ssh_password_unset);
  }

  private static String commandFor(String address) {
    return "ssh root@" + address + " -p " + TerminalService.SSH_PORT;
  }

  /** Wi-Fi / 以太网 / 热点上的 IPv4 地址，不含蜂窝和 VPN 隧道。 */
  private static List<String> lanAddresses() {
    List<String> result = new ArrayList<>();
    try {
      for (java.net.NetworkInterface nif :
          java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
        String name = nif.getName();
        if (!nif.isUp() || nif.isLoopback()
            || !(name.startsWith("wlan") || name.startsWith("eth") || name.startsWith("ap")
                || name.startsWith("swlan") || name.startsWith("rndis") || name.startsWith("usb")))
          continue;
        for (java.net.InetAddress address : java.util.Collections.list(nif.getInetAddresses()))
          if (address instanceof java.net.Inet4Address) result.add(address.getHostAddress());
      }
    } catch (java.net.SocketException ignored) {
      // 没有网络接口时返回空列表
    }
    return result;
  }

  private void toggle() {
    // 按钮和整行都可点击，启停进行中时忽略重复点击
    if (!sshButton.isEnabled()) return;
    if (!installed) {
      host.runInTerminal(host.getString(R.string.ssh_install_action), "ubox-install apt openssh-server");
      return;
    }
    TerminalService bound = service;
    if (bound == null) return;
    sshButton.setEnabled(false);
    if (bound.isSshRunning()) {
      sshState.setText(R.string.ssh_stopping);
      Async.run(host, "settings-ssh-stop",
          bound::stopSsh,
          freed -> {
            sshButton.setEnabled(true);
            updateUi();
            if (!freed)
              Toast.makeText(host,
                  host.getString(R.string.ssh_port_busy, TerminalService.SSH_PORT), Toast.LENGTH_LONG)
                  .show();
          },
          error -> {
            sshButton.setEnabled(true);
            updateUi();
          });
      return;
    }
    sshState.setText(R.string.ssh_starting);
    Async.run(host, "settings-ssh-start",
        () -> {
          bound.startSsh();
          return null;
        },
        ignored -> {
          sshButton.setEnabled(true);
          // sshd 启动需要一两秒，之后检查它是否还活着
          sshState.setText(R.string.ssh_starting);
          sshState.postDelayed(() -> {
            updateUi();
            if (service != null && !service.isSshRunning()) {
              showLog();
            } else {
              boolean warned = host.maybeWarnBatteryOptimization();
              if (!warned && keyCount == 0 && !hasPassword)
                Toast.makeText(host, R.string.ssh_started_hint, Toast.LENGTH_LONG)
                    .show();
            }
          }, 2500);
        },
        error -> {
          sshButton.setEnabled(true);
          updateUi();
          Toast.makeText(host, host.getString(R.string.ssh_start_failed, error.getMessage()), Toast.LENGTH_LONG).show();
        });
  }

  private void copyCommand() {
    List<String> addresses = lanAddresses();
    if (addresses.isEmpty()) {
      Toast.makeText(host, R.string.ssh_not_connected, Toast.LENGTH_SHORT).show();
      return;
    }
    String command = commandFor(addresses.get(0));
    host.getSystemService(ClipboardManager.class)
        .setPrimaryClip(ClipData.newPlainText("ssh", command));
    Toast.makeText(host, host.getString(R.string.ssh_copied, command), Toast.LENGTH_SHORT).show();
  }

  private void addPublicKey() {
    AppCompatEditText input = new AppCompatEditText(host);
    input.setHint("ssh-ed25519 AAAA... user@host");
    input.setTypeface(Typeface.MONOSPACE);
    input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
    input.setMinLines(3);
    ClipData clip = host.getSystemService(ClipboardManager.class).getPrimaryClip();
    if (clip != null && clip.getItemCount() > 0) {
      CharSequence copied = clip.getItemAt(0).coerceToText(host);
      if (copied != null && copied.toString().trim().matches("^(ssh-|ecdsa-|sk-)\\S+ \\S+.*"))
        input.setText(copied.toString().trim());
    }
    new AlertDialog.Builder(host)
        .setTitle(R.string.ssh_add_key_row)
        .setMessage(R.string.ssh_add_key_message)
        .setView(input)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.ssh_add, (d, w) -> savePublicKeys(input.getText().toString()))
        .show();
  }

  private void savePublicKeys(String text) {
    StringBuilder keys = new StringBuilder();
    for (String line : text.split("\n")) {
      line = line.trim();
      if (line.matches("^(ssh-(ed25519|rsa|dss)|ecdsa-sha2-\\S+|sk-\\S+) \\S+.*"))
        keys.append(line).append('\n');
    }
    if (keys.length() == 0) {
      Toast.makeText(host, R.string.ssh_no_key_found, Toast.LENGTH_LONG).show();
      return;
    }
    File ssh = new File(new Rootfs(host).rootfs, "root/.ssh");
    File file = new File(ssh, "authorized_keys");
    try {
      ssh.mkdirs();
      android.system.Os.chmod(ssh.getAbsolutePath(), 0700);
      try (FileOutputStream out = new FileOutputStream(file, true)) {
        out.write(keys.toString().getBytes(StandardCharsets.UTF_8));
      }
      android.system.Os.chmod(file.getAbsolutePath(), 0600);
      Toast.makeText(host, R.string.ssh_key_added, Toast.LENGTH_SHORT).show();
    } catch (IOException | android.system.ErrnoException error) {
      Toast.makeText(host, host.getString(R.string.ssh_key_write_failed, error.getMessage()), Toast.LENGTH_LONG).show();
    }
    host.refreshStatus();
  }

  private void setRootPassword() {
    AppCompatEditText input = new AppCompatEditText(host);
    input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
        | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
    input.setHint(R.string.ssh_password_hint);
    new AlertDialog.Builder(host)
        .setTitle(R.string.ssh_password_title)
        .setMessage(R.string.ssh_password_message)
        .setView(input)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.ssh_save, (d, w) -> savePassword(input.getText().toString()))
        .show();
  }

  private void savePassword(String password) {
    if (password.length() < 6 || password.contains("\n") || password.contains(":")) {
      Toast.makeText(host, R.string.ssh_password_too_short, Toast.LENGTH_LONG).show();
      return;
    }
    // base64 传入，避免密码中的特殊字符被 shell 解释
    String encoded = android.util.Base64.encodeToString(
        ("root:" + password).getBytes(StandardCharsets.UTF_8),
        android.util.Base64.NO_WRAP);
    Async.run(host, "settings-password",
        () -> UbuntuProcess.runScript(host,
            "printf %s " + encoded + " | base64 -d | chpasswd && echo ok",
            UbuntuProcess.timeoutMs(20)),
        output -> {
          Toast.makeText(host,
              output.trim().endsWith("ok") ? host.getString(R.string.ssh_password_saved)
                  : host.getString(R.string.ssh_password_failed, output.trim()),
              Toast.LENGTH_LONG).show();
          host.refreshStatus();
        },
        error -> {
          Toast.makeText(host, host.getString(R.string.ssh_password_failed, error.getMessage()), Toast.LENGTH_LONG).show();
          host.refreshStatus();
        });
  }

  private void showLog() {
    String log = "";
    if (service != null) {
      File file = service.sshLog();
      try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
        long start = Math.max(0, in.length() - 8192);
        byte[] bytes = new byte[(int) (in.length() - start)];
        in.seek(start);
        in.readFully(bytes);
        log = new String(bytes, StandardCharsets.UTF_8);
      } catch (IOException missing) {
        log = "";
      }
    }
    AppCompatTextView view = text(
        log.isEmpty() ? host.getString(R.string.ssh_no_log) : log, 11, Theme.TEXT);
    view.setTypeface(Typeface.MONOSPACE);
    view.setTextIsSelectable(true);
    view.setPadding(dp(16), dp(8), dp(16), dp(8));
    ScrollView scroll = new ScrollView(host);
    scroll.addView(view);
    new AlertDialog.Builder(host)
        .setTitle(R.string.ssh_log_title).setView(scroll).setPositiveButton(R.string.ssh_close, null).show();
  }

  // ---------------------------------------------------------------- 视图工具

  private AppCompatTextView header(String title) {
    AppCompatTextView view = text(title, 13, Theme.ACCENT);
    view.setTypeface(Typeface.DEFAULT_BOLD);
    view.setPadding(0, UiViews.dp(host, 24), 0, UiViews.dp(host, 4));
    return view;
  }

  private AppCompatTextView header(@StringRes int titleRes) {
    return header(host.getString(titleRes));
  }

  private LinearLayout row(String title, View action) {
    return UiViews.row(host, title, action);
  }

  private LinearLayout row(@StringRes int titleRes, View action) {
    return row(host.getString(titleRes), action);
  }

  private AppCompatTextView subtitle(LinearLayout row) {
    return UiViews.subtitle(row);
  }

  private AppCompatButton actionButton() {
    AppCompatButton button = new AppCompatButton(host, null, 0);
    // AppCompatButton 无 borderless defStyleRes 构造：手动套水波纹背景复刻 borderless 观感
    TypedValue ripple = new TypedValue();
    host.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
    button.setBackgroundResource(ripple.resourceId);
    button.setAllCaps(false);
    button.setText("…");
    button.setTextColor(Theme.TEXT_DIM);
    return button;
  }

  private AppCompatTextView text(String value, int sp, int color) {
    return UiViews.text(host, value, sp, color);
  }

  private int dp(int value) {
    return UiViews.dp(host, value);
  }
}
