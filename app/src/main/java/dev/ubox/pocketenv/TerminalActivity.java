package dev.ubox.pocketenv;

import androidx.annotation.NonNull;
import dev.ubox.pocketenv.runtime.Rootfs;
import dev.ubox.pocketenv.runtime.TerminalService;
import dev.ubox.pocketenv.ui.EdgeToEdgeKt;
import dev.ubox.pocketenv.ui.LogcatSection;
import dev.ubox.pocketenv.ui.compose.components.DialogState;
import dev.ubox.pocketenv.ui.compose.terminal.SessionItem;
import dev.ubox.pocketenv.ui.compose.terminal.TerminalCallbacks;
import dev.ubox.pocketenv.ui.compose.terminal.TerminalComposeHostKt;
import dev.ubox.pocketenv.ui.compose.terminal.TerminalUiState;
import dev.ubox.pocketenv.util.AppExit;
import dev.ubox.pocketenv.util.Async;
import dev.ubox.pocketenv.util.CommandExecutor;
import dev.ubox.pocketenv.util.CommandStore;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.inputmethod.InputMethodManager;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 终端页：Compose 渲染外壳（标题栏、会话抽屉、额外按键），
 * {@link TerminalView} 由 AndroidView 承载；会话与命令操作仍在本类执行。
 */
public class TerminalActivity extends AppCompatActivity implements TerminalCallbacks {
  private static final String TAG = "PocketEnv";
  /** 项目页拉起 agent 的入口：intent 携带工作目录下要执行的命令 + 会话名。 */
  public static final String EXTRA_COMMAND = "command";
  public static final String EXTRA_NAME = "name";

