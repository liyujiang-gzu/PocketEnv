package dev.ubox.pocketenv;

import dev.ubox.pocketenv.runtime.Rootfs;
import dev.ubox.pocketenv.runtime.TerminalService;
import dev.ubox.pocketenv.ui.Theme;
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
import android.graphics.drawable.GradientDrawable;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.drawerlayout.widget.DrawerLayout;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class TerminalActivity extends AppCompatActivity {
  private static final String TAG = "PocketEnv";
  private static final int REQUEST_SETTINGS = 2;
  /** 终端页标题栏色（与 activity_terminal.xml 的 toolbar 背景一致），状态栏取同色对齐。 */
  private static final int TITLE_BAR_COLOR = 0xFF1E1E1E;
  /** 项目页拉起 agent 的入口：intent 携带工作目录下要执行的命令 + 会话名。 */
  public static final String EXTRA_COMMAND = "command";
  public static final String EXTRA_NAME = "name";

  private TerminalView terminalView;
  /** 项目页拉起 agent 时通过 intent 传入：在指定目录执行的命令与会话名，连接服务后消费一次。 */
  private String pendingCommand, pendingName;
  private View installPanel, extraKeysScroll;
  private DrawerLayout drawerLayout;
  private LinearLayout sessionDrawer, sessionList, commandList;
  private CommandStore commandStore;
  private CommandExecutor commandExecutor;
  private AppCompatTextView installStatus;
  private ProgressBar installProgress;
  private TerminalService service;
  private boolean bound;
  private int textSize;
  private boolean ctrlDown, altDown, shiftDown;
  private AppCompatButton ctrlButton, altButton, shiftButton;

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
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
          service = null;
        }
      };

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_terminal);
    setSupportActionBar(findViewById(R.id.toolbar));
    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    drawerLayout = findViewById(R.id.root);
    // Android 15+ 强制 edge-to-edge：statusBarColor 被忽略，状态栏透明，颜色由该区域绘制的内容决定。
    // 终端页未走 EdgeToEdge.padForSystemBars，由 DrawerLayout 的 fitsSystemWindows 自行处理 insets，
    // 它会用「状态栏背景色」绘制状态栏区域（默认取主题/动态色，为淡青）。这里显式设为标题栏色，
    // 与标题栏背景（#FF1E1E1E）对齐，避免状态栏与标题栏出现色差、也避免透出淡青。
    drawerLayout.setBackgroundColor(TITLE_BAR_COLOR);
    drawerLayout.setStatusBarBackgroundColor(TITLE_BAR_COLOR);
    terminalView = findViewById(R.id.terminal);
    installPanel = findViewById(R.id.install_panel);
    installStatus = findViewById(R.id.install_status);
    installProgress = findViewById(R.id.install_progress);
    extraKeysScroll = findViewById(R.id.extra_keys_scroll);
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
    // 遮罩点击关闭、滑入滑出动画都由 DrawerLayout 内置处理；颜色用 MD3 32% 黑
    drawerLayout.setScrimColor(Theme.SCRIM);
    drawerLayout.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
      @Override public void onDrawerOpened(View drawerView) { refreshBackCallback(); }
      @Override public void onDrawerClosed(View drawerView) { refreshBackCallback(); }
    });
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
  protected void onNewIntent(Intent intent) {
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
          closeSessionDrawer();
        }
      };

  /** 会话抽屉是否展开（判定单点化：返回键回调与标题栏箭头共用）。 */
  private boolean isSessionDrawerOpen() {
    return drawerLayout != null && drawerLayout.isDrawerOpen(sessionDrawer);
  }

  /** 按当前抽屉状态同步返回键回调是否启用。 */
  private void refreshBackCallback() {
    backCallback.setEnabled(isSessionDrawerOpen());
  }

  /**
   * 标题栏返回箭头：抽屉展开时先关抽屉，否则直接退回上一页。
   *
   * <p>必须覆写 {@link #onSupportNavigateUp()}：Toolbar 的箭头点击经
   * {@code onMenuItemSelected(android.R.id.home)} 进入 AppCompat，最终调用的是
   * {@code onSupportNavigateUp()}，{@code onNavigateUp()} 在这条路径上不会被调用。
   */
  @Override
  public boolean onSupportNavigateUp() {
    if (isSessionDrawerOpen()) {
      closeSessionDrawer();
    } else {
      finish();
    }
    return true;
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

  private void showInstall(String text) {
    installPanel.setVisibility(View.VISIBLE);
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
      Toast.makeText(this, getString(R.string.terminal_start_failed, error.getMessage()), Toast.LENGTH_LONG).show();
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
    setTitle(session.isRunning() ? name : getString(R.string.terminal_title_exited, name));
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
        ? context.getString(R.string.terminal_session_unnamed, number)
        : context.getString(R.string.terminal_session_numbered, number, hint);
    String label = context.getString(R.string.terminal_session_numbered, number, custom);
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
    getMenuInflater().inflate(R.menu.terminal, menu);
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
        .setTitle(R.string.terminal_restart_title)
        .setMessage(R.string.terminal_restart_message)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.terminal_restart, (d, w) -> restartAll())
        .show();
  }

  /** 结束全部会话，再开一个新会话；前台服务不停止。 */
  private void restartAll() {
    if (service == null) return;
    for (TerminalSession s : List.copyOf(service.sessions())) service.removeSession(s);
    newSession();
  }

  /** 退出：与项目页共用确认弹窗、结束会话与杀进程流程。 */
  private void confirmExit() {
    AppExit.confirm(this, service);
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
      Toast.makeText(this, getString(R.string.terminal_start_failed, error.getMessage()), Toast.LENGTH_LONG).show();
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
    drawerLayout.openDrawer(sessionDrawer);
    refreshBackCallback(); // 抽屉展开，启用返回键拦截
  }

  private void closeSessionDrawer() {
    if (!drawerLayout.isDrawerOpen(sessionDrawer)) return;
    drawerLayout.closeDrawer(sessionDrawer);
  }

  // ---------------------------------------------------------------- 命令与会话（命令区）

  /** 重新填充抽屉里的命令列表（位于会话列表之前）。 */
  private void refreshCommandList() {
    commandList.removeAllViews();
    List<String> commands = commandStore.load();
    if (commands.isEmpty()) {
      // 无命令时用暗灰占位文本提示，避免「命令」标题下留一片空白
      commandList.addView(emptyHint(getString(R.string.terminal_no_commands)));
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

  /** 抽屉里一条命令，右侧「执行」「编辑」「删除」文字按钮。 */
  private View commandRow(String command, int index) {
    LinearLayout row = drawerRow();
    row.addView(drawerText(command, Theme.TEXT), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
    row.addView(drawerAction(getString(R.string.terminal_run), Theme.ACCENT, v -> executeCommand(command)));
    row.addView(drawerAction(getString(R.string.terminal_edit), Theme.TEXT_DIM, v -> editCommand(index)));
    row.addView(drawerAction(getString(R.string.terminal_delete), Theme.DANGER, v -> deleteCommand(index)));
    return row;
  }

  /** 点击命令：写入当前会话立即执行；无运行中会话则先新建一个再写入。 */
  private void executeCommand(String command) {
    if (service == null) return;
    if (commandExecutor.execute(command)) closeSessionDrawer();
  }

  /** 新建命令：弹输入框，确定后追加到列表并持久化。 */
  private void newCommand() {
    promptCommand(getString(R.string.terminal_new_command), "", this::addCommand);
  }

  /** 编辑命令：预填原命令，确定后原位更新。 */
  private void editCommand(int index) {
    List<String> commands = commandStore.load();
    if (index < 0 || index >= commands.size()) return;
    promptCommand(getString(R.string.terminal_edit_command), commands.get(index), text -> updateCommand(index, text));
  }

  /** 删除命令：确认后移除并持久化。 */
  private void deleteCommand(int index) {
    List<String> commands = commandStore.load();
    if (index < 0 || index >= commands.size()) return;
    String command = commands.get(index);
    new AlertDialog.Builder(this)
        .setTitle(R.string.terminal_delete_command_title)
        .setMessage(command)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(
            R.string.terminal_delete,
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
    input.setHint(R.string.terminal_command_hint);
    new AlertDialog.Builder(this)
        .setTitle(title)
        .setView(input)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(
            R.string.terminal_ok,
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
    String name = sessionLabel(this, sessionNumber(session), session.mSessionName, session.getTitle());
    boolean current = session == terminalView.getCurrentSession();
    LinearLayout row = drawerRow();
    if (current) {
      // 当前会话激活态：primaryContainer 底 + 左侧主色竖条
      row.setBackground(activeRowBackground());
      row.setPadding(dp(12), dp(8), dp(8), dp(8));
    }
    row.addView(
        drawerText(session.isRunning() ? name : getString(R.string.terminal_session_exited, name),
            current ? Theme.ON_PRIMARY_CONTAINER : Theme.TEXT),
        new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

    row.addView(drawerAction(getString(R.string.terminal_switch), current ? Theme.ON_PRIMARY_CONTAINER : Theme.OK, v -> {
      attach(session);
      closeSessionDrawer();
    }));
    row.addView(drawerAction(getString(R.string.terminal_stop), current ? Theme.ON_PRIMARY_CONTAINER : Theme.DANGER, v -> deleteSession(session)));
    return row;
  }

  // ---------------------------------------------------------------- 抽屉行视觉（MD3）

  /** 统一行容器：12dp 圆角 + surfaceContainer 底 + 8dp 内边距，行与行留 4dp 间距。 */
  private LinearLayout drawerRow() {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(Theme.SURFACE_CONTAINER);
    bg.setCornerRadius(dp(12));
    row.setBackground(bg);
    row.setMinimumHeight(dp(48));
    row.setPadding(dp(8), dp(6), dp(8), dp(6));
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    lp.setMargins(0, 0, 0, dp(4));
    row.setLayoutParams(lp);
    return row;
  }

  /** 激活态行背景：primaryContainer 底 + 12dp 圆角（当前会话高亮，无点击行为故无需水波纹）。 */
  private GradientDrawable activeRowBackground() {
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(Theme.PRIMARY_CONTAINER);
    bg.setCornerRadius(dp(12));
    return bg;
  }

  /** 行前置图标：24dp，着色由调用方指定。 */
  private ImageView drawerIcon(int res, int tint) {
    ImageView icon = new ImageView(this);
    icon.setImageResource(res);
    icon.setColorFilter(tint);
    icon.setContentDescription(null);
    icon.setPadding(dp(6), 0, dp(6), 0);
    return icon;
  }

  /** 行主体文本：单行 + 结尾省略 + 14sp。 */
  private AppCompatTextView drawerText(String text, int color) {
    AppCompatTextView view = new AppCompatTextView(this);
    view.setText(text);
    view.setTextColor(color);
    view.setTextSize(14);
    view.setSingleLine(true);
    view.setEllipsize(TextUtils.TruncateAt.END);
    view.setPadding(dp(4), 0, dp(4), 0);
    return view;
  }

  /** 行内文字动作按钮：≥48dp 触控目标，圆角水波纹按压态。 */
  private AppCompatTextView drawerAction(String label, int color, View.OnClickListener listener) {
    AppCompatTextView view = new AppCompatTextView(this);
    view.setText(label);
    view.setTextColor(color);
    view.setTextSize(13);
    view.setGravity(Gravity.CENTER);
    view.setMinWidth(dp(22));
    view.setMinimumHeight(dp(48));
    view.setPadding(dp(10), 0, dp(10), 0);
    view.setBackgroundResource(R.drawable.row_ripple);
    view.setOnClickListener(listener);
    return view;
  }

  /** dp 转像素。 */
  private int dp(int value) {
    return (int) (value * getResources().getDisplayMetrics().density);
  }

  /** 结束会话；运行中的会话先确认，避免误点终止正在执行的安装或编译。 */
  private void deleteSession(TerminalSession session) {
    if (service == null) return;
    if (session.isRunning()) {
      String sessionTitle = sessionLabel(this, sessionNumber(session), session.mSessionName, session.getTitle());
      new AlertDialog.Builder(this)
          .setTitle(R.string.terminal_stop_running_title)
          .setMessage(getString(R.string.terminal_stop_running_message, sessionTitle))
          .setNegativeButton(R.string.dialog_cancel, null)
          .setPositiveButton(R.string.terminal_stop, (d, which) -> doDeleteSession(session))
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

  /** 设置页确认重置后回调：删除整个环境，再回启动页重新解压安装。 */
  private void resetEnvironment() {
    if (service != null) {
      service.setOnExit(null);
      for (TerminalSession s : List.copyOf(service.sessions())) service.removeSession(s);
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
        error -> installStatus.setText(getString(R.string.terminal_delete_failed, error.getMessage())));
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
    addKey(row1, "BKSPACE", v -> sendKey(KeyEvent.KEYCODE_DEL));
    addKey(row1, "DEL", v -> sendKey(KeyEvent.KEYCODE_FORWARD_DEL));

    // 方向键从第一行移到第二行，替掉原来的符号键
    addKey(row2, " ← ", v -> sendKey(KeyEvent.KEYCODE_DPAD_LEFT));
    addKey(row2, " ↓ ", v -> sendKey(KeyEvent.KEYCODE_DPAD_DOWN));
    addKey(row2, " ↑ ", v -> sendKey(KeyEvent.KEYCODE_DPAD_UP));
    addKey(row2, " → ", v -> sendKey(KeyEvent.KEYCODE_DPAD_RIGHT));
    addKey(row2, "HOME", v -> sendKey(KeyEvent.KEYCODE_MOVE_HOME));
    addKey(row2, "END", v -> sendKey(KeyEvent.KEYCODE_MOVE_END));
    // 常用 Ctrl 组合一键直达，避免先点 CTRL 粘滞键再找字母
    addKey(row2, "CLEAR(^L)", v -> terminalView.inputCodePoint('L', true, false));
    addKey(row2, "BREAK(^C)", v -> terminalView.inputCodePoint('C', true, false));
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
