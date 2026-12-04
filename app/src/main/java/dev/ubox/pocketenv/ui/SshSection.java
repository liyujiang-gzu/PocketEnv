package dev.ubox.pocketenv.ui;

import dev.ubox.pocketenv.R;
import dev.ubox.pocketenv.activity.SettingsActivity;
import dev.ubox.pocketenv.runtime.Rootfs;
import dev.ubox.pocketenv.runtime.TerminalService;
import dev.ubox.pocketenv.runtime.UbuntuProcess;
import dev.ubox.pocketenv.ui.compose.components.DialogState;
import dev.ubox.pocketenv.ui.compose.settings.SettingsUiState;
import dev.ubox.pocketenv.util.Async;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.util.Base64;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 设置页「局域网访问」（SSH）逻辑：启停、公钥/密码管理、日志。
 *
 * <p>UI 由 Compose 渲染，本类只更新 {@link SettingsUiState} 与弹窗状态。
 * SSH 状态数据由 SettingsActivity 检测后通过 {@link #updateStatus} 推入。
 */
public final class SshSection {
  private final SettingsActivity host;
  private final SettingsUiState state;
  private TerminalService service;
  private boolean installed;
  private int keyCount;
  private boolean hasPassword;

  public SshSection(SettingsActivity host, SettingsUiState state) {
    this.host = host;
    this.state = state;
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

  private void updateUi() {
    boolean running = service != null && service.isSshRunning();
    state.setSshInstalled(installed);
    state.setSshRunning(running);
    state.setSshKeyCount(keyCount);
    state.setSshHasPassword(hasPassword);
    state.setSshCommands(lanAddresses());
  }

  private static String commandFor(String address) {
    return "ssh root@" + address + " -p " + TerminalService.SSH_PORT;
  }

  /** Wi-Fi / 以太网 / 热点上的 IPv4 地址，不含蜂窝和 VPN 隧道。 */
  static List<String> lanAddresses() {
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

  public void toggle() {
    if (state.getSshBusy()) return;
    if (!installed) {
      host.runInTerminal(host.getString(R.string.ssh_install_action), "ubox-install apt openssh-server");
      return;
    }
    TerminalService bound = service;
    if (bound == null) return;
    state.setSshBusy(true);
    if (bound.isSshRunning()) {
      Async.run(host, "settings-ssh-stop",
          bound::stopSsh,
          freed -> {
            state.setSshBusy(false);
            updateUi();
            if (!freed)
              Toast.makeText(host,
                  host.getString(R.string.ssh_port_busy, TerminalService.SSH_PORT), Toast.LENGTH_LONG)
                  .show();
          },
          error -> {
            state.setSshBusy(false);
            updateUi();
          });
      return;
    }
    Async.run(host, "settings-ssh-start",
        () -> {
          bound.startSsh();
          return null;
        },
        ignored -> {
          // sshd 启动需要一两秒，之后检查它是否还活着
          state.setSshBusy(true);
          updateUi();
          new android.os.Handler(host.getMainLooper()).postDelayed(() -> {
            state.setSshBusy(false);
            updateUi();
            if (service != null && !service.isSshRunning()) {
              showLog();
            } else {
              boolean warned = host.maybeWarnBatteryOptimization();
              if (!warned && keyCount == 0 && !hasPassword)
                Toast.makeText(host, R.string.ssh_started_hint, Toast.LENGTH_LONG).show();
            }
          }, 2500);
        },
        error -> {
          state.setSshBusy(false);
          updateUi();
          Toast.makeText(host, host.getString(R.string.ssh_start_failed, error.getMessage()), Toast.LENGTH_LONG).show();
        });
  }

  public void copyCommand() {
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

  public void addPublicKey() {
    String initial = "";
    ClipData clip = host.getSystemService(ClipboardManager.class).getPrimaryClip();
    if (clip != null && clip.getItemCount() > 0) {
      CharSequence copied = clip.getItemAt(0).coerceToText(host);
      if (copied != null && copied.toString().trim().matches("^(ssh-|ecdsa-|sk-)\\S+ \\S+.*"))
        initial = copied.toString().trim();
    }
    state.setDialog(new DialogState.Form(
        host.getString(R.string.ssh_add_key_row),
        host.getString(R.string.ssh_add_key_message),
        Arrays.asList(new DialogState.Field(
            host.getString(R.string.ssh_public_key_label), initial, false, true)),
        host.getString(R.string.ssh_add),
        null,
        this::dismissDialog,
        values -> savePublicKeys(values.get(0))));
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

  public void setRootPassword() {
    state.setDialog(new DialogState.Form(
        host.getString(R.string.ssh_password_title),
        host.getString(R.string.ssh_password_message),
        Arrays.asList(new DialogState.Field(
            host.getString(R.string.ssh_password_label), "", true, false)),
        host.getString(R.string.ssh_save),
        null,
        this::dismissDialog,
        values -> savePassword(values.get(0))));
  }

  private void savePassword(String password) {
    if (password.length() < 6 || password.contains("\n") || password.contains(":")) {
      Toast.makeText(host, R.string.ssh_password_too_short, Toast.LENGTH_LONG).show();
      return;
    }
    // base64 传入，避免密码中的特殊字符被 shell 解释
    String encoded = Base64.encodeToString(
        ("root:" + password).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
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

  public void showLog() {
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
    state.setDialog(new DialogState.Output(
        host.getString(R.string.ssh_log_title),
        log.isEmpty() ? host.getString(R.string.ssh_no_log) : log,
        true,
        false,
        this::dismissDialog));
  }

  private void dismissDialog() {
    state.setDialog(null);
  }
}
