package dev.ubox.pocketenv;

import dev.ubox.pocketenv.runtime.Rootfs;
import dev.ubox.pocketenv.runtime.RootfsDownloader;
import dev.ubox.pocketenv.runtime.TerminalService;
import dev.ubox.pocketenv.ui.EdgeToEdge;
import dev.ubox.pocketenv.ui.Theme;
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
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.appcompat.widget.AppCompatRadioButton;
import androidx.appcompat.widget.AppCompatTextView;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {
  private static final String TAG = "PocketEnv";
  private static final int REQUEST_SETTINGS = 2;
  /** 第二行单字符符号键额外权重：估算宽度 10，加宽到 14，降低相邻键误触。 */
  private static final float SYMBOL_EXTRA_WEIGHT = 4f;

  private TerminalView terminalView;
  private View installPanel, extraKeysScroll;
  private View drawerScrim;
  private LinearLayout sessionDrawer, sessionList, commandList;
  private CommandStore commandStore;
  private CommandExecutor commandExecutor;
  private AppCompatTextView installStatus;
  private ProgressBar installProgress;
  private AppCompatButton installRetry;
  private TerminalService service;
  private boolean bound;
  private int textSize;
  private boolean ctrlDown, altDown, shiftDown;
  private AppCompatButton ctrlButton, altButton, shiftButton;

  private final ServiceConnection connection =
      new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
          service = ((TerminalService.LocalBinder) binder).service();
          service.setOnExit(MainActivity.this::finishAndRemoveTask);
          for (TerminalSession session : service.sessions())
            session.updateTerminalSessionClient(sessionClient);
          List<TerminalSession> sessions = service.sessions();
          if (sessions.isEmpty()) newSession();
          else attach(sessions.get(sessions.size() - 1));
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
          service = null;
        }
      };

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);
    setSupportActionBar(findViewById(R.id.toolbar));
    EdgeToEdge.padForSystemBars(findViewById(R.id.root));
    terminalView = findViewById(R.id.terminal);
    installPanel = findViewById(R.id.install_panel);
    installStatus = findViewById(R.id.install_status);
    installProgress = findViewById(R.id.install_progress);
    installRetry = findViewById(R.id.install_retry);
    extraKeysScroll = findViewById(R.id.extra_keys_scroll);
    drawerScrim = findViewById(R.id.drawer_scrim);
    sessionDrawer = findViewById(R.id.session_drawer);
    sessionList = findViewById(R.id.session_list);
    commandList = findViewById(R.id.command_list);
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
    drawerScrim.setOnClickListener(v -> closeSessionDrawer());
    findViewById(R.id.drawer_new_command)
        .setOnClickListener(
            v -> {
              newCommand();
            });
    findViewById(R.id.drawer_new_session)
        .setOnClickListener(
            v -> {
              closeSessionDrawer();
              newSession();
            });

    textSize = (int) TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP, 12, getResources().getDisplayMetrics());
    terminalView.setTerminalViewClient(viewClient);
    terminalView.setTextSize(textSize);
    terminalView.setTypeface(Typeface.MONOSPACE);
    buildExtraKeys();
    installRetry.setOnClickListener(v -> ensureInstalledThenStart());

    if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED)
      requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 1);

    // 返回键：抽屉展开时先关抽屉，否则交回系统默认（走预测性返回手势）
    getOnBackPressedDispatcher().addCallback(this, backCallback);

    ensureInstalledThenStart();
  }

  /** 抽屉展开时拦截返回键关闭抽屉；未展开时不启用，返回键交给系统处理。 */
  private final OnBackPressedCallback backCallback =
      new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
          closeSessionDrawer();
        }
      };

  /** 按当前抽屉状态同步返回键回调是否启用。 */
  private void refreshBackCallback() {
    backCallback.setEnabled(sessionDrawer != null
        && sessionDrawer.getVisibility() == View.VISIBLE);
  }

  @Override
  protected void onDestroy() {
    if (service != null) {
      service.setOnExit(null);
      service.detachClient(new SilentSessionClient());
    }
    if (bound) unbindService(connection);
    bound = false;
    super.onDestroy();
  }

  // ---------------------------------------------------------------- 安装与启动

  private void ensureInstalledThenStart() {
    Rootfs rootfs = new Rootfs(this);
    if (rootfs.isInstalled()) {
      startTerminal();
      return;
    }
    // 未安装：先让用户选下载源（或自定义地址）再下载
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

  /** 下载并解压 Ubuntu rootfs。customUrl 非空时优先使用自定义地址。 */
  private void install(int sourceIndex, String customUrl) {
    showInstall(getString(R.string.main_preparing_download));
    Async.run(this, "rootfs-install", () -> {
          File tarball =
              new RootfsDownloader(this)
                  .download(sourceIndex, customUrl,
                      (done, total) -> runOnUiThread(() -> {
                        installStatus.setText(R.string.rootfs_downloading);
                        installProgress.setProgress(total > 0 ? (int) (done * 1000 / total) : 0);
                      }));
          new Rootfs(this).install(this, tarball, (stage, done, total) ->
              runOnUiThread(() -> {
                installStatus.setText(stage);
                installProgress.setProgress(total > 0 ? (int) (done * 1000 / total) : 0);
              }));
          return null;
        },
        ignored -> startTerminal(),
        error -> {
          installStatus.setText(getString(R.string.install_failed, error.getMessage()));
          installRetry.setVisibility(View.VISIBLE);
        });
  }

  private void showInstall(String text) {
    installPanel.setVisibility(View.VISIBLE);
    installRetry.setVisibility(View.GONE);
    terminalView.setVisibility(View.GONE);
    extraKeysScroll.setVisibility(View.GONE);
    installStatus.setText(text);
    installProgress.setProgress(0);
  }

  private void startTerminal() {
    installPanel.setVisibility(View.GONE);
    terminalView.setVisibility(View.VISIBLE);
    extraKeysScroll.setVisibility(View.VISIBLE);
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
      Toast.makeText(this, getString(R.string.main_start_failed, error.getMessage()), Toast.LENGTH_LONG).show();
      return null;
    }
  }

  private void attach(TerminalSession session) {
    terminalView.attachSession(session);
    terminalView.requestFocus();
    updateTitle();
  }

  private void updateTitle() {
    TerminalSession session = terminalView.getCurrentSession();
    if (session == null) return;
    String name = sessionLabel(this, sessionNumber(session), session.mSessionName, session.getTitle());
    setTitle(session.isRunning() ? name : getString(R.string.main_title_exited, name));
  }

  /** 会话在当前列表中的序号（从 1 开始）；回调时会话可能已被移除，兜底为 1。 */
  private int sessionNumber(TerminalSession session) {
    List<TerminalSession> sessions = service == null ? List.of() : service.sessions();
    int index = sessions.indexOf(session);
    return index < 0 ? 1 : index + 1;
  }

  /** 无标题文字显示「会话N」，有标题文字显示「N. 名称 · 标题」（名称为安装任务的自定义名）。 */
  static String sessionLabel(Context context, int number, String name, String title) {
    String custom = name == null ? "" : name;
    String hint = title == null ? "" : title;
    if (custom.isEmpty()) return hint.isEmpty()
        ? context.getString(R.string.main_session_unnamed, number)
        : context.getString(R.string.main_session_numbered, number, hint);
    String label = context.getString(R.string.main_session_numbered, number, custom);
    return hint.isEmpty() ? label : label + " · " + hint;
  }

  /** 结束会话后统一选择接替会话；返回是否因没有剩余会话而新建了会话。 */
  private boolean afterSessionRemoved(boolean wasCurrent) {
    List<TerminalSession> sessions = service == null ? List.of() : service.sessions();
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
    return true;
  }

  // ---------------------------------------------------------------- 菜单

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.main, menu);
    return true;
  }

  @Override
  public boolean onPrepareOptionsMenu(Menu menu) {
    menu.findItem(R.id.menu_wakelock).setChecked(service != null && service.isWakeLockHeld());
    return super.onPrepareOptionsMenu(menu);
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    int id = item.getItemId();
    if (id == R.id.menu_sessions) manageSessions();
    else if (id == R.id.menu_settings)
      startActivityForResult(new Intent(this, SettingsActivity.class), REQUEST_SETTINGS);
    else if (id == R.id.menu_keyboard) showKeyboard();
    else if (id == R.id.menu_wakelock && service != null) service.setWakeLock(!item.isChecked());
    else if (id == R.id.menu_restart && service != null) confirmRestart();
    else if (id == R.id.menu_exit && service != null) confirmExit();
    else return super.onOptionsItemSelected(item);
    return true;
  }

  /** 重启：结束全部会话并启动一个新会话（前台服务保持运行）。 */
  private void confirmRestart() {
    new AlertDialog.Builder(this)
        .setTitle(R.string.main_restart_title)
        .setMessage(R.string.main_restart_message)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.main_restart, (d, w) -> restartAll())
        .show();
  }

  /** 结束全部会话，再开一个新会话；前台服务不停止。 */
  private void restartAll() {
    if (service == null) return;
    for (TerminalSession s : List.copyOf(service.sessions())) service.removeSession(s);
    newSession();
  }

  /** 退出：确认后结束全部会话、停止前台服务，并杀掉应用进程（彻底退出 JVM）。 */
  private void confirmExit() {
    new AlertDialog.Builder(this)
        .setTitle(R.string.main_exit_title)
        .setMessage(R.string.main_exit_message)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.main_exit, (d, w) -> exitApp())
        .show();
  }

  /** 结束全部会话并杀掉应用进程；service 已断连时也兜底直接杀进程。 */
  private void exitApp() {
    if (service != null) {
      // onExit 在 service.exit() 末尾触发：先 finish 移除任务，再彻底结束进程
      service.setOnExit(this::finishAndKillProcess);
      service.exit();
    } else {
      finishAndKillProcess();
    }
  }

  /** 从最近任务移除并杀掉当前进程，确保 JVM/ART 真正退出、不留后台残留。 */
  private void finishAndKillProcess() {
    finishAndRemoveTask();
    android.os.Process.killProcess(android.os.Process.myPid());
    System.exit(0);
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode != REQUEST_SETTINGS || resultCode != RESULT_OK || data == null) return;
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
      Toast.makeText(this, getString(R.string.main_start_failed, error.getMessage()), Toast.LENGTH_LONG).show();
    }
  }

  /** 会话管理侧边栏抽屉：从右侧滑入，每行一个会话，可切换或结束。 */
  private void manageSessions() {
    if (service == null) return;
    if (service.sessions().isEmpty()) {
      newSession();
      return;
    }
    refreshCommandList();
    refreshSessionList();
    sessionDrawer.setVisibility(View.VISIBLE);
    drawerScrim.setVisibility(View.VISIBLE);
    refreshBackCallback(); // 抽屉展开，启用返回键拦截
    // 视图刚从 gone 变可见，宽度尚未量出，布局后再做滑入动画（左侧抽屉从屏左滑入）
    sessionDrawer.post(
        () -> {
          sessionDrawer.setTranslationX(-sessionDrawer.getWidth());
          sessionDrawer.animate().translationX(0f).setDuration(200).start();
          drawerScrim.setAlpha(0f);
          drawerScrim.animate().alpha(1f).setDuration(200).start();
        });
  }

  private void closeSessionDrawer() {
    if (sessionDrawer.getVisibility() != View.VISIBLE) return;
    refreshBackCallback(); // 抽屉收起中，先停用返回键拦截
    sessionDrawer
        .animate()
        .translationX(-sessionDrawer.getWidth())
        .setDuration(200)
        .withEndAction(
            () -> {
              sessionDrawer.setVisibility(View.GONE);
              drawerScrim.setVisibility(View.GONE);
            })
        .start();
    drawerScrim.animate().alpha(0f).setDuration(200).start();
  }

  // ---------------------------------------------------------------- 命令与会话（命令区）

  /** 重新填充抽屉里的命令列表（位于会话列表之前）。 */
  private void refreshCommandList() {
    commandList.removeAllViews();
    List<String> commands = commandStore.load();
    if (commands.isEmpty()) {
      // 无命令时用暗灰占位文本提示，避免「命令」标题下留一片空白
      commandList.addView(emptyHint(getString(R.string.main_no_commands)));
      return;
    }
    for (int i = 0; i < commands.size(); i++) {
      commandList.addView(commandRow(commands.get(i), i));
    }
  }

  /** 抽屉列表的空态占位：不可点击的暗灰说明文字。 */
  private AppCompatTextView emptyHint(String text) {
    AppCompatTextView view = new AppCompatTextView(this);
    view.setText(text);
    view.setTextColor(Theme.TEXT_DIM);
    view.setTextSize(13);
    int pad = (int) (16 * getResources().getDisplayMetrics().density);
    view.setPadding(pad, pad / 2, pad, pad / 2);
    return view;
  }

  /** 抽屉里一条命令：点「执行」运行，右侧「编辑」「删除」；点击命令文本本身不触发执行。 */
  private View commandRow(String command, int index) {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);

    AppCompatTextView label = new AppCompatTextView(this);
    label.setText(command);
    label.setSingleLine(true);
    label.setEllipsize(TextUtils.TruncateAt.END);
    int pad = (int) (8 * getResources().getDisplayMetrics().density);
    label.setPadding(pad, pad, pad, pad);
    row.addView(
        label,
        new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

    row.addView(clickableText(getString(R.string.main_run), Theme.ACCENT, v -> executeCommand(command)));
    row.addView(clickableText(getString(R.string.main_edit), Theme.TEXT_DIM, v -> editCommand(index)));
    row.addView(clickableText(getString(R.string.main_delete), Theme.DANGER, v -> deleteCommand(index)));
    return row;
  }

  /** 点击命令：写入当前会话立即执行；无运行中会话则先新建一个再写入。 */
  private void executeCommand(String command) {
    if (service == null) return;
    if (commandExecutor.execute(command)) closeSessionDrawer();
  }

  /** 新建命令：弹输入框，确定后追加到列表并持久化。 */
  private void newCommand() {
    promptCommand(getString(R.string.main_new_command), "", this::addCommand);
  }

  /** 编辑命令：预填原命令，确定后原位更新。 */
  private void editCommand(int index) {
    List<String> commands = commandStore.load();
    if (index < 0 || index >= commands.size()) return;
    promptCommand(getString(R.string.main_edit_command), commands.get(index), text -> updateCommand(index, text));
  }

  /** 删除命令：确认后移除并持久化。 */
  private void deleteCommand(int index) {
    List<String> commands = commandStore.load();
    if (index < 0 || index >= commands.size()) return;
    String command = commands.get(index);
    new AlertDialog.Builder(this)
        .setTitle(R.string.main_delete_command_title)
        .setMessage(command)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(
            R.string.main_delete,
            (d, w) -> {
              List<String> next = new ArrayList<>(commandStore.load());
              if (index < next.size()) next.remove(index);
              commandStore.save(next);
              refreshCommandList();
            })
        .show();
  }

  /** 命令输入弹窗：新建预填为空，编辑预填原命令；空输入不保存。 */
  private void promptCommand(String title, String initial, CommandCallback onOk) {
    AppCompatEditText input = new AppCompatEditText(this);
    input.setText(initial);
    input.setSingleLine(true);
    input.setHint(R.string.main_command_hint);
    new AlertDialog.Builder(this)
        .setTitle(title)
        .setView(input)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(
            R.string.main_ok,
            (d, w) -> {
              String text = input.getText().toString().trim();
              if (!text.isEmpty()) onOk.onResult(text);
            })
        .show();
  }

  private void addCommand(String command) {
    List<String> commands = new ArrayList<>(commandStore.load());
    commands.add(command);
    commandStore.save(commands);
    refreshCommandList();
  }

  private void updateCommand(int index, String command) {
    List<String> commands = new ArrayList<>(commandStore.load());
    if (index < 0 || index >= commands.size()) return;
    commands.set(index, command);
    commandStore.save(commands);
    refreshCommandList();
  }

  /** 命令输入回调，避免依赖 java.util.function（desugar 差异）。 */
  private interface CommandCallback {
    void onResult(String command);
  }

  /** 重新填充抽屉里的会话列表。 */
  private void refreshSessionList() {
    sessionList.removeAllViews();
    for (TerminalSession session : List.copyOf(service.sessions())) {
      sessionList.addView(sessionRow(session));
    }
  }

  /** 抽屉的一行：名称 + 切换 + 结束。 */
  private View sessionRow(TerminalSession session) {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);

    String name = sessionLabel(this, sessionNumber(session), session.mSessionName, session.getTitle());
    AppCompatTextView label = new AppCompatTextView(this);
    label.setText(session.isRunning() ? name : getString(R.string.session_exited, name));
    label.setSingleLine(true);
    label.setEllipsize(TextUtils.TruncateAt.END);
    int pad = (int) (8 * getResources().getDisplayMetrics().density);
    label.setPadding(pad, pad, pad, pad);
    row.addView(
        label,
        new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

    row.addView(clickableText(getString(R.string.main_switch), Theme.OK, v -> {
      attach(session);
      closeSessionDrawer();
    }));
    row.addView(clickableText(getString(R.string.main_stop), Theme.DANGER, v -> deleteSession(session)));
    return row;
  }

  /** 会话管理行的可点击文本操作：无按钮背景，仅主题色文字 + 水波纹反馈。 */
  private AppCompatTextView clickableText(String label, int color, View.OnClickListener listener) {
    AppCompatTextView view = new AppCompatTextView(this);
    view.setText(label);
    view.setTextColor(color);
    TypedValue ripple = new TypedValue();
    getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
    view.setBackgroundResource(ripple.resourceId);
    int pad = (int) (8 * getResources().getDisplayMetrics().density);
    view.setPadding(pad, pad, pad, pad);
    view.setOnClickListener(listener);
    return view;
  }

  /** 结束会话；运行中的会话先确认，避免误点终止正在执行的安装或编译。 */
  private void deleteSession(TerminalSession session) {
    if (service == null) return;
    if (session.isRunning()) {
      String sessionTitle = sessionLabel(this, sessionNumber(session), session.mSessionName, session.getTitle());
      new AlertDialog.Builder(this)
          .setTitle(R.string.main_stop_running_title)
          .setMessage(getString(R.string.main_stop_running_message, sessionTitle))
          .setNegativeButton(R.string.dialog_cancel, null)
          .setPositiveButton(R.string.main_stop, (d, which) -> doDeleteSession(session))
          .show();
      return;
    }
    doDeleteSession(session);
  }

  private void doDeleteSession(TerminalSession session) {
    if (service == null) return;
    boolean current = session == terminalView.getCurrentSession();
    service.removeSession(session);
    if (afterSessionRemoved(current)) closeSessionDrawer();
    refreshSessionList();
  }

  /** 设置页确认重置后回调：删除整个环境并重新解压。 */
  private void resetEnvironment() {
    if (service != null) {
      service.setOnExit(null);
      for (TerminalSession s : List.copyOf(service.sessions())) service.removeSession(s);
    }
    showInstall(getString(R.string.main_deleting_old));
    Async.run(this, "rootfs-reset",
        () -> {
          new Rootfs(this).delete();
          return null;
        },
        ignored -> {
          if (service != null) service.setOnExit(MainActivity.this::finishAndRemoveTask);
          ensureInstalledThenStart();
        },
        error -> installStatus.setText(getString(R.string.delete_failed, error.getMessage())));
  }

  private void showKeyboard() {
    terminalView.requestFocus();
    getSystemService(InputMethodManager.class).showSoftInput(terminalView, 0);
  }

  // ---------------------------------------------------------------- 额外按键

  private void buildExtraKeys() {
    LinearLayout row1 = findViewById(R.id.extra_row_1);
    LinearLayout row2 = findViewById(R.id.extra_row_2);
    addKey(row1, "ESC", v -> sendKey(KeyEvent.KEYCODE_ESCAPE));
    addKey(row1, "TAB", v -> sendKey(KeyEvent.KEYCODE_TAB));
    shiftButton = addKey(row1, "SHIFT", v -> {
      shiftDown = !shiftDown;
      refreshModifiers();
    });
    ctrlButton = addKey(row1, "CTRL", v -> {
      ctrlDown = !ctrlDown;
      refreshModifiers();
    });
    altButton = addKey(row1, "ALT", v -> {
      altDown = !altDown;
      refreshModifiers();
    });
    addKey(row1, "ENTER", v -> sendKey(KeyEvent.KEYCODE_ENTER));
    addKey(row1, "←", v -> sendKey(KeyEvent.KEYCODE_DPAD_LEFT));
    addKey(row1, "↓", v -> sendKey(KeyEvent.KEYCODE_DPAD_DOWN));
    addKey(row1, "↑", v -> sendKey(KeyEvent.KEYCODE_DPAD_UP));
    addKey(row1, "→", v -> sendKey(KeyEvent.KEYCODE_DPAD_RIGHT));

    for (String symbol : new String[] {"-", "/", "|", "~", "*", "$", "&"})
      addKey(row2, symbol, SYMBOL_EXTRA_WEIGHT,
          v -> terminalView.inputCodePoint(symbol.codePointAt(0), false, false));
    addKey(row2, "HOME", v -> sendKey(KeyEvent.KEYCODE_MOVE_HOME));
    addKey(row2, "END", v -> sendKey(KeyEvent.KEYCODE_MOVE_END));
    addKey(row2, "PGUP", v -> sendKey(KeyEvent.KEYCODE_PAGE_UP));
    addKey(row2, "PGDN", v -> sendKey(KeyEvent.KEYCODE_PAGE_DOWN));
    addKey(row2, "PASTE", v -> sessionClient.onPasteTextFromClipboard(terminalView.getCurrentSession()));
  }

  private AppCompatButton addKey(LinearLayout row, String label, View.OnClickListener listener) {
    return addKey(row, label, 0f, listener);
  }

  /** extraWeight 在标签估算宽度之外额外加宽，用于避免相邻的单字符符号键太窄而误触。 */
  private AppCompatButton addKey(LinearLayout row, String label, float extraWeight,
      View.OnClickListener listener) {
    AppCompatButton button = new AppCompatButton(this, null, 0);
    // AppCompatButton 无 borderless defStyleRes 构造：手动套水波纹背景复刻 borderless 观感
    TypedValue ripple = new TypedValue();
    getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
    button.setBackgroundResource(ripple.resourceId);
    button.setText(label);
    button.setAllCaps(false);
    button.setTextColor(Theme.TEXT);
    button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
    button.setGravity(Gravity.CENTER);
    button.setMinWidth(0);
    button.setMinimumWidth(0);
    int pad = (int) TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, 2, getResources().getDisplayMetrics());
    button.setPadding(pad, 0, pad, 0);
    button.setOnClickListener(listener);
    // 按标签所需宽度分配权重：窄屏下 SHIFT/HOME 等长标签不被裁剪，符号键相应收窄。
    row.addView(button, new LinearLayout.LayoutParams(
        0, LinearLayout.LayoutParams.MATCH_PARENT, keyWeight(label) + extraWeight));
    return button;
  }

  /** 标签的近似视觉宽度（dp）：中文按 12、大写字母 7.4、其余 6，再加左右各 2dp padding。 */
  static float keyWeight(String label) {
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
    ctrlButton.setTextColor(ctrlDown ? Theme.ACCENT : Theme.TEXT);
    altButton.setTextColor(altDown ? Theme.ACCENT : Theme.TEXT);
    shiftButton.setTextColor(shiftDown ? Theme.ACCENT : Theme.TEXT);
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
          CharSequence text = clip.getItemAt(0).coerceToText(MainActivity.this);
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
