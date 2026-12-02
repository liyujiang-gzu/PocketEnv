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
import dev.ubox.pocketenv.ui.EdgeToEdge;
import dev.ubox.pocketenv.ui.Theme;
import dev.ubox.pocketenv.ui.UiViews;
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
import androidx.appcompat.widget.Toolbar;
import androidx.core.splashscreen.SplashScreen;
import android.content.Intent;
import android.graphics.Typeface;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
public class ProjectActivity extends AppCompatActivity {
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

  // —— 项目启动台视图（代码构建）——
  String workspace;                         // 用户可见的工作区路径（未解析，如 ~/work/）
  private LinearLayout projectContainer;
  private AppCompatTextView workspaceValue;
  final List<Projects.Project> projects = new ArrayList<>();
  /** 已安装的 AI Agent（id → 工具），用于「使用 X 打开」菜单。 */
  final Map<String, Toolbox.Tool> installedAgents = new HashMap<>();
  /** AI Agent 检测进度：区分「检测中 / 完成 / 失败」，避免把未加载完误报成「未安装」。 */
  enum AgentLoadState { LOADING, DONE, FAILED }
  AgentLoadState agentLoadState = AgentLoadState.LOADING;
  /** 最近一次 agent 检测失败的错误消息，用于失败提示展示。 */
  private String lastAgentError;
  /** 是否已进入项目启动台：安装流程未挂 toolbar，不应填充右上角菜单。 */
  private boolean hubReady;
  /** 首次 onResume 由 showHub 完成首扫，跳过以免重复扫描；后续返回时刷新列表。 */
  private boolean firstResume = true;
  /** 引导安装弹窗的当前引用：装完或取消后据此关闭，避免返回项目台时残留。 */
  private AlertDialog gitMissingDialog;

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

  /** 右上角菜单：必须通过 Activity 回调填充，setSupportActionBar 会清空 toolbar 自带菜单。 */
  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    if (!hubReady) return false;
    getMenuInflater().inflate(R.menu.project, menu);
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    int id = item.getItemId();
    if (id == R.id.action_open_terminal) {
      enterTerminal(null, null);
      return true;
    }
    if (id == R.id.action_settings) {
      startActivityForResult(new Intent(this, SettingsActivity.class), REQUEST_SETTINGS);
      return true;
    }
    if (id == R.id.menu_exit) {
      AppExit.confirm(this, null);
      return true;
    }
    return super.onOptionsItemSelected(item);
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

