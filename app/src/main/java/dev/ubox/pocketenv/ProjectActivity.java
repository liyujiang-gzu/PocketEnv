package dev.ubox.pocketenv;

import dev.ubox.pocketenv.model.GitOps;
import dev.ubox.pocketenv.model.Projects;
import dev.ubox.pocketenv.model.Templates;
import dev.ubox.pocketenv.model.Toolbox;
import dev.ubox.pocketenv.runtime.Rootfs;
import dev.ubox.pocketenv.runtime.RootfsDownloader;
import dev.ubox.pocketenv.runtime.TemplateImport;
import dev.ubox.pocketenv.runtime.TerminalService;
import dev.ubox.pocketenv.runtime.UbuntuProcess;
import dev.ubox.pocketenv.ui.compose.components.DialogState;
import dev.ubox.pocketenv.ui.compose.project.AgentLoadState;
import dev.ubox.pocketenv.ui.compose.project.ProjectComposeHostKt;
import dev.ubox.pocketenv.ui.compose.project.ProjectHubCallbacks;
import dev.ubox.pocketenv.ui.compose.project.ProjectUiState;
import dev.ubox.pocketenv.util.AppExit;
import dev.ubox.pocketenv.util.Async;
import dev.ubox.pocketenv.util.Shell;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.appcompat.widget.AppCompatRadioButton;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.splashscreen.SplashScreen;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.Toast;

import java.io.File;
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
 * <p><b>未安装</b>（首次使用或重置后）：走「源选择 → 下载 → 解压安装」宿主流程，成功后进本页项目视图。
 *
 * <p><b>已安装</b>：展示项目启动台——顶部设置工作区路径（默认 {@code ~/work/}，可改、持久化），
 * 下方列出该工作区下的子目录作为项目并自动识别类型；点某个项目弹出「使用 X 打开」菜单，
 * 列出已安装的 AI Agent（复用 {@link Toolbox} 状态检测），选中即在项目目录里拉起对应 agent 的终端会话。
 * 右上角菜单可直接打开终端、进 {@link SettingsActivity} 或复用终端页流程退出应用。
 */
public class ProjectActivity extends AppCompatActivity implements ProjectHubCallbacks {
  private static final String TAG = "PocketEnv";
  /** 工作区路径持久化（默认 ~/work/）。 */
  private static final String PREF = "project";
  private static final String KEY_WORKSPACE = "workspace";
  /** 设置页回传安装/卸载命令的请求码。 */
  static final int REQUEST_SETTINGS = 4;

  // —— 首次安装流程视图（activity_project.xml）——
  private AppCompatTextView status;
  private ProgressBar progress;
  private AppCompatButton retry;

