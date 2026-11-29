package dev.ubox.pocketenv;

import dev.ubox.pocketenv.model.MirrorOption;
import dev.ubox.pocketenv.model.Toolbox;
import dev.ubox.pocketenv.model.UpdateMeta;
import dev.ubox.pocketenv.runtime.TerminalService;
import dev.ubox.pocketenv.runtime.UbuntuProcess;
import dev.ubox.pocketenv.ui.EdgeToEdge;
import dev.ubox.pocketenv.ui.SshSection;
import dev.ubox.pocketenv.ui.Theme;
import dev.ubox.pocketenv.ui.UiViews;
import dev.ubox.pocketenv.util.Async;
import dev.ubox.pocketenv.util.Io;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.appcompat.widget.SwitchCompat;
import androidx.appcompat.widget.Toolbar;
import com.google.android.material.tabs.TabLayout;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.PowerManager;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 设置页：软件源切换、工具安装、SSH 管理。安装在新终端会话里执行，进度和错误都直接可见。
 *
 *  <p>工具目录数据在 {@link Toolbox}，软件源模型在 {@link MirrorOption}，本类只负责 UI 组装与交互。
 */
public class SettingsActivity extends AppCompatActivity {
  static final String EXTRA_NAME = "name";
  static final String EXTRA_COMMAND = "command";
  static final String EXTRA_RESET = "reset";
  private static final int REQUEST_PICK_BACKUP = 3;

  /** APT 源：切换走 ubox-mirror。 */
  private static final MirrorOption[] MIRRORS = {
    new MirrorOption("official", "官方（默认）", "ports.ubuntu.com", "ports.ubuntu.com", "mirror"),
    new MirrorOption("tuna", "清华（推荐）", "mirrors.tuna.tsinghua.edu.cn",
        "mirrors.tuna.tsinghua.edu.cn", "mirror"),
    new MirrorOption("ustc", "中科大", "mirrors.ustc.edu.cn", "mirrors.ustc.edu.cn", "mirror"),
    new MirrorOption("aliyun", "阿里云", "mirrors.aliyun.com", "mirrors.aliyun.com", "mirror"),
  };

  /** npm 源（registry）：切换走 ubox-npm-registry。 */
  private static final MirrorOption[] NPM_REGISTRIES = {
    new MirrorOption("official", "官方（默认）", "https://registry.npmjs.org",
        "https://registry.npmjs.org", "npm-registry"),
    new MirrorOption("aliyun", "阿里云（推荐）", "https://registry.npmmirror.com",
        "https://registry.npmmirror.com", "npm-registry"),
    new MirrorOption("tencent", "腾讯云", "https://mirrors.cloud.tencent.com/npm",
        "https://mirrors.cloud.tencent.com/npm", "npm-registry"),
    new MirrorOption("huawei", "华为云", "https://repo.huaweicloud.com/repository/npm",
        "https://repo.huaweicloud.com/repository/npm", "npm-registry"),
  };

  /** PyPI 源：切换走 ubox-pypi-mirror（同时配 pip 和 uv）。 */
  private static final MirrorOption[] PYPI_MIRRORS = {
    new MirrorOption("official", "官方（默认）", "https://pypi.org/simple",
        "https://pypi.org/simple", "pypi-mirror"),
    new MirrorOption("tuna", "清华（推荐）", "https://pypi.tuna.tsinghua.edu.cn/simple",
        "https://pypi.tuna.tsinghua.edu.cn/simple", "pypi-mirror"),
    new MirrorOption("aliyun", "阿里云", "https://mirrors.aliyun.com/pypi/simple",
        "https://mirrors.aliyun.com/pypi/simple", "pypi-mirror"),
    new MirrorOption("tencent", "腾讯云", "https://mirrors.cloud.tencent.com/pypi/simple",
        "https://mirrors.cloud.tencent.com/pypi/simple", "pypi-mirror"),
  };

  /** GO 源（Go 模块代理 GOPROXY）：切换走 ubox-goproxy。 */
  private static final MirrorOption[] GO_PROXIES = {
    new MirrorOption("official", "官方（默认）", "https://proxy.golang.org",
        "https://proxy.golang.org", "goproxy"),
    new MirrorOption("goproxy", "七牛云（推荐）", "https://goproxy.cn",
        "https://goproxy.cn", "goproxy"),
  };

  /** 项目 GitHub 开源地址，项目源码跳转用。 */
  private static final String GITHUB_URL = "https://github.com/liyujiang-gzu/PocketEnv";
  /** 项目 GitEE 开源地址，项目源码跳转用。 */
  private static final String GITEE_URL = "https://gitee.com/li_yu_jiang/PocketEnv";
  /** 意见反馈地址，按平台跳转对应 Issues。 */
  private static final String FEEDBACK_URL_GITEE = "https://gitee.com/li_yu_jiang/PocketEnv/issues";
  private static final String FEEDBACK_URL_GITHUB = "https://github.com/liyujiang-gzu/PocketEnv/issues";
  /** 作者联系邮箱，联系作者跳转用。 */
  private static final String AUTHOR_EMAIL = "1032694760@qq.com";
  /** 版本更新地址，跳转 GitHub Releases。 */
  private static final String RELEASES_URL = "https://github.com/liyujiang-gzu/PocketEnv/releases/";
  /** 版本元数据地址（仓库根目录 update.json），按更新源选择。 */
  private static final String META_URL_GITEE =
      "https://gitee.com/li_yu_jiang/PocketEnv/raw/main/update.json";
  private static final String META_URL_GITHUB =
      "https://raw.githubusercontent.com/liyujiang-gzu/PocketEnv/main/update.json";

