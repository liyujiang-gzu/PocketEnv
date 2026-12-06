package dev.ubox.pocketenv.activity;

import dev.ubox.pocketenv.BuildConfig;
import dev.ubox.pocketenv.R;
import dev.ubox.pocketenv.model.GenImageConfig;
import dev.ubox.pocketenv.model.GenImageModels;
import dev.ubox.pocketenv.model.GitOps;
import dev.ubox.pocketenv.model.MirrorOption;
import dev.ubox.pocketenv.model.Mirrors;
import dev.ubox.pocketenv.model.SkillPacks;
import dev.ubox.pocketenv.model.Toolbox;
import dev.ubox.pocketenv.model.UpdateMeta;
import dev.ubox.pocketenv.runtime.TerminalService;
import dev.ubox.pocketenv.runtime.UbuntuProcess;
import dev.ubox.pocketenv.ui.EdgeToEdgeKt;
import dev.ubox.pocketenv.ui.LicenseSection;
import dev.ubox.pocketenv.ui.SshSection;
import dev.ubox.pocketenv.ui.compose.components.DialogState;
import dev.ubox.pocketenv.ui.compose.settings.SettingsCallbacks;
import dev.ubox.pocketenv.ui.compose.settings.SettingsNavHostKt;
import dev.ubox.pocketenv.ui.compose.settings.SettingsUiState;
import dev.ubox.pocketenv.util.Async;
import dev.ubox.pocketenv.util.Io;
import dev.ubox.pocketenv.util.SafAccess;
import dev.ubox.pocketenv.util.Shell;
import dev.ubox.pocketenv.util.Snackable;
import dev.ubox.pocketenv.util.SnackbarMixin;

import android.annotation.SuppressLint;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.compose.material3.SnackbarHostState;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.PowerManager;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.provider.Settings;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** 设置页：软件源切换、工具安装、SSH 管理。安装在新终端会话里执行，进度和错误都直接可见。
 *
 *  <p>工具目录数据在 {@link Toolbox}，软件源模型在 {@link MirrorOption}；
 *  本类只负责检测与执行，页面由 Compose 渲染 {@link SettingsUiState}。
 */
public class SettingsActivity extends AppCompatActivity implements SettingsCallbacks, Snackable {
  public static final String EXTRA_NAME = "name";
  public static final String EXTRA_COMMAND = "command";
  public static final String EXTRA_RESET = "reset";

  /** 应用级瞬时反馈宿主：Compose 页面挂 SnackbarHost 收集，业务代码经 snacker 投递。 */
  public final SnackbarHostState snackbarHost = new SnackbarHostState();
  public final SnackbarMixin snacker = new SnackbarMixin();

  @Override
  public SnackbarMixin snackbar() {
    return snacker;
  }
  /** 打开设置页时定位到的分区 tab 索引（0 系统 / 1 环境 / 2 智能 / 3 关于）。 */
  public static final String EXTRA_TAB = "tab";
  /** 当前 tab 的保存键，用于配置变更或进程重建后恢复。 */
  private static final String STATE_TAB = "state_tab";

  /** Gen Image 连接器的配置存放于集中 prefs 文件。 */
  private static final String PREFS = "ubox";
  private static final String KEY_GEN_IMAGE_BASE = "gen_image_base_url";
  private static final String KEY_GEN_IMAGE_API_KEY = "gen_image_api_key";
  private static final String KEY_GEN_IMAGE_MODELS = "gen_image_models";
  /** MCP 连接器上次勾选的智能体集合，按连接器 id 分别保存。 */
  private static final String KEY_MCP_AGENTS_PREFIX = "mcp_agents_";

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

