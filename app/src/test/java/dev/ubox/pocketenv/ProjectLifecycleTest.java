package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Dialog;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import java.io.File;
import java.io.IOException;

/** 项目页生命周期：回到项目台刷新列表、返回键弹退出确认。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ProjectLifecycleTest {
  private final Context context = RuntimeEnvironment.getApplication();

  /** 覆写刷新以计数，避免启动真实后台扫描线程。 */
  public static class CountingProjectActivity extends ProjectActivity {
    int refreshCount;

    @Override
    void refreshProjects() {
      refreshCount++;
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

  @Test public void 项目台按返回键弹出退出确认弹窗() throws IOException {
    fakeInstalled();
    ProjectActivity activity = Robolectric.buildActivity(ProjectActivity.class).setup().get();
    activity.getOnBackPressedDispatcher().onBackPressed();
    Dialog dialog = ShadowDialog.getLatestDialog();
    assertNotNull(dialog);
    View decor = dialog.getWindow().getDecorView();
    assertNotNull(findText(decor, context.getString(R.string.terminal_exit_title)));
    assertNotNull(findText(decor, context.getString(R.string.terminal_exit_message)));
  }
}