  private final Map<String, Boolean> installed = new HashMap<>();
  private final Map<String, AppCompatButton> buttons = new HashMap<>();
  private AppCompatTextView mirrorValue, npmRegistryValue, pypiMirrorValue, goProxyValue, statusLine;
  private SwitchCompat storageSwitch, batterySwitch;
  private TerminalService service;
  private SshSection sshSection;
  /** 三个分区标签页的内容容器，selectTab() 切换 visibility。 */
  private LinearLayout[] tabContainers;
  private final android.content.ServiceConnection connection =
      new android.content.ServiceConnection() {
        @Override
        public void onServiceConnected(android.content.ComponentName name, android.os.IBinder binder) {
          service = ((TerminalService.LocalBinder) binder).service();
          sshSection.bind(service);
        }

        @Override
        public void onServiceDisconnected(android.content.ComponentName name) {
          service = null;
        }
      };

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    statusLine = text("正在检查安装状态…", 13, Theme.TEXT_DIM);
    statusLine.setPadding(dp(16), dp(8), dp(16), 0);

    // 三个分区容器：TabLayout 切换 visibility（复用 SshSection 的 visibility 模式），
    // 状态字段（mirrorValue/buttons/sshSection/storageSwitch）全部留在本 Activity，
    // applyStatus 直接更新这些 view 引用，与原单条 list 的数据流一致。
    LinearLayout envList = tabContent();
    LinearLayout systemList = tabContent();
    LinearLayout aboutList = tabContent();
    buildEnvSection(envList);
    buildSystemSection(systemList);
    buildAboutSection(aboutList);
    tabContainers = new LinearLayout[] {systemList, envList, aboutList};

    Toolbar toolbar = new Toolbar(this);
    toolbar.setBackgroundColor(Theme.SURFACE);
    toolbar.setTitleTextColor(Theme.TEXT);
    toolbar.setMinimumHeight(dp(48));