  /** rootfs 已就绪：构建并展示项目启动台。 */
  private void showHub() {
    hubReady = true;
    workspace = prefs().getString(KEY_WORKSPACE, Projects.DEFAULT_WORKSPACE);

    Toolbar toolbar = new Toolbar(this);
    toolbar.setBackgroundColor(Theme.SURFACE);
    toolbar.setTitleTextColor(Theme.TEXT);
    toolbar.setTitle(R.string.project_title);

    LinearLayout content = new LinearLayout(this);
    content.setOrientation(LinearLayout.VERTICAL);
    int pad = UiViews.dp(this, 16);
    content.setPadding(pad, UiViews.dp(this, 8), pad, UiViews.dp(this, 24));

    // 工作区路径行
    addSectionHeader(content, getString(R.string.project_workspace_label), null);
    LinearLayout workspaceRow = UiViews.row(this, workspace, null);
    workspaceValue = UiViews.subtitle(workspaceRow);
    workspaceValue.setText(R.string.project_workspace_hint);
    workspaceRow.setOnClickListener(v -> editWorkspace());
    content.addView(workspaceRow);

    // 项目列表：标题右侧「新建项目」「克隆项目」入口
    addSectionHeader(content, getString(R.string.project_section_projects), projectActionButtons());
    projectContainer = new LinearLayout(this);
    projectContainer.setOrientation(LinearLayout.VERTICAL);
    content.addView(projectContainer);

    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(Theme.BACKGROUND);
    scroll.addView(content, new ScrollView.LayoutParams(
        ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    // 根背景取标题栏色：edge-to-edge 下状态栏区域由根背景绘制，与标题栏同色
    root.setBackgroundColor(Theme.SURFACE);
    root.addView(toolbar, new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    root.addView(scroll, new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

    setContentView(root);
    setSupportActionBar(toolbar);
    EdgeToEdge.padForSystemBars(root);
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

  /** 分区标题：右侧可挂操作视图（如「新建项目」），与标题同一行。 */
  private void addSectionHeader(LinearLayout parent, String title, View action) {
    LinearLayout header = new LinearLayout(this);
    header.setOrientation(LinearLayout.HORIZONTAL);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.setPadding(0, UiViews.dp(this, 24), 0, UiViews.dp(this, 4));
    AppCompatTextView view = UiViews.text(this, title, 13, Theme.ACCENT);
    view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    header.addView(view, new LinearLayout.LayoutParams(
        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
    if (action != null) header.addView(action);
    parent.addView(header);
  }

  /** 标题右侧的操作按钮：「克隆项目」在左、「新建项目」在右，并排。 */
  private View projectActionButtons() {
    LinearLayout bar = new LinearLayout(this);
    bar.setOrientation(LinearLayout.HORIZONTAL);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    bar.addView(cloneProjectButton(), left);
    bar.addView(newProjectButton());
    return bar;
  }

  /** 「克隆项目」：弹窗输 git URL，clone 进工作区。 */
  private View cloneProjectButton() {
    AppCompatTextView button = UiViews.text(this, getString(R.string.project_clone), 13, Theme.ACCENT);
    button.setPadding(UiViews.dp(this, 8), 0, 0, 0);
    button.setOnClickListener(v -> showCloneDialog());
    return button;
  }

  private void showCloneDialog() {
    AppCompatEditText input = new AppCompatEditText(this);
    input.setHint(R.string.project_clone_hint);
    input.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
    new AlertDialog.Builder(this)
        .setTitle(R.string.project_clone)
        .setView(input)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.project_clone_confirm, (d, w) -> {
          String url = input.getText().toString().trim();
          if (!url.isEmpty()) cloneProject(url);
        })
        .show();
  }

  /** 在 guest 工作区下 git clone 仓库为项目，完成后刷新列表。 */
  private void cloneProject(String url) {
    String dir = Projects.resolveWorkspace(workspace);
    ensureGit(() -> runWithOutputDialog(getString(R.string.project_clone_started),
        () -> UbuntuProcess.runScript(this, "cd " + Shell.quote(dir) + " && git clone " + Shell.quote(url),
            UbuntuProcess.timeoutMs(120)),
        this::refreshProjects));
  }

  /** 标题右侧的「新建项目」：点击选模板。只有 Vue 3 真正创建，其余提示开发中。 */
  private View newProjectButton() {
    AppCompatTextView button = UiViews.text(this, getString(R.string.project_new), 13, Theme.ACCENT);
    button.setPadding(UiViews.dp(this, 8), 0, 0, 0);
    button.setOnClickListener(v -> showNewProjectMenu());
    return button;
  }

  private void showNewProjectMenu() {
    String[] templates = {
        getString(R.string.project_template_vue),
        getString(R.string.project_template_springboot),
        getString(R.string.project_template_uniappx),
        getString(R.string.project_template_goframe),
        getString(R.string.project_template_react),
        getString(R.string.project_template_php),
        getString(R.string.project_template_android),
        getString(R.string.project_template_goio)
    };
    new AlertDialog.Builder(this)
        .setTitle(R.string.project_new)
        .setItems(templates, (dialog, which) -> {
          if (which == 0) showNewVue3NameDialog();
          else Toast.makeText(this, R.string.project_coming_soon, Toast.LENGTH_SHORT).show();
        })
        .show();
  }

  /** 输入 Vue 3 项目名，校验通过后创建骨架并 git init。 */
  private void showNewVue3NameDialog() {
    AppCompatEditText input = new AppCompatEditText(this);
    input.setHint(R.string.project_name_hint);
    input.setInputType(InputType.TYPE_CLASS_TEXT);
    int pad = UiViews.dp(this, 16);
    input.setPadding(pad, 0, pad, 0);
    AlertDialog dialog = new AlertDialog.Builder(this)
        .setTitle(R.string.project_new_vue3_title)
        .setView(input)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.project_create, null)
        .create();
    dialog.show();
    // 显示后再装 listener：Robolectric 下 create 阶段 listener 可能被覆盖
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
      String name = input.getText().toString().trim();
      if (!Templates.isValidName(name)) {
        Toast.makeText(this, R.string.project_name_invalid, Toast.LENGTH_SHORT).show();
        return;
      }
      dialog.dismiss();
      createVue3Project(name);
    });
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
        },
        error -> {
          // 检测失败与「未安装」不同：记日志与错误消息，点开项目时提示检测失败而非「未安装」
          agentLoadState = AgentLoadState.FAILED;
          lastAgentError = error.getMessage();
          Log.w(TAG, "agent detection failed", error);
        });
  }

  /** 扫描工作区下的项目并渲染列表。 */
  void refreshProjects() {
    projectContainer.removeAllViews();
    AppCompatTextView loading = UiViews.text(this, getString(R.string.project_loading), 13, Theme.TEXT_DIM);
    projectContainer.addView(loading);
    String resolved = Projects.resolveWorkspace(workspace);
    Async.run(this, "scan-projects",
        () -> UbuntuProcess.runScript(this, Projects.listingScript(resolved), UbuntuProcess.timeoutMs(20)),
        output -> {
          projects.clear();
          projects.addAll(Projects.parse(output));
          renderProjects();
        },
        error -> {
          projectContainer.removeAllViews();
          projectContainer.addView(UiViews.text(this,
              getString(R.string.project_scan_failed, error.getMessage()), 13, Theme.DANGER));
        });
  }

  /** 按当前 projects 渲染项目行；空则显示空态提示。 */
  void renderProjects() {
    projectContainer.removeAllViews();
    if (projects.isEmpty()) {
      AppCompatTextView empty = UiViews.text(this, getString(R.string.project_empty), 13, Theme.TEXT_DIM);
      empty.setPadding(0, UiViews.dp(this, 8), 0, 0);
      projectContainer.addView(empty);
      return;
    }
    for (Projects.Project project : projects) {
      LinearLayout row = UiViews.row(this, project.name(), null);
      UiViews.subtitle(row).setText(project.type());
      row.setOnClickListener(v -> showOpenWith(project));
      projectContainer.addView(row);
    }
  }

  /** 点项目：弹出「操作」菜单——Git 仓库先列拉取/推送，再列 Agent 打开，末尾删除。 */
  AlertDialog showOpenWith(Projects.Project project) {
    // 区分「检测中 / 检测失败 / 真未安装」，避免把未加载完或失败误报成「未安装」
    if (agentLoadState == AgentLoadState.LOADING) {
      return new AlertDialog.Builder(this)
          .setTitle(getString(R.string.project_actions))
          .setMessage(R.string.project_checking_agents)
          .setPositiveButton(R.string.dialog_cancel, null)
          .show();
    }
    if (agentLoadState == AgentLoadState.FAILED) {
      return new AlertDialog.Builder(this)
          .setTitle(getString(R.string.project_actions))
          .setMessage(getString(R.string.project_agents_check_failed, lastAgentError))
          .setPositiveButton(R.string.project_retry, (d, w) -> refreshAgents())
          .setNegativeButton(R.string.dialog_cancel, null)
          .show();
    }
    boolean isGit = Projects.isGitType(project.type());
    // 无 Agent 只挡「打开方式」：Git 操作与删除不依赖 Agent，未装 Agent 时仍应可用
    if (installedAgents.isEmpty() && !isGit) {
      return new AlertDialog.Builder(this)
          .setTitle(getString(R.string.project_actions))
          .setMessage(R.string.project_no_agent)
          .setPositiveButton(R.string.menu_settings, (d, w) ->
              startActivityForResult(new Intent(this, SettingsActivity.class), REQUEST_SETTINGS))
          .setNegativeButton(R.string.dialog_cancel, null)
          .show();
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

    return new AlertDialog.Builder(this)
        .setTitle(getString(R.string.project_actions))
        .setItems(labels.toArray(new String[0]), (d, which) -> {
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
        })
        .setNegativeButton(R.string.dialog_cancel, null)
        .show();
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
  AlertDialog showCommitDialog(String name, String dir, List<String> files) {
    LinearLayout container = new LinearLayout(this);
    container.setOrientation(LinearLayout.VERTICAL);
    int pad = UiViews.dp(this, 16);
    container.setPadding(pad, pad, pad, pad);
    List<CheckBox> boxes = new ArrayList<>();
    LinearLayout fileList = new LinearLayout(this);
    fileList.setOrientation(LinearLayout.VERTICAL);
    for (String file : files) {
      CheckBox box = new CheckBox(this);
      box.setText(file);
      box.setChecked(true);
      fileList.addView(box);
      boxes.add(box);
    }
    ScrollView scroll = new ScrollView(this);
    scroll.addView(fileList);
    container.addView(scroll, new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, UiViews.dp(this, 180)));
    AppCompatEditText message = new AppCompatEditText(this);
    message.setHint(R.string.project_commit_message_hint);
    container.addView(message);

    AlertDialog dialog = new AlertDialog.Builder(this)
        .setTitle(R.string.project_action_commit)
        .setView(container)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.project_commit_confirm, null)
        .create();
    dialog.show();
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
      List<String> chosen = new ArrayList<>();
      for (int i = 0; i < files.size(); i++)
        if (boxes.get(i).isChecked()) chosen.add(files.get(i));
      String text = message.getText().toString().trim();
      if (chosen.isEmpty()) {
        Toast.makeText(this, R.string.project_commit_need_file, Toast.LENGTH_SHORT).show();
        return;
      }
      if (text.isEmpty()) {
        Toast.makeText(this, R.string.project_commit_need_message, Toast.LENGTH_SHORT).show();
        return;
      }
      dialog.dismiss();
      runCommit(name, dir, chosen, text);
    });
    return dialog;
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
    AppCompatTextView log = new AppCompatTextView(this);
    log.setText(text.isEmpty() ? getString(R.string.project_log_empty) : text);
    log.setTypeface(Typeface.MONOSPACE);
    log.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
    int pad = UiViews.dp(this, 16);
    ScrollView scroll = new ScrollView(this);
    scroll.setPadding(pad, pad, pad, pad);
    scroll.addView(log);
    new AlertDialog.Builder(this)
        .setTitle(R.string.project_action_log)
        .setView(scroll)
        .setPositiveButton(R.string.dialog_close, null)
        .show();
  }

  /** 删除项目：第一次确认，第二次确认后才真正删除目录。返回第一次确认弹窗（供测试断言）。 */
  AlertDialog confirmDeleteProject(String name, String dir) {
    return new AlertDialog.Builder(this)
        .setTitle(getString(R.string.project_action_delete))
        .setMessage(getString(R.string.project_action_delete_confirm, name))
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.project_action_delete_button, (d, w) -> {
          // 先关掉第一个确认框再弹第二个：确保第二个成为真正的「最近弹窗」
          d.dismiss();
          AlertDialog second = new AlertDialog.Builder(this)
              .setTitle(getString(R.string.project_action_delete))
              .setMessage(getString(R.string.project_action_delete_confirm2, name))
              .setNegativeButton(R.string.dialog_cancel, null)
              .setPositiveButton(R.string.project_action_delete_button, (d2, w2) -> doDelete(name, dir))
              .show();
          // 显示阶段再装饰按钮，确保点击触发删除（Robolectric 下 create 阶段 listener 可能被覆盖）
          second.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> doDelete(name, dir));
        })
        .show();
  }

  /** 删除确认链的最终动作：真正执行删除。positive 按钮 handler 与测试共用。 */
  void doDelete(String name, String dir) {
    deleteProject(name, dir);
  }

  /** 第二次删除确认：复用同一套按钮/文案（接收任意 Dialog，便于测试复用 dismiss 语义）。 */
  AlertDialog showSecondDeleteConfirm(String name, String dir) {
    return new AlertDialog.Builder(this)
        .setTitle(getString(R.string.project_action_delete))
        .setMessage(getString(R.string.project_action_delete_confirm2, name))
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.project_action_delete_button, (d2, w2) -> doDelete(name, dir))
        .show();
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
    dismissGitMissingDialog();
    Intent intent = new Intent(this, SettingsActivity.class);
    intent.putExtra(SettingsActivity.EXTRA_TAB, 1);
    AlertDialog dialog = new AlertDialog.Builder(this)
        .setTitle(R.string.git_missing_title)
        .setMessage(R.string.git_missing_message)
        .setPositiveButton(R.string.git_missing_install, null)
        .setNegativeButton(R.string.dialog_cancel, null)
        .create();
    dialog.show();
    gitMissingDialog = dialog;
    // 显示后再装 listener：Robolectric 下 create 阶段 listener 可能被覆盖
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v ->
        startActivityForResult(intent, REQUEST_SETTINGS));
    // 取消即关闭：返回项目台后不应残留该弹窗
    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> dismissGitMissingDialog());
  }

  private void dismissGitMissingDialog() {
    if (gitMissingDialog != null && gitMissingDialog.isShowing()) gitMissingDialog.dismiss();
  }

  /**
   * 执行一个可能耗时的后台任务，弹窗等待并把输出追加展示。
   *
   * <p>执行中显示「执行中…」，任务返回后输出一次性填入弹窗（runScript 阻塞返回完整输出，
   * 非流式），启用「关闭」按钮；完成后回调 onDone（如刷新列表）。
   */
  void runWithOutputDialog(String title, Async.Task<String> task, Runnable onDone) {
    AppCompatTextView output = new AppCompatTextView(this);
    output.setText(R.string.project_running);
    int pad = UiViews.dp(this, 16);
    ScrollView scroll = new ScrollView(this);
    scroll.setPadding(pad, pad, pad, pad);
    scroll.addView(output);
    AlertDialog dialog = new AlertDialog.Builder(this)
        .setTitle(title)
        .setView(scroll)
        .setPositiveButton(R.string.dialog_close, null)
        .create();
    dialog.show();
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
    Async.run(this, "run-script",
        task,
        result -> {
          output.setText(result == null || result.isEmpty()
              ? getString(R.string.project_done) : result);
          dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
          if (onDone != null) onDone.run();
        },
        error -> {
          output.setText(getString(R.string.project_run_failed, error.getMessage()));
          dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
          // 失败也可能留下半成品（如部分克隆/删除），照样刷新列表
          if (onDone != null) onDone.run();
        });
  }

  /** 编辑工作区路径：弹窗输入，确认后持久化并刷新列表。 */
  private void editWorkspace() {
    AppCompatEditText input = new AppCompatEditText(this);
    input.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
    input.setText(workspace);
    int pad = UiViews.dp(this, 16);
    input.setPadding(pad, 0, pad, 0);
    new AlertDialog.Builder(this)
        .setTitle(R.string.project_workspace_label)
        .setMessage(R.string.project_workspace_hint)
        .setView(input)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.terminal_ok, (d, w) -> {
          String value = input.getText().toString().trim();
          if (value.isEmpty()) return;
          workspace = value;
          prefs().edit().putString(KEY_WORKSPACE, value).apply();
          workspaceValue.setText(R.string.project_workspace_hint);
          refreshProjects();
        })
        .show();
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
