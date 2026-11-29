package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.content.Context;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;

import androidx.appcompat.view.menu.MenuBuilder;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** 项目启动页右上角菜单：条目只为「设置 / 退出」，复用终端页的退出项与文案。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ProjectMenuTest {
  private final Context context = RuntimeEnvironment.getApplication();

  private Menu inflateProjectMenu() {
    Menu menu = new MenuBuilder(context);
    new MenuInflater(context).inflate(R.menu.project, menu);
    return menu;
  }

  @Test public void 菜单只有设置和退出两项() {
    Menu menu = inflateProjectMenu();
    assertEquals(2, menu.size());
    assertEquals(R.id.action_settings, menu.getItem(0).getItemId());
    assertEquals(R.id.menu_exit, menu.getItem(1).getItemId());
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
}
