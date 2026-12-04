package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import dev.ubox.pocketenv.activity.ProjectActivity;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;

import java.io.File;
import java.io.IOException;

import dev.ubox.pocketenv.ui.compose.components.DialogState;

/** 项目页「新建项目」入口：模板菜单 + 名称输入 + Vue 3 创建校验。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class NewProjectMenuTest {
  private final Context context = RuntimeEnvironment.getApplication();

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
    public void createVue3Project(String name) {
      createdName = name;
    }
  }

  private DialogState.Menu openMenu(ProjectActivity activity) {
    activity.onNewProject();
    DialogState.Menu menu = (DialogState.Menu) activity.ui.getDialog();
    assertNotNull(menu);
    return menu;
  }

  @Test public void 点新建项目弹出八种模板菜单_Vue3在首位() throws IOException {
    DialogState.Menu menu = openMenu(launch(ProjectActivity.class));
    assertEquals(8, menu.getItems().size());
    assertEquals(context.getString(R.string.project_template_vue), menu.getItems().get(0));
    assertEquals(context.getString(R.string.project_template_springboot), menu.getItems().get(1));
    assertEquals(context.getString(R.string.project_template_uniappx), menu.getItems().get(2));
    assertEquals(context.getString(R.string.project_template_goframe), menu.getItems().get(3));
    assertEquals(context.getString(R.string.project_template_react), menu.getItems().get(4));
    assertEquals(context.getString(R.string.project_template_php), menu.getItems().get(5));
    assertEquals(context.getString(R.string.project_template_android), menu.getItems().get(6));
    assertEquals(context.getString(R.string.project_template_goio), menu.getItems().get(7));
  }

  @Test public void 选择非Vue3模板提示开发中敬请期待() throws IOException {
    ProjectActivity activity = launch(ProjectActivity.class);
    openMenu(activity).getOnSelect().accept(1);
    assertEquals(context.getString(R.string.project_coming_soon), ShadowToast.getTextOfLatestToast());
    assertNull(activity.ui.getDialog());
  }

  @Test public void 选择Vue3模板弹出项目名称输入框() throws IOException {
    ProjectActivity activity = launch(ProjectActivity.class);
    openMenu(activity).getOnSelect().accept(0);
    DialogState.Input dialog = (DialogState.Input) activity.ui.getDialog();
    assertNotNull(dialog);
    assertEquals(context.getString(R.string.project_new_vue3_title), dialog.getTitle());
  }

  @Test public void 合法项目名触发Vue3创建() throws IOException {
    CapturingProjectActivity activity = launch(CapturingProjectActivity.class);
    openMenu(activity).getOnSelect().accept(0);
    DialogState.Input dialog = (DialogState.Input) activity.ui.getDialog();
    dialog.getOnConfirm().accept("web-app");
    assertEquals("web-app", activity.createdName);
    assertNull(activity.ui.getDialog());
  }

  @Test public void 非法项目名提示且不创建() throws IOException {
    CapturingProjectActivity activity = launch(CapturingProjectActivity.class);
    openMenu(activity).getOnSelect().accept(0);
    DialogState.Input dialog = (DialogState.Input) activity.ui.getDialog();
    dialog.getOnConfirm().accept("a b");
    assertEquals(context.getString(R.string.project_name_invalid), ShadowToast.getTextOfLatestToast());
    assertNull(activity.createdName);
    assertSame(dialog, activity.ui.getDialog());
  }
}