  final TerminalUiState ui = new TerminalUiState();
  /** 设置页回传安装/卸载命令或重置请求。 */
  private final ActivityResultLauncher<Intent> settingsLauncher =
      registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        if (result.getResultCode() != RESULT_OK) return;
        Intent data = result.getData();
        if (data != null) handleSettingsResult(data);
      });

  private TerminalView terminalView;
  /** 项目页拉起 agent 时通过 intent 传入：在指定目录执行的命令与会话名，连接服务后消费一次。 */
  private String pendingCommand, pendingName;
  private CommandStore commandStore;
  private CommandExecutor commandExecutor;
  private TerminalService service;
  /** 终端菜单「采集日志」（logcat）逻辑。 */
  private LogcatSection logcatSection;
  private boolean bound;
  private int textSize;
  private boolean ctrlDown, altDown, shiftDown;

  /** 在项目目录拉起 agent 命令会话并附加；失败时回退到普通空会话。冷启动与温启动共用。 */
  private void runCommandSession(String command, String name) {
    try {
      TerminalSession session = service.createSession(sessionClient, name, command);
      attach(session);
    } catch (IOException | RuntimeException error) {
      Log.e(TAG, "agent session failed", error);
      Toast.makeText(this,
          getString(R.string.terminal_start_failed, error.getMessage()), Toast.LENGTH_LONG).show();
      newSession();
    }
  }

  private final ServiceConnection connection =
      new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
          service = ((TerminalService.LocalBinder) binder).service();
          service.setOnExit(TerminalActivity.this::finishAndRemoveTask);
          for (TerminalSession session : service.sessions())
            session.updateTerminalSessionClient(sessionClient);
          // 项目页拉起：用传入命令在指定目录开一个会话（无既有会话时），否则走默认逻辑
          if (pendingCommand != null) {
            String command = pendingCommand;
            String sessionName = pendingName;
            pendingCommand = null;
            pendingName = null;
            runCommandSession(command, sessionName);
            return;
          }
          List<TerminalSession> sessions = service.sessions();
          if (sessions.isEmpty()) newSession();
          else attach(sessions.get(sessions.size() - 1));
          refreshSessions();
          refreshCommands();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
          service = null;
          refreshSessions();
        }
      };

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    EdgeToEdgeKt.enablePocketEdgeToEdge(this);
    super.onCreate(savedInstanceState);

    terminalView = new TerminalView(this, null);
    terminalView.setFocusable(true);
    terminalView.setFocusableInTouchMode(true);
    textSize = (int) TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP, 12, getResources().getDisplayMetrics());
    terminalView.setTerminalViewClient(viewClient);
    terminalView.setTextSize(textSize);
    terminalView.setTypeface(Typeface.MONOSPACE);

    commandStore = new CommandStore(this);
    // 命令执行协作：当前会话 / 新建会话 / 写入（追加换行 + UTF-8）
    commandExecutor =
        new CommandExecutor(
            () -> terminalView.getCurrentSession(),
            this::createSessionAttached,
            (session, command) -> {
              byte[] data = (command + "\n").getBytes(StandardCharsets.UTF_8);
              session.write(data, 0, data.length);
            });

    // 菜单「采集日志」：上次为开则恢复采集
    logcatSection = new LogcatSection(this);
    logcatSection.restoreIfNeeded();
    ui.setLogcatRunning(logcatSection.isRunning());

    TerminalComposeHostKt.showTerminalCompose(this, ui, this, terminalView);

    if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED)
      requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 1);

    // 返回键：抽屉展开时先关抽屉，否则交回系统默认（走预测性返回手势）
    getOnBackPressedDispatcher().addCallback(this, backCallback);

    // 项目页「用某 agent 打开某项目」跳转进来时，携带了要在项目目录执行的命令
    consumeLaunchCommand(getIntent());

    // 启动页（ProjectActivity）已确保 rootfs 安装；此处兜底：万一缺失则回启动页重装
    if (!new Rootfs(this).isInstalled()) {
      startActivity(new Intent(this, ProjectActivity.class));
      finish();
      return;
    }
    startTerminal();
  }

  /**
   * 读取并暂存 intent 里的启动命令（项目页「用某 agent 打开某项目」）。
   * 命令在 {@link #connection} 连接服务后消费一次。冷启动（onCreate）与温启动
   * （onNewIntent，singleTask 复用已存活实例）都走这里，避免温启动丢命令。
   */
  private void consumeLaunchCommand(Intent intent) {
    if (intent == null) return;
    pendingCommand = intent.getStringExtra(EXTRA_COMMAND);
    pendingName = intent.getStringExtra(EXTRA_NAME);
  }

  /** singleTask 温启动：实例已存在时走 onNewIntent，需重新读取并消费启动命令。 */
  @Override
  protected void onNewIntent(@NonNull Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    consumeLaunchCommand(intent);
    // 服务通常已连接，直接消费；若尚未连接，留待 onServiceConnected 消费
    if (pendingCommand != null && service != null) {
      String command = pendingCommand;
      String sessionName = pendingName;
      pendingCommand = null;
      pendingName = null;
      runCommandSession(command, sessionName);
    }
  }

  /** 抽屉展开时拦截返回键关闭抽屉；未展开时不启用，返回键交给系统处理。 */
  private final OnBackPressedCallback backCallback =
      new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
          setDrawerOpen(false);
        }
      };

  /** 标题栏返回箭头：抽屉展开时先关抽屉，否则直接退回上一页。 */
  @Override
  public boolean onSupportNavigateUp() {
    if (ui.getDrawerOpen()) {
      setDrawerOpen(false);
    } else {
      finish();
    }
    return true;
  }

  @Override
  public void onBack() {
    onSupportNavigateUp();
  }

  /** 同步抽屉状态与返回键拦截（Compose 手势滑动时也会回调到这里）。 */
  private void setDrawerOpen(boolean open) {
    if (ui.getDrawerOpen() != open) ui.setDrawerOpen(open);
    backCallback.setEnabled(open);
  }

  @Override
  public void onDrawerChanged(boolean open) {
    setDrawerOpen(open);
  }

  @Override
  public void onToggleDrawer() {
    if (!ui.getDrawerOpen()) manageSessions();
    else setDrawerOpen(false);
  }

  @Override
  protected void onDestroy() {
    if (logcatSection != null) logcatSection.shutdown();
    if (service != null) {
      service.setOnExit(null);
      service.detachClient(new SilentSessionClient());
    }
    if (bound) unbindService(connection);
    bound = false;
    super.onDestroy();
  }

  private void showInstall(String text) {
    ui.setInstallVisible(true);
    ui.setInstallStatus(text);
    ui.setInstallProgress(0);
  }

  private void startTerminal() {
    ui.setInstallVisible(false);
    Intent intent = new Intent(this, TerminalService.class);
    startForegroundService(intent);
    if (!bound) bound = bindService(intent, connection, Context.BIND_AUTO_CREATE);
    else if (service != null && service.sessions().isEmpty()) newSession();
  }

  private void newSession() {
    if (service == null) return;
    createSessionAttached();
  }

  /** 新建会话并附加到终端；失败时提示并返回 null。 */
  private TerminalSession createSessionAttached() {
    try {
      TerminalSession session = service.createSession(sessionClient);
      attach(session);
      return session;
    } catch (IOException | RuntimeException error) {
      Log.e(TAG, "session failed", error);
      Toast.makeText(this, getString(R.string.terminal_start_failed, error.getMessage()), Toast.LENGTH_LONG).show();
      return null;
    }
  }

  private void attach(TerminalSession session) {
    terminalView.attachSession(session);
    terminalView.requestFocus();
    updateTitle();
    refreshSessions();
  }

  private void updateTitle() {
    TerminalSession session = terminalView.getCurrentSession();
    if (session == null) return;
    String name = sessionLabel(this, sessionNumber(session), session.mSessionName, session.getTitle());
    String title = session.isRunning() ? name : getString(R.string.terminal_title_exited, name);
    ui.setTitle(title);
    setTitle(title);
  }

  /** 会话在当前列表中的序号（从 1 开始）；回调时会话可能已被移除，兜底为 1。 */
  private int sessionNumber(TerminalSession session) {
    List<TerminalSession> sessions = service == null ? new ArrayList<>() : service.sessions();
    int index = sessions.indexOf(session);
    return index < 0 ? 1 : index + 1;
  }

  /** 无标题文字显示「会话N」，有标题文字显示「N. 名称 · 标题」（名称为安装任务的自定义名）。 */
  static String sessionLabel(Context context, int number, String name, String title) {
    String custom = name == null ? "" : name;
    String hint = title == null ? "" : title;
    if (custom.isEmpty()) return hint.isEmpty()
        ? context.getString(R.string.terminal_session_unnamed, number)
        : context.getString(R.string.terminal_session_numbered, number, hint);
    String label = context.getString(R.string.terminal_session_numbered, number, custom);
    return hint.isEmpty() ? label : label + " · " + hint;
  }

  /** 结束会话后统一选择接替会话；返回是否因没有剩余会话而新建了会话。 */
  private boolean afterSessionRemoved(boolean wasCurrent) {
    List<TerminalSession> sessions = service == null ? new ArrayList<>() : service.sessions();
    if (sessions.isEmpty()) {
      newSession();
      return true;
    }
    if (wasCurrent) attach(sessions.get(sessions.size() - 1));
    return false;
  }

  /** 已退出的会话保留输出，按回车后才关闭，便于看到错误信息。 */
  private boolean closeIfFinished(TerminalSession session) {
    if (session == null || session.isRunning() || service == null) return false;
    service.removeSession(session);
    afterSessionRemoved(true);
    refreshSessions();
    return true;
  }

  // ---------------------------------------------------------------- 菜单动作

  @Override
  public void onOpenSettings() {
    settingsLauncher.launch(new Intent(this, SettingsActivity.class));
  }

  @Override
  public void onShowKeyboard() {
    showKeyboard();
  }

  @Override
  public void onToggleWakeLock() {
    if (service == null) return;
    service.setWakeLock(!service.isWakeLockHeld());
    ui.setWakeLock(service.isWakeLockHeld());
  }

  /** 菜单「采集日志」：开关 logcat 子进程，开启后提示可点「查看日志」。 */
  @Override
  public void onToggleLogcat() {
    boolean running;
    try {
      running = logcatSection.toggle();
    } catch (Exception error) {
      ui.setLogcatRunning(false);
      Toast.makeText(this,
          getString(R.string.terminal_logcat_failed, error.getMessage()), Toast.LENGTH_LONG).show();
      return;
    }
    ui.setLogcatRunning(running);
    Toast.makeText(this,
        running ? R.string.terminal_logcat_started : R.string.terminal_logcat_stopped,
        Toast.LENGTH_SHORT).show();
  }

  /** 菜单「查看日志」：弹出缓冲内的本应用日志。 */
  @Override
  public void onViewLogcat() {
    String log = logcatSection.snapshot();
    long dropped = logcatSection.dropped();
    String text;
    if (log.isEmpty()) {
      text = getString(R.string.terminal_logcat_empty);
    } else {
      text = dropped > 0
          ? getString(R.string.terminal_logcat_truncated, dropped) + "\n\n" + log
          : log;
    }
    ui.setDialog(new DialogState.Output(
        getString(R.string.terminal_logcat_title),
        text,
        true,
        false,
        this::dismissDialog));
  }

  @Override
  public void onRestartEnvironment() {
    if (service != null) confirmRestart();
  }

  @Override
  public void onExit() {
    ui.setDialog(AppExit.confirmState(this, this::dismissDialog, service));
  }

  /** 重启：结束全部会话并启动一个新会话（前台服务保持运行）。 */
  private void confirmRestart() {
    ui.setDialog(new DialogState.Confirm(
        getString(R.string.terminal_restart_title),
        getString(R.string.terminal_restart_message),
        getString(R.string.terminal_restart),
        true,
        getString(R.string.dialog_cancel),
        this::dismissDialog,
        () -> {
          dismissDialog();
          restartAll();
        }));
  }

  /** 结束全部会话，再开一个新会话；前台服务不停止。 */
  private void restartAll() {
    if (service == null) return;
    for (TerminalSession s : new ArrayList<>(service.sessions())) service.removeSession(s);
    newSession();
    refreshSessions();
  }

  private void handleSettingsResult(Intent data) {
    if (data.getBooleanExtra(SettingsActivity.EXTRA_RESET, false)) {
      resetEnvironment();
      return;
    }
    String name = data.getStringExtra(SettingsActivity.EXTRA_NAME);
    String command = data.getStringExtra(SettingsActivity.EXTRA_COMMAND);
    if (service == null || command == null) return;
    try {
      attach(service.createSession(sessionClient, name, command));
    } catch (IOException | RuntimeException error) {
      Log.e(TAG, "install session failed", error);
      Toast.makeText(this, getString(R.string.terminal_start_failed, error.getMessage()), Toast.LENGTH_LONG).show();
    }
  }

  /** 会话管理侧边栏抽屉：每行一个会话，可切换或结束。 */
  private void manageSessions() {
    if (service == null) return;
    if (service.sessions().isEmpty()) {
      newSession();
      return;
    }
    refreshCommands();
    refreshSessions();
    setDrawerOpen(true);
  }

  // ---------------------------------------------------------------- 命令与会话

  /** 刷新抽屉命令列表（从持久化存储读取）。 */
  private void refreshCommands() {
    ui.setCommands(commandStore.load());
  }

  /** 刷新抽屉会话快照与唤醒状态。 */
  private void refreshSessions() {
    List<SessionItem> items = new ArrayList<>();
    if (service != null) {
      TerminalSession current = terminalView.getCurrentSession();
      for (TerminalSession session : new ArrayList<>(service.sessions())) {
        String name = sessionLabel(this, sessionNumber(session), session.mSessionName, session.getTitle());
        items.add(new SessionItem(name, session.isRunning(), session == current));
      }
      ui.setWakeLock(service.isWakeLockHeld());
    }
    ui.setSessions(items);
  }

  @Override
  public void onRunCommand(int index) {
    if (service == null) return;
    List<String> commands = commandStore.load();
    if (index < 0 || index >= commands.size()) return;
    if (commandExecutor.execute(commands.get(index))) setDrawerOpen(false);
  }

  @Override
  public void onNewCommand() {
    promptCommand(getString(R.string.terminal_new_command), "", this::addCommand);
  }

  @Override
  public void onEditCommand(int index) {
    List<String> commands = commandStore.load();
    if (index < 0 || index >= commands.size()) return;
    promptCommand(getString(R.string.terminal_edit_command), commands.get(index),
        text -> updateCommand(index, text));
  }

  @Override
  public void onDeleteCommand(int index) {
    List<String> commands = commandStore.load();
    if (index < 0 || index >= commands.size()) return;
    String command = commands.get(index);
    ui.setDialog(new DialogState.Confirm(
        getString(R.string.terminal_delete_command_title),
        command,
        getString(R.string.terminal_delete),
        true,
        getString(R.string.dialog_cancel),
        this::dismissDialog,
        () -> {
          dismissDialog();
          List<String> next = new ArrayList<>(commandStore.load());
          if (index < next.size()) next.remove(index);
          commandStore.save(next);
          refreshCommands();
        }));
  }

  /** 命令输入弹窗：新建预填为空，编辑预填原命令；空输入不保存。 */
  private void promptCommand(String title, String initial, CommandCallback onOk) {
    ui.setDialog(new DialogState.Input(
        title,
        getString(R.string.terminal_command_hint),
        initial,
        getString(R.string.terminal_ok),
        null,
        this::dismissDialog,
        text -> {
          dismissDialog();
          String command = text.trim();
          if (!command.isEmpty()) onOk.onResult(command);
        }));
  }

  private void addCommand(String command) {
    List<String> commands = new ArrayList<>(commandStore.load());
    commands.add(command);
    commandStore.save(commands);
    refreshCommands();
  }

  private void updateCommand(int index, String command) {
    List<String> commands = new ArrayList<>(commandStore.load());
    if (index < 0 || index >= commands.size()) return;
    commands.set(index, command);
    commandStore.save(commands);
    refreshCommands();
  }

  /** 命令输入回调，避免依赖 java.util.function（desugar 差异）。 */
  private interface CommandCallback {
    void onResult(String command);
  }

  @Override
  public void onNewSession() {
    setDrawerOpen(false);
    newSession();
  }

  @Override
  public void onSwitchSession(int index) {
    if (service == null) return;
    List<TerminalSession> sessions = service.sessions();
    if (index < 0 || index >= sessions.size()) return;
    attach(sessions.get(index));
    setDrawerOpen(false);
  }

  @Override
  public void onStopSession(int index) {
    if (service == null) return;
    List<TerminalSession> sessions = service.sessions();
    if (index < 0 || index >= sessions.size()) return;
    deleteSession(sessions.get(index));
  }

  /** 结束会话；运行中的会话先确认，避免误点终止正在执行的安装或编译。 */
  private void deleteSession(TerminalSession session) {
    if (service == null) return;
    if (!session.isRunning()) {
      doDeleteSession(session);
      return;
    }
    String sessionTitle = sessionLabel(this, sessionNumber(session), session.mSessionName, session.getTitle());
    ui.setDialog(new DialogState.Confirm(
        getString(R.string.terminal_stop_running_title),
        getString(R.string.terminal_stop_running_message, sessionTitle),
        getString(R.string.terminal_stop),
        true,
        getString(R.string.dialog_cancel),
        this::dismissDialog,
        () -> {
          dismissDialog();
          doDeleteSession(session);
        }));
  }

  private void doDeleteSession(TerminalSession session) {
    if (service == null) return;
    boolean current = session == terminalView.getCurrentSession();
    service.removeSession(session);
    if (afterSessionRemoved(current)) setDrawerOpen(false);
    refreshSessions();
  }

  /** 设置页确认重置后回调：删除整个环境，再回启动页重新解压安装。 */
  private void resetEnvironment() {
    if (service != null) {
      service.setOnExit(null);
      for (TerminalSession s : new ArrayList<>(service.sessions())) service.removeSession(s);
    }
    showInstall(getString(R.string.terminal_deleting_old));
    Async.run(this, "rootfs-reset",
        () -> {
          new Rootfs(this).delete();
          return null;
        },
        ignored -> {
          if (service != null) service.setOnExit(TerminalActivity.this::finishAndRemoveTask);
          // 重装流程统一走启动页（源选择 + 下载 + 解压）
          startActivity(new Intent(this, ProjectActivity.class));
          finish();
        },
        error -> ui.setInstallStatus(getString(R.string.terminal_delete_failed, error.getMessage())));
  }

  private void showKeyboard() {
    terminalView.requestFocus();
    getSystemService(InputMethodManager.class).showSoftInput(terminalView, 0);
  }

  // ---------------------------------------------------------------- 额外按键

  /** 额外按键点击：修饰键切换状态，其余直接发送按键/控制序列。 */
  @Override
  public void onExtraKey(String label) {
    switch (label) {
      case "SHIFT":
        shiftDown = !shiftDown;
        refreshModifiers();
        break;
      case "CTRL":
        ctrlDown = !ctrlDown;
        refreshModifiers();
        break;
      case "ALT":
        altDown = !altDown;
        refreshModifiers();
        break;
      case "ESC": sendKey(KeyEvent.KEYCODE_ESCAPE); break;
      case "TAB": sendKey(KeyEvent.KEYCODE_TAB); break;
      case "ENTER": sendKey(KeyEvent.KEYCODE_ENTER); break;
      case "BKSPACE": sendKey(KeyEvent.KEYCODE_DEL); break;
      case "DEL": sendKey(KeyEvent.KEYCODE_FORWARD_DEL); break;
      case " ← ": sendKey(KeyEvent.KEYCODE_DPAD_LEFT); break;
      case " ↓ ": sendKey(KeyEvent.KEYCODE_DPAD_DOWN); break;
      case " ↑ ": sendKey(KeyEvent.KEYCODE_DPAD_UP); break;
      case " → ": sendKey(KeyEvent.KEYCODE_DPAD_RIGHT); break;
      case "HOME": sendKey(KeyEvent.KEYCODE_MOVE_HOME); break;
      case "END": sendKey(KeyEvent.KEYCODE_MOVE_END); break;
      // 常用 Ctrl 组合一键直达，避免先点 CTRL 粘滞键再找字母
      case "CLEAR(^L)": terminalView.inputCodePoint('L', true, false); break;
      case "BREAK(^C)": terminalView.inputCodePoint('C', true, false); break;
      default: break;
    }
  }

  /** 标签的近似视觉宽度（dp）：中文按 12、大写字母 7.4、其余 6，再加左右各 2dp padding。 */
  public static float keyWeight(String label) {
    float width = 4;
    for (int i = 0; i < label.length(); i++) {
      char c = label.charAt(i);
      width += c > 127 ? 12 : (Character.isUpperCase(c) ? 7.4f : 6);
    }
    return width;
  }

  private void sendKey(int keyCode) {
    terminalView.onKeyDown(keyCode, new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
  }

  private void refreshModifiers() {
    ui.setCtrlDown(ctrlDown);
    ui.setAltDown(altDown);
    ui.setShiftDown(shiftDown);
  }

  private void dismissDialog() {
    ui.setDialog(null);
  }

  // ---------------------------------------------------------------- Termux 回调

  private final TerminalViewClient viewClient =
      new TerminalViewClient() {
        @Override
        public float onScale(float scale) {
          if (scale < 0.9f || scale > 1.1f) {
            int step = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 1, getResources().getDisplayMetrics());
            int min = step * 6, max = step * 32;
            textSize = Math.max(min, Math.min(max, textSize + (scale > 1f ? step : -step)));
            terminalView.setTextSize(textSize);
            return 1.0f;
          }
          return scale;
        }

        @Override
        public void onSingleTapUp(MotionEvent e) {
          showKeyboard();
        }

        @Override
        public boolean shouldBackButtonBeMappedToEscape() {
          return false;
        }

        @Override
        public boolean shouldEnforceCharBasedInput() {
          return true;
        }

        @Override
        public boolean shouldUseCtrlSpaceWorkaround() {
          return false;
        }

        @Override
        public boolean isTerminalViewSelected() {
          return true;
        }

        @Override
        public void copyModeChanged(boolean copyMode) {}

        @Override
        public boolean onKeyDown(int keyCode, KeyEvent e, TerminalSession session) {
          if (keyCode == KeyEvent.KEYCODE_ENTER && closeIfFinished(session)) return true;
          return false;
        }

        @Override
        public boolean onKeyUp(int keyCode, KeyEvent e) {
          return false;
        }

        @Override
        public boolean onLongPress(MotionEvent event) {
          return false;
        }

        // 与 Termux 一致：读取即消费，粘滞键只作用于下一次按键
        @Override
        public boolean readControlKey() {
          boolean value = ctrlDown;
          if (value) {
            ctrlDown = false;
            refreshModifiers();
          }
          return value;
        }

        @Override
        public boolean readAltKey() {
          boolean value = altDown;
          if (value) {
            altDown = false;
            refreshModifiers();
          }
          return value;
        }

        @Override
        public boolean readShiftKey() {
          boolean value = shiftDown;
          if (value) {
            shiftDown = false;
            refreshModifiers();
          }
          return value;
        }

        @Override
        public boolean readFnKey() {
          return false;
        }

        @Override
        public boolean onCodePoint(int codePoint, boolean ctrlDown, TerminalSession session) {
          return (codePoint == '\r' || codePoint == '\n') && closeIfFinished(session);
        }

        @Override
        public void onEmulatorSet() {}

        @Override
        public void logError(String tag, String message) {
          Log.e(tag, message);
        }

        @Override
        public void logWarn(String tag, String message) {
          Log.w(tag, message);
        }

        @Override
        public void logInfo(String tag, String message) {
          Log.i(tag, message);
        }

        @Override
        public void logDebug(String tag, String message) {}

        @Override
        public void logVerbose(String tag, String message) {}

        @Override
        public void logStackTraceWithMessage(String tag, String message, Exception e) {
          Log.e(tag, message, e);
        }

        @Override
        public void logStackTrace(String tag, Exception e) {
          Log.e(tag, "error", e);
        }
      };

  private final TerminalSessionClient sessionClient =
      new SilentSessionClient() {
        @Override
        public void onTextChanged(TerminalSession session) {
          if (session == terminalView.getCurrentSession()) terminalView.onScreenUpdated();
        }

        @Override
        public void onTitleChanged(TerminalSession session) {
          if (session == terminalView.getCurrentSession()) updateTitle();
        }

        @Override
        public void onSessionFinished(TerminalSession session) {
          if (session == terminalView.getCurrentSession()) updateTitle();
          refreshSessions();
        }

        @Override
        public void onCopyTextToClipboard(TerminalSession session, String text) {
          getSystemService(ClipboardManager.class)
              .setPrimaryClip(ClipData.newPlainText("terminal", text));
        }

        @Override
        public void onPasteTextFromClipboard(TerminalSession session) {
          ClipData clip = getSystemService(ClipboardManager.class).getPrimaryClip();
          if (clip == null || clip.getItemCount() == 0 || session == null) return;
          CharSequence text = clip.getItemAt(0).coerceToText(TerminalActivity.this);
          if (text != null && session.getEmulator() != null)
            session.getEmulator().paste(text.toString());
        }

        @Override
        public void onColorsChanged(TerminalSession session) {
          if (session == terminalView.getCurrentSession()) terminalView.invalidate();
        }
      };

  /** Activity 不在时使用的空回调。 */
  static class SilentSessionClient implements TerminalSessionClient {
    @Override public void onTextChanged(TerminalSession session) {}
    @Override public void onTitleChanged(TerminalSession session) {}
    @Override public void onSessionFinished(TerminalSession session) {}
    @Override public void onCopyTextToClipboard(TerminalSession session, String text) {}
    @Override public void onPasteTextFromClipboard(TerminalSession session) {}
    @Override public void onBell(TerminalSession session) {}
    @Override public void onColorsChanged(TerminalSession session) {}
    @Override public void onTerminalCursorStateChange(boolean state) {}
    @Override public Integer getTerminalCursorStyle() { return null; }
    @Override public void logError(String tag, String message) { Log.e(tag, message); }
    @Override public void logWarn(String tag, String message) { Log.w(tag, message); }
    @Override public void logInfo(String tag, String message) {}
    @Override public void logDebug(String tag, String message) {}
    @Override public void logVerbose(String tag, String message) {}
    @Override public void logStackTraceWithMessage(String tag, String message, Exception e) { Log.e(tag, message, e); }
    @Override public void logStackTrace(String tag, Exception e) { Log.e(tag, "error", e); }
  }
}
