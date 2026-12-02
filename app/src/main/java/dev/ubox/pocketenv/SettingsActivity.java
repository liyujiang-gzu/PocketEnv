package dev.ubox.pocketenv;

import dev.ubox.pocketenv.model.GitOps;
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
import dev.ubox.pocketenv.util.SafAccess;
import dev.ubox.pocketenv.util.Shell;

import android.annotation.SuppressLint;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.appcompat.widget.SwitchCompat;
import androidx.appcompat.widget.Toolbar;
import com.google.android.material.tabs.TabLayout;
import androidx.annotation.StringRes;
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
import android.text.InputType;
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
  /** 打开设置页时定位到的分区 tab 索引（0 系统 / 1 环境……）。 */
  static final String EXTRA_TAB = "tab";
  private static final int REQUEST_PICK_BACKUP = 3;
  /** APP 自身许可全文随包 asset（由仓库根 LICENSE 拷贝，单测校验一致性）。 */
  private static final String APP_LICENSE_ASSET = "licenses/MulanPSL-2.0.txt";

  /** APT 源：切换走 ubox-mirror。 */
  private static final MirrorOption[] MIRRORS = {
    new MirrorOption("official", R.string.mirror_official, "ports.ubuntu.com",
        "ports.ubuntu.com", "mirror"),
    new MirrorOption("tuna", R.string.mirror_tuna, "mirrors.tuna.tsinghua.edu.cn",
        "mirrors.tuna.tsinghua.edu.cn", "mirror"),
    new MirrorOption("ustc", R.string.mirror_ustc, "mirrors.ustc.edu.cn",
        "mirrors.ustc.edu.cn", "mirror"),
    new MirrorOption("aliyun", R.string.mirror_aliyun, "mirrors.aliyun.com",
        "mirrors.aliyun.com", "mirror"),
  };

  /** npm 源（registry）：切换走 ubox-npm-registry。 */
  private static final MirrorOption[] NPM_REGISTRIES = {
    new MirrorOption("official", R.string.mirror_official, "https://registry.npmjs.org",
        "https://registry.npmjs.org", "npm-registry"),
    new MirrorOption("aliyun", R.string.mirror_npm_aliyun, "https://registry.npmmirror.com",
        "https://registry.npmmirror.com", "npm-registry"),
    new MirrorOption("tencent", R.string.mirror_tencent, "https://mirrors.cloud.tencent.com/npm",
        "https://mirrors.cloud.tencent.com/npm", "npm-registry"),
    new MirrorOption("huawei", R.string.mirror_npm_huawei,
        "https://repo.huaweicloud.com/repository/npm",
        "https://repo.huaweicloud.com/repository/npm", "npm-registry"),
  };

  /** PyPI 源：切换走 ubox-pypi-mirror（同时配 pip 和 uv）。 */
  private static final MirrorOption[] PYPI_MIRRORS = {
    new MirrorOption("official", R.string.mirror_official, "https://pypi.org/simple",
        "https://pypi.org/simple", "pypi-mirror"),
    new MirrorOption("tuna", R.string.mirror_tuna, "https://pypi.tuna.tsinghua.edu.cn/simple",
        "https://pypi.tuna.tsinghua.edu.cn/simple", "pypi-mirror"),
    new MirrorOption("aliyun", R.string.mirror_aliyun, "https://mirrors.aliyun.com/pypi/simple",
        "https://mirrors.aliyun.com/pypi/simple", "pypi-mirror"),
    new MirrorOption("tencent", R.string.mirror_tencent,
        "https://mirrors.cloud.tencent.com/pypi/simple",
        "https://mirrors.cloud.tencent.com/pypi/simple", "pypi-mirror"),
  };

  /** GO 源（Go 模块代理 GOPROXY）：切换走 ubox-goproxy。 */
  private static final MirrorOption[] GO_PROXIES = {
    new MirrorOption("official", R.string.mirror_official, "https://proxy.golang.org",
        "https://proxy.golang.org", "goproxy"),
    new MirrorOption("goproxy", R.string.mirror_go_goproxy, "https://goproxy.cn",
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
  /** Git 条目上的「配置」入口（已安装时才可见）。 */
  private AppCompatTextView gitConfigLink;
  /** Node.js 行的 npm 源配置入口（已安装时才可见）。 */
  private AppCompatTextView npmConfigLink;
  /** Python 行的 PyPI 源配置入口（已安装时才可见）。 */
  private AppCompatTextView pypiConfigLink;
  /** Go 行的 GOPROXY 源配置入口（已安装时才可见）。 */
  private AppCompatTextView goConfigLink;
  /** MySQL / PostgreSQL 行的账号配置入口（已安装时才可见）。 */
  private AppCompatTextView mysqlConfigLink, postgresConfigLink;
  private AppCompatTextView kernelValue, distroValue, mirrorValue, statusLine;

  /** 当前生效的各源原始值，供源选择弹窗标注 ✓。 */
  private String currentMirror = "", currentNpm = "", currentPypi = "", currentGo = "";
  private SwitchCompat storageSwitch, batterySwitch, ubuntuSwitch;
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

    statusLine = text(getString(R.string.settings_checking_status), 13, Theme.TEXT_DIM);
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
    // 环境（常用工具+开发工具+数据库+AI Agent）/ 关于（应用介绍+版权声明）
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
    tabs.addTab(tabs.newTab().setText(R.string.settings_tab_system));
    tabs.addTab(tabs.newTab().setText(R.string.settings_tab_env));
    tabs.addTab(tabs.newTab().setText(R.string.settings_tab_about));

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
    // 根背景取标题栏色：edge-to-edge 下状态栏区域由根背景绘制，与标题栏同色
    root.setBackgroundColor(Theme.SURFACE);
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
    setTitle(R.string.title_settings);
    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    EdgeToEdge.padForSystemBars(root);
    int tab = Math.max(0,
        Math.min(tabContainers.length - 1, getIntent().getIntExtra(EXTRA_TAB, 0)));
    if (tabs.getTabAt(tab) != null) tabs.getTabAt(tab).select();
    selectTab(tab);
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

  /** 环境页：常用工具 + 开发工具 + 数据库 + AI Agent（常用工具排在最前）。 */
  private void buildEnvSection(LinearLayout list) {
    buildToolboxSection(list, 0);
    buildToolboxSection(list, 1);
    buildToolboxSection(list, 2);
    buildToolboxSection(list, 3);
  }

  /** 软件源分区（APT/NPM/PyPI/GO），渲染进「系统」页并排在局域网访问之前。 */
  private void buildMirrorSection(LinearLayout list) {
    addHeader(list, R.string.settings_section_sources);
    // 内核与发行版：只读信息行（值由 statusScript 的 uname -srm / os-release 采集）
    LinearLayout kernelRow = row(R.string.settings_row_kernel, null);
    kernelValue = subtitle(kernelRow);
    kernelValue.setText(R.string.settings_reading);
    list.addView(kernelRow);
    LinearLayout distroRow = row(R.string.settings_row_distro, null);
    distroValue = subtitle(distroRow);
    distroValue.setText(R.string.settings_reading);
    list.addView(distroRow);
    LinearLayout mirrorRow = row(R.string.settings_row_apt, null);
    mirrorValue = subtitle(mirrorRow);
    mirrorValue.setText(R.string.settings_reading);
    mirrorRow.setOnClickListener(v -> chooseMirror());
    list.addView(mirrorRow);
    // npm / PyPI / GOPROXY 源已移到开发工具对应工具行（Node.js / Python / Go）的「配置」入口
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
    addHeader(list, section.title());
    for (Toolbox.Tool tool : section.tools()) {
      AppCompatButton action = actionButton();
      action.setOnClickListener(v -> onToolClicked(tool));
      buttons.put(tool.id(), action);
      LinearLayout toolRow = row(tool.title(), action);
      subtitle(toolRow).setText(tool.summary());
      toolRow.setOnClickListener(v -> onToolClicked(tool));
      if (tool.id().equals("git")) {
        // Git 行：已安装时在副标题下方显示可点击「配置」，用于设置全局提交署名
        gitConfigLink = UiViews.text(this, getString(R.string.settings_git_config), 13, Theme.ACCENT);
        gitConfigLink.setPadding(dp(8), dp(6), dp(8), dp(6));
        gitConfigLink.setVisibility(View.GONE);
        gitConfigLink.setOnClickListener(v -> showGitConfigDialog());
        // 放进 row 的文本列（与副标题同列），不改通用 UiViews.row 结构
        ((LinearLayout) toolRow.getChildAt(0)).addView(gitConfigLink);
      }
      if (tool.id().equals("node")) {
        // Node.js 行：已安装时在副标题下方显示「配置」，点击弹窗选择 npm 源
        npmConfigLink = addConfigLink(toolRow, v -> chooseNpmRegistry());
      }
      if (tool.id().equals("python")) {
        // Python 行：已安装时显示「配置」，点击弹窗选择 PyPI 源
        pypiConfigLink = addConfigLink(toolRow, v -> choosePypiMirror());
      }
      if (tool.id().equals("golang")) {
        // Go 行：已安装时显示「配置」，点击弹窗选择 GOPROXY 源
        goConfigLink = addConfigLink(toolRow, v -> chooseGoProxy());
      }
      if (tool.id().equals("mysql")) {
        // MySQL 行：已安装时显示「配置」，点击弹窗设置默认用户名/密码
        mysqlConfigLink = addConfigLink(toolRow, v -> showDbUserDialog("mysql"));
      }
      if (tool.id().equals("postgres")) {
        // PostgreSQL 行：已安装时显示「配置」，点击弹窗设置默认用户名/密码
        postgresConfigLink = addConfigLink(toolRow, v -> showDbUserDialog("postgres"));
      }
      list.addView(toolRow);
    }
  }

  /**
   * 在工具行文本列（与副标题同列）下方加一个「配置」入口，默认隐藏、状态刷新时按安装状态显示。
   * 不改通用 {@link UiViews#row} 结构。
   */
  private AppCompatTextView addConfigLink(LinearLayout toolRow, View.OnClickListener onClick) {
    AppCompatTextView link =
        UiViews.text(this, getString(R.string.settings_tool_config), 13, Theme.ACCENT);
    link.setPadding(dp(8), dp(6), dp(8), dp(6));
    link.setVisibility(View.GONE);
    link.setOnClickListener(onClick);
    ((LinearLayout) toolRow.getChildAt(0)).addView(link);
    return link;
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
  public boolean onSupportNavigateUp() {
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
      Toast.makeText(this, R.string.settings_backup_pick_hint, Toast.LENGTH_LONG).show();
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
        error -> statusLine.setText(getString(R.string.settings_status_check_failed, error.getMessage())));
  }

  /** 解析状态脚本输出并刷新 UI。 */
  private void applyStatus(String output) {
    Map<String, Boolean> result = new HashMap<>();
    String mirror = "";
    String npmRegistry = "";
    String pypiMirror = "";
    String goProxy = "";
    String kernel = "";
    String distro = "";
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
      // 内核/发行版信息行同样空格分隔（值含空格，如 "Linux 6.8.0"、"Ubuntu 24.04.5 LTS"）
      if (line.startsWith("kernel ")) {
        kernel = line.substring("kernel ".length()).trim();
        continue;
      }
      if (line.startsWith("distro ")) {
        distro = line.substring("distro ".length()).trim();
        continue;
      }
      int split = line.indexOf('=');
      if (split <= 0) continue;
      String key = line.substring(0, split), value = line.substring(split + 1).trim();
      if (key.equals("mirror")) mirror = value;
      else if (key.equals("sshkeys")) keys = parseInt(value);
      else result.put(key, value.equals("1"));
    }
    kernelValue.setText(kernel.isEmpty() ? getString(R.string.settings_reading) : kernel);
    distroValue.setText(distro.isEmpty() ? getString(R.string.settings_reading) : distro);
    applyStatus(result, mirror, npmRegistry, pypiMirror, goProxy, keys);
  }

  /** 按解析结果刷新各分区。包内可见，便于单独验证解析逻辑。 */
  void applyStatus(Map<String, Boolean> result, String mirror, String npmRegistry,
      String pypiMirror, String goProxy, int keys) {
    installed.clear();
    installed.putAll(result);
    currentMirror = mirror;
    currentNpm = npmRegistry;
    currentPypi = pypiMirror;
    currentGo = goProxy;
    mirrorValue.setText(describeMirror(mirror));
    sshSection.updateStatus(
        Boolean.TRUE.equals(result.get("sshd")), keys, Boolean.TRUE.equals(result.get("sshpw")));
    for (Map.Entry<String, AppCompatButton> entry : buttons.entrySet())
      styleButton(entry.getValue(), Boolean.TRUE.equals(installed.get(entry.getKey())));
    if (gitConfigLink != null)
      gitConfigLink.setVisibility(
          Boolean.TRUE.equals(installed.get("git")) ? View.VISIBLE : View.GONE);
    // npm/PyPI/GOPROXY 源配置入口：装了对应工具才显示；文本固定「配置」，切换后经 refreshStatus 恢复
    if (npmConfigLink != null) {
      npmConfigLink.setVisibility(
          Boolean.TRUE.equals(installed.get("node")) ? View.VISIBLE : View.GONE);
      npmConfigLink.setText(R.string.settings_tool_config);
    }
    if (pypiConfigLink != null) {
      pypiConfigLink.setVisibility(
          Boolean.TRUE.equals(installed.get("python")) ? View.VISIBLE : View.GONE);
      pypiConfigLink.setText(R.string.settings_tool_config);
    }
    if (goConfigLink != null) {
      goConfigLink.setVisibility(
          Boolean.TRUE.equals(installed.get("golang")) ? View.VISIBLE : View.GONE);
      goConfigLink.setText(R.string.settings_tool_config);
    }
    // MySQL/PostgreSQL 账号配置入口：装了对应数据库才显示
    if (mysqlConfigLink != null)
      mysqlConfigLink.setVisibility(
          Boolean.TRUE.equals(installed.get("mysql")) ? View.VISIBLE : View.GONE);
    if (postgresConfigLink != null)
      postgresConfigLink.setVisibility(
          Boolean.TRUE.equals(installed.get("postgres")) ? View.VISIBLE : View.GONE);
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

  private String describeMirror(String uri) {
    return MirrorOption.describe(this, MIRRORS, uri);
  }

  // ---------------------------------------------------------------- 操作

  private void chooseMirror() {
    MirrorOption.choose(this, R.string.settings_mirror_pick_apt, MIRRORS,
        currentMirror, getString(R.string.settings_mirror_pick_apt_suffix),
        () -> mirrorValue.setText(R.string.settings_switching), this::refreshStatus);
  }

  private String describeNpmRegistry(String url) {
    return MirrorOption.describeByPrefix(this, NPM_REGISTRIES, url,
        R.string.settings_mirror_npm_not_installed);
  }

  private void chooseNpmRegistry() {
    MirrorOption.choose(this, R.string.settings_mirror_pick_npm, NPM_REGISTRIES,
        currentNpm, "",
        () -> npmConfigLink.setText(R.string.settings_switching), this::refreshStatus);
  }

  private String describePypiMirror(String url) {
    return MirrorOption.describeByPrefix(this, PYPI_MIRRORS, url,
        R.string.settings_mirror_pypi_default);
  }

  private void choosePypiMirror() {
    MirrorOption.choose(this, R.string.settings_mirror_pick_pypi, PYPI_MIRRORS,
        currentPypi, getString(R.string.settings_mirror_pick_pypi_suffix),
        () -> pypiConfigLink.setText(R.string.settings_switching), this::refreshStatus);
  }

  private String describeGoProxy(String url) {
    return MirrorOption.describeByPrefix(this, GO_PROXIES, url,
        R.string.settings_mirror_go_default);
  }

  private void chooseGoProxy() {
    MirrorOption.choose(this, R.string.settings_mirror_pick_go, GO_PROXIES,
        currentGo, getString(R.string.settings_mirror_pick_go_suffix),
        () -> goConfigLink.setText(R.string.settings_switching), this::refreshStatus);
  }

  private void onToolClicked(Toolbox.Tool tool) {
    if (!Boolean.TRUE.equals(installed.get(tool.id()))) {
      runInTerminal(getString(R.string.settings_install_action, tool.title()), tool.installCommand());
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle(getString(R.string.settings_tool_installed_title, tool.title()))
        .setItems(
            new String[] {getString(R.string.settings_reinstall), getString(R.string.settings_uninstall)},
            (dialog, which) -> {
              if (which == 0) runInTerminal(getString(R.string.settings_install_action, tool.title()), tool.installCommand());
              else confirmRemove(tool);
            })
        .show();
  }

  /** 点击 Git 行的「配置」：读取现有全局用户名/邮箱后弹窗修改。 */
  private void showGitConfigDialog() {
    Async.run(this, "git-config-read",
        () -> UbuntuProcess.runScript(this, GitOps.configReadScript(), UbuntuProcess.timeoutMs(15)),
        this::showGitConfigInput,
        error -> showGitConfigInput(""));
  }

  /**
   * 三输入框（用户名 / 邮箱 / 默认分支），预填现有值，保存写回全局配置。
   *
   * <p>默认分支对应 {@code init.defaultBranch}，为空时用 {@code main} 作为起步值。
   */
  private void showGitConfigInput(String output) {
    String name = GitOps.configValue(output, "name");
    String email = GitOps.configValue(output, "email");
    String branch = GitOps.configValue(output, "branch");
    LinearLayout container = new LinearLayout(this);
    container.setOrientation(LinearLayout.VERTICAL);
    int pad = dp(16);
    container.setPadding(pad, pad, pad, pad);
    AppCompatEditText nameInput = addLabeledInput(container,
        R.string.settings_git_config_name_label, name);
    AppCompatEditText emailInput = addLabeledInput(container,
        R.string.settings_git_config_email_label, email);
    AppCompatEditText branchInput = addLabeledInput(container,
        R.string.settings_git_config_branch_label, branch.isEmpty() ? "main" : branch);
    new AlertDialog.Builder(this)
        .setTitle(R.string.settings_git_config_title)
        .setMessage(R.string.settings_git_config_message)
        .setView(container)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.settings_git_config_save, (d, w) ->
            saveGitConfig(nameInput.getText().toString().trim(),
                emailInput.getText().toString().trim(),
                branchInput.getText().toString().trim()))
        .show();
  }

  /** 在 {@code container} 里加一组「label + 输入框」，返回输入框；label 在输入框上方。 */
  private AppCompatEditText addLabeledInput(LinearLayout container, int labelRes, String value) {
    AppCompatTextView label = UiViews.text(this, getString(labelRes), 13, Theme.TEXT_DIM);
    label.setPadding(0, dp(12), 0, dp(2));
    container.addView(label);
    AppCompatEditText input = new AppCompatEditText(this);
    input.setText(value);
    container.addView(input, new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    return input;
  }

  /**
   * 点击 MySQL / PostgreSQL 行的「配置」：弹窗设置默认用户名与密码（方案 A，凭据落到 Ubuntu 侧数据库）。
   *
   * <p>两个字段均必填；保存后在后台跑 {@link Toolbox#dbUserScript} 创建/改密，成功或失败都 Toast 提示
   * （数据库服务未启动时会失败，提示里带原始错误便于排查）。
   *
   * @param toolId {@code mysql} 或 {@code postgres}
   */
  private void showDbUserDialog(String toolId) {
    String title = getString(R.string.settings_db_config_title, dbLabel(toolId));
    LinearLayout container = new LinearLayout(this);
    container.setOrientation(LinearLayout.VERTICAL);
    int pad = dp(16);
    container.setPadding(pad, pad, pad, pad);
    AppCompatEditText userInput = addLabeledInput(container,
        R.string.settings_db_config_user_label, "");
    AppCompatEditText passwordInput = addLabeledInput(container,
        R.string.settings_db_config_password_label, "");
    passwordInput.setInputType(InputType.TYPE_CLASS_TEXT
        | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    new AlertDialog.Builder(this)
        .setTitle(title)
        .setMessage(R.string.settings_db_config_message)
        .setView(container)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.settings_db_config_save, (d, w) -> {
          String user = userInput.getText().toString().trim();
          String password = passwordInput.getText().toString();
          if (user.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, R.string.settings_db_config_required, Toast.LENGTH_SHORT).show();
            return;
          }
          saveDbUser(toolId, user, password);
        })
        .show();
  }

  /** 数据库工具 id → 展示用名称，供弹窗标题与 Toast 共用，避免映射写两遍。 */
  private static String dbLabel(String toolId) {
    return toolId.equals("mysql") ? "MySQL" : "PostgreSQL";
  }

  /** 后台执行建用户/改密脚本，结果 Toast 提示（脚本经 proot 以 root 运行，无需已知口令）。 */
  private void saveDbUser(String toolId, String user, String password) {
    String script = Toolbox.dbUserScript(toolId, user, password);
    String label = dbLabel(toolId);
    Async.run(this, "db-user-" + toolId,
        () -> UbuntuProcess.runScript(this, script, UbuntuProcess.timeoutMs(30)),
        ignored -> Toast.makeText(this,
            getString(R.string.settings_db_config_saved, label), Toast.LENGTH_LONG).show(),
        error -> Toast.makeText(this,
            getString(R.string.settings_db_config_failed, label, error.getMessage()),
            Toast.LENGTH_LONG).show());
  }

  private void saveGitConfig(String name, String email, String branch) {
    String script = GitOps.configWriteScript(name, email, branch);
    if (script.isEmpty()) return;
    Async.run(this, "git-config-write",
        () -> UbuntuProcess.runScript(this, script, UbuntuProcess.timeoutMs(15)),
        ignored -> Toast.makeText(this, R.string.settings_git_config_saved, Toast.LENGTH_SHORT).show(),
        error -> Toast.makeText(this,
            getString(R.string.settings_git_config_failed, error.getMessage()),
            Toast.LENGTH_LONG).show());
  }

  private void confirmRemove(Toolbox.Tool tool) {
    String purge = tool.dataPurgeCommand();
    if (purge == null) {
      // 无用户数据的工具，直接确认卸载
      new AlertDialog.Builder(this)
          .setTitle(getString(R.string.settings_uninstall_title, tool.title()))
          .setMessage(tool.kind() == Toolbox.Kind.APT
              ? getString(R.string.settings_uninstall_apt_message, String.join(" ", tool.packages()))
              : getString(R.string.settings_uninstall_local_message))
          .setNegativeButton(R.string.dialog_cancel, null)
          .setPositiveButton(R.string.settings_uninstall,
              (d, w) -> runInTerminal(getString(R.string.settings_uninstall_title, tool.title()), tool.removeCommand()))
          .show();
      return;
    }
    // 有用户数据（编译/项目缓存等）的开发环境：先问是否一并清理
    new AlertDialog.Builder(this)
        .setTitle(getString(R.string.settings_uninstall_title, tool.title()))
        .setMessage(R.string.settings_uninstall_data_message)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setNeutralButton(R.string.settings_keep_data, (d, w) ->
            runInTerminal(getString(R.string.settings_uninstall_title, tool.title()), tool.removeCommand()))
        .setPositiveButton(R.string.settings_discard_data, (d, w) ->
            runInTerminal(getString(R.string.settings_uninstall_with_data, tool.title()),
                tool.removeCommand() + " && " + purge))
        .show();
  }

  /** 交给 TerminalActivity 在新会话中执行，便于看到实时输出。 */
  public void runInTerminal(String name, String command) {
    setResult(RESULT_OK, new Intent().putExtra(EXTRA_NAME, name).putExtra(EXTRA_COMMAND, command));
    finish();
  }

  // ---------------------------------------------------------------- 权限与数据

  private void buildPermissionSection(LinearLayout list) {
    addHeader(list, R.string.settings_section_permissions);

    batterySwitch = new SwitchCompat(this);
    batterySwitch.setOnClickListener(v -> requestIgnoreBatteryOptimizations());
    LinearLayout batteryRow = row(R.string.settings_row_battery, batterySwitch);
    subtitle(batteryRow).setText(R.string.settings_battery_desc);
    batteryRow.setOnClickListener(v -> requestIgnoreBatteryOptimizations());
    list.addView(batteryRow);

    storageSwitch = new SwitchCompat(this);
    storageSwitch.setOnClickListener(v -> requestAllFilesAccess());
    LinearLayout storageRow = row(R.string.settings_row_storage, storageSwitch);
    subtitle(storageRow).setText(R.string.settings_storage_desc);
    storageRow.setOnClickListener(v -> requestAllFilesAccess());
    list.addView(storageRow);

    ubuntuSwitch = new SwitchCompat(this);
    ubuntuSwitch.setOnClickListener(v -> toggleUbuntuAccess());
    LinearLayout ubuntuRow = row(R.string.settings_row_ubuntu, ubuntuSwitch);
    subtitle(ubuntuRow).setText(R.string.settings_ubuntu_desc);
    ubuntuRow.setOnClickListener(v -> toggleUbuntuAccess());
    list.addView(ubuntuRow);

    LinearLayout backupRow = row(R.string.settings_row_backup, null);
    subtitle(backupRow).setText(R.string.settings_backup_desc);
    backupRow.setOnClickListener(v -> runInTerminal(getString(R.string.settings_backup_action), "ubox-backup"));
    list.addView(backupRow);

    LinearLayout restoreRow = row(R.string.settings_row_restore, null);
    subtitle(restoreRow).setText(R.string.settings_restore_desc);
    restoreRow.setOnClickListener(v -> pickBackup());
    list.addView(restoreRow);

    LinearLayout resetRow = row(R.string.settings_row_reset, null);
    subtitle(resetRow).setText(R.string.settings_reset_desc);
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
        .setTitle(R.string.settings_restore_title)
        .setMessage(getString(R.string.settings_restore_message, name))
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.settings_restore_confirm, (dialog, which) -> copyAndRestore(uri, name))
        .show();
  }

  private void copyAndRestore(Uri uri, String name) {
    File external = getExternalFilesDir(null);
    if (external == null) {
      Toast.makeText(this, R.string.settings_restore_no_storage, Toast.LENGTH_LONG).show();
      return;
    }
    File dir = new File(external, "restore");
    if (!dir.isDirectory() && !dir.mkdirs()) {
      Toast.makeText(this, getString(R.string.settings_restore_mktmp_failed, dir), Toast.LENGTH_LONG).show();
      return;
    }
    File archive = new File(dir, name);
    File partial = new File(dir, name + ".part");
    AlertDialog progress = new AlertDialog.Builder(this)
        .setTitle(R.string.settings_restore_preparing)
        .setMessage(getString(R.string.settings_restore_copying) + "\n\n"
            + getString(R.string.settings_restore_copy_hint))
        .setCancelable(false)
        .create();
    progress.show();
    Async.run(this, "restore-copy",
        () -> {
          File sidecar = new File(archive.getPath() + ".sha256");
          sidecar.delete(); // 避免上一次选择留下的旧校验文件误伤本次归档
          try (InputStream in = getContentResolver().openInputStream(uri);
              OutputStream out = new FileOutputStream(partial)) {
            if (in == null) throw new IOException(getString(R.string.settings_restore_read_failed));
            Io.transferTo(in, out);
          }
          archive.delete();
          if (!partial.renameTo(archive)) throw new IOException(
              getString(R.string.settings_restore_write_failed, archive));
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
          Toast.makeText(this, getString(R.string.settings_restore_copy_failed, error.getMessage()),
              Toast.LENGTH_LONG).show();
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
    String command = "ubox-restore " + Shell.quote(archive.getAbsolutePath());
    String action = getString(R.string.settings_restore_action);
    if (service == null || !service.isSshRunning()) {
      runInTerminal(action, command);
      return;
    }
    Async.run(this, "restore-stop-ssh",
        () -> {
          service.stopSsh();
          return null;
        },
        ignored -> runInTerminal(action, command),
        error -> runInTerminal(action, command));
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

  /** 返回设置页时刷新授权与电池优化状态（从系统页返回后同步开关真实状态）。 */
  private void updatePermissionUi() {
    if (storageSwitch != null) {
      // 内联 SDK_INT 判断而非走 AndroidCompat，便于 lint 流分析识别 API 30 守卫
      boolean granted = Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager();
      storageSwitch.setChecked(granted);
    }
    if (batterySwitch != null) batterySwitch.setChecked(ignoringBatteryOptimizations());
    if (ubuntuSwitch != null) {
      // 纯软件控制：开关真实状态就是 prefs 标志值，直接回读同步
      ubuntuSwitch.setChecked(SafAccess.granted(this));
    }
  }

  /** 切换「授权访问 Ubuntu」：写 prefs 标志，provider 即时生效，回读同步开关。 */
  private void toggleUbuntuAccess() {
    boolean granted = !SafAccess.granted(this);
    SafAccess.setGranted(this, granted);
    if (ubuntuSwitch != null) ubuntuSwitch.setChecked(granted);
  }

  private boolean ignoringBatteryOptimizations() {
    PowerManager power = (PowerManager) getSystemService(android.content.Context.POWER_SERVICE);
    return power != null && power.isIgnoringBatteryOptimizations(getPackageName());
  }

  /** 授权/撤销「所有文件访问」：系统无编程撤销接口，统一跳系统页由用户开/关，返回后 onResume 同步。 */
  private void requestAllFilesAccess() {
    if (Build.VERSION.SDK_INT < 30) {
      Toast.makeText(this, R.string.settings_storage_not_needed, Toast.LENGTH_SHORT).show();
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
  // 终端类应用的会话必须绕过系统电池优化，否则后台长连接会被杀，属有意设计。
  @SuppressLint("BatteryLife")
  private void requestIgnoreBatteryOptimizations() {
    startActivity(
        new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:" + getPackageName())));
  }

  private void confirmReset() {
    new AlertDialog.Builder(this)
        .setTitle(R.string.settings_row_reset)
        .setMessage(R.string.settings_reset_message)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.settings_reset_positive, (dialog, which) -> confirmResetAgain())
        .show();
  }

  /** 重置不可恢复，再确认一次。 */
  private void confirmResetAgain() {
    new AlertDialog.Builder(this)
        .setTitle(R.string.settings_reset_risk_title)
        .setMessage(R.string.settings_reset_risk_message)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(
            R.string.settings_reset_confirm,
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
        .setTitle(R.string.settings_battery_warn_title)
        .setMessage(R.string.settings_battery_warn_message)
        .setNegativeButton(R.string.settings_battery_warn_later, null)
        .setPositiveButton(R.string.settings_battery_warn_go, (dialog, which) -> requestIgnoreBatteryOptimizations())
        .show();
    return true;
  }

  // ---------------------------------------------------------------- 关于

  private void buildAboutSection(LinearLayout list) {
    addHeader(list, R.string.settings_section_intro);

    AppCompatTextView summary = text(getString(R.string.settings_about_intro), 13, Theme.TEXT_DIM);
    summary.setLineSpacing(0, 1.3f);
    list.addView(summary);

    LinearLayout sourceRow = row(R.string.settings_row_source, null);
    subtitle(sourceRow).setText(R.string.settings_about_source_repos);
    sourceRow.setOnClickListener(v -> chooseSourceRepo());
    list.addView(sourceRow);

    LinearLayout feedbackRow = row(R.string.settings_row_feedback, null);
    subtitle(feedbackRow).setText(R.string.settings_feedback_desc);
    feedbackRow.setOnClickListener(v -> chooseFeedbackPlatform());
    list.addView(feedbackRow);

    LinearLayout versionRow = row(R.string.settings_row_version, null);
    subtitle(versionRow).setText(appVersion());
    versionRow.setOnClickListener(v -> chooseUpdateSource());
    list.addView(versionRow);

    addHeader(list, R.string.settings_section_copyright);

    AppCompatTextView copyright = text(
        getString(R.string.settings_copyright_text,
            java.util.Calendar.getInstance().get(java.util.Calendar.YEAR), AUTHOR_EMAIL),
        12, Theme.TEXT_DIM);
    copyright.setLineSpacing(0, 1.3f);
    list.addView(copyright);

    LinearLayout licenseRow = row(R.string.settings_row_license, null);
    subtitle(licenseRow).setText(R.string.settings_license_desc);
    licenseRow.setOnClickListener(v -> showAppLicense());
    list.addView(licenseRow);

    // 第三方组件清单仍保留入口（README 有引用，也是分发时的合规义务）。
    LinearLayout thirdPartyRow = row(R.string.settings_row_third_party, null);
    subtitle(thirdPartyRow).setText(R.string.settings_third_party_desc);
    thirdPartyRow.setOnClickListener(
        v -> startActivity(new Intent(this, ThirdPartyActivity.class)));
    list.addView(thirdPartyRow);

    LinearLayout contactRow = row(R.string.settings_row_contact, null);
    subtitle(contactRow).setText(AUTHOR_EMAIL);
    contactRow.setOnClickListener(v -> openUrl("mailto:" + AUTHOR_EMAIL));
    list.addView(contactRow);
  }

  /** 版本名称 + 内部版本号，来自 Gradle 打包时注入的 BuildConfig 常量。 */
  private String appVersion() {
    return getString(R.string.settings_version_with_code,
        BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE);
  }

  /** 跳转 APP 自身许可详情页：读随包的 MulanPSL-2.0 全文，交给共用的 LicenseDetailActivity 渲染。 */
  private void showAppLicense() {
    String title = getString(R.string.title_app_license);
    StringBuilder body = new StringBuilder();
    try (java.io.BufferedReader reader = new java.io.BufferedReader(
        new java.io.InputStreamReader(getAssets().open(APP_LICENSE_ASSET)))) {
      String line;
      while ((line = reader.readLine()) != null) body.append(line).append('\n');
    } catch (Exception error) {
      body.append(getString(R.string.settings_app_license_load_failed, error.getMessage()));
    }
    startActivity(LicenseDetailActivity.intent(this, title, body.toString()));
  }

  /** 弹窗选择更新源（默认 Gitee），选定后拉取对应平台的版本元数据。 */
  private void chooseUpdateSource() {
    String[] labels = platformLabels();
    int checked = 0; // 默认 Gitee
    new AlertDialog.Builder(this)
        .setTitle(R.string.settings_pick_update_source)
        .setSingleChoiceItems(labels, checked, null)
        .setPositiveButton(R.string.settings_check_update, (dialog, which) -> {
          int selected = ((AlertDialog) dialog).getListView().getCheckedItemPosition();
          checkUpdate(selected == 1 ? META_URL_GITHUB : META_URL_GITEE,
              selected == 1 ? UpdateSource.GITHUB : UpdateSource.GITEE);
        })
        .setNegativeButton(R.string.dialog_cancel, null)
        .show();
  }

  /** 弹窗选择意见反馈平台（默认 GitEE），选定后跳转对应 Issues 页。 */
  private void chooseFeedbackPlatform() {
    String[] labels = platformLabels();
    int checked = 0; // 默认 Gitee
    new AlertDialog.Builder(this)
        .setTitle(R.string.settings_pick_feedback_platform)
        .setSingleChoiceItems(labels, checked, null)
        .setPositiveButton(R.string.settings_open, (dialog, which) -> {
          int selected = ((AlertDialog) dialog).getListView().getCheckedItemPosition();
          openUrl(selected == 1 ? FEEDBACK_URL_GITHUB : FEEDBACK_URL_GITEE);
        })
        .setNegativeButton(R.string.dialog_cancel, null)
        .show();
  }

  /** 更新源枚举，决定有新版本时跳转哪个平台的发布页。 */
  private enum UpdateSource { GITEE, GITHUB }

  /** 弹窗选择项目源码托管平台（默认 GitEE），选定后跳转对应仓库主页。 */
  private void chooseSourceRepo() {
    String[] labels = platformLabels();
    int checked = 0; // 默认 Gitee
    new AlertDialog.Builder(this)
        .setTitle(R.string.settings_pick_source_repo)
        .setSingleChoiceItems(labels, checked, null)
        .setPositiveButton(R.string.settings_open, (dialog, which) -> {
          int selected = ((AlertDialog) dialog).getListView().getCheckedItemPosition();
          openUrl(selected == 1 ? GITHUB_URL : GITEE_URL);
        })
        .setNegativeButton(R.string.dialog_cancel, null)
        .show();
  }

  /** 「GitEE（推荐）/ GitHub」二选一弹窗共用的候选标签。 */
  private String[] platformLabels() {
    return new String[] {getString(R.string.platform_gitee), getString(R.string.platform_github)};
  }

  /** 后台拉取版本元数据并解析，有新版本时弹窗提示。 */
  private void checkUpdate(String metaUrl, UpdateSource source) {
    statusLine.setText(R.string.settings_checking_update);
    Async.run(this, "check-update",
        () -> fetchText(metaUrl),
        json -> {
          statusLine.setText("");
          try {
            UpdateMeta meta = parseUpdateMeta(json);
            if (!meta.isNewer(BuildConfig.VERSION_CODE)) {
              Toast.makeText(this, getString(R.string.settings_already_latest,
                  BuildConfig.VERSION_NAME), Toast.LENGTH_SHORT).show();
              return;
            }
            showUpdateDialog(meta, source);
          } catch (Exception error) {
            Toast.makeText(this, getString(R.string.settings_parse_update_failed,
                error.getMessage()), Toast.LENGTH_LONG).show();
          }
        },
        error -> {
          statusLine.setText("");
          Toast.makeText(this, getString(R.string.settings_check_update_failed,
              error.getMessage()), Toast.LENGTH_LONG).show();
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
    String notes = meta.releaseNotes().isEmpty()
        ? getString(R.string.settings_no_release_notes) : meta.releaseNotes();
    new AlertDialog.Builder(this)
        .setTitle(getString(R.string.settings_new_version_title, meta.versionName()))
        .setMessage(notes + "\n\n" + getString(R.string.settings_current_version, BuildConfig.VERSION_NAME)
            + "\n" + getString(R.string.settings_latest_version, meta.versionName()))
        .setPositiveButton(R.string.settings_update_now, (dialog, which) -> openUrl(url))
        .setNegativeButton(R.string.settings_update_later, null)
        .show();
  }

  private void openUrl(String url) {
    try {
      startActivity(new Intent(Intent.ACTION_VIEW).setData(Uri.parse(url)));
    } catch (Exception error) {
      Toast.makeText(this, getString(R.string.settings_open_link_failed, url), Toast.LENGTH_LONG).show();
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

  private AppCompatTextView header(@StringRes int titleRes) {
    return header(getString(titleRes));
  }

  /**
   * 添加分区标题。容器里的第一个标题紧跟 Tab 栏，去掉上间距，
   * 避免 Tab 与正文之间出现过大空白；后续标题仍保留 24dp 作为分区间隔。
   */
  private void addHeader(LinearLayout list, String title) {
    AppCompatTextView view = header(title);
    if (list.getChildCount() == 0) view.setPadding(0, 0, 0, dp(4));
    list.addView(view);
  }

  private void addHeader(LinearLayout list, @StringRes int titleRes) {
    addHeader(list, getString(titleRes));
  }

  private LinearLayout row(String title, View action) {
    return UiViews.row(this, title, action);
  }

  private LinearLayout row(@StringRes int titleRes, View action) {
    return row(getString(titleRes), action);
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
    button.setText(isInstalled ? R.string.settings_installed : R.string.settings_install);
    button.setTextColor(isInstalled ? Theme.OK : Theme.ACCENT);
  }

  private AppCompatTextView text(String value, int sp, int color) {
    return UiViews.text(this, value, sp, color);
  }

  private int dp(int value) {
    return UiViews.dp(this, value);
  }
}
