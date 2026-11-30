package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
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
    File rootfs = new File(context.getFilesDir(), "ubox/rootfs");
    File bin = new File(rootfs, "bin");
    assertTrue(bin.mkdirs() || bin.isDirectory());
    assertTrue(new File(rootfs, ".ubox-installed").exists()
        || new File(rootfs, ".ubox-installed").createNewFile());
    assertTrue(new File(rootfs, "bin/bash").exists()
        || new File(rootfs, "bin/bash").createNewFile());
    return Robolectric.buildActivity(ProjectActivity.class).setup().get();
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

  @Test public void 点新建项目弹出三种模板菜单() throws IOException {
    ListView list = openMenu(launchHub()).getListView();
    assertEquals(3, list.getAdapter().getCount());
    assertEquals(context.getString(R.string.project_template_vue), list.getAdapter().getItem(0).toString());
    assertEquals(context.getString(R.string.project_template_android), list.getAdapter().getItem(1).toString());
    assertEquals(context.getString(R.string.project_template_goio), list.getAdapter().getItem(2).toString());
  }

  @Test public void 选择模板提示开发中敬请期待() throws IOException {
    ProjectActivity activity = launchHub();
    ListView list = openMenu(activity).getListView();
    list.performItemClick(null, 1, 0);
    assertEquals(context.getString(R.string.project_coming_soon), ShadowToast.getTextOfLatestToast());
    assertFalse(activity.isFinishing());
  }
}
