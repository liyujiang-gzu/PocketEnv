package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowToast;

import java.io.File;
import java.io.IOException;

/** 项目页「新建项目」入口：标题右侧按钮 + 模板占位提示。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class NewProjectMenuTest {
  private final Context context = RuntimeEnvironment.getApplication();

  private ProjectActivity launchHub() throws IOException {
    return launch(ProjectActivity.class);
  }

  private <T extends ProjectActivity> T launch(Class<T> type) throws IOException {
    File rootfs = new File(context.getFilesDir(), "ubox/rootfs");
    File bin = new File(rootfs, "bin");
    assertTrue(bin.mkdirs() || bin.isDirectory());
    assertTrue(new File(rootfs, ".ubox-installed").exists()
        || new File(rootfs, ".ubox-installed").createNewFile());
    assertTrue(new File(rootfs, "bin/bash").exists()
        || new File(rootfs, "bin/bash").createNewFile());
    return Robolectric.buildActivity(type).setup().get();
  }

  /** 捕获创建调用，避免在单测里真跑 git/解压。 */
  public static class CapturingProjectActivity extends ProjectActivity {
    String createdName;

    @Override
    void createVue3Project(String name) {
      createdName = name;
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

  private static EditText findEditText(View root) {
    if (root instanceof EditText) return (EditText) root;
    if (root instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) root;
      for (int i = 0; i < group.getChildCount(); i++) {
        EditText found = findEditText(group.getChildAt(i));
        if (found != null) return found;
      }
    }
    return null;
  }

  private AlertDialog openMenu(ProjectActivity activity) {
    View button = findText(activity.findViewById(android.R.id.content),
        context.getString(R.string.project_new));
    assertNotNull(button);
    assertTrue(button.performClick());
    AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(dialog);
    return dialog;
  }

  @Test public void 项目标题右侧有新建项目按钮() throws IOException {
    assertNotNull(findText(launchHub().findViewById(android.R.id.content),
        context.getString(R.string.project_new)));
  }

  @Test public void 点新建项目弹出八种模板菜单_Vue3在首位() throws IOException {
    ListView list = openMenu(launchHub()).getListView();
    assertEquals(8, list.getAdapter().getCount());
    assertEquals(context.getString(R.string.project_template_vue), list.getAdapter().getItem(0).toString());
    assertEquals(context.getString(R.string.project_template_springboot), list.getAdapter().getItem(1).toString());
    assertEquals(context.getString(R.string.project_template_uniappx), list.getAdapter().getItem(2).toString());
    assertEquals(context.getString(R.string.project_template_goframe), list.getAdapter().getItem(3).toString());
    assertEquals(context.getString(R.string.project_template_react), list.getAdapter().getItem(4).toString());
    assertEquals(context.getString(R.string.project_template_php), list.getAdapter().getItem(5).toString());
    assertEquals(context.getString(R.string.project_template_android), list.getAdapter().getItem(6).toString());
    assertEquals(context.getString(R.string.project_template_goio), list.getAdapter().getItem(7).toString());
  }

  @Test public void 选择非Vue3模板提示开发中敬请期待() throws IOException {
    ProjectActivity activity = launchHub();
    ListView list = openMenu(activity).getListView();
    list.performItemClick(null, 1, 0);
    assertEquals(context.getString(R.string.project_coming_soon), ShadowToast.getTextOfLatestToast());
    assertFalse(activity.isFinishing());
  }

  @Test public void 选择Vue3模板弹出项目名称输入框() throws IOException {
    ProjectActivity activity = launchHub();
    ListView list = openMenu(activity).getListView();
    list.performItemClick(null, 0, 0);
    AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
    assertNotNull(dialog);
    assertNotNull(findText(dialog.getWindow().getDecorView(),
        context.getString(R.string.project_new_vue3_title)));
  }

  @Test public void 合法项目名触发Vue3创建() throws IOException {
    CapturingProjectActivity activity = launch(CapturingProjectActivity.class);
    ListView list = openMenu(activity).getListView();
    list.performItemClick(null, 0, 0);
    AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
    findEditText(dialog.getWindow().getDecorView()).setText("web-app");
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    assertEquals("web-app", activity.createdName);
  }

  @Test public void 非法项目名提示且不创建() throws IOException {
    CapturingProjectActivity activity = launch(CapturingProjectActivity.class);
    ListView list = openMenu(activity).getListView();
    list.performItemClick(null, 0, 0);
    AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
    findEditText(dialog.getWindow().getDecorView()).setText("a b");
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    assertEquals(context.getString(R.string.project_name_invalid), ShadowToast.getTextOfLatestToast());
    assertNull(activity.createdName);
  }
}