    // 分区标签页：系统（软件源+局域网访问+权限与数据）/
    // 环境（常用工具+开发环境+数据库+AI Agent）/ 关于（应用介绍+版权声明）
    // Material TabLayout 默认按主题解析背景与文字色；AppTheme 缺 Material 的 colorPrimary 等
    // 属性时 tab 会渲染成浅色背景+浅色文字，在纯黑背景上看不见。故显式设暗背景、文字色与
    // 指示器色（这些 setter 不依赖主题解析），确保 tab 在暗色主题下可见。
    TabLayout tabs = new TabLayout(this);
    tabs.setBackgroundColor(Theme.SURFACE);
    tabs.setTabTextColors(Theme.TEXT_DIM, Theme.ACCENT); // 未选中暗灰，选中橙
    tabs.setSelectedTabIndicatorColor(Theme.ACCENT);
    tabs.setTabGravity(TabLayout.GRAVITY_FILL);
    tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
      @Override public void onTabSelected(TabLayout.Tab tab) { selectTab(tab.getPosition()); }
      @Override public void onTabUnselected(TabLayout.Tab tab) {}
      @Override public void onTabReselected(TabLayout.Tab tab) {}
    });
    tabs.addTab(tabs.newTab().setText("系统"));
    tabs.addTab(tabs.newTab().setText("环境"));
    tabs.addTab(tabs.newTab().setText("关于"));

    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(Theme.BACKGROUND);
    FrameLayout content = new FrameLayout(this);
    for (LinearLayout container : tabContainers)
      content.addView(container, new FrameLayout.LayoutParams(
          FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
    // 三个 tab 容器挂在 content 上，content 必须放进 ScrollView，否则正文全空。
    scroll.addView(content, new FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Theme.BACKGROUND);
    root.addView(toolbar, new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    root.addView(tabs, new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    root.addView(statusLine, new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    root.addView(scroll, new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
    setContentView(root);
    setSupportActionBar(toolbar);
    setTitle("设置");
    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    EdgeToEdge.padForSystemBars(root);
    selectTab(0);
    bindService(new Intent(this, TerminalService.class), connection, BIND_AUTO_CREATE);
  }

  /** 一个分区标签页的内容容器，padding 从原单条 list 移到每个容器。 */
  private LinearLayout tabContent() {
    LinearLayout list = new LinearLayout(this);
    list.setOrientation(LinearLayout.VERTICAL);
    list.setPadding(dp(16), dp(8), dp(16), dp(24));
    return list;
  }

  /** 选中某个分区标签页，显示对应容器、隐藏其余。 */
  private void selectTab(int index) {
    for (int i = 0; i < tabContainers.length; i++)
      tabContainers[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
  }

  /** 环境页：常用工具 + 开发环境 + 数据库 + AI Agent（常用工具排在最前）。 */
  private void buildEnvSection(LinearLayout list) {
    buildToolboxSection(list, 0);
    buildToolboxSection(list, 1);
    buildToolboxSection(list, 2);
    buildToolboxSection(list, 3);
  }

  /** 软件源分区（APT/NPM/PyPI/GO），渲染进「系统」页并排在局域网访问之前。 */
  private void buildMirrorSection(LinearLayout list) {
    list.addView(header("软件源"));
    LinearLayout mirrorRow = row("APT 源", null);
    mirrorValue = subtitle(mirrorRow);
    mirrorValue.setText("读取中…");
    mirrorRow.setOnClickListener(v -> chooseMirror());
    list.addView(mirrorRow);

    LinearLayout npmRow = row("NPM 源", null);
    npmRegistryValue = subtitle(npmRow);
    npmRegistryValue.setText("读取中…");
    npmRow.setOnClickListener(v -> chooseNpmRegistry());
    list.addView(npmRow);

    LinearLayout pypiRow = row("PyPI 源", null);
    pypiMirrorValue = subtitle(pypiRow);
    pypiMirrorValue.setText("读取中…");
    pypiRow.setOnClickListener(v -> choosePypiMirror());
    list.addView(pypiRow);

    LinearLayout goRow = row("GO 源", null);
    goProxyValue = subtitle(goRow);
    goProxyValue.setText("读取中…");
    goRow.setOnClickListener(v -> chooseGoProxy());
    list.addView(goRow);
  }

  /** 系统页：软件源 + 局域网访问 + 权限与数据。 */
  private void buildSystemSection(LinearLayout list) {
    buildMirrorSection(list);
    sshSection = new SshSection(this);
    sshSection.build(list);
    buildPermissionSection(list);
  }

  /** 渲染一个工具目录分区（含分区标题与每个工具的安装/卸载行）。 */
  private void buildToolboxSection(LinearLayout list, int sectionIndex) {
    Toolbox.Section section = Toolbox.SECTIONS[sectionIndex];
    list.addView(header(section.title()));
    for (Toolbox.Tool tool : section.tools()) {
      AppCompatButton action = actionButton();
      action.setOnClickListener(v -> onToolClicked(tool));
      buttons.put(tool.id(), action);
      LinearLayout toolRow = row(tool.title(), action);
      subtitle(toolRow).setText(tool.summary());
      toolRow.setOnClickListener(v -> onToolClicked(tool));
      list.addView(toolRow);
    }
  }

  @Override
  protected void onDestroy() {
    unbindService(connection);
    super.onDestroy();
  }

  @Override
  protected void onResume() {
    super.onResume();
    updatePermissionUi();
    refreshStatus();
  }

  @Override
  public boolean onNavigateUp() {
    finish();
    return true;
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode != REQUEST_PICK_BACKUP || resultCode != RESULT_OK
        || data == null || data.getData() == null) return;
    Uri uri = data.getData();
    String name = displayName(uri);
    if (name != null && !isBackupFile(name)) {
      Toast.makeText(this, "请选择 .tar.gz 或 .tgz 格式的备份文件", Toast.LENGTH_LONG).show();
      return;
    }
    confirmRestore(uri, safeFileName(name));
  }

  // ---------------------------------------------------------------- 状态

  public void refreshStatus() {
    String statusScript = Toolbox.statusScript();
    Async.run(this, "settings-status",
        () -> UbuntuProcess.runScript(this, statusScript, UbuntuProcess.timeoutMs(30)),
        output -> applyStatus(output),
        error -> statusLine.setText("检查安装状态失败：" + error.getMessage()));
  }

  /** 解析状态脚本输出并刷新 UI。 */
  private void applyStatus(String output) {
    Map<String, Boolean> result = new HashMap<>();
    String mirror = "";
    String npmRegistry = "";
    String pypiMirror = "";
    String goProxy = "";
    int keys = 0;
    for (String line : output.split("\n")) {
      // npm 源行是空格分隔（URL 含 = ），单独处理
      if (line.startsWith("npmreg ")) {
        npmRegistry = line.substring("npmreg ".length()).trim();
        continue;
      }
      // PyPI 源行同样空格分隔
      if (line.startsWith("pypi ")) {
        pypiMirror = line.substring("pypi ".length()).trim();
        continue;
      }
      // GO 源行同样空格分隔
      if (line.startsWith("goproxy ")) {
        goProxy = line.substring("goproxy ".length()).trim();
        continue;
      }
      int split = line.indexOf('=');
      if (split <= 0) continue;
      String key = line.substring(0, split), value = line.substring(split + 1).trim();
      if (key.equals("mirror")) mirror = value;
      else if (key.equals("sshkeys")) keys = parseInt(value);
      else result.put(key, value.equals("1"));
    }
    applyStatus(result, mirror, npmRegistry, pypiMirror, goProxy, keys);
  }

  /** 按解析结果刷新各分区。包内可见，便于单独验证解析逻辑。 */
  void applyStatus(Map<String, Boolean> result, String mirror, String npmRegistry,
      String pypiMirror, String goProxy, int keys) {
    installed.clear();
    installed.putAll(result);
    mirrorValue.setText(describeMirror(mirror));
    npmRegistryValue.setText(describeNpmRegistry(npmRegistry));
    pypiMirrorValue.setText(describePypiMirror(pypiMirror));
    goProxyValue.setText(describeGoProxy(goProxy));
    sshSection.updateStatus(
        Boolean.TRUE.equals(result.get("sshd")), keys, Boolean.TRUE.equals(result.get("sshpw")));
    for (Map.Entry<String, AppCompatButton> entry : buttons.entrySet())
      styleButton(entry.getValue(), Boolean.TRUE.equals(installed.get(entry.getKey())));
    // 状态已刷新，清掉加载中的占位提示，不再常驻「安装会在新的终端会话中进行」这类说明。
    statusLine.setText("");
  }

  private static int parseInt(String value) {
    try {
      return Integer.parseInt(value.split("\\s+")[0]);
    } catch (NumberFormatException error) {
      return 0;
    }
  }

  private static String describeMirror(String uri) {
    return MirrorOption.describe(MIRRORS, uri);
  }

  // ---------------------------------------------------------------- 操作

  private void chooseMirror() {
    MirrorOption.choose(this, "选择 APT 源", MIRRORS, "，下次安装时会自动 apt update",
        () -> mirrorValue.setText("切换中…"), this::refreshStatus);
  }

  private static String describeNpmRegistry(String url) {
    return MirrorOption.describeByPrefix(NPM_REGISTRIES, url, "未安装 Node.js");
  }

  private void chooseNpmRegistry() {
    MirrorOption.choose(this, "选择 NPM 源", NPM_REGISTRIES, "",
        () -> npmRegistryValue.setText("切换中…"), this::refreshStatus);
  }

  private static String describePypiMirror(String url) {
    return MirrorOption.describeByPrefix(PYPI_MIRRORS, url, "pip 默认（未配置）");
  }

  private void choosePypiMirror() {
    MirrorOption.choose(this, "选择 PyPI 源（pip + uv）", PYPI_MIRRORS, "（pip + uv）",
        () -> pypiMirrorValue.setText("切换中…"), this::refreshStatus);
  }

  private static String describeGoProxy(String url) {
    return MirrorOption.describeByPrefix(GO_PROXIES, url, "官方默认（未配置）");
  }

  private void chooseGoProxy() {
    MirrorOption.choose(this, "选择 GO 源（Go 模块代理）", GO_PROXIES, "（GOPROXY）",
        () -> goProxyValue.setText("切换中…"), this::refreshStatus);
  }

  private void onToolClicked(Toolbox.Tool tool) {
    if (!Boolean.TRUE.equals(installed.get(tool.id()))) {
      runInTerminal("安装 " + tool.title(), tool.installCommand());
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle(tool.title() + " 已安装")
        .setItems(
            new String[] {"重新安装 / 更新", "卸载"},
            (dialog, which) -> {
              if (which == 0) runInTerminal("安装 " + tool.title(), tool.installCommand());
              else confirmRemove(tool);
            })
        .show();
  }

  private void confirmRemove(Toolbox.Tool tool) {
    String purge = tool.dataPurgeCommand();
    if (purge == null) {
      // 无用户数据的工具，直接确认卸载
      new AlertDialog.Builder(this)
          .setTitle("卸载 " + tool.title() + "？")
          .setMessage(tool.kind() == Toolbox.Kind.APT
              ? "将执行 apt-get remove " + String.join(" ", tool.packages()) + "，依赖它们的其他软件也可能被一起移除。"
              : "将从 /usr/local 中移除。")
          .setNegativeButton("取消", null)
          .setPositiveButton("卸载", (d, w) -> runInTerminal("卸载 " + tool.title(), tool.removeCommand()))
          .show();
      return;
    }
    // 有用户数据（编译/项目缓存等）的开发环境：先问是否一并清理
    new AlertDialog.Builder(this)
        .setTitle("卸载 " + tool.title() + "？")
        .setMessage("是否保留该工具产生的用户数据（编译缓存、项目数据等）？\n"
            + "保留：仅卸载工具本体，数据留在原处。\n"
            + "不保留：连同用户数据一起删除，释放空间但不可恢复。")
        .setNegativeButton("取消", null)
        .setNeutralButton("保留数据", (d, w) ->
            runInTerminal("卸载 " + tool.title(), tool.removeCommand()))
        .setPositiveButton("不保留，全部删除", (d, w) ->
            runInTerminal("卸载 " + tool.title() + "（含用户数据）",
                tool.removeCommand() + " && " + purge))
        .show();
  }

  /** 交给 MainActivity 在新会话中执行，便于看到实时输出。 */
  public void runInTerminal(String name, String command) {
    setResult(RESULT_OK, new Intent().putExtra(EXTRA_NAME, name).putExtra(EXTRA_COMMAND, command));
    finish();
  }

  // ---------------------------------------------------------------- 权限与数据

  private void buildPermissionSection(LinearLayout list) {
    list.addView(header("权限与数据"));

    storageSwitch = new SwitchCompat(this);
    storageSwitch.setOnClickListener(v -> requestAllFilesAccess());
    LinearLayout storageRow = row("授权访问 /sdcard", storageSwitch);
    subtitle(storageRow).setText("开启后新会话可读写手机存储；关闭即撤销授权");
    storageRow.setOnClickListener(v -> requestAllFilesAccess());
    list.addView(storageRow);

    batterySwitch = new SwitchCompat(this);
    batterySwitch.setOnClickListener(v -> requestIgnoreBatteryOptimizations());
    LinearLayout batteryRow = row("忽略电池优化", batterySwitch);
    subtitle(batteryRow).setText("避免系统后台限制导致会话中断；关闭即恢复系统优化");
    batteryRow.setOnClickListener(v -> requestIgnoreBatteryOptimizations());
    list.addView(batteryRow);

    LinearLayout backupRow = row("备份 Ubuntu 数据", null);
    subtitle(backupRow).setText("备份新增或修改的内容与空目录，输出到 /sdcard/Download/backups，打包为 .tar.gz");
    backupRow.setOnClickListener(v -> runInTerminal("备份 Ubuntu 新增内容", "ubox-backup"));
    list.addView(backupRow);

    LinearLayout restoreRow = row("恢复 Ubuntu 备份", null);
    subtitle(restoreRow).setText("从 .tar.gz 备份文件恢复，覆盖现有同名文件，请先授权访问 /sdcard");
    restoreRow.setOnClickListener(v -> pickBackup());
    list.addView(restoreRow);

    LinearLayout resetRow = row("重置 Ubuntu 环境", null);
    subtitle(resetRow).setText("结束所有会话并删除整个 Ubuntu 环境后重置到初始的 Base 系统，数据不可恢复");
    resetRow.setOnClickListener(v -> confirmReset());
    list.addView(resetRow);
  }

  // ---------------------------------------------------------------- 恢复

  /** 系统文件选择器挑备份文件；选中后复制到 guest 可见的应用外部目录再恢复。 */
  private void pickBackup() {
    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType("*/*");
    // 默认打开备份输出目录；目录不存在时由文件选择器自行处理
    intent.putExtra(
        DocumentsContract.EXTRA_INITIAL_URI,
        DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents", "primary:Download/backups"));
    startActivityForResult(intent, REQUEST_PICK_BACKUP);
  }

  private void confirmRestore(Uri uri, String name) {
    new AlertDialog.Builder(this)
        .setTitle("恢复 Ubuntu 备份")
        .setMessage("将从「" + name + "」恢复备份：\n\n"
            + "• 覆盖当前环境中的同名文件，备份之后新增的文件会保留\n"
            + "• 正在运行的 SSH 服务会先停止\n"
            + "• 恢复不可撤销，建议先做一次 Ubuntu 备份\n\n确定继续吗？")
        .setNegativeButton("取消", null)
        .setPositiveButton("确认恢复", (dialog, which) -> copyAndRestore(uri, name))
        .show();
  }

  private void copyAndRestore(Uri uri, String name) {
    File external = getExternalFilesDir(null);
    if (external == null) {
      Toast.makeText(this, "外部存储不可用，无法准备备份文件", Toast.LENGTH_LONG).show();
      return;
    }
    File dir = new File(external, "restore");
    if (!dir.isDirectory() && !dir.mkdirs()) {
      Toast.makeText(this, "无法创建临时目录：" + dir, Toast.LENGTH_LONG).show();
      return;
    }
    File archive = new File(dir, name);
    File partial = new File(dir, name + ".part");
    AlertDialog progress = new AlertDialog.Builder(this)
        .setTitle("准备恢复")
        .setMessage("正在复制备份文件…\n\n文件较大时可能需要一段时间，请勿退出。")
        .setCancelable(false)
        .create();
    progress.show();
    Async.run(this, "restore-copy",
        () -> {
          File sidecar = new File(archive.getPath() + ".sha256");
          sidecar.delete(); // 避免上一次选择留下的旧校验文件误伤本次归档
          try (InputStream in = getContentResolver().openInputStream(uri);
              OutputStream out = new FileOutputStream(partial)) {
            if (in == null) throw new IOException("无法读取所选文件");
            Io.transferTo(in, out);
          }
          archive.delete();
          if (!partial.renameTo(archive)) throw new IOException("无法写入 " + archive);
          copyChecksum(uri, archive);
          return null;
        },
        ignored -> {
          progress.dismiss();
          stopSshThenRestore(archive);
        },
        error -> {
          progress.dismiss();
          partial.delete();
          Toast.makeText(this, "复制失败：" + error.getMessage(), Toast.LENGTH_LONG).show();
        });
  }

  /** 从标准备份目录选择时顺带复制同名 .sha256；拿不到就跳过，由脚本退化为 gzip 校验。 */
  private void copyChecksum(Uri uri, File archive) {
    try {
      if (!"com.android.externalstorage.documents".equals(uri.getAuthority())) return;
      String docId = DocumentsContract.getDocumentId(uri);
      int split = docId.indexOf(':');
      if (split <= 0) return;
      String volume = docId.substring(0, split);
      File root = "primary".equals(volume)
          ? Environment.getExternalStorageDirectory() : new File("/storage", volume);
      File source = new File(root, docId.substring(split + 1) + ".sha256");
      if (!source.isFile()) return;
      try (InputStream in = new FileInputStream(source);
          OutputStream out = new FileOutputStream(new File(archive.getPath() + ".sha256"))) {
        Io.transferTo(in, out);
      }
    } catch (Exception ignored) {
      // 无存储权限或文件提供方不支持定位旁文件
    }
  }

  private void stopSshThenRestore(File archive) {
    String command = "ubox-restore " + shellQuote(archive.getAbsolutePath());
    if (service == null || !service.isSshRunning()) {
      runInTerminal("恢复 Ubuntu 备份文件", command);
      return;
    }
    Async.run(this, "restore-stop-ssh",
        () -> {
          service.stopSsh();
          return null;
        },
        ignored -> runInTerminal("恢复 Ubuntu 备份文件", command),
        error -> runInTerminal("恢复 Ubuntu 备份文件", command));
  }

  private String displayName(Uri uri) {
    try (android.database.Cursor cursor = getContentResolver()
        .query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
      if (cursor != null && cursor.moveToFirst()) return cursor.getString(0);
    } catch (RuntimeException ignored) {
      // 个别文件提供方不支持查询，交给扩展名兜底
    }
    return null;
  }

  /** 只接受 gzip 备份，避免把任意文件复制进恢复目录。 */
  static boolean isBackupFile(String name) {
    String lower = name.toLowerCase(Locale.ROOT);
    return lower.endsWith(".tar.gz") || lower.endsWith(".tgz");
  }

  /** 去掉路径分隔符，避免 SAF 返回的文件名把文件写到目标目录之外。 */
  static String safeFileName(String name) {
    if (name == null) return "restore.tar.gz";
    name = name.replace('/', '_').replace('\\', '_').trim();
    return name.isEmpty() || name.equals(".") || name.equals("..") ? "restore.tar.gz" : name;
  }

  private static String shellQuote(String value) {
    return "'" + value.replace("'", "'\\''") + "'";
  }

  /** 返回设置页时刷新授权与电池优化状态（从系统页返回后同步开关真实状态）。 */
  private void updatePermissionUi() {
    if (storageSwitch != null) {
      // 内联 SDK_INT 判断而非走 AndroidCompat，便于 lint 流分析识别 API 30 守卫
      boolean granted = Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager();
      storageSwitch.setChecked(granted);
    }
    if (batterySwitch != null) batterySwitch.setChecked(ignoringBatteryOptimizations());
  }

  private boolean ignoringBatteryOptimizations() {
    PowerManager power = (PowerManager) getSystemService(android.content.Context.POWER_SERVICE);
    return power != null && power.isIgnoringBatteryOptimizations(getPackageName());
  }

  /** 授权/撤销「所有文件访问」：系统无编程撤销接口，统一跳系统页由用户开/关，返回后 onResume 同步。 */
  private void requestAllFilesAccess() {
    if (Build.VERSION.SDK_INT < 30) {
      Toast.makeText(this, "Android 10 及以下不需要该权限", Toast.LENGTH_SHORT).show();
      // 系统无此权限概念，开关复位为关
      if (storageSwitch != null) storageSwitch.setChecked(false);
      return;
    }
    // 该系统页带本应用的开关，用户可在此开启或撤销；真实状态由 onResume 回读
    startActivity(
        new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
            .setData(Uri.parse("package:" + getPackageName())));
  }

  /** 忽略/恢复电池优化：统一跳本应用专属授权弹窗，用户可在此开启或撤销。 */
  private void requestIgnoreBatteryOptimizations() {
    startActivity(
        new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:" + getPackageName())));
  }

  private void confirmReset() {
    new AlertDialog.Builder(this)
        .setTitle("重置 Ubuntu 环境")
        .setMessage("将结束所有会话并删除整个 Ubuntu 环境（包括 /root 下的所有文件和已安装的软件），然后重新解压。此操作不可恢复，建议先备份。")
        .setNegativeButton("取消", null)
        .setPositiveButton("删除并重置", (dialog, which) -> confirmResetAgain())
        .show();
  }

  /** 重置不可恢复，再确认一次。 */
  private void confirmResetAgain() {
    new AlertDialog.Builder(this)
        .setTitle("风险提示")
        .setMessage("删除后无法恢复 /root/ 下的文件和已安装的软件，确定继续重置吗？")
        .setNegativeButton("取消", null)
        .setPositiveButton(
            "确认重置",
            (dialog, which) -> {
              setResult(RESULT_OK, new Intent().putExtra(EXTRA_RESET, true));
              finish();
            })
        .show();
  }

  /** 锁屏后 Doze 会挂起网络，提示把应用加入电池优化白名单，否则仅靠唤醒锁仍可能断连。 */
  public boolean maybeWarnBatteryOptimization() {
    if (isFinishing() || ignoringBatteryOptimizations()) return false;
    new AlertDialog.Builder(this)
        .setTitle("锁屏后保持 SSH 连接")
        .setMessage(
            "Android 会在锁屏后休眠 CPU 并限制后台网络，SSH 可能因此断开。"
                + "建议把口袋环境加入电池优化白名单。")
        .setNegativeButton("稍后", null)
        .setPositiveButton("去设置", (dialog, which) -> requestIgnoreBatteryOptimizations())
        .show();
    return true;
  }

  // ---------------------------------------------------------------- 关于

  private void buildAboutSection(LinearLayout list) {
    list.addView(header("应用介绍"));

    AppCompatTextView summary = text(
        "口袋里的开发环境：在 Android 上免 root 运行完整的 Ubuntu 24.04，"
            + "内置多语言运行环境与主流编程智能体，开箱即用。",
        13, Theme.TEXT_DIM);
    summary.setLineSpacing(0, 1.3f);
    list.addView(summary);

    LinearLayout sourceRow = row("项目源码", null);
    subtitle(sourceRow).setText("GitEE：https://gitee.com/li_yu_jiang/PocketEnv\n"
        + "GitHub：https://github.com/liyujiang-gzu/PocketEnv");
    sourceRow.setOnClickListener(v -> chooseSourceRepo());
    list.addView(sourceRow);

    LinearLayout feedbackRow = row("意见反馈", null);
    subtitle(feedbackRow).setText("点此提交问题或建议");
    feedbackRow.setOnClickListener(v -> chooseFeedbackPlatform());
    list.addView(feedbackRow);

    LinearLayout versionRow = row("版本更新", null);
    subtitle(versionRow).setText(appVersion());
    versionRow.setOnClickListener(v -> chooseUpdateSource());
    list.addView(versionRow);

    list.addView(header("版权声明"));

    AppCompatTextView copyright = text(
        "Copyright © 2026 PocketEnv, gzu-liyujiang (" + AUTHOR_EMAIL + "), "
            + "Licensed under MulanPSL-2.0.",
        12, Theme.TEXT_DIM);
    copyright.setLineSpacing(0, 1.3f);
    list.addView(copyright);

    LinearLayout licenseRow = row("许可协议", null);
    subtitle(licenseRow).setText("查看本应用自身的许可协议（木兰宽松许可证第 2 版）");
    licenseRow.setOnClickListener(
        v -> startActivity(new Intent(this, AppLicenseActivity.class)));
    list.addView(licenseRow);

    // 第三方组件清单仍保留入口（README 有引用，也是分发时的合规义务）。
    LinearLayout thirdPartyRow = row("第三方开源许可", null);
    subtitle(thirdPartyRow).setText("查看本应用使用的第三方组件及其许可证");
    thirdPartyRow.setOnClickListener(
        v -> startActivity(new Intent(this, LicensesActivity.class)));
    list.addView(thirdPartyRow);

    LinearLayout contactRow = row("联系作者", null);
    subtitle(contactRow).setText(AUTHOR_EMAIL);
    contactRow.setOnClickListener(v -> openUrl("mailto:" + AUTHOR_EMAIL));
    list.addView(contactRow);
  }

  /** 版本名称 + 内部版本号，来自 Gradle 打包时注入的 BuildConfig 常量。 */
  private String appVersion() {
    return BuildConfig.VERSION_NAME + "（内部版本号 " + BuildConfig.VERSION_CODE + "）";
  }

  /** 弹窗选择更新源（默认 Gitee），选定后拉取对应平台的版本元数据。 */
  private void chooseUpdateSource() {
    String[] labels = {"GitEE（推荐）", "GitHub"};
    int checked = 0; // 默认 Gitee
    new AlertDialog.Builder(this)
        .setTitle("选择更新源")
        .setSingleChoiceItems(labels, checked, null)
        .setPositiveButton("检查更新", (dialog, which) -> {
          int selected = ((AlertDialog) dialog).getListView().getCheckedItemPosition();
          checkUpdate(selected == 1 ? META_URL_GITHUB : META_URL_GITEE,
              selected == 1 ? UpdateSource.GITHUB : UpdateSource.GITEE);
        })
        .setNegativeButton("取消", null)
        .show();
  }

  /** 弹窗选择意见反馈平台（默认 GitEE），选定后跳转对应 Issues 页。 */
  private void chooseFeedbackPlatform() {
    String[] labels = {"GitEE（推荐）", "GitHub"};
    int checked = 0; // 默认 Gitee
    new AlertDialog.Builder(this)
        .setTitle("选择反馈平台")
        .setSingleChoiceItems(labels, checked, null)
        .setPositiveButton("打开", (dialog, which) -> {
          int selected = ((AlertDialog) dialog).getListView().getCheckedItemPosition();
          openUrl(selected == 1 ? FEEDBACK_URL_GITHUB : FEEDBACK_URL_GITEE);
        })
        .setNegativeButton("取消", null)
        .show();
  }

  /** 更新源枚举，决定有新版本时跳转哪个平台的发布页。 */
  private enum UpdateSource { GITEE, GITHUB }

  /** 弹窗选择项目源码托管平台（默认 GitEE），选定后跳转对应仓库主页。 */
  private void chooseSourceRepo() {
    String[] labels = {"GitEE（推荐）", "GitHub"};
    int checked = 0; // 默认 Gitee
    new AlertDialog.Builder(this)
        .setTitle("选择源码平台")
        .setSingleChoiceItems(labels, checked, null)
        .setPositiveButton("打开", (dialog, which) -> {
          int selected = ((AlertDialog) dialog).getListView().getCheckedItemPosition();
          openUrl(selected == 1 ? GITHUB_URL : GITEE_URL);
        })
        .setNegativeButton("取消", null)
        .show();
  }

  /** 后台拉取版本元数据并解析，有新版本时弹窗提示。 */
  private void checkUpdate(String metaUrl, UpdateSource source) {
    statusLine.setText("正在检查更新…");
    Async.run(this, "check-update",
        () -> fetchText(metaUrl),
        json -> {
          statusLine.setText("");
          try {
            UpdateMeta meta = parseUpdateMeta(json);
            if (!meta.isNewer(BuildConfig.VERSION_CODE)) {
              Toast.makeText(this, "已是最新版本（" + BuildConfig.VERSION_NAME + "）",
                  Toast.LENGTH_SHORT).show();
              return;
            }
            showUpdateDialog(meta, source);
          } catch (Exception error) {
            Toast.makeText(this, "解析更新信息失败：" + error.getMessage(),
                Toast.LENGTH_LONG).show();
          }
        },
        error -> {
          statusLine.setText("");
          Toast.makeText(this, "检查更新失败：" + error.getMessage(), Toast.LENGTH_LONG).show();
        });
  }

  /** 拉取远端文本（版本元数据 JSON）。 */
  private static String fetchText(String url) throws IOException {
    HttpURLConnection connection = (HttpURLConnection) new java.net.URL(url).openConnection();
    connection.setConnectTimeout(8000);
    connection.setReadTimeout(8000);
    connection.setRequestProperty("User-Agent", "PocketEnv-UpdateCheck");
    try {
      int code = connection.getResponseCode();
      if (code != 200) throw new IOException("HTTP " + code);
      try (InputStream in = connection.getInputStream()) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        return out.toString("UTF-8");
      }
    } finally {
      connection.disconnect();
    }
  }

  /** 解析版本元数据 JSON（org.json），字段缺失时给出兜底值。 */
  private static UpdateMeta parseUpdateMeta(String json) throws org.json.JSONException {
    org.json.JSONObject object = new org.json.JSONObject(json);
    return new UpdateMeta(
        object.optInt("versionCode", 0),
        object.optString("versionName", ""),
        object.optString("releaseNotes", ""),
        object.optString("releaseUrlGitee", RELEASES_URL),
        object.optString("releaseUrlGithub", RELEASES_URL));
  }

  /** 弹窗展示新版本与更新说明，确认后跳转所选平台的发布页。 */
  private void showUpdateDialog(UpdateMeta meta, UpdateSource source) {
    String url = source == UpdateSource.GITHUB ? meta.releaseUrlGithub() : meta.releaseUrlGitee();
    String notes = meta.releaseNotes().isEmpty() ? "无更新说明" : meta.releaseNotes();
    new AlertDialog.Builder(this)
        .setTitle("发现新版本 " + meta.versionName())
        .setMessage(notes + "\n\n当前版本：" + BuildConfig.VERSION_NAME
            + "\n最新版本：" + meta.versionName())
        .setPositiveButton("立即更新", (dialog, which) -> openUrl(url))
        .setNegativeButton("稍后再说", null)
        .show();
  }

  private void openUrl(String url) {
    try {
      startActivity(new Intent(Intent.ACTION_VIEW).setData(Uri.parse(url)));
    } catch (Exception error) {
      Toast.makeText(this, "无法打开链接：" + url, Toast.LENGTH_LONG).show();
    }
  }

  private AppCompatTextView subtitle(LinearLayout row) {
    return UiViews.subtitle(row);
  }

  // ---------------------------------------------------------------- 视图

  private AppCompatTextView header(String title) {
    AppCompatTextView view = text(title, 13, Theme.ACCENT);
    view.setTypeface(Typeface.DEFAULT_BOLD);
    view.setPadding(0, dp(24), 0, dp(4));
    return view;
  }

  private LinearLayout row(String title, View action) {
    return UiViews.row(this, title, action);
  }

  private AppCompatButton actionButton() {
    AppCompatButton button = new AppCompatButton(this, null, 0);
    // AppCompatButton 无 borderless defStyleRes 构造：手动套水波纹背景复刻 borderless 观感
    TypedValue ripple = new TypedValue();
    getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
    button.setBackgroundResource(ripple.resourceId);
    button.setAllCaps(false);
    button.setText("…");
    button.setTextColor(Theme.TEXT_DIM);
    return button;
  }

  private static void styleButton(AppCompatButton button, boolean isInstalled) {
    button.setText(isInstalled ? "已安装 ✓" : "安装");
    button.setTextColor(isInstalled ? Theme.OK : Theme.ACCENT);
  }

  private AppCompatTextView text(String value, int sp, int color) {
    return UiViews.text(this, value, sp, color);
  }

  private int dp(int value) {
    return UiViews.dp(this, value);
  }
}
