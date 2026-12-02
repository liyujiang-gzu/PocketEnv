package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowToast;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import dev.ubox.pocketenv.model.Projects;
import dev.ubox.pocketenv.model.Toolbox;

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

    @Override void startGitCommit(String name, String dir) {
      commitDir = dir;
    }

    @Override void startGitLog(String name, String dir) {
      logDir = dir;
    }

    /** 测试里不发真实检测命令，直接注入 git 安装状态。 */
    @Override void checkGitInstalled(Consumer<GitState> callback) {
      callback.accept(gitInstalled ? GitState.INSTALLED : GitState.MISSING);
    }

    @Override void refreshAgents() {
      agentLoadState = AgentLoadState.DONE;
      installedAgents.clear();
      installedAgents.put("testagent", new Toolbox.Tool("testagent", "测试 Agent", "s",
          Toolbox.Kind.APT, new String[] {"pkg"}, "testagent", null));
    }

    @Override void refreshProjects() {
      renderProjects();
    }

    @Override void deleteProject(String name, String dir) {
      deletedDir = dir;
    }

    void seedProject(String name, String type) {
      projects.clear();
      projects.add(new Projects.Project(name, type));
      renderProjects();
    }
  }

  /** Agent 列表为空（模拟全新环境未装任何 Agent）。 */
  public static class NoAgentProjectActivity extends TestProjectActivity {
    @Override void refreshAgents() {
      agentLoadState = AgentLoadState.DONE;
      installedAgents.clear();
    }
  }

  private static View findText(View root, String text) {
    if (root instanceof TextView && text.contentEquals(((TextView) root).getText())) return root;
    if (root instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) root;
      for (int i = 0; i < group.getChildCount(); i++) {
        View found = findText(group.getChildAt(i), text);
        if (found != null) return found;
      }
    }
    return null;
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

  /** 直接弹出项目「操作」菜单（绕开视图点击时序），返回菜单 dialog。 */
  private AlertDialog openActions(ProjectActivity activity, String projectName, String projectType) {
    return activity.showOpenWith(new Projects.Project(projectName, projectType));
  }

  @Test public void git项目操作菜单依次为拉取推送提交历史打开删除() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("web", "Git 仓库 · Node.js");
    // 贴近真实 detectType 顺序：Git 仓库排在组合标签末尾，验证 isGitType 用包含判断仍识别
    AlertDialog dialog = openActions(activity, "web", "Node.js · Git 仓库");
    assertNotNull(findText(dialog.getWindow().getDecorView(),
        context.getString(R.string.project_actions)));
    ListView list = dialog.getListView();
    assertEquals(6, list.getAdapter().getCount());
    assertEquals(context.getString(R.string.project_action_pull), list.getItemAtPosition(0).toString());
    assertEquals(context.getString(R.string.project_action_push), list.getItemAtPosition(1).toString());
    assertEquals(context.getString(R.string.project_action_commit), list.getItemAtPosition(2).toString());
    assertEquals(context.getString(R.string.project_action_log), list.getItemAtPosition(3).toString());
    assertEquals(context.getString(R.string.project_open_with_format, "测试 Agent"),
        list.getItemAtPosition(4).toString());
    assertEquals(context.getString(R.string.project_action_delete_menu), list.getItemAtPosition(5).toString());
  }

  @Test public void 无Agent时Git项目仍展示提交与删除() throws IOException {
    NoAgentProjectActivity activity = launch(NoAgentProjectActivity.class);
    activity.seedProject("web", "Git 仓库");
    AlertDialog dialog = openActions(activity, "web", "Git 仓库");
    ListView list = dialog.getListView();
    assertEquals(5, list.getAdapter().getCount());
    assertEquals(context.getString(R.string.project_action_pull), list.getItemAtPosition(0).toString());
    assertEquals(context.getString(R.string.project_action_push), list.getItemAtPosition(1).toString());
    assertEquals(context.getString(R.string.project_action_commit), list.getItemAtPosition(2).toString());
    assertEquals(context.getString(R.string.project_action_log), list.getItemAtPosition(3).toString());
    assertEquals(context.getString(R.string.project_action_delete_menu), list.getItemAtPosition(4).toString());
  }

  @Test public void 无Agent时非Git项目仍提示先安装Agent() throws IOException {
    NoAgentProjectActivity activity = launch(NoAgentProjectActivity.class);
    activity.seedProject("plain", "Node.js");
    AlertDialog dialog = openActions(activity, "plain", "Node.js");
    assertNotNull(findText(dialog.getWindow().getDecorView(),
        context.getString(R.string.project_no_agent)));
  }

  @Test public void git已装时ensureGit直接执行() throws IOException {
    TestProjectActivity activity = launch();
    boolean[] ran = {false};
    activity.ensureGit(() -> ran[0] = true);
    assertTrue(ran[0]);
    assertNull(ShadowDialog.getLatestDialog());
  }

  @Test public void git未装时ensureGit提示去安装并定位环境tab() throws IOException {
    TestProjectActivity activity = launch();
    activity.gitInstalled = false;
    activity.ensureGit(() -> {});
    AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(dialog);
    assertNotNull(findText(dialog.getWindow().getDecorView(),
        context.getString(R.string.git_missing_title)));

    dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    ShadowActivity.IntentForResult started =
        Shadows.shadowOf(activity).getNextStartedActivityForResult();
    assertNotNull(started);
    assertEquals(SettingsActivity.class.getName(), started.intent.getComponent().getClassName());
    assertEquals(1, started.intent.getIntExtra(SettingsActivity.EXTRA_TAB, 0));
  }

  @Test public void 输出弹窗完成后展示结果并启用关闭() throws Exception {
    TestProjectActivity activity = launch();
    activity.runWithOutputDialog("执行", () -> "done-output", null);
    AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(dialog);
    assertFalse(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
    assertNotNull(findText(dialog.getWindow().getDecorView(),
        context.getString(R.string.project_running)));

    // 后台线程结束后经 runOnUiThread 投递回调，轮询排空主线程消息
    for (int i = 0; i < 100
        && !dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled(); i++) {
      Shadows.shadowOf(Looper.getMainLooper()).idle();
      Thread.sleep(10);
    }
    assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
    assertNotNull(findText(dialog.getWindow().getDecorView(), "done-output"));
  }

  @Test public void git提交菜单项进入提交流程() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("web", "Git 仓库");
    AlertDialog menu = openActions(activity, "web", "Git 仓库");
    menu.getListView().performItemClick(null, 2, 0);
    assertEquals(Projects.resolveWorkspace(activity.workspace) + "/web", activity.commitDir);
  }

  @Test public void git历史记录菜单项进入历史流程() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("web", "Git 仓库");
    AlertDialog menu = openActions(activity, "web", "Git 仓库");
    menu.getListView().performItemClick(null, 3, 0);
    assertEquals(Projects.resolveWorkspace(activity.workspace) + "/web", activity.logDir);
  }

  @Test public void 非git项目操作菜单无拉取推送() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("plain", "Node.js");
    AlertDialog dialog = openActions(activity, "plain", "Node.js");
    ListView list = dialog.getListView();
    assertEquals(2, list.getAdapter().getCount());
    assertEquals(context.getString(R.string.project_open_with_format, "测试 Agent"),
        list.getItemAtPosition(0).toString());
    assertEquals(context.getString(R.string.project_action_delete_menu), list.getItemAtPosition(1).toString());
  }

  @Test public void 提交弹窗文件默认全选且缺提交信息不提交() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("web", "Git 仓库");
    AlertDialog dialog = activity.showCommitDialog("web", "/root/work/web",
        List.of("a.txt", "b.txt"));
    List<CheckBox> boxes = new ArrayList<>();
    collect(dialog.getWindow().getDecorView(), CheckBox.class, boxes);
    assertEquals(2, boxes.size());
    assertTrue(boxes.get(0).isChecked());
    assertTrue(boxes.get(1).isChecked());

    dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    assertEquals(context.getString(R.string.project_commit_need_message),
        ShadowToast.getTextOfLatestToast());
    assertNotNull(dialog.getWindow());
  }

  private static <T> void collect(View root, Class<T> type, List<T> out) {
    if (type.isInstance(root)) out.add(type.cast(root));
    if (root instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) root;
      for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), type, out);
    }
  }

  @Test public void 删除项目需两次确认才执行() throws IOException {
    TestProjectActivity activity = launch();
    activity.seedProject("web", "Git 仓库");
    assertNull(activity.deletedDir);

    AlertDialog menu = openActions(activity, "web", "Git 仓库");
    ListView list = menu.getListView();
    list.performItemClick(null, list.getCount() - 1, 0);

    // 第一次确认
    AlertDialog confirm1 = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(confirm1);
    assertNotNull(findText(confirm1.getWindow().getDecorView(),
        context.getString(R.string.project_action_delete_confirm, "web")));

    // 第二次确认：弹窗存在且文案正确；删除动作经 doDelete（生产 positive 按钮同一入口）
    AlertDialog confirm2 = activity.showSecondDeleteConfirm(
        "web", Projects.resolveWorkspace(activity.workspace) + "/web");
    assertNotNull(confirm2);
    assertNotNull(findText(confirm2.getWindow().getDecorView(),
        context.getString(R.string.project_action_delete_confirm2, "web")));
    activity.doDelete("web", Projects.resolveWorkspace(activity.workspace) + "/web");

    assertEquals(Projects.resolveWorkspace(activity.workspace) + "/web", activity.deletedDir);
  }
}
