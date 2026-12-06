package dev.ubox.pocketenv.activity;

import dev.ubox.pocketenv.R;
import dev.ubox.pocketenv.model.GitOps;
import dev.ubox.pocketenv.model.Projects;
import dev.ubox.pocketenv.model.Templates;
import dev.ubox.pocketenv.model.Toolbox;
import dev.ubox.pocketenv.runtime.Rootfs;
import dev.ubox.pocketenv.runtime.RootfsDownloader;
import dev.ubox.pocketenv.runtime.TemplateImport;
import dev.ubox.pocketenv.runtime.TerminalService;
import dev.ubox.pocketenv.runtime.UbuntuProcess;
import dev.ubox.pocketenv.ui.ConsentSection;
import dev.ubox.pocketenv.ui.EdgeToEdgeKt;
import dev.ubox.pocketenv.ui.OnboardingFlow;
import dev.ubox.pocketenv.ui.compose.components.DialogState;
import dev.ubox.pocketenv.ui.compose.project.AgentLoadState;
import dev.ubox.pocketenv.ui.compose.project.InstallCallbacks;
import dev.ubox.pocketenv.ui.compose.project.InstallPhase;
import dev.ubox.pocketenv.ui.compose.project.InstallUiState;
import dev.ubox.pocketenv.ui.compose.project.ProjectComposeHostKt;
import dev.ubox.pocketenv.ui.compose.project.ProjectHubCallbacks;
import dev.ubox.pocketenv.ui.compose.project.ProjectUiState;
import dev.ubox.pocketenv.util.AppExit;
import dev.ubox.pocketenv.util.Async;
import dev.ubox.pocketenv.util.Shell;
import dev.ubox.pocketenv.util.Snackable;
import dev.ubox.pocketenv.util.SnackbarMixin;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.compose.material3.SnackbarHostState;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.splashscreen.SplashScreen;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 项目启动页（launcher 入口）：品牌闪屏后按 rootfs 是否就绪分两态。
 *
 * <p><b>未安装</b>（首次使用或重置后）：走「源选择 → 下载 → 解压 → 权限设置 → 设置 APT 源 →
 * 安装常用工具 → 安装 OpenCode」宿主流程，完成后进本页项目视图；初始化中断后再次启动会从
 * 权限步骤续跑。
 *
 * <p><b>已安装</b>：展示项目启动台——顶部设置工作区路径（默认 {@code ~/work/}，可改、持久化），
 * 下方列出该工作区下的子目录作为项目并自动识别类型；点某个项目弹出「使用 X 打开」菜单，
 * 列出已安装的 AI Agent（复用 {@link Toolbox} 状态检测），选中即在项目目录里拉起对应 agent 的终端会话。
 * 右上角菜单可直接打开终端、进 {@link SettingsActivity} 或复用终端页流程退出应用。
 */
