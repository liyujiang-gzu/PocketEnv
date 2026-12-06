package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import dev.ubox.pocketenv.activity.SettingsActivity;
import dev.ubox.pocketenv.activity.ProjectActivity;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Looper;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;

import dev.ubox.pocketenv.model.Projects;
import dev.ubox.pocketenv.model.Toolbox;
import dev.ubox.pocketenv.ui.compose.components.DialogState;
import dev.ubox.pocketenv.ui.compose.project.AgentLoadState;

/** 项目页项目「操作」菜单：Git 仓库加拉取/推送（前两位）、所有项目末尾删除、删除两次确认。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ProjectActionsMenuTest {
  private final Context context = RuntimeEnvironment.getApplication();

  /**
   * 测试用项目页：禁用后台扫描/检测线程，改为直接注入状态，避免异步回调覆盖测试数据。
   * 同时捕获删除目录，不真跑 rm。
   */
  public static class TestProjectActivity extends ProjectActivity {
    String deletedDir;
    String commitDir;
    String logDir;
    boolean gitInstalled = true;

    @Override public void startGitCommit(String name, String dir) {
      commitDir = dir;
    }

    @Override public void startGitLog(String name, String dir) {
      logDir = dir;
    }

    /** 测试里不发真实检测命令，直接注入 git 安装状态。 */
    @Override public void checkGitInstalled(Consumer<GitState> callback) {
      callback.accept(gitInstalled ? GitState.INSTALLED : GitState.MISSING);
    }

    @Override public void refreshAgents() {
      agentLoadState = AgentLoadState.DONE;
      installedAgents.clear();
      installedAgents.put("testagent", new Toolbox.Tool("testagent", "测试 Agent", "s",
          Toolbox.Kind.APT, new String[] {"pkg"}, "testagent", null));
      ui.setAgentState(AgentLoadState.DONE);
      ui.setInstalledAgents(List.copyOf(installedAgents.values()));
    }

    @Override public void refreshProjects() { }

    @Override public void deleteProject(String name, String dir) {
      deletedDir = dir;
    }

    void seedProject(String name, String type) {
      projects.clear();
      projects.add(new Projects.Project(name, type));
      ui.setProjects(List.copyOf(projects));
    }
  }

  /** Agent 列表为空（模拟全新环境未装任何 Agent）。 */
  public static class NoAgentProjectActivity extends TestProjectActivity {
    @Override public void refreshAgents() {
      agentLoadState = AgentLoadState.DONE;
      installedAgents.clear();
      ui.setAgentState(AgentLoadState.DONE);
      ui.setInstalledAgents(List.of());
    }
  }

  private void fakeInstalled() throws IOException {
    File rootfs = new File(context.getFilesDir(), "ubox/rootfs");
    File bin = new File(rootfs, "bin");
    assertTrue(bin.mkdirs() || bin.isDirectory());
    assertTrue(new File(rootfs, ".ubox-installed").exists()
        || new File(rootfs, ".ubox-installed").createNewFile());
    assertTrue(new File(rootfs, "bin/bash").exists()
        || new File(rootfs, "bin/bash").createNewFile());
  }

  private TestProjectActivity launch() throws IOException {
    return launch(TestProjectActivity.class);
  }

  private <T extends ProjectActivity> T launch(Class<T> type) throws IOException {
    fakeInstalled();
    T activity = Robolectric.buildActivity(type).setup().get();
    // 排空生命周期 pending 的消息，避免点击后状态被覆盖
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    return activity;
  }

  /** 直接弹出项目「操作」菜单（绕开视图点击时序），返回菜单状态。 */
  private DialogState openActions(ProjectActivity activity, String projectName, String projectType) {
    return activity.showOpenWith(new Projects.Project(projectName, projectType));
  }

  @Test public void git项目操作菜单依次为拉取推送提交历史打开删除() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("web", "Git 仓库 · Node.js");
    // 贴近真实 detectType 顺序：Git 仓库排在组合标签末尾，验证 isGitType 用包含判断仍识别
    DialogState.Menu menu = (DialogState.Menu) openActions(activity, "web", "Node.js · Git 仓库");
    assertEquals(context.getString(R.string.project_actions), menu.getTitle());
    assertEquals("web", menu.getMessage());
    assertEquals("delete", menu.getDangerKey());
    assertEquals(6, menu.getItems().size());
    assertEquals("git-pull", menu.getItems().get(0).getKey());
    assertEquals(context.getString(R.string.project_action_pull), menu.getItems().get(0).getLabel());
    assertEquals("git-push", menu.getItems().get(1).getKey());
    assertEquals("git-commit", menu.getItems().get(2).getKey());
    assertEquals("git-log", menu.getItems().get(3).getKey());
    assertEquals("agent:testagent", menu.getItems().get(4).getKey());
    assertEquals(context.getString(R.string.project_open_with_format, "测试 Agent"),
        menu.getItems().get(4).getLabel());
    assertEquals("delete", menu.getItems().get(5).getKey());
    assertEquals(context.getString(R.string.project_action_delete_menu), menu.getItems().get(5).getLabel());
  }

  @Test public void 无Agent时Git项目仍展示提交与删除() throws IOException {
    NoAgentProjectActivity activity = launch(NoAgentProjectActivity.class);
    activity.seedProject("web", "Git 仓库");
    DialogState.Menu menu = (DialogState.Menu) openActions(activity, "web", "Git 仓库");
    assertEquals(5, menu.getItems().size());
    assertEquals("git-pull", menu.getItems().get(0).getKey());
    assertEquals(context.getString(R.string.project_action_pull), menu.getItems().get(0).getLabel());
    assertEquals("git-push", menu.getItems().get(1).getKey());
    assertEquals("git-commit", menu.getItems().get(2).getKey());
    assertEquals("git-log", menu.getItems().get(3).getKey());
    assertEquals("delete", menu.getItems().get(4).getKey());
    assertEquals(context.getString(R.string.project_action_delete_menu), menu.getItems().get(4).getLabel());
  }

  @Test public void 无Agent时非Git项目仍提示先安装Agent() throws IOException {
    NoAgentProjectActivity activity = launch(NoAgentProjectActivity.class);
    activity.seedProject("plain", "Node.js");
    DialogState.Confirm dialog = (DialogState.Confirm) openActions(activity, "plain", "Node.js");
    assertEquals(context.getString(R.string.project_no_agent), dialog.getMessage());
  }

  @Test public void git已装时ensureGit直接执行() throws IOException {
    TestProjectActivity activity = launch();
    boolean[] ran = {false};
    activity.ensureGit(() -> ran[0] = true);
    assertTrue(ran[0]);
    assertNull(activity.ui.getDialog());
  }

  @Test public void git未装时ensureGit提示去安装并定位环境tab() throws IOException {
    TestProjectActivity activity = launch();
    activity.gitInstalled = false;
    activity.ensureGit(() -> {});
    DialogState.Confirm dialog = (DialogState.Confirm) activity.ui.getDialog();
    assertNotNull(dialog);
    assertEquals(context.getString(R.string.git_missing_title), dialog.getTitle());

    dialog.getOnConfirm().run();
    ShadowActivity.IntentForResult started =
        Shadows.shadowOf(activity).getNextStartedActivityForResult();
    assertNotNull(started);
    assertEquals(SettingsActivity.class.getName(), started.intent.getComponent().getClassName());
    assertEquals(1, started.intent.getIntExtra(SettingsActivity.EXTRA_TAB, 0));
  }

  @Test public void 输出弹窗完成后展示结果并允许关闭() throws Exception {
    TestProjectActivity activity = launch();
    activity.runWithOutputDialog("执行", () -> "done-output", null);
    DialogState.Output running = (DialogState.Output) activity.ui.getDialog();
    assertNotNull(running);
    assertTrue(running.getBusy());
    assertEquals(context.getString(R.string.project_running), running.getText());

    // 后台线程结束后经 runOnUiThread 投递回调，轮询排空主线程消息
    for (int i = 0; i < 100; i++) {
      Shadows.shadowOf(Looper.getMainLooper()).idle();
      if (!((DialogState.Output) activity.ui.getDialog()).getBusy()) break;
      Thread.sleep(10);
    }
    DialogState.Output done = (DialogState.Output) activity.ui.getDialog();
    assertFalse(done.getBusy());
    assertEquals("done-output", done.getText());
  }

  @Test public void git提交菜单项进入提交流程() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("web", "Git 仓库");
    ((DialogState.Menu) openActions(activity, "web", "Git 仓库")).getOnSelect().accept("git-commit");
    assertEquals(Projects.resolveWorkspace(activity.workspace) + "/web", activity.commitDir);
  }

  @Test public void git历史记录菜单项进入历史流程() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("web", "Git 仓库");
    ((DialogState.Menu) openActions(activity, "web", "Git 仓库")).getOnSelect().accept("git-log");
    assertEquals(Projects.resolveWorkspace(activity.workspace) + "/web", activity.logDir);
  }

  @Test public void 非git项目操作菜单无拉取推送() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("plain", "Node.js");
    DialogState.Menu menu = (DialogState.Menu) openActions(activity, "plain", "Node.js");
    assertEquals(2, menu.getItems().size());
    assertEquals("agent:testagent", menu.getItems().get(0).getKey());
    assertEquals(context.getString(R.string.project_open_with_format, "测试 Agent"),
        menu.getItems().get(0).getLabel());
    assertEquals("delete", menu.getItems().get(1).getKey());
    assertEquals(context.getString(R.string.project_action_delete_menu), menu.getItems().get(1).getLabel());
  }

  @Test public void 提交弹窗文件默认全选且缺提交信息不提交() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("web", "Git 仓库");
    DialogState.Checklist dialog = (DialogState.Checklist) activity.showCommitDialog(
        "web", "/root/work/web", List.of("a.txt", "b.txt"));
    assertEquals(2, dialog.getOptions().size());
    assertEquals(2, dialog.getInitialSelected().size());
    assertTrue(dialog.getInitialSelected().contains(0));
    assertTrue(dialog.getInitialSelected().contains(1));

    dialog.getOnConfirm().accept(List.of("a.txt"), "");
    assertEquals(context.getString(R.string.project_commit_need_message),
        activity.snacker.lastSnack().getMessage());
    assertSame(dialog, activity.ui.getDialog());

    dialog.getOnConfirm().accept(List.of(), "fix");
    assertEquals(context.getString(R.string.project_commit_need_file),
        activity.snacker.lastSnack().getMessage());
    assertSame(dialog, activity.ui.getDialog());
  }

  @Test public void 删除项目需两次确认才执行() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("web", "Git 仓库");
    assertNull(activity.deletedDir);

    String dir = Projects.resolveWorkspace(activity.workspace) + "/web";
    DialogState.Confirm first = activity.confirmDeleteProject("web", dir);
    assertEquals(context.getString(R.string.project_action_delete_confirm, "web"), first.getMessage());

    first.getOnConfirm().run();
    DialogState.Confirm second = (DialogState.Confirm) activity.ui.getDialog();
    assertNotNull(second);
    assertEquals(context.getString(R.string.project_action_delete_confirm2, "web"), second.getMessage());

    second.getOnConfirm().run();
    assertEquals(dir, activity.deletedDir);
    assertNull(activity.ui.getDialog());
  }

  @Test public void android项目操作菜单运行在首位() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("app", "Android · Gradle");
    DialogState.Menu menu = (DialogState.Menu) openActions(activity, "app", "Android · Gradle");
    // 运行提到首位，其后直接 Agent 打开，末尾删除；无 Git 项
    assertEquals("run", menu.getItems().get(0).getKey());
    assertEquals(context.getString(R.string.project_action_run), menu.getItems().get(0).getLabel());
    assertEquals("agent:testagent", menu.getItems().get(1).getKey());
    assertEquals(context.getString(R.string.project_open_with_format, "测试 Agent"),
        menu.getItems().get(1).getLabel());
    assertEquals("delete", menu.getItems().get(2).getKey());
    assertEquals(context.getString(R.string.project_action_delete_menu), menu.getItems().get(2).getLabel());
    assertEquals(3, menu.getItems().size());
  }

  @Test public void android且Git项目运行首位Git项随后() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("app", "Android · Gradle · Git 仓库");
    DialogState.Menu menu =
        (DialogState.Menu) openActions(activity, "app", "Android · Gradle · Git 仓库");
    // 运行占首项，其后 Git 四项，末位删除；以 key 区分
    assertEquals("run", menu.getItems().get(0).getKey());
    assertEquals(context.getString(R.string.project_action_run), menu.getItems().get(0).getLabel());
    assertEquals("git-pull", menu.getItems().get(1).getKey());
    assertEquals(context.getString(R.string.project_action_pull), menu.getItems().get(1).getLabel());
    assertEquals("git-push", menu.getItems().get(2).getKey());
    assertEquals("git-commit", menu.getItems().get(3).getKey());
    assertEquals("git-log", menu.getItems().get(4).getKey());
    assertEquals("delete", menu.getItems().get(menu.getItems().size() - 1).getKey());
    assertEquals(context.getString(R.string.project_action_delete_menu),
        menu.getItems().get(menu.getItems().size() - 1).getLabel());
  }

  @Test public void vite项目操作菜单运行在首位() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("web", "Vite · Node.js · Git 仓库");
    DialogState.Menu menu =
        (DialogState.Menu) openActions(activity, "web", "Vite · Node.js · Git 仓库");
    assertEquals("run", menu.getItems().get(0).getKey());
    assertEquals(context.getString(R.string.project_action_run), menu.getItems().get(0).getLabel());
  }

  @Test public void vite依赖脚本有lock用ci无lock回退install() {
    String script = ProjectActivity.viteDepsScript();
    // 有 lock：走 npm ci 冻结依赖
    assertTrue(script.contains("npm ci"));
    assertTrue(script.contains("package-lock.json"));
    // 无 lock 分支：回退 npm install（info 以便在终端看关键日志）
    assertTrue(script.contains("npm install --loglevel info"));
    // 两个分支互斥：ci 在 if 内、install 在 else 内
    assertTrue(script.indexOf("npm ci") < script.indexOf("else"));
    assertTrue(script.indexOf("else") < script.indexOf("npm install"));
  }
}
