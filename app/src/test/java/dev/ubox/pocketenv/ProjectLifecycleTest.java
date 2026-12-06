package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import dev.ubox.pocketenv.activity.ProjectActivity;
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
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;
import java.util.function.Consumer;

import dev.ubox.pocketenv.ui.ConsentSection;
import dev.ubox.pocketenv.ui.compose.components.DialogState;

/** 项目页生命周期：回到项目台刷新列表、返回键弹退出确认。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ProjectLifecycleTest {
  private final Context context = RuntimeEnvironment.getApplication();

  /** 首次启动同意弹窗与项目台流程独立：预先同意隐私弹窗，专注项目台行为。 */
  @org.junit.Before public void grantConsent() {
    ConsentSection.setConsentGranted(context, true);
  }

  /** 覆写刷新以计数，避免启动真实后台扫描线程。 */
  public static class CountingProjectActivity extends ProjectActivity {
    int refreshCount;

    @Override
    public void refreshProjects() {
      refreshCount++;
    }
  }

  /** 注入 git 安装状态，并屏蔽真实工作区扫描与 agent 检测。 */
  public static class GitPromptActivity extends ProjectActivity {
    ProjectActivity.GitState gitState = ProjectActivity.GitState.MISSING;

    @Override
    public void checkGitInstalled(Consumer<ProjectActivity.GitState> callback) {
      callback.accept(gitState);
    }

    @Override
    public void refreshProjects() { }

    @Override
    public void refreshAgents() { }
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

  @Test public void 重新进入项目台会刷新项目列表() throws IOException {
    fakeInstalled();
    ActivityController<CountingProjectActivity> controller =
        Robolectric.buildActivity(CountingProjectActivity.class).setup();
    CountingProjectActivity activity = controller.get();
    int before = activity.refreshCount;
    controller.pause().resume();
    assertEquals(before + 1, activity.refreshCount);
  }

  @Test public void 安装流程不因resume刷新项目列表() {
    ActivityController<CountingProjectActivity> controller =
        Robolectric.buildActivity(CountingProjectActivity.class).setup();
    CountingProjectActivity activity = controller.get();
    assertEquals(0, activity.refreshCount);
    controller.pause().resume();
    assertEquals(0, activity.refreshCount);
  }

  @Test public void 点取消会关闭引导安装弹窗() throws IOException {
    fakeInstalled();
    GitPromptActivity activity = Robolectric.buildActivity(GitPromptActivity.class).setup().get();
    activity.showGitMissingDialog();
    DialogState.Confirm dialog = (DialogState.Confirm) activity.ui.getDialog();
    assertNotNull(dialog);
    dialog.getOnDismiss().run();
    assertNull(activity.ui.getDialog());
  }

  @Test public void 首次进入未装会弹引导安装弹窗() throws IOException {
    fakeInstalled();
    GitPromptActivity activity = Robolectric.buildActivity(GitPromptActivity.class).setup().get();
    DialogState.Confirm dialog = (DialogState.Confirm) activity.ui.getDialog();
    assertNotNull(dialog);
    assertEquals(context.getString(R.string.git_missing_title), dialog.getTitle());
  }

  @Test public void 首次进入已装不弹引导安装弹窗() throws IOException {
    fakeInstalled();
    ActivityController<GitPromptActivity> controller =
        Robolectric.buildActivity(GitPromptActivity.class);
    controller.get().gitState = ProjectActivity.GitState.INSTALLED;
    controller.setup();
    assertNull(controller.get().ui.getDialog());
  }

  @Test public void 返回项目台已装会关闭引导安装弹窗() throws IOException {
    fakeInstalled();
    ActivityController<GitPromptActivity> controller =
        Robolectric.buildActivity(GitPromptActivity.class).setup();
    DialogState dialog = controller.get().ui.getDialog();
    assertNotNull(dialog);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    controller.get().gitState = ProjectActivity.GitState.INSTALLED;
    controller.pause().resume();
    assertNull(controller.get().ui.getDialog());
  }

  @Test public void 返回项目台未装不重复弹窗() throws IOException {
    fakeInstalled();
    ActivityController<GitPromptActivity> controller =
        Robolectric.buildActivity(GitPromptActivity.class).setup();
    DialogState dialog = controller.get().ui.getDialog();
    assertNotNull(dialog);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    controller.pause().resume();
    assertSame(dialog, controller.get().ui.getDialog());
  }

  @Test public void 进入检测失败不弹引导安装弹窗() throws IOException {
    fakeInstalled();
    ActivityController<GitPromptActivity> controller =
        Robolectric.buildActivity(GitPromptActivity.class);
    controller.get().gitState = ProjectActivity.GitState.UNKNOWN;
    controller.setup();
    assertNull(controller.get().ui.getDialog());
  }

  @Test public void 项目台按返回键弹出退出确认弹窗() throws IOException {
    fakeInstalled();
    ProjectActivity activity = Robolectric.buildActivity(ProjectActivity.class).setup().get();
    activity.getOnBackPressedDispatcher().onBackPressed();
    DialogState.Confirm confirm = (DialogState.Confirm) activity.ui.getDialog();
    assertNotNull(confirm);
    assertEquals(context.getString(R.string.terminal_exit_title), confirm.getTitle());
    assertEquals(context.getString(R.string.terminal_exit_message), confirm.getMessage());
  }
}