  // —— 项目启动台状态（Compose）——
  String workspace;                         // 用户可见的工作区路径（未解析，如 ~/work/）
  final ProjectUiState ui = new ProjectUiState();
  final List<Projects.Project> projects = new ArrayList<>();
  /** 已安装的 AI Agent（id → 工具），用于「使用 X 打开」菜单。 */
  final Map<String, Toolbox.Tool> installedAgents = new HashMap<>();
  /** AI Agent 检测进度：区分「检测中 / 完成 / 失败」，避免把未加载完误报成「未安装」。 */
  AgentLoadState agentLoadState = AgentLoadState.LOADING;
  /** 最近一次 agent 检测失败的错误消息，用于失败提示展示。 */
  private String lastAgentError;
  /** 是否已进入项目启动台：安装流程未挂 toolbar，不应填充右上角菜单。 */
  private boolean hubReady;
  /** 首次 onResume 由 showHub 完成首扫，跳过以免重复扫描；后续返回时刷新列表。 */
  private boolean firstResume = true;
  /** 引导安装弹窗的当前引用：装完或取消后据此关闭，避免返回项目台时残留。 */
  private DialogState gitMissingDialog;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    SplashScreen.installSplashScreen(this);
    super.onCreate(savedInstanceState);
    if (new Rootfs(this).isInstalled()) {
      showHub();
      return;
    }
    setContentView(R.layout.activity_project);
    status = findViewById(R.id.splash_status);
    progress = findViewById(R.id.splash_progress);
    retry = findViewById(R.id.splash_retry);
    retry.setOnClickListener(v -> ensureInstalled());
    status.setText(R.string.project_preparing_download);
    ensureInstalled();
  }

  /** 回到项目台时异步重扫工作区并重测 git；首次由 showHub 完成首扫，避免重复。 */
  @Override
  protected void onResume() {
    super.onResume();
    if (firstResume) firstResume = false;
    else if (hubReady) {
      refreshProjects();
      refreshGit(false);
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
    showOpenWith(project);
  }

  @Override
  public void onOpenTerminal() {
    enterTerminal(null, null);
  }

  @Override
  public void onOpenSettings() {
    startActivityForResult(new Intent(this, SettingsActivity.class), REQUEST_SETTINGS);
  }

  @Override
  public void onExit() {
    AppExit.confirm(this, null);
  }

  private void closeDialog() {
    ui.setDialog(null);
  }

  /**
   * 设置页的安装/卸载命令与重置请求都通过 result 回传；从项目页进入时由这里接手，
   * 否则设置页只会 finish，命令或重置意图被丢弃。
   */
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
    if (command != null) enterTerminal(name, command);
  }

  /**
   * 重置环境：停掉可能仍在运行的服务与会话，删除 rootfs 后重建页面，
   * 让 onCreate 按「未安装」走源选择 → 下载 → 安装的首次流程。
   */
  void resetEnvironment() {
    TerminalService service = TerminalService.instance();
    if (service != null) {
      service.setOnExit(null); // 退出服务时不要触发终端页的 finishAndRemoveTask
      service.exit();
    }
    Async.run(this, "rootfs-reset",
        () -> {
          new Rootfs(this).delete();
          return null;
        },
        ignored -> recreate(),
        error -> Toast.makeText(this,
            getString(R.string.terminal_delete_failed, error.getMessage()), Toast.LENGTH_LONG).show());
  }

  /** rootfs 已就绪：挂载 Compose 项目台。 */
  private void showHub() {
    hubReady = true;
    workspace = prefs().getString(KEY_WORKSPACE, Projects.DEFAULT_WORKSPACE);
    ui.setWorkspace(workspace);

    ProjectComposeHostKt.showProjectHubCompose(this, ui, this);
    // 返回键等同右上角「退出」：只在项目台拦截，安装流程保持默认返回
    getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
      @Override
      public void handleOnBackPressed() {
        AppExit.confirm(ProjectActivity.this, null);
      }
    });
    refreshAgents();
    refreshProjects();
    refreshGit(true);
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
        }));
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
    List<String> templates = new ArrayList<>();
    templates.add(getString(R.string.project_template_vue));
    templates.add(getString(R.string.project_template_springboot));
    templates.add(getString(R.string.project_template_uniappx));
    templates.add(getString(R.string.project_template_goframe));
    templates.add(getString(R.string.project_template_react));
    templates.add(getString(R.string.project_template_php));
    templates.add(getString(R.string.project_template_android));
    templates.add(getString(R.string.project_template_goio));
    ui.setDialog(new DialogState.Menu(
        getString(R.string.project_new),
        templates,
        this::closeDialog,
        which -> {
          closeDialog();
          if (which == 0) showNewVue3NameDialog();
          else Toast.makeText(this, R.string.project_coming_soon, Toast.LENGTH_SHORT).show();
        }));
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
            Toast.makeText(this, R.string.project_name_invalid, Toast.LENGTH_SHORT).show();
            return;
          }
          closeDialog();
          createVue3Project(name);
        }));
  }

  /** 解压 assets 里的 Vue 3 模板到 guest 暂存区，再搬进工作区并 git init。 */
  void createVue3Project(String name) {
    ensureGit(() -> {
      String workspaceDir = Projects.resolveWorkspace(workspace);
      String token = "t" + System.nanoTime();
      runWithOutputDialog(getString(R.string.project_create_started, name), () -> {
        String staging = TemplateImport.extract(this, new Rootfs(this), Templates.VUE3_ASSET, token, name);
        return UbuntuProcess.runScript(this,
            Templates.createScript(workspaceDir, name, staging), UbuntuProcess.timeoutMs(60));
      }, this::refreshProjects);
    });
  }

  /** 后台检测已安装的 AI Agent（只跑 AI Agent 分区的状态命令，轻量）。 */
  void refreshAgents() {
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
  void refreshProjects() {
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

  /** 点项目：弹出「操作」菜单——Git 仓库先列拉取/推送，再列 Agent 打开，末尾删除。 */
  DialogState showOpenWith(Projects.Project project) {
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
    // 无 Agent 只挡「打开方式」：Git 操作与删除不依赖 Agent，未装 Agent 时仍应可用
    if (installedAgents.isEmpty() && !isGit) {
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
    // action0..n 对应 labels 的动作：0=拉取 1=推送 2=提交 3=历史记录 4..=Agent 打开 末=删除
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
    labels.add(getString(R.string.project_action_delete_menu));

    return showDialog(new DialogState.Menu(
        getString(R.string.project_actions),
        labels,
        this::closeDialog,
        which -> {
          closeDialog();
          if (isGit && which == 0) {
            runProjectGit(dir, "git pull", R.string.project_action_pull_started);
            return;
          }
          if (isGit && which == 1) {
            runProjectGit(dir, "git push", R.string.project_action_push_started);
            return;
          }
          if (isGit && which == 2) {
            startGitCommit(project.name(), dir);
            return;
          }
          if (isGit && which == 3) {
            startGitLog(project.name(), dir);
            return;
          }
          if (which < agentStart + agents.size()) {
            Toolbox.Tool agent = agents.get(which - agentStart);
            enterTerminal(project.name() + " · " + agent.title(),
                "cd " + Shell.quote(dir) + " && " + agent.launchCommand());
          } else confirmDeleteProject(project.name(), dir);
        }));
  }

  private <T extends DialogState> T showDialog(T dialog) {
    ui.setDialog(dialog);
    return dialog;
  }

  /** 在项目目录后台执行一条 git 命令（拉取/推送），弹窗展示输出，完成刷新。 */
  private void runProjectGit(String dir, String gitCmd, int startedRes) {
    ensureGit(() -> runWithOutputDialog(getString(startedRes),
        () -> UbuntuProcess.runScript(this, "cd " + Shell.quote(dir) + " && " + gitCmd,
            UbuntuProcess.timeoutMs(120)),
        this::refreshProjects));
  }

  /** Git 提交：先查变更，有变更则弹「勾选文件 + 提交信息」共用一个弹窗。 */
  void startGitCommit(String name, String dir) {
    ensureGit(() -> Async.run(this, "git-status-" + name,
        () -> UbuntuProcess.runScript(this, GitOps.statusScript(dir), UbuntuProcess.timeoutMs(30)),
        output -> {
          List<String> files = GitOps.changedFiles(output);
          if (files.isEmpty())
            Toast.makeText(this, R.string.project_commit_empty, Toast.LENGTH_SHORT).show();
          else showCommitDialog(name, dir, files);
        },
        error -> Toast.makeText(this,
            getString(R.string.project_action_git_failed, "git status", error.getMessage()),
            Toast.LENGTH_LONG).show()));
  }

  /** 一个弹窗内：上半变更文件多选（默认全选），下半提交信息输入；确定后只暂存勾选项并提交。 */
  DialogState.Checklist showCommitDialog(String name, String dir, List<String> files) {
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
            Toast.makeText(this, R.string.project_commit_need_file, Toast.LENGTH_SHORT).show();
            return;
          }
          if (text.trim().isEmpty()) {
            Toast.makeText(this, R.string.project_commit_need_message, Toast.LENGTH_SHORT).show();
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
  void startGitLog(String name, String dir) {
    ensureGit(() -> Async.run(this, "git-log-" + name,
        () -> UbuntuProcess.runScript(this, GitOps.logScript(dir), UbuntuProcess.timeoutMs(30)),
        this::showGitLogDialog,
        error -> Toast.makeText(this,
            getString(R.string.project_action_git_failed, "git log", error.getMessage()),
            Toast.LENGTH_LONG).show()));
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
  DialogState.Confirm confirmDeleteProject(String name, String dir) {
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
  DialogState.Confirm showSecondDeleteConfirm(String name, String dir) {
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
  void deleteProject(String name, String dir) {
    runWithOutputDialog(getString(R.string.project_action_delete_started),
        () -> UbuntuProcess.runScript(this, "rm -rf " + Shell.quote(dir), UbuntuProcess.timeoutMs(120)),
        this::refreshProjects);
  }

  // ================================================================ Git 可用性 / 执行反馈

  /** git 检测结果三态：区分「确实未装」与「检测失败」，避免把失败误报成未安装。 */
  enum GitState { INSTALLED, MISSING, UNKNOWN }

  /** 检测 git 安装状态：已安装则关闭引导安装弹窗；确认未安装且允许提示时弹出该弹窗。检测失败不弹，交由后续 git 操作时再测。 */
  void refreshGit(boolean promptIfMissing) {
    checkGitInstalled(state -> {
      if (state == GitState.INSTALLED) dismissGitMissingDialog();
      else if (state == GitState.MISSING && promptIfMissing) showGitMissingDialog();
    });
  }

  /** git 已装则执行 onReady；未装或检测失败均弹窗引导去设置页安装。 */
  void ensureGit(Runnable onReady) {
    checkGitInstalled(state -> {
      if (state == GitState.INSTALLED) onReady.run();
      else showGitMissingDialog();
    });
  }

  /** 检测 git 是否已安装，结果回调到 UI 线程；包级可见以便测试注入。 */
  void checkGitInstalled(Consumer<GitState> callback) {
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

  void showGitMissingDialog() {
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
    startActivityForResult(intent, REQUEST_SETTINGS);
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
  void runWithOutputDialog(String title, Async.Task<String> task, Runnable onDone) {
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
        }));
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

  /** 检查 rootfs：已安装进项目台，否则走首次安装流程。 */
  private void ensureInstalled() {
    if (new Rootfs(this).isInstalled()) {
      showHub();
      return;
    }
    showSourcePicker();
  }

  /** 首次使用的下载源选择弹窗：内置镜像或自定义地址，选好后下载安装。 */
  private void showSourcePicker() {
    RootfsDownloader.Source[] sources = RootfsDownloader.SOURCES;
    final int customIndex = sources.length;
    final int[] selected = {0}; // 默认选第一个源

    LinearLayout panel = new LinearLayout(this);
    panel.setOrientation(LinearLayout.VERTICAL);
    int pad = (int) (16 * getResources().getDisplayMetrics().density);
    panel.setPadding(pad, pad, pad, 0);

    AppCompatTextView listTitle = new AppCompatTextView(this);
    listTitle.setText(R.string.project_mirror_pick_title);
    listTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
    panel.addView(listTitle);

    // 自定义地址区域：仅选中「自定义」时显示
    LinearLayout customPanel = new LinearLayout(this);
    customPanel.setOrientation(LinearLayout.VERTICAL);
    customPanel.setVisibility(View.GONE);
    AppCompatTextView hint = new AppCompatTextView(this);
    hint.setText(R.string.project_mirror_custom_hint);
    hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
    customPanel.addView(hint);
    AppCompatEditText customInput = new AppCompatEditText(this);
    customInput.setHint("https://…/ubuntu-base-24.04-base-arm64.tar.gz");
    customInput.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
    customPanel.addView(customInput);

    RadioGroup group = new RadioGroup(this);
    for (int i = 0; i < sources.length; i++) {
      AppCompatRadioButton button = new AppCompatRadioButton(this);
      // RadioGroup 靠 id 互斥选中，代码创建的按钮必须显式设置
      button.setId(i + 1);
      button.setText(sources[i].name(this));
      button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
      button.setChecked(i == 0);
      final int index = i;
      button.setOnCheckedChangeListener((b, checked) -> {
        if (checked) {
          selected[0] = index;
          customPanel.setVisibility(View.GONE);
        }
      });
      group.addView(button);
    }
    AppCompatRadioButton customButton = new AppCompatRadioButton(this);
    customButton.setId(customIndex + 1);
    customButton.setText(R.string.project_mirror_custom);
    customButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
    customButton.setOnCheckedChangeListener((b, checked) -> {
      if (checked) {
        selected[0] = customIndex;
        customPanel.setVisibility(View.VISIBLE);
      }
    });
    group.addView(customButton);
    panel.addView(group);
    panel.addView(customPanel);

    AlertDialog dialog = new AlertDialog.Builder(this)
        .setTitle(R.string.project_install_title)
        .setView(panel)
        .setCancelable(false)
        .setNegativeButton(R.string.dialog_cancel, (d, w) -> AppExit.exitNow(this))
        .setPositiveButton(R.string.project_download_install, null)
        .create();
    dialog.show();
    // 自定义源必须填地址：校验通过才关闭弹窗，否则停在弹窗提示
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
      String customUrl = selected[0] == customIndex
          ? customInput.getText().toString().trim() : "";
      if (selected[0] == customIndex && customUrl.isEmpty()) {
        Toast.makeText(this, R.string.project_mirror_custom_required, Toast.LENGTH_SHORT).show();
        return;
      }
      dialog.dismiss();
      onSourceSelected(selected[0], customUrl);
    });
  }

  /** 选好下载源后：若存在旧版本数据，先提示备份再安装（旧目录不迁移、将被覆盖）。 */
  private void onSourceSelected(int sourceIndex, String customUrl) {
    File legacy = new File(new File(getFilesDir(), "ubox"), "rootfs");
    if (legacy.isDirectory()) {
      new AlertDialog.Builder(this)
          .setTitle(R.string.project_backup_first_title)
          .setMessage(R.string.project_backup_first_message)
          .setNegativeButton(R.string.dialog_cancel, (d, w) -> finish())
          .setPositiveButton(R.string.project_backup_done_continue, (d, w) -> install(sourceIndex, customUrl))
          .setCancelable(false)
          .show();
    } else {
      install(sourceIndex, customUrl);
    }
  }

  /** 下载并解压 Ubuntu rootfs。customUrl 非空时优先使用自定义地址，成功后进项目台。 */
  private void install(int sourceIndex, String customUrl) {
    showStatus(getString(R.string.project_preparing_download));
    Async.run(this, "rootfs-install", () -> {
          File tarball =
              new RootfsDownloader(this)
                  .download(sourceIndex, customUrl,
                      (done, total) -> runOnUiThread(() -> {
                        status.setText(R.string.project_rootfs_downloading);
                        progress.setProgress(total > 0 ? (int) (done * 1000 / total) : 0);
                      }));
          new Rootfs(this).install(this, tarball, (stage, done, total) ->
              runOnUiThread(() -> {
                status.setText(stage);
                progress.setProgress(total > 0 ? (int) (done * 1000 / total) : 0);
              }));
          return null;
        },
        ignored -> showHub(),
        error -> {
          status.setText(getString(R.string.project_install_failed, error.getMessage()));
          retry.setVisibility(View.VISIBLE);
        });
  }

  private void showStatus(String text) {
    status.setText(text);
    progress.setProgress(0);
    retry.setVisibility(View.GONE);
  }
}