public class ProjectActivity extends AppCompatActivity
    implements ProjectHubCallbacks, InstallCallbacks, Snackable {
  private static final String TAG = "PocketEnv";
  /** 工作区路径持久化（默认 ~/work/）。 */
  private static final String PREF = "project";
  private static final String KEY_WORKSPACE = "workspace";

  /** 应用级瞬时反馈宿主：Compose 页面挂 SnackbarHost 收集，业务代码经 snacker 投递。 */
  public final SnackbarHostState snackbarHost = new SnackbarHostState();
  public final SnackbarMixin snacker = new SnackbarMixin();

  @Override
  public SnackbarMixin snackbar() {
    return snacker;
  }

  // —— 首次安装流程（Compose）——
  public final InstallUiState installUi = new InstallUiState();
  /** 首次安装/初始化向导：承载源选择、下载进度、权限、APT、工具、OpenCode 等流程逻辑。 */
  private final OnboardingFlow onboarding =
      new OnboardingFlow(this, installUi, this::showHub, this::install);
  /** rootfs 目录布局与安装状态；整个 Activity 复用同一份，避免重复 new。 */
  private Rootfs rootfs;

  /** 延迟到 onCreate 之后创建：字段初始化阶段 Activity 尚未绑定 Context。 */
  public Rootfs rootfs() {
    if (rootfs == null) rootfs = new Rootfs(this);
    return rootfs;
  }

  /** 下载速度估算状态：上一次进度回调的字节数与时间。 */
  private long lastDone;
  private long lastTimeMs;
  private long lastSpeed;

  // —— 项目启动台状态（Compose）——
  public String workspace;                         // 用户可见的工作区路径（未解析，如 ~/work/）
  public final ProjectUiState ui = new ProjectUiState();
  public final List<Projects.Project> projects = new ArrayList<>();
  /** 已安装的 AI Agent（id → 工具），用于「使用 X 打开」菜单。 */
  public final Map<String, Toolbox.Tool> installedAgents = new HashMap<>();
  /** 最近一次用户通过菜单打开的 Agent id，用于"继续上次会话"。 */
  private String lastUsedAgentId;
  /** AI Agent 检测进度：区分「检测中 / 完成 / 失败」，避免把未加载完误报成「未安装」。 */
  public AgentLoadState agentLoadState = AgentLoadState.LOADING;
  /** 最近一次 agent 检测失败的错误消息，用于失败提示展示。 */
  private String lastAgentError;
  /** 是否已进入项目启动台：安装流程未挂 toolbar，不应填充右上角菜单。 */
  private boolean hubReady;
  /** 首次 onResume 由 showHub 完成首扫，跳过以免重复扫描；后续返回时刷新列表。 */
  private boolean firstResume = true;
  /** 引导安装弹窗的当前引用：装完或取消后据此关闭，避免返回项目台时残留。 */
  private DialogState gitMissingDialog;
  /** 设置页回传安装/卸载命令或重置请求。 */
  private final ActivityResultLauncher<Intent> settingsLauncher =
      registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        if (result.getResultCode() != RESULT_OK) return;
        Intent data = result.getData();
        if (data != null) handleSettingsResult(data);
      });

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    SplashScreen.installSplashScreen(this);
    EdgeToEdgeKt.enablePocketEdgeToEdge(this);
    super.onCreate(savedInstanceState);
    if (rootfs().isInstalled()) {
      if (rootfs().isSetupPending()) onboarding.showSetup();
      else showHub();
    } else {
      onboarding.showInstall();
    }
    if (ConsentSection.needsConsent(this)) showConsent();
  }

  /** 首次启动同意弹窗：未同意时弹出，同意后不再弹；「暂不使用」为用户主动退出。 */
  private void showConsent() {
    List<DialogState.ConsentItem> items = List.of(
        new DialogState.ConsentItem("privacy", getString(R.string.consent_item_privacy),
            ConsentSection.privacyBody(this)),
        new DialogState.ConsentItem("agreement", getString(R.string.consent_item_agreement),
            ConsentSection.agreementBody(this)));
    // 首启在 install 流程用 installUi；rootfs 已装（升级场景）用项目台的 ui
    boolean hub = rootfs().isInstalled() && !rootfs().isSetupPending();
    DialogState.Consent consent = new DialogState.Consent(
        getString(R.string.consent_title), getString(R.string.consent_message), items,
        getString(R.string.consent_agree), getString(R.string.consent_decline),
        // 暂不使用：结束首启页即退出应用；不强制退出（拒绝动作本身不退出）
        this::finish,
        ids -> {
          ConsentSection.setConsentGranted(this, true);
          if (hub) ui.setDialog(null); else installUi.setDialog(null);
        });
    if (hub) ui.setDialog(consent); else installUi.setDialog(consent);
  }

  /** 回到项目台时异步重扫工作区并重测 git；首次由 showHub 完成首扫，避免重复。 */
  @Override
  protected void onResume() {
    super.onResume();
    // 从系统权限页返回后同步真实状态
    if (installUi.getPhase() == InstallPhase.PERMISSIONS) onboarding.refreshPermissions();
    if (firstResume) firstResume = false;
    else if (hubReady) {
      refreshProjects();
      refreshGit(false);
      refreshSshState();
    }
  }

  // ================================================================ 项目启动台

  // ================================================================ 顶栏菜单回调（Compose）

  @Override
  public void onEditWorkspace() {
    editWorkspace();
  }

  @Override
  public void onCloneProject() {
    showCloneDialog();
  }

  @Override
  public void onNewProject() {
    showNewProjectMenu();
  }

  @Override
  public void onProjectClick(Projects.Project project) {
    // 点击直接进入"继续上次会话"模式
    String dir = Projects.resolveWorkspace(workspace) + "/" + project.name();
    if (lastUsedAgentId != null && installedAgents.containsKey(lastUsedAgentId)) {
      Toolbox.Tool agent = installedAgents.get(lastUsedAgentId);
      enterTerminal(project.name() + " · " + agent.title(),
          "cd " + Shell.quote(dir) + " && " + agent.launchCommand());
      return;
    }
    if (!installedAgents.isEmpty()) {
      Toolbox.Tool agent = installedAgents.values().iterator().next();
      enterTerminal(project.name() + " · " + agent.title(),
          "cd " + Shell.quote(dir) + " && " + agent.launchCommand());
      return;
    }
    enterTerminal(project.name(), "cd " + Shell.quote(dir));
  }

  @Override
  public void onProjectLongClick(Projects.Project project) {
    showOpenWith(project);
  }

  public void onProjectRun(Projects.Project project) {
    if (Projects.isViteType(project.type())) {
      runViteDev(project);
      return;
    }
    buildAndInstallApk(project);
  }

  /** Vite 项目：在终端启动开发服务器；按 lock 冻结依赖（有 package-lock.json 用 npm ci）。 */
  private void runViteDev(Projects.Project project) {
    String dir = Projects.resolveWorkspace(workspace) + "/" + project.name();
    String script =
        "cd " + Shell.quote(dir) + "\n"
        + viteDepsScript() + "\n"
        + "npm run dev";
    enterTerminal(project.name(), script);
  }

  /** Vite 依赖安装段：有 lock 文件用 npm ci 冻结依赖，否则回退 npm install。抽成纯函数便于单测。 */
  public static String viteDepsScript() {
    return "if [ -f package-lock.json ]; then\n"
        + "  echo '检测到 package-lock.json，按 lock 冻结依赖…'\n"
        + "  npm ci --loglevel info || { echo 'npm ci 失败'; exit 1; }\n"
        + "else\n"
        + "  npm install --loglevel info || { echo 'npm install 失败'; exit 1; }\n"
        + "fi";
  }

  /** Android 项目：在 guest 里构建 APK，成功后拷到 /sdcard/Download/ 再由宿主安装。 */
  private void buildAndInstallApk(Projects.Project project) {
    String dir = Projects.resolveWorkspace(workspace) + "/" + project.name();
    String script =
        "cd " + Shell.quote(dir) + "\n"
        + "source /etc/profile.d/ubox-android-sdk.sh 2>/dev/null\n"
        + "./gradlew assembleDebug -q &&\n"
        + "APK=\"$(find . -path '*/build/outputs/apk/debug/*.apk' | head -1)\"\n"
        + "[ -n \"$APK\" ] || { echo '构建失败：未找到 APK'; exit 1; }\n"
        + "cp \"$APK\" /sdcard/Download/ && echo '已拷贝到 /sdcard/Download/' &&\n"
        + "basename \"$APK\"";
    runWithOutputDialog(
        getString(R.string.project_action_build_started, project.name()),
        () -> UbuntuProcess.runScript(this, script, UbuntuProcess.timeoutMs(600)),
        () -> {
          installLatestApk();
          refreshProjects();
        });
  }

  /** 安装 /sdcard/Download/ 里最新的 APK；找不到则 Snackbar 提示。 */
  private void installLatestApk() {
    try {
      File downloadDir = new File("/storage/emulated/0/Download");
      File[] apks = downloadDir.listFiles((d, name) -> name.endsWith(".apk"));
      if (apks == null || apks.length == 0) {
        snacker.show(getString(R.string.project_install_apk_not_found));
        return;
      }
      File latest = apks[0];
      for (File f : apks) if (f.lastModified() > latest.lastModified()) latest = f;
      installApk(latest);
    } catch (Exception e) {
      snacker.show(getString(R.string.project_install_apk_failed) + "\n" + e.getMessage(), true);
    }
  }

  /** 通过 FileProvider 触发系统 APK 安装。 */
  private void installApk(File apk) {
    try {
      Intent intent = new Intent(Intent.ACTION_VIEW);
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      android.net.Uri uri = androidx.core.content.FileProvider.getUriForFile(
          this, getPackageName() + ".fileprovider", apk);
      intent.setDataAndType(uri, "application/vnd.android.package-archive");
      startActivity(intent);
    } catch (Exception e) {
      snacker.show(getString(R.string.project_install_apk_failed));
    }
  }

  @Override
  public void onOpenTerminal() {
    enterTerminal(null, null);
  }

  @Override
  public void onOpenSettings() {
    settingsLauncher.launch(new Intent(this, SettingsActivity.class));
  }

  @Override
  public void onRestartEnvironment() {
    TerminalService service = TerminalService.instance();
    if (service == null) {
      snacker.show(getString(R.string.project_restart_unavailable));
      return;
    }
    ui.setDialog(new DialogState.Confirm(
        getString(R.string.terminal_restart_title),
        getString(R.string.terminal_restart_message),
        getString(R.string.terminal_restart),
        true,
        getString(R.string.dialog_cancel),
        this::closeDialog,
        () -> {
          closeDialog();
          restartService(service);
        }));
  }

  /** 重启运行环境：结束全部会话与 SSH，服务保持运行；下次进终端自动新建会话。 */
  private void restartService(TerminalService service) {
    service.restart();
    snacker.show(getString(R.string.project_restart_done));
  }

  @Override
  public void onExit() {
    ui.setDialog(AppExit.confirmState(this, this::closeDialog, null));
  }

  private void closeDialog() {
    ui.setDialog(null);
  }

  /**
   * 设置页的安装/卸载命令与重置请求都通过 result 回传；从项目页进入时由这里接手，
   * 否则设置页只会 finish，命令或重置意图被丢弃。
   */
  private void handleSettingsResult(Intent data) {
    if (data.getBooleanExtra(SettingsActivity.EXTRA_RESET, false)) {
      resetEnvironment();
      return;
    }
    String name = data.getStringExtra(SettingsActivity.EXTRA_NAME);
    String command = data.getStringExtra(SettingsActivity.EXTRA_COMMAND);
    if (command != null) enterTerminal(name, command);
  }

  /**
   * 重置环境：停掉可能仍在运行的服务与会话，删除 rootfs 后重建页面，
   * 让 onCreate 按「未安装」走源选择 → 下载 → 安装的首次流程。
   */
  public void resetEnvironment() {
    TerminalService service = TerminalService.instance();
    if (service != null) {
      service.setOnExit(null); // 退出服务时不要触发终端页的 finishAndRemoveTask
      service.exit();
    }
    Async.run(this, "rootfs-reset",
        () -> {
          rootfs().delete();
          return null;
        },
        ignored -> recreate(),
        error -> snacker.show(getString(R.string.terminal_delete_failed, error.getMessage()), true));
  }

  /** rootfs 已就绪：挂载 Compose 项目台。 */
  private void showHub() {
    hubReady = true;
    workspace = prefs().getString(KEY_WORKSPACE, Projects.DEFAULT_WORKSPACE);
    ui.setWorkspace(workspace);

    ProjectComposeHostKt.showProjectHubCompose(this, ui, this, snackbarHost, snacker.flow());
    // 返回键等同右上角「退出」：只在项目台拦截，安装流程保持默认返回
    getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
      @Override
      public void handleOnBackPressed() {
        ui.setDialog(AppExit.confirmState(ProjectActivity.this, ProjectActivity.this::closeDialog,
            null));
      }
    });
    refreshAgents();
    refreshProjects();
    refreshGit(true);
    refreshSshState();
  }

  private void showCloneDialog() {
    ui.setDialog(new DialogState.Input(
        getString(R.string.project_clone),
        getString(R.string.project_clone_hint),
        "",
        getString(R.string.project_clone_confirm),
        null,
        this::closeDialog,
        url -> {
          String trimmed = url.trim();
          if (trimmed.isEmpty()) return;
          closeDialog();
          cloneProject(trimmed);
        },
        getString(R.string.project_clone_label)));
  }

  /** 在 guest 工作区下 git clone 仓库为项目，完成后刷新列表。 */
  private void cloneProject(String url) {
    String dir = Projects.resolveWorkspace(workspace);
    ensureGit(() -> runWithOutputDialog(getString(R.string.project_clone_started),
        () -> UbuntuProcess.runScript(this, "cd " + Shell.quote(dir) + " && git clone " + Shell.quote(url),
            UbuntuProcess.timeoutMs(120)),
        this::refreshProjects));
  }

  private void showNewProjectMenu() {
    List<String> templates = List.of(
        getString(R.string.project_template_vue),
        getString(R.string.project_template_springboot),
        getString(R.string.project_template_uniappx),
        getString(R.string.project_template_goframe),
        getString(R.string.project_template_react),
        getString(R.string.project_template_php),
        getString(R.string.project_template_android),
        getString(R.string.project_template_goio)
    );

    ui.setDialog(new DialogState.Menu(
        getString(R.string.project_new),
        templates,
        this::closeDialog,
        which -> {
          closeDialog();
          if (which == 0) {
            showNewVue3NameDialog();
          } else {
            snacker.show(getString(R.string.project_coming_soon));
          }
        }
    ));
  }

  /** 输入 Vue 3 项目名，校验通过后创建骨架并 git init。 */
  private void showNewVue3NameDialog() {
    ui.setDialog(new DialogState.Input(
        getString(R.string.project_new_vue3_title),
        getString(R.string.project_name_hint),
        "",
        getString(R.string.project_create),
        null,
        this::closeDialog,
        value -> {
          String name = value.trim();
          if (!Templates.isValidName(name)) {
            snacker.show(getString(R.string.project_name_invalid));
            return;
          }
          closeDialog();
          createVue3Project(name);
        },
        getString(R.string.project_name_label)));
  }

  /** 解压 assets 里的 Vue 3 模板到 guest 暂存区，再搬进工作区并 git init。 */
  public void createVue3Project(String name) {
    ensureGit(() -> {
      String workspaceDir = Projects.resolveWorkspace(workspace);
      String token = "t" + System.nanoTime();
      runWithOutputDialog(getString(R.string.project_create_started, name), () -> {
        String staging = TemplateImport.extract(this, rootfs(), Templates.VUE3_ASSET, token, name);
        return UbuntuProcess.runScript(this,
            Templates.createScript(workspaceDir, name, staging), UbuntuProcess.timeoutMs(60));
      }, this::refreshProjects);
    });
  }

  /** 后台检测已安装的 AI Agent（只跑 AI Agent 分区的状态命令，轻量）。 */
  public void refreshAgents() {
    agentLoadState = AgentLoadState.LOADING;
    ui.setAgentState(AgentLoadState.LOADING);
    StringBuilder script = new StringBuilder();
    for (Toolbox.Tool tool : Toolbox.aiAgents()) script.append(tool.statusCheck()).append('\n');
    Async.run(this, "project-agents",
        () -> UbuntuProcess.runScript(this, script.toString(), UbuntuProcess.timeoutMs(30)),
        output -> {
          installedAgents.clear();
          Map<String, Boolean> installed = Toolbox.parseInstalled(output);
          for (Toolbox.Tool tool : Toolbox.aiAgents())
            if (Boolean.TRUE.equals(installed.get(tool.id()))) installedAgents.put(tool.id(), tool);
          agentLoadState = AgentLoadState.DONE;
          ui.setInstalledAgents(new ArrayList<>(installedAgents.values()));
          ui.setAgentState(AgentLoadState.DONE);
        },
        error -> {
          // 检测失败与「未安装」不同：记日志与错误消息，点开项目时提示检测失败而非「未安装」
          agentLoadState = AgentLoadState.FAILED;
          lastAgentError = error.getMessage();
          ui.setAgentError(lastAgentError);
          ui.setAgentState(AgentLoadState.FAILED);
          Log.w(TAG, "agent detection failed", error);
        });
  }

  /** 扫描工作区下的项目并刷新 Compose 列表。 */
  public void refreshProjects() {
    ui.setLoading(true);
    ui.setScanError(null);
    String resolved = Projects.resolveWorkspace(workspace);
    Async.run(this, "scan-projects",
        () -> UbuntuProcess.runScript(this, Projects.listingScript(resolved), UbuntuProcess.timeoutMs(20)),
        output -> {
          projects.clear();
          projects.addAll(Projects.parse(output));
          ui.setProjects(new ArrayList<>(projects));
          ui.setLoading(false);
        },
        error -> {
          ui.setScanError(error.getMessage());
          ui.setLoading(false);
        });
  }
  
  /** 长按项目：弹出「操作」菜单——Android/Vite 首列「运行」，Git 仓库再列拉取/推送，然后 Agent 打开，末尾删除。 */
  public DialogState showOpenWith(Projects.Project project) {
    // 区分「检测中 / 检测失败 / 真未安装」，避免把未加载完或失败误报成「未安装」
    if (agentLoadState == AgentLoadState.LOADING) {
      return showDialog(new DialogState.Output(
          getString(R.string.project_actions),
          getString(R.string.project_checking_agents),
          false, false, this::closeDialog));
    }
    if (agentLoadState == AgentLoadState.FAILED) {
      return showDialog(new DialogState.Confirm(
          getString(R.string.project_actions),
          getString(R.string.project_agents_check_failed, lastAgentError),
          getString(R.string.project_retry),
          false,
          getString(R.string.dialog_cancel),
          this::closeDialog,
          () -> {
            closeDialog();
            refreshAgents();
          }));
    }
    boolean isGit = Projects.isGitType(project.type());
    boolean isAndroid = Projects.isAndroidType(project.type());
    boolean isVite = Projects.isViteType(project.type());
    // 无 Agent 只挡「打开方式」：Git 操作与删除不依赖 Agent，未装 Agent 时仍应可用
    if (installedAgents.isEmpty() && !isGit && !isAndroid && !isVite) {
      return showDialog(new DialogState.Confirm(
          getString(R.string.project_actions),
          getString(R.string.project_no_agent),
          getString(R.string.menu_settings),
          false,
          getString(R.string.dialog_cancel),
          this::closeDialog,
          () -> {
            closeDialog();
            onOpenSettings();
          }));
    }
    String dir = Projects.resolveWorkspace(workspace) + "/" + project.name();
    List<String> labels = new ArrayList<>();
    // 「运行」放首位（仅 Android/Vite），其后 Git 操作，再 Agent 打开，末尾删除
    int runIndex;
    if (isAndroid || isVite) {
      runIndex = labels.size();
      labels.add(getString(R.string.project_action_run));
    } else {
      runIndex = -1;
    }
    int gitStart = labels.size();
    if (isGit) {
      labels.add(getString(R.string.project_action_pull));
      labels.add(getString(R.string.project_action_push));
      labels.add(getString(R.string.project_action_commit));
      labels.add(getString(R.string.project_action_log));
    }
    int agentStart = labels.size();
    List<Toolbox.Tool> agents = new ArrayList<>(installedAgents.values());
    for (Toolbox.Tool agent : agents)
      labels.add(getString(R.string.project_open_with_format, agent.title()));
    int deleteIndex = labels.size();
    labels.add(getString(R.string.project_action_delete_menu));

    return showDialog(new DialogState.Menu(
        getString(R.string.project_actions),
        labels,
        this::closeDialog,
        which -> {
          closeDialog();
          if (which == runIndex) {
            onProjectRun(project);
            return;
          }
          if (isGit) {
            int gitWhich = which - gitStart;
            if (gitWhich == 0) {
              runProjectGit(dir, "git pull", R.string.project_action_pull_started);
              return;
            }
            if (gitWhich == 1) {
              runProjectGit(dir, "git push", R.string.project_action_push_started);
              return;
            }
            if (gitWhich == 2) {
              startGitCommit(project.name(), dir);
              return;
            }
            if (gitWhich == 3) {
              startGitLog(project.name(), dir);
              return;
            }
          }
          if (which < agentStart + agents.size()) {
            Toolbox.Tool agent = agents.get(which - agentStart);
            lastUsedAgentId = agent.id();
            enterTerminal(project.name() + " · " + agent.title(),
                "cd " + Shell.quote(dir) + " && " + agent.launchCommand());
          } else if (which == deleteIndex) {
            confirmDeleteProject(project.name(), dir);
          }
        },
        project.name(),
        deleteIndex));
  }

  private <T extends DialogState> T showDialog(T dialog) {
    ui.setDialog(dialog);
    return dialog;
  }

  /** 在项目目录后台执行一条 git 命令（拉取/推送），弹窗展示输出，完成刷新。 */
  public void runProjectGit(String dir, String gitCmd, int startedRes) {
    ensureGit(() -> runWithOutputDialog(getString(startedRes),
        () -> UbuntuProcess.runScript(this, "cd " + Shell.quote(dir) + " && " + gitCmd,
            UbuntuProcess.timeoutMs(120)),
        this::refreshProjects));
  }

  /** Git 提交：先查变更，有变更则弹「勾选文件 + 提交信息」共用一个弹窗。 */
  public void startGitCommit(String name, String dir) {
    ensureGit(() -> Async.run(this, "git-status-" + name,
        () -> UbuntuProcess.runScript(this, GitOps.statusScript(dir), UbuntuProcess.timeoutMs(30)),
        output -> {
          List<String> files = GitOps.changedFiles(output);
          if (files.isEmpty())
            snacker.show(getString(R.string.project_commit_empty));
          else showCommitDialog(name, dir, files);
        },
        error -> snacker.show(getString(R.string.project_action_git_failed, "git status", error.getMessage()), true)));
  }

  /** 一个弹窗内：上半变更文件多选（默认全选），下半提交信息输入；确定后只暂存勾选项并提交。 */
  public DialogState.Checklist showCommitDialog(String name, String dir, List<String> files) {
    Set<Integer> selected = new LinkedHashSet<>();
    for (int i = 0; i < files.size(); i++) selected.add(i);
    return showDialog(new DialogState.Checklist(
        getString(R.string.project_action_commit),
        files,
        selected,
        getString(R.string.project_commit_message_hint),
        "",
        getString(R.string.project_commit_confirm),
        null,
        this::closeDialog,
        (chosen, text) -> {
          if (chosen.isEmpty()) {
            snacker.show(getString(R.string.project_commit_need_file));
            return;
          }
          if (text.trim().isEmpty()) {
            snacker.show(getString(R.string.project_commit_need_message));
            return;
          }
          closeDialog();
          runCommit(name, dir, chosen, text.trim());
        }));
  }

  /** 执行提交（只暂存勾选文件），弹窗展示输出。 */
  private void runCommit(String name, String dir, List<String> files, String message) {
    runWithOutputDialog(getString(R.string.project_commit_running),
        () -> UbuntuProcess.runScript(this, GitOps.commitScript(dir, files, message),
            UbuntuProcess.timeoutMs(120)),
        this::refreshProjects);
  }

  /** Git 历史记录：拉取最近提交日志，弹窗逐行展示。 */
  public void startGitLog(String name, String dir) {
    ensureGit(() -> Async.run(this, "git-log-" + name,
        () -> UbuntuProcess.runScript(this, GitOps.logScript(dir), UbuntuProcess.timeoutMs(30)),
        this::showGitLogDialog,
        error -> snacker.show(getString(R.string.project_action_git_failed, "git log", error.getMessage()), true)));
  }

  /** 弹窗展示提交历史（等宽字体逐行：hash 日期 作者: 说明）；空仓库给「暂无提交」提示。 */
  void showGitLogDialog(String output) {
    String text = output == null ? "" : output.trim();
    showDialog(new DialogState.Output(
        getString(R.string.project_action_log),
        text.isEmpty() ? getString(R.string.project_log_empty) : text,
        true,
        false,
        this::closeDialog));
  }

  /** 删除项目：第一次确认，第二次确认后才真正删除目录。返回第一次确认弹窗（供测试断言）。 */
  public DialogState.Confirm confirmDeleteProject(String name, String dir) {
    return showDialog(new DialogState.Confirm(
        getString(R.string.project_action_delete),
        getString(R.string.project_action_delete_confirm, name),
        getString(R.string.project_action_delete_button),
        true,
        getString(R.string.dialog_cancel),
        this::closeDialog,
        () -> {
          closeDialog();
          showSecondDeleteConfirm(name, dir);
        }));
  }

  /** 删除确认链的最终动作：真正执行删除。positive 按钮 handler 与测试共用。 */
  void doDelete(String name, String dir) {
    deleteProject(name, dir);
  }

  /** 第二次删除确认：复用同一套按钮/文案。 */
  public DialogState.Confirm showSecondDeleteConfirm(String name, String dir) {
    return showDialog(new DialogState.Confirm(
        getString(R.string.project_action_delete),
        getString(R.string.project_action_delete_confirm2, name),
        getString(R.string.project_action_delete_button),
        true,
        getString(R.string.dialog_cancel),
        this::closeDialog,
        () -> {
          closeDialog();
          doDelete(name, dir);
        }));
  }

  /** 真正删除项目目录并刷新列表。 */
  public void deleteProject(String name, String dir) {
    runWithOutputDialog(getString(R.string.project_action_delete_started),
        () -> UbuntuProcess.runScript(this, "rm -rf " + Shell.quote(dir), UbuntuProcess.timeoutMs(120)),
        this::refreshProjects);
  }

  // ================================================================ Git 可用性 / 执行反馈

  /** git 检测结果三态：区分「确实未装」与「检测失败」，避免把失败误报成未安装。 */
  public enum GitState { INSTALLED, MISSING, UNKNOWN }

  /** 检测 git 安装状态：已安装则关闭引导安装弹窗；确认未安装且允许提示时弹出该弹窗。检测失败不弹，交由后续 git 操作时再测。 */
  void refreshGit(boolean promptIfMissing) {
    checkGitInstalled(state -> {
      if (state == GitState.INSTALLED) dismissGitMissingDialog();
      else if (state == GitState.MISSING && promptIfMissing) showGitMissingDialog();
    });
  }

  /** 从 TerminalService 同步 SSH 运行状态到 UI。 */
  private void refreshSshState() {
    TerminalService service = TerminalService.instance();
    ui.setSshRunning(service != null && service.isSshRunning());
  }

  /** git 已装则执行 onReady；未装或检测失败均弹窗引导去设置页安装。 */
  public void ensureGit(Runnable onReady) {
    checkGitInstalled(state -> {
      if (state == GitState.INSTALLED) onReady.run();
      else showGitMissingDialog();
    });
  }

  /** 检测 git 是否已安装，结果回调到 UI 线程；包级可见以便测试注入。 */
  public void checkGitInstalled(Consumer<GitState> callback) {
    Toolbox.Tool git = Toolbox.find("git");
    Async.run(this, "git-check",
        () -> UbuntuProcess.runScript(this, git.statusCheck(), UbuntuProcess.timeoutMs(15)),
        output -> callback.accept(parseGitState(output)),
        error -> callback.accept(GitState.UNKNOWN));
  }

  /** 解析状态脚本输出为三态：git=1 已装，git=0 未装，其余视为检测失败。 */
  private static GitState parseGitState(String output) {
    Boolean installed = Toolbox.parseInstalled(output).get("git");
    if (installed == null) return GitState.UNKNOWN;
    return installed ? GitState.INSTALLED : GitState.MISSING;
  }

  public void showGitMissingDialog() {
    // 首次启动同意未决时，不得被 git 缺失提示覆盖（同意见不得被绕过）
    if (ConsentSection.needsConsent(this)) return;
    if (gitMissingDialog != null && ui.getDialog() == gitMissingDialog) return;
    gitMissingDialog = new DialogState.Confirm(
        getString(R.string.git_missing_title),
        getString(R.string.git_missing_message),
        getString(R.string.git_missing_install),
        false,
        getString(R.string.dialog_cancel),
        this::dismissGitMissingDialog,
        this::openSettingsForGit);
    ui.setDialog(gitMissingDialog);
  }

  /** 「去安装」：先关弹窗，再带环境 Tab 打开设置页。 */
  private void openSettingsForGit() {
    dismissGitMissingDialog();
    Intent intent = new Intent(this, SettingsActivity.class);
    intent.putExtra(SettingsActivity.EXTRA_TAB, 1);
    settingsLauncher.launch(intent);
  }

  private void dismissGitMissingDialog() {
    if (gitMissingDialog != null && ui.getDialog() == gitMissingDialog) ui.setDialog(null);
    gitMissingDialog = null;
  }

  /**
   * 执行一个可能耗时的后台任务，弹窗等待并展示输出。
   *
   * <p>执行中显示「执行中…」且关闭按钮禁用，任务返回后一次性填入输出并允许关闭；
   * 完成后回调 onDone（如刷新列表）。
   */
  public void runWithOutputDialog(String title, Async.Task<String> task, Runnable onDone) {
    ui.setDialog(new DialogState.Output(
        title, getString(R.string.project_running), false, true, this::closeDialog));
    Async.run(this, "run-script",
        task,
        result -> {
          String text = result == null || result.isEmpty()
              ? getString(R.string.project_done) : result;
          ui.setDialog(new DialogState.Output(title, text, false, false, this::closeDialog));
          if (onDone != null) onDone.run();
        },
        error -> {
          ui.setDialog(new DialogState.Output(
              title, getString(R.string.project_run_failed, error.getMessage()),
              false, false, this::closeDialog));
          // 失败也可能留下半成品（如部分克隆/删除），照样刷新列表
          if (onDone != null) onDone.run();
        });
  }

  /** 编辑工作区路径：弹窗输入，确认后持久化并刷新列表。 */
  private void editWorkspace() {
    ui.setDialog(new DialogState.Input(
        getString(R.string.project_workspace_label),
        getString(R.string.project_workspace_hint),
        workspace,
        getString(R.string.terminal_ok),
        null,
        this::closeDialog,
        value -> {
          String trimmed = value.trim();
          if (trimmed.isEmpty()) return;
          closeDialog();
          workspace = trimmed;
          ui.setWorkspace(trimmed);
          prefs().edit().putString(KEY_WORKSPACE, trimmed).apply();
          refreshProjects();
        },
        getString(R.string.project_workspace_label)));
  }

  private SharedPreferences prefs() {
    return getSharedPreferences(PREF, MODE_PRIVATE);
  }

  /** 进入终端：command 为空则开普通会话，否则在指定目录执行该命令（拉起 agent）。 */
  private void enterTerminal(String name, String command) {
    Intent intent = new Intent(this, TerminalActivity.class);
    if (command != null) {
      intent.putExtra(TerminalActivity.EXTRA_COMMAND, command);
      intent.putExtra(TerminalActivity.EXTRA_NAME, name);
    }
    // 不 finish 本页：从终端按返回/返回箭头可回到项目页（本页保留在返回栈）
    startActivity(intent);
  }

  // ================================================================ 首次安装流程（rootfs 未就绪）

  // 具体流程在 OnboardingFlow；本类只做转发，保持 Compose 与测试的调用面不变。

  @Override
  public void onStartInstall(int sourceIndex, String customUrl, String customSha256) {
    onboarding.onStartInstall(sourceIndex, customUrl, customSha256);
  }

  @Override
  public void onCancelInstall() {
    onboarding.onCancelInstall();
  }

  @Override
  public void showCancelConfirm() {
    onboarding.onCancelInstall();
  }

  @Override
  public void onRetryInstall() {
    onboarding.onRetryInstall();
  }

  @Override
  public void onAptSourceSelected(String mirrorId) {
    onboarding.onAptSourceSelected(mirrorId);
  }

  @Override
  public void onInstallTools() {
    onboarding.onInstallTools();
  }

  @Override
  public void onSkipTools() {
    onboarding.onSkipTools();
  }

  @Override
  public void onChangeAptSource() {
    onboarding.onChangeAptSource();
  }

  @Override
  public void onRequestBattery() {
    onboarding.onRequestBattery();
  }

  @Override
  public void onRequestStorage() {
    onboarding.onRequestStorage();
  }

  @Override
  public void onGrantUbuntu() {
    onboarding.onGrantUbuntu();
  }

  @Override
  public void onContinuePermissions() {
    onboarding.onContinuePermissions();
  }

  @Override
  public void onInstallOpencode() {
    onboarding.onInstallOpencode();
  }

  @Override
  public void onSkipOpencode() {
    onboarding.onSkipOpencode();
  }

  /** 根据两次进度回调的字节差与时间差估算下载速度（指数平滑），并换算预计剩余秒数。 */
  private void updateDownloadSpeed(long done) {
    long now = SystemClock.elapsedRealtime();
    long delta = now - lastTimeMs;
    long speed = lastSpeed;
    if (delta > 0 && done >= lastDone) {
      long instant = (done - lastDone) * 1000L / delta;
      speed = lastSpeed == 0 ? instant : (long) (lastSpeed * 0.7 + instant * 0.3);
    }
    lastDone = done;
    lastTimeMs = now;
    lastSpeed = speed;
    installUi.setSpeedBytes(speed);
    long total = installUi.getDownloadTotal();
    if (total > 0 && speed > 0) {
      installUi.setEtaSeconds((total - done) * 1000L / speed / 1000L);
    } else {
      installUi.setEtaSeconds(-1);
    }
  }

  /** 下载并解压 Ubuntu rootfs。customUrl 非空时优先使用自定义地址，成功后进入初始化步骤。 */
  public void install(int sourceIndex, String customUrl, String customSha256) {
    installUi.setPhase(InstallPhase.RUNNING);
    installUi.setIndeterminate(false);
    installUi.setStatus(getString(R.string.project_preparing_download));
    installUi.setProgress(0f);
    lastDone = 0;
    lastTimeMs = 0;
    lastSpeed = 0;
    installUi.setDownloadDone(0);
    installUi.setDownloadTotal(-1);
    installUi.setSpeedBytes(0);
    installUi.setEtaSeconds(-1);
    Async.run(this, "rootfs-install", () -> {
          File tarball =
              new RootfsDownloader(this)
                  .download(sourceIndex, customUrl, customSha256,
                      (done, total) -> runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        installUi.setStatus(getString(R.string.project_rootfs_downloading));
                        installUi.setProgress(total > 0 ? (float) done / total : 0f);
                        installUi.setIndeterminate(total <= 0);
                        installUi.setDownloadDone(done);
                        installUi.setDownloadTotal(total);
                        updateDownloadSpeed(done);
                      }));
          rootfs().install(this, tarball, (stage, done, total) ->
              runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                installUi.setStatus(stage);
                installUi.setProgress(total > 0 ? (float) done / total : 0f);
              }));
          return null;
        },
        ignored -> {
          if (isFinishing() || isDestroyed()) return;
          try {
            rootfs().markSetupPending();
          } catch (IOException error) {
            Log.w(TAG, "写入初始化标记失败", error);
          }
          installUi.setIndeterminate(false);
          installUi.setProgress(0f);
          installUi.setStatus("");
          installUi.setPhase(InstallPhase.PERMISSIONS);
          onboarding.refreshPermissions();
        },
        error -> {
          if (isFinishing() || isDestroyed()) return;
          installUi.setFailedFrom(InstallPhase.SOURCE);
          installUi.setPhase(InstallPhase.FAILED);
          installUi.setIndeterminate(false);
          installUi.setStatus(getString(R.string.project_install_failed, error.getMessage()));
        });
  }
}
