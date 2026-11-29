package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.ViewGroup;

import androidx.appcompat.view.menu.MenuBuilder;
import androidx.appcompat.widget.Toolbar;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.io.File;

/** 项目启动页右上角菜单：依次为「设置 / 打开终端 / 退出」，复用终端页的退出项与文案。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ProjectMenuTest {
  private final Context context = RuntimeEnvironment.getApplication();

  private Menu inflateProjectMenu() {
    Menu menu = new MenuBuilder(context);
    new MenuInflater(context).inflate(R.menu.project, menu);
    return menu;
  }

  @Test public void 菜单依次是设置打开终端退出() {
    Menu menu = inflateProjectMenu();
    assertEquals(3, menu.size());
    assertEquals(R.id.action_settings, menu.getItem(0).getItemId());
    assertEquals(R.id.action_open_terminal, menu.getItem(1).getItemId());
    assertEquals(R.id.menu_exit, menu.getItem(2).getItemId());
  }

  @Test public void 退出项复用终端页文案() {
    MenuItem exit = inflateProjectMenu().findItem(R.id.menu_exit);
    assertNotNull(exit);
    assertEquals(context.getString(R.string.terminal_menu_exit), exit.getTitle().toString());
  }

  @Test public void 设置项复用通用文案() {
    MenuItem settings = inflateProjectMenu().findItem(R.id.action_settings);
    assertNotNull(settings);
    assertEquals(context.getString(R.string.menu_settings), settings.getTitle().toString());
  }

  @Test public void 打开终端项使用项目页文案() {
    MenuItem terminal = inflateProjectMenu().findItem(R.id.action_open_terminal);
    assertNotNull(terminal);
    assertEquals(context.getString(R.string.project_open_terminal), terminal.getTitle().toString());
  }

  @Test public void 点打开终端跳转到终端页() {
    ProjectActivity activity = Robolectric.buildActivity(ProjectActivity.class).setup().get();
    assertTrue(activity.onOptionsItemSelected(
        inflateProjectMenu().findItem(R.id.action_open_terminal)));
    Intent intent = Shadows.shadowOf(activity).getNextStartedActivity();
    assertNotNull(intent);
    assertEquals(TerminalActivity.class.getName(), intent.getComponent().getClassName());
  }

  @Test public void 安装流程不填充右上角菜单() {
    ProjectActivity activity = Robolectric.buildActivity(ProjectActivity.class).setup().get();
    Menu menu = new MenuBuilder(activity);
    assertFalse(activity.onCreateOptionsMenu(menu));
    assertEquals(0, menu.size());
  }

  @Test public void 已安装时启动台填充右上角菜单() throws Exception {
    // 造出 rootfs 已安装的假象，让 onCreate 直接走 showHub() 而非首次安装流程
    File rootfs = new File(context.getFilesDir(), "ubox/rootfs");
    File bin = new File(rootfs, "bin");
    assertTrue(bin.mkdirs() || bin.isDirectory());
    assertTrue(new File(rootfs, ".ubox-installed").createNewFile());
    assertTrue(new File(rootfs, "bin/bash").createNewFile());

    ProjectActivity activity = Robolectric.buildActivity(ProjectActivity.class).setup().get();
    ViewGroup content = activity.findViewById(android.R.id.content);
    Toolbar toolbar = (Toolbar) ((ViewGroup) content.getChildAt(0)).getChildAt(0);
    assertEquals(3, toolbar.getMenu().size());
    assertNotNull(toolbar.getMenu().findItem(R.id.action_settings));
    assertNotNull(toolbar.getMenu().findItem(R.id.action_open_terminal));
    assertNotNull(toolbar.getMenu().findItem(R.id.menu_exit));
  }
}