  public final SettingsUiState ui = new SettingsUiState();
  /** 系统文件选择器返回的备份文件。 */
  private final ActivityResultLauncher<Intent> backupLauncher =
      registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        if (result.getResultCode() != RESULT_OK) return;
        Intent data = result.getData();
        if (data != null && data.getData() != null) handleBackupPicked(data.getData());
      });

  /** 当前生效的各源原始值，供源选择弹窗标注 ✓。 */
  private String currentMirror = "", currentNpm = "", currentPypi = "", currentGo = "";
  private TerminalService service;
  private SshSection sshSection;
  /** 许可清单与正文数据源，供导航图里的许可列表/详情页使用。 */
  private LicenseSection licenseSection;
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
    EdgeToEdgeKt.enablePocketEdgeToEdge(this);
    super.onCreate(savedInstanceState);

    ui.setStatus(getString(R.string.settings_checking_status));
    ui.setKernel(getString(R.string.settings_reading));
    ui.setDistro(getString(R.string.settings_reading));
    ui.setMirror(getString(R.string.settings_reading));
    ui.setAppVersion(appVersion());
    ui.setContactEmail(AUTHOR_EMAIL);
    ui.setCopyright(getString(R.string.settings_copyright_text,
        Calendar.getInstance().get(Calendar.YEAR), AUTHOR_EMAIL));
    int tab = savedInstanceState != null && savedInstanceState.containsKey(STATE_TAB)
        ? savedInstanceState.getInt(STATE_TAB)
        : getIntent().getIntExtra(EXTRA_TAB, 0);
    ui.setTab(Math.max(0, Math.min(3, tab)));
    ui.setSkillPacks(
        SkillPacks.forLocale(getResources().getConfiguration().getLocales().get(0).getLanguage()));

    sshSection = new SshSection(this, ui);
    // 用 Application Context：LicenseSection 只读 assets/资源，且会被 ViewModel 长期持有，不能泄漏 Activity
    licenseSection = new LicenseSection(getApplicationContext());
    licenseSection.components(); // 提前解析许可清单，避免在 Compose 组合期读取 assets
    SettingsNavHostKt.showSettingsNav(this, ui, this, licenseSection, snackbarHost, snacker.flow());
    bindService(new Intent(this, TerminalService.class), connection, BIND_AUTO_CREATE);
  }

  @Override
  protected void onSaveInstanceState(Bundle outState) {
    super.onSaveInstanceState(outState);
    outState.putInt(STATE_TAB, ui.getTab());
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
  public void onBack() {
    finish();
  }

  @Override
  public void onSelectTab(int index) {
    ui.setTab(Math.max(0, Math.min(3, index)));
  }

  private void handleBackupPicked(Uri uri) {
    String name = displayName(uri);
    if (name != null && !isBackupFile(name)) {
      snacker.show(getString(R.string.settings_backup_pick_hint), true);
      return;
    }
    confirmRestore(uri, safeFileName(name));
  }

  // ---------------------------------------------------------------- 状态

  public void refreshStatus() {
    String statusScript = Toolbox.statusScript() + SkillPacks.statusScript();
    Async.run(this, "settings-status",
        () -> UbuntuProcess.runScript(this, statusScript, UbuntuProcess.timeoutMs(30)),
        output -> applyStatus(output),
        error -> ui.setStatus(getString(R.string.settings_status_check_failed, error.getMessage())));
  }

  /** 解析状态脚本输出并刷新 UI。 */
  private void applyStatus(String output) {
    Map<String, Boolean> result = new HashMap<>();
    Map<String, Boolean> skills = new HashMap<>();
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
      else if (key.startsWith("skill_"))
        skills.put(key.substring("skill_".length()), value.equals("1"));
      else result.put(key, value.equals("1"));
    }
    ui.setKernel(kernel.isEmpty() ? getString(R.string.settings_reading) : kernel);
    ui.setDistro(distro.isEmpty() ? getString(R.string.settings_reading) : distro);
    ui.setSkillInstalled(skills);
    applyStatus(result, mirror, npmRegistry, pypiMirror, goProxy, keys);
  }

  /** 按解析结果刷新各分区。包内可见，便于单独验证解析逻辑。 */
  public void applyStatus(Map<String, Boolean> result, String mirror, String npmRegistry,
      String pypiMirror, String goProxy, int keys) {
    Map<String, Boolean> installed = new HashMap<>();
    result.forEach((id, yes) -> {
      if (Boolean.TRUE.equals(yes)) installed.put(id, true);
    });
    ui.setInstalled(installed);
    currentMirror = mirror;
    currentNpm = npmRegistry;
    currentPypi = pypiMirror;
    currentGo = goProxy;
    ui.setMirror(describeMirror(mirror));
    sshSection.updateStatus(
        Boolean.TRUE.equals(result.get("sshd")), keys, Boolean.TRUE.equals(result.get("sshpw")));
    ui.setStatus("");
  }

  private static int parseInt(String value) {
    try {
      return Integer.parseInt(value.split("\\s+")[0]);
    } catch (NumberFormatException error) {
      return 0;
    }
  }

  private String describeMirror(String uri) {
    return MirrorOption.describe(this, Mirrors.APT, uri);
  }

  private boolean isInstalled(String id) {
    return Boolean.TRUE.equals(ui.getInstalled().get(id));
  }

  // ---------------------------------------------------------------- 软件源

  @Override
  public void onChooseMirror() {
    showMirrorMenu(R.string.settings_mirror_pick_apt, Mirrors.APT, currentMirror);
  }

  private void showMirrorMenu(int titleRes, MirrorOption[] options, String current) {
    List<String> items = new ArrayList<>();
    for (MirrorOption option : options) {
      String mark = option.isCurrent(current) ? "  ✓" : "";
      items.add(option.label(this) + mark + "\n" + option.detail);
    }
    ui.setDialog(new DialogState.Menu(getString(titleRes), items, this::dismissDialog,
        which -> {
          dismissDialog();
          applyMirror(options[which]);
        }));
  }

  private void applyMirror(MirrorOption option) {
    ui.setStatus(getString(R.string.settings_switching));
    Async.run(this, "settings-mirror-" + option.id,
        () -> UbuntuProcess.runScript(this, "ubox-" + option.script + " " + option.id,
            UbuntuProcess.timeoutMs(15)),
        () -> {
          snacker.show(getString(R.string.settings_mirror_switched, option.label(this)), true);
          refreshStatus();
        },
        error -> {
          snacker.show(getString(R.string.settings_mirror_switch_failed, error.getMessage()), true);
          refreshStatus();
        });
  }

  private void chooseNpmRegistry() {
    showMirrorMenu(R.string.settings_mirror_pick_npm, NPM_REGISTRIES, currentNpm);
  }

  private void choosePypiMirror() {
    showMirrorMenu(R.string.settings_mirror_pick_pypi, PYPI_MIRRORS, currentPypi);
  }

  private void chooseGoProxy() {
    showMirrorMenu(R.string.settings_mirror_pick_go, GO_PROXIES, currentGo);
  }

  // ---------------------------------------------------------------- 工具

  @Override
  public void onInstallTool(Toolbox.Tool tool) {
    if ("gen-image".equals(tool.id()) && !isInstalled(tool.id())) {
      installGenImage(tool);
      return;
    }
    runInTerminal(getString(R.string.settings_install_action, tool.title()),
        tool.installCommand());
  }

  @Override
  public void onReinstallTool(Toolbox.Tool tool) {
    runInTerminal(getString(R.string.settings_install_action, tool.title()),
        tool.installCommand());
  }

  @Override
  public void onUninstallTool(Toolbox.Tool tool) {
    confirmRemove(tool);
  }

  @Override
  public void onConfigureTool(String toolId) {
    if ("gen-image".equals(toolId)) {
      showGenImageConfig();
      return;
    }
    Toolbox.Tool tool = Toolbox.find(toolId);
    // MCP 连接器先选智能体，再按勾选注册；其余工具走各自的配置弹窗
    if (Toolbox.isConnector(toolId)) {
      configureMcp(tool);
      return;
    }
    switch (toolId) {
      case "git": showGitConfigDialog(); break;
      case "node": chooseNpmRegistry(); break;
      case "python": choosePypiMirror(); break;
      case "golang": chooseGoProxy(); break;
      case "mysql":
      case "postgres": showDbUserDialog(toolId); break;
      default: break;
    }
  }

  /** 让用户勾选要注册的智能体，确认后按勾选结果注册/移除。 */
  private void configureMcp(Toolbox.Tool tool) {
    if (tool == null) return;
    showMcpAgentPicker(tool, ids -> {
      String script = Toolbox.connectorConfigScript(tool.id(), new HashSet<>(ids));
      if (script == null) return;
      runConnectorConfigure("configure-" + tool.id(), script,
          ids.isEmpty() ? R.string.settings_mcp_removed : R.string.settings_mcp_configured,
          R.string.settings_mcp_config_failed, false);
    });
  }

  /**
   * 弹出智能体多选框：只列已安装的智能体，默认全选，并记住上次勾选。
   * 没有已安装智能体时直接提示，不执行脚本。
   */
  private void showMcpAgentPicker(Toolbox.Tool tool, Consumer<List<String>> onConfirm) {
    List<Toolbox.Tool> agents = new ArrayList<>();
    for (Toolbox.Tool agent : Toolbox.aiAgents())
      if (isInstalled(agent.id())) agents.add(agent);
    if (agents.isEmpty()) {
      snacker.show(getString(R.string.settings_mcp_no_agents), true);
      return;
    }
    String key = KEY_MCP_AGENTS_PREFIX + tool.id();
    Set<String> saved = prefs().getStringSet(key, null);
    List<DialogState.Choice> choices = new ArrayList<>();
    Set<Integer> selected = new LinkedHashSet<>();
    for (int i = 0; i < agents.size(); i++) {
      Toolbox.Tool agent = agents.get(i);
      choices.add(new DialogState.Choice(agent.id(), agent.title()));
      // 从未保存过时默认全选；保存过空集合表示用户主动全部取消
      if (saved == null || saved.contains(agent.id())) selected.add(i);
    }
    ui.setDialog(new DialogState.MultiSelect(
        getString(R.string.settings_mcp_agents_title, tool.title()),
        getString(R.string.settings_mcp_agents_message),
        choices, selected,
        getString(R.string.settings_mcp_agents_confirm),
        this::dismissDialog,
        ids -> {
          dismissDialog();
          saveMcpAgents(tool.id(), ids);
          onConfirm.accept(ids);
        }));
  }

  /** 保存连接器勾选的智能体，供下次配置沿用。 */
  public void saveMcpAgents(String toolId, List<String> ids) {
    prefs().edit()
        .putStringSet(KEY_MCP_AGENTS_PREFIX + toolId, new HashSet<>(ids))
        .apply();
  }

  /** Gen Image 需要先安装；安装成功后弹配置表单，保存时再写启动器并注册。 */
  private void installGenImage(Toolbox.Tool tool) {
    ui.setDialog(new DialogState.Output(
        getString(R.string.settings_gen_image_installing),
        getString(R.string.project_running), false, true, this::dismissDialog));
    Async.run(this, "install-gen-image",
        () -> UbuntuProcess.runScript(this, tool.installCommand(), UbuntuProcess.timeoutMs(600)),
        output -> {
          refreshStatus();
          showGenImageConfig();
        },
        error -> ui.setDialog(new DialogState.Output(
            getString(R.string.settings_gen_image_install_failed),
            error.getMessage() == null ? error.toString() : error.getMessage(),
            false, false, this::dismissDialog)));
  }

  /** 弹 Gen Image 配置表单，预填已保存的值。 */
  private void showGenImageConfig() {
    showGenImageConfig(
        prefs().getString(KEY_GEN_IMAGE_BASE, ""),
        prefs().getString(KEY_GEN_IMAGE_API_KEY, ""),
        prefs().getString(KEY_GEN_IMAGE_MODELS, ""),
        null,
        List.of());
  }

  /**
   * 弹配置表单。options 为已获取的模型列表，非空时模型框可下拉选择；
   * error 用于校验或拉取失败后原地回显。
   */
  private void showGenImageConfig(String base, String apiKey, String models, String error,
      List<String> options) {
    List<DialogState.FormAction> actions = List.of(new DialogState.FormAction(
        1, getString(R.string.settings_gen_image_fetch_models),
        values -> fetchGenImageModels(values, options)));
    ui.setDialog(new DialogState.Form(
        getString(R.string.settings_gen_image_config_title),
        getString(R.string.settings_gen_image_config_message),
        Arrays.asList(
            new DialogState.Field(getString(R.string.settings_gen_image_base_url_label), base),
            new DialogState.Field(getString(R.string.settings_gen_image_api_key_label), apiKey, true),
            new DialogState.Field(getString(R.string.settings_gen_image_models_label), models,
                false, false, options)),
        getString(R.string.settings_gen_image_save),
        error,
        this::dismissDialog,
        values -> onGenImageConfigSaved(values, options),
        actions));
  }

  /** 校验并保存表单；缺项时带错误重弹，不落盘。 */
  private void onGenImageConfigSaved(List<String> values, List<String> options) {
    GenImageConfig config = new GenImageConfig(values.get(0), values.get(1), values.get(2));
    if (!config.isComplete()) {
      showGenImageConfig(values.get(0), values.get(1), values.get(2),
          getString(R.string.settings_gen_image_incomplete), options);
      return;
    }
    prefs().edit()
        .putString(KEY_GEN_IMAGE_BASE, config.baseUrl())
        .putString(KEY_GEN_IMAGE_API_KEY, config.apiKey())
        .putString(KEY_GEN_IMAGE_MODELS, config.models())
        .apply();
    dismissDialog();
    applyGenImageConfig(config);
  }

  /**
   * 从服务的 /v1/models 拉取模型列表。请求在 guest 内用 Node 发出，与服务运行环境一致；
   * 成功后回填表单，模型框为空时自动填入第一个模型。
   */
  private void fetchGenImageModels(List<String> values, List<String> options) {
    String base = values.get(0);
    String apiKey = values.get(1);
    String models = values.get(2);
    if (base.isBlank() || apiKey.isBlank()) {
      showGenImageConfig(base, apiKey, models,
          getString(R.string.settings_gen_image_missing_credentials), options);
      return;
    }
    ui.setDialog(new DialogState.Output(
        getString(R.string.settings_gen_image_fetching_models),
        getString(R.string.project_running), false, true, this::dismissDialog));
    Async.run(this, "gen-image-models",
        () -> UbuntuProcess.runScript(this, GenImageModels.listScript(base, apiKey),
            UbuntuProcess.timeoutMs(30)),
        output -> {
          List<String> fetched = GenImageModels.parse(output);
          if (fetched.isEmpty()) {
            showGenImageConfig(base, apiKey, models,
                getString(R.string.settings_gen_image_models_empty), options);
            return;
          }
          String selected = models.isBlank() ? fetched.get(0) : models;
          showGenImageConfig(base, apiKey, selected, null, fetched);
          snacker.show(getResources().getQuantityString(
              R.plurals.settings_gen_image_models_fetched, fetched.size(), fetched.size()), false);
        },
        error -> {
          String detail = error.getMessage() == null ? error.toString() : error.getMessage();
          showGenImageConfig(base, apiKey, models,
              getString(R.string.settings_gen_image_models_failed, detail), options);
        });
  }

  /** 写启动器脚本并按勾选注册到智能体；完成后刷新状态。 */
  private void applyGenImageConfig(GenImageConfig config) {
    Toolbox.Tool tool = Toolbox.find("gen-image");
    if (tool == null) return;
    showMcpAgentPicker(tool, ids ->
        runConnectorConfigure("configure-gen-image",
            Toolbox.genImageConfigureScript(config, new HashSet<>(ids)),
            ids.isEmpty() ? R.string.settings_mcp_removed : R.string.settings_gen_image_configured,
            R.string.settings_gen_image_config_failed, true));
  }

  /** 统一的连接器配置执行：忙态、无智能体提示、成功/失败反馈。 */
  private void runConnectorConfigure(String task, String script, int configuredRes, int failedRes,
      boolean refresh) {
    ui.setStatus(getString(R.string.settings_mcp_configuring));
    Async.run(this, task,
        () -> UbuntuProcess.runScript(this, script, UbuntuProcess.timeoutMs(120)),
        output -> {
          ui.setStatus("");
          // 脚本未发现任何智能体时输出标记，避免把“无需配置”提示成“配置成功”
          boolean noAgents = output != null && output.contains("mcp_no_agents=1");
          snacker.show(getString(noAgents ? R.string.settings_mcp_no_agents : configuredRes), true);
          if (refresh) refreshStatus();
        },
        error -> {
          ui.setStatus("");
          String detail = error.getMessage() == null ? error.toString() : error.getMessage();
          snacker.show(getString(failedRes, detail), true);
        });
  }

  private SharedPreferences prefs() {
    return getSharedPreferences(PREFS, MODE_PRIVATE);
  }

  @Override
  public void onSkillInstall(String packId, String title) {
    runInTerminal(
        getString(R.string.settings_install_action, title), SkillPacks.installCommand(packId));
  }

  @Override
  public void onSkillUninstall(String packId, String title) {
    ui.setDialog(new DialogState.Confirm(
        getString(R.string.settings_uninstall_title, title),
        getString(R.string.settings_skill_uninstall_message),
        getString(R.string.settings_uninstall), true,
        getString(R.string.dialog_cancel), this::dismissDialog,
        () -> {
          dismissDialog();
          runInTerminal(getString(R.string.settings_uninstall) + " " + title,
              SkillPacks.uninstallCommand(packId));
        }));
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
    ui.setDialog(new DialogState.Form(
        getString(R.string.settings_git_config_title),
        getString(R.string.settings_git_config_message),
        Arrays.asList(
            new DialogState.Field(getString(R.string.settings_git_config_name_label), name),
            new DialogState.Field(getString(R.string.settings_git_config_email_label), email),
            new DialogState.Field(getString(R.string.settings_git_config_branch_label),
                branch.isEmpty() ? "main" : branch)),
        getString(R.string.settings_git_config_save),
        null,
        this::dismissDialog,
        values -> {
          dismissDialog();
          saveGitConfig(values.get(0).trim(), values.get(1).trim(), values.get(2).trim());
        }));
  }

  /**
   * 点击 MySQL / PostgreSQL 行的「配置」：弹窗设置默认用户名与密码（凭据落到 Ubuntu 侧数据库）。
   *
   * @param toolId {@code mysql} 或 {@code postgres}
   */
  private void showDbUserDialog(String toolId) {
    ui.setDialog(new DialogState.Form(
        getString(R.string.settings_db_config_title, dbLabel(toolId)),
        getString(R.string.settings_db_config_message),
        Arrays.asList(
            new DialogState.Field(getString(R.string.settings_db_config_user_label), ""),
            new DialogState.Field(getString(R.string.settings_db_config_password_label), "", true)),
        getString(R.string.settings_db_config_save),
        null,
        this::dismissDialog,
        values -> {
          dismissDialog();
          String user = values.get(0).trim();
          String password = values.get(1);
          if (user.isEmpty() || password.isEmpty()) {
            snacker.show(getString(R.string.settings_db_config_required));
            return;
          }
          saveDbUser(toolId, user, password);
        }));
  }

  /** 数据库工具 id → 展示用名称，供弹窗标题与 Snackbar 共用，避免映射写两遍。 */
  private static String dbLabel(String toolId) {
    return toolId.equals("mysql") ? "MySQL" : "PostgreSQL";
  }

  /** 后台执行建用户/改密脚本，结果 Snackbar 提示（脚本经 proot 以 root 运行，无需已知口令）。 */
  private void saveDbUser(String toolId, String user, String password) {
    String script = Toolbox.dbUserScript(toolId, user, password);
    String label = dbLabel(toolId);
    Async.run(this, "db-user-" + toolId,
        () -> UbuntuProcess.runScript(this, script, UbuntuProcess.timeoutMs(30)),
        ignored -> snacker.show(getString(R.string.settings_db_config_saved, label), true),
        error -> snacker.show(getString(R.string.settings_db_config_failed, label, error.getMessage()), true));
  }

  private void saveGitConfig(String name, String email, String branch) {
    String script = GitOps.configWriteScript(name, email, branch);
    if (script.isEmpty()) return;
    Async.run(this, "git-config-write",
        () -> UbuntuProcess.runScript(this, script, UbuntuProcess.timeoutMs(15)),
        ignored -> snacker.show(getString(R.string.settings_git_config_saved)),
        error -> snacker.show(getString(R.string.settings_git_config_failed, error.getMessage()), true));
  }

  private void confirmRemove(Toolbox.Tool tool) {
    String purge = tool.dataPurgeCommand();
    String title = getString(R.string.settings_uninstall_title, tool.title());
    if (purge == null) {
      // 无用户数据的工具，直接确认卸载
      String message = tool.kind() == Toolbox.Kind.APT
          ? getString(R.string.settings_uninstall_apt_message, String.join(" ", tool.packages()))
          : getString(R.string.settings_uninstall_local_message);
      ui.setDialog(new DialogState.Confirm(
          title, message, getString(R.string.settings_uninstall), true,
          getString(R.string.dialog_cancel), this::dismissDialog,
          () -> {
            dismissDialog();
            uninstall(tool, title, tool.removeCommand());
          }));
      return;
    }
    // 有用户数据（编译/项目缓存等）的开发环境：先问是否一并清理
    ui.setDialog(new DialogState.Menu(
        title,
        Arrays.asList(getString(R.string.settings_keep_data), getString(R.string.settings_discard_data)),
        this::dismissDialog,
        which -> {
          dismissDialog();
          if (which == 0) {
            uninstall(tool, title, tool.removeCommand());
          } else {
            uninstall(tool, getString(R.string.settings_uninstall_with_data, tool.title()),
                tool.removeCommand() + " && " + purge);
          }
        },
        getString(R.string.settings_uninstall_data_message)));
  }

  /** 卸载 Gen Image 时同步清除应用内配置，避免密钥与失效配置残留。 */
  private void uninstall(Toolbox.Tool tool, String title, String command) {
    if ("gen-image".equals(tool.id())) {
      prefs().edit()
          .remove(KEY_GEN_IMAGE_BASE)
          .remove(KEY_GEN_IMAGE_API_KEY)
          .remove(KEY_GEN_IMAGE_MODELS)
          .apply();
    }
    runInTerminal(title, command);
  }

  /** 交给 TerminalActivity 在新会话中执行，便于看到实时输出。 */
  public void runInTerminal(String name, String command) {
    dismissDialog();
    setResult(RESULT_OK, new Intent().putExtra(EXTRA_NAME, name).putExtra(EXTRA_COMMAND, command));
    finish();
  }

  // ---------------------------------------------------------------- SSH

  @Override public void onSshToggle() { sshSection.toggle(); }
  @Override public void onSshCopy() { sshSection.copyCommand(); }
  @Override public void onSshAddKey() { sshSection.addPublicKey(); }
  @Override public void onSshSetPassword() { sshSection.setRootPassword(); }
  @Override public void onSshLog() { sshSection.showLog(); }

  // ---------------------------------------------------------------- 权限与数据

  @Override public void onBattery() { requestIgnoreBatteryOptimizations(); }
  @Override public void onStorage() { requestAllFilesAccess(); }
  @Override public void onUbuntu() { toggleUbuntuAccess(); }
  @Override public void onBackup() {
    ui.setDialog(new DialogState.Confirm(
        getString(R.string.settings_backup_title),
        getString(R.string.settings_backup_confirm_message),
        getString(R.string.settings_backup_confirm_label),
        false,
        getString(R.string.dialog_cancel),
        this::dismissDialog,
        () -> runInTerminal(getString(R.string.settings_backup_action), "ubox-backup")));
  }
  @Override public void onRestore() { pickBackup(); }
  @Override public void onReset() { confirmReset(); }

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
    backupLauncher.launch(intent);
  }

  private void confirmRestore(Uri uri, String name) {
    ui.setDialog(new DialogState.Confirm(
        getString(R.string.settings_restore_title),
        getString(R.string.settings_restore_message, name),
        getString(R.string.settings_restore_confirm),
        false,
        getString(R.string.dialog_cancel),
        this::dismissDialog,
        () -> {
          dismissDialog();
          copyAndRestore(uri, name);
        }));
  }

  private void copyAndRestore(Uri uri, String name) {
    File external = getExternalFilesDir(null);
    if (external == null) {
      snacker.show(getString(R.string.settings_restore_no_storage), true);
      return;
    }
    File dir = new File(external, "restore");
    if (!dir.isDirectory() && !dir.mkdirs()) {
      snacker.show(getString(R.string.settings_restore_mktmp_failed, dir), true);
      return;
    }
    File archive = new File(dir, name);
    File partial = new File(dir, name + ".part");
    ui.setDialog(new DialogState.Output(
        getString(R.string.settings_restore_preparing),
        getString(R.string.settings_restore_copying) + "\n\n"
            + getString(R.string.settings_restore_copy_hint),
        false, true, () -> {}));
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
          dismissDialog();
          stopSshThenRestore(archive);
        },
        error -> {
          dismissDialog();
          partial.delete();
          snacker.show(getString(R.string.settings_restore_copy_failed, error.getMessage()), true);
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
  public static boolean isBackupFile(String name) {
    String lower = name.toLowerCase(Locale.ROOT);
    return lower.endsWith(".tar.gz") || lower.endsWith(".tgz");
  }

  /** 去掉路径分隔符，避免 SAF 返回的文件名把文件写到目标目录之外。 */
  public static String safeFileName(String name) {
    if (name == null) return "restore.tar.gz";
    name = name.replace('/', '_').replace('\\', '_').trim();
    return name.isEmpty() || name.equals(".") || name.equals("..") ? "restore.tar.gz" : name;
  }

  /** 返回设置页时刷新授权与电池优化状态（从系统页返回后同步开关真实状态）。 */
  private void updatePermissionUi() {
    // 内联 SDK_INT 判断而非走 AndroidCompat，便于 lint 流分析识别 API 30 守卫
    ui.setStorage(Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager());
    ui.setBattery(ignoringBatteryOptimizations());
    // 纯软件控制：开关真实状态就是 prefs 标志值，直接回读同步
    ui.setUbuntu(SafAccess.granted(this));
  }

  /** 切换「授权访问 Ubuntu」：写 prefs 标志，provider 即时生效，回读同步开关。 */
  private void toggleUbuntuAccess() {
    boolean granted = !SafAccess.granted(this);
    SafAccess.setGranted(this, granted);
    ui.setUbuntu(granted);
  }

  private boolean ignoringBatteryOptimizations() {
    PowerManager power = (PowerManager) getSystemService(android.content.Context.POWER_SERVICE);
    return power != null && power.isIgnoringBatteryOptimizations(getPackageName());
  }

  /** 授权/撤销「所有文件访问」：系统无编程撤销接口，统一跳系统页由用户开/关，返回后 onResume 同步。 */
  private void requestAllFilesAccess() {
    if (Build.VERSION.SDK_INT < 30) {
      snacker.show(getString(R.string.settings_storage_not_needed));
      // 系统无此权限概念，开关复位为关
      ui.setStorage(false);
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
    ui.setDialog(new DialogState.Confirm(
        getString(R.string.settings_row_reset),
        getString(R.string.settings_reset_message),
        getString(R.string.settings_reset_positive),
        true,
        getString(R.string.dialog_cancel),
        this::dismissDialog,
        () -> {
          dismissDialog();
          confirmResetAgain();
        }));
  }

  /** 重置不可恢复，再确认一次。 */
  private void confirmResetAgain() {
    ui.setDialog(new DialogState.Confirm(
        getString(R.string.settings_reset_risk_title),
        getString(R.string.settings_reset_risk_message),
        getString(R.string.settings_reset_confirm),
        true,
        getString(R.string.dialog_cancel),
        this::dismissDialog,
        () -> {
          dismissDialog();
          setResult(RESULT_OK, new Intent().putExtra(EXTRA_RESET, true));
          finish();
        }));
  }

  /** 锁屏后 Doze 会挂起网络，提示把应用加入电池优化白名单，否则仅靠唤醒锁仍可能断连。 */
  public boolean maybeWarnBatteryOptimization() {
    if (isFinishing() || ignoringBatteryOptimizations()) return false;
    ui.setDialog(new DialogState.Confirm(
        getString(R.string.settings_battery_warn_title),
        getString(R.string.settings_battery_warn_message),
        getString(R.string.settings_battery_warn_go),
        false,
        getString(R.string.settings_battery_warn_later),
        this::dismissDialog,
        () -> {
          dismissDialog();
          requestIgnoreBatteryOptimizations();
        }));
    return true;
  }

  // ---------------------------------------------------------------- 关于

  @Override public void onSourceRepo() {
    showPlatformPicker(R.string.settings_pick_source_repo, R.string.settings_open,
        GITEE_URL, GITHUB_URL);
  }

  @Override public void onFeedback() {
    showPlatformPicker(R.string.settings_pick_feedback_platform, R.string.settings_open,
        FEEDBACK_URL_GITEE, FEEDBACK_URL_GITHUB);
  }

  @Override public void onCheckUpdate() {
    showPlatformPicker(R.string.settings_pick_update_source, R.string.settings_check_update,
        META_URL_GITEE, META_URL_GITHUB);
  }

  @Override public void onContact() { openUrl("mailto:" + AUTHOR_EMAIL); }

  /** 版本名称 + 内部版本号，来自 Gradle 打包时注入的 BuildConfig 常量。 */
  private String appVersion() {
    return getString(R.string.settings_version_with_code,
        BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE);
  }

  /** 平台二选一弹窗：更新检查选中后拉元数据，其余直接打开对应地址。 */
  private void showPlatformPicker(int titleRes, int confirmRes, String gitee, String github) {
    String[] labels = platformLabels();
    ui.setDialog(new DialogState.Choose(
        getString(titleRes),
        Arrays.asList(labels),
        0,
        getString(confirmRes),
        this::dismissDialog,
        which -> {
          dismissDialog();
          if (titleRes == R.string.settings_pick_update_source) {
            checkUpdate(which == 1 ? META_URL_GITHUB : META_URL_GITEE,
                which == 1 ? UpdateSource.GITHUB : UpdateSource.GITEE);
          } else {
            openUrl(which == 1 ? github : gitee);
          }
        }));
  }

  /** 更新源枚举，决定有新版本时跳转哪个平台的发布页。 */
  private enum UpdateSource { GITEE, GITHUB }

  /** 「GitEE（推荐）/ GitHub」二选一弹窗共用的候选标签。 */
  private String[] platformLabels() {
    return new String[] {getString(R.string.platform_gitee), getString(R.string.platform_github)};
  }

  /** 后台拉取版本元数据并解析，有新版本时弹窗提示。 */
  private void checkUpdate(String metaUrl, UpdateSource source) {
    ui.setStatus(getString(R.string.settings_checking_update));
    Async.run(this, "check-update",
        () -> fetchText(metaUrl),
        json -> {
          ui.setStatus("");
          try {
            UpdateMeta meta = parseUpdateMeta(json);
            if (!meta.isNewer(BuildConfig.VERSION_CODE)) {
              snacker.show(getString(R.string.settings_already_latest,
                  BuildConfig.VERSION_NAME));
              return;
            }
            showUpdateDialog(meta, source);
          } catch (Exception error) {
            snacker.show(getString(R.string.settings_parse_update_failed,
                error.getMessage()), true);
          }
        },
        error -> {
          ui.setStatus("");
          snacker.show(getString(R.string.settings_check_update_failed,
              error.getMessage()), true);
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
    ui.setDialog(new DialogState.Confirm(
        getString(R.string.settings_new_version_title, meta.versionName()),
        notes + "\n\n" + getString(R.string.settings_current_version, BuildConfig.VERSION_NAME)
            + "\n" + getString(R.string.settings_latest_version, meta.versionName()),
        getString(R.string.settings_update_now),
        false,
        getString(R.string.settings_update_later),
        this::dismissDialog,
        () -> {
          dismissDialog();
          openUrl(url);
        }));
  }

  private void openUrl(String url) {
    try {
      startActivity(new Intent(Intent.ACTION_VIEW).setData(Uri.parse(url)));
    } catch (Exception error) {
      snacker.show(getString(R.string.settings_open_link_failed, url), true);
    }
  }

  private void dismissDialog() {
    ui.setDialog(null);
  }
}
