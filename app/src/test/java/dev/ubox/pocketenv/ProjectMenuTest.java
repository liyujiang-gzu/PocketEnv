package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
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

import java.io.File;
import java.io.IOException;

import dev.ubox.pocketenv.model.Projects;

/** 项目台顶栏回调：设置 / 打开终端 / 退出；未安装时保持安装流程。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ProjectMenuTest {
  private final Context context = RuntimeEnvironment.getApplication();

  private void fakeInstalled() throws IOException {
    File rootfs = new File(context.getFilesDir(), "ubox/rootfs");
    File bin = new File(rootfs, "bin");
    assertTrue(bin.mkdirs() || bin.isDirectory());
    assertTrue(new File(rootfs, ".ubox-installed").exists()
        || new File(rootfs, ".ubox-installed").createNewFile());
    assertTrue(new File(rootfs, "bin/bash").exists()
        || new File(rootfs, "bin/bash").createNewFile());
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

  @Test public void 点打开终端跳转到终端页() throws IOException {
    fakeInstalled();
    ProjectActivity activity = Robolectric.buildActivity(ProjectActivity.class).setup().get();
    activity.onOpenTerminal();
    Intent intent = Shadows.shadowOf(activity).getNextStartedActivity();
    assertNotNull(intent);
    assertEquals(TerminalActivity.class.getName(), intent.getComponent().getClassName());
  }

  @Test public void 打开设置等待结果() throws IOException {
    fakeInstalled();
    ProjectActivity activity = Robolectric.buildActivity(ProjectActivity.class).setup().get();
    activity.onOpenSettings();
    ShadowActivity.IntentForResult started =
        Shadows.shadowOf(activity).getNextStartedActivityForResult();
    assertNotNull(started);
    assertEquals(SettingsActivity.class.getName(), started.intent.getComponent().getClassName());
    assertEquals(ProjectActivity.REQUEST_SETTINGS, started.requestCode);
  }

  @Test public void 退出项弹出终端页同款确认弹窗() throws IOException {
    fakeInstalled();
    ProjectActivity activity = Robolectric.buildActivity(ProjectActivity.class).setup().get();
    activity.onExit();
    AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(dialog);
    View decor = dialog.getWindow().getDecorView();
    assertNotNull(findText(decor, context.getString(R.string.terminal_exit_title)));
  }

  @Test public void 已安装时项目台载入工作区() throws IOException {
    fakeInstalled();
    ProjectActivity activity = Robolectric.buildActivity(ProjectActivity.class).setup().get();
    assertEquals(Projects.DEFAULT_WORKSPACE, activity.ui.getWorkspace());
  }

  @Test public void 安装流程不载入项目台() {
    ProjectActivity activity = Robolectric.buildActivity(ProjectActivity.class).setup().get();
    assertEquals("", activity.ui.getWorkspace());
  }
}
