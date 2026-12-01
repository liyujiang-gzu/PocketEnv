package dev.ubox.pocketenv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.MenuItem;
import android.view.View;
import android.view.Window;

import androidx.appcompat.view.menu.ActionMenuItem;
import androidx.appcompat.widget.Toolbar;
import androidx.drawerlayout.widget.DrawerLayout;

import dev.ubox.pocketenv.runtime.TerminalService;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;

/**
 * 终端标题栏返回箭头的行为：抽屉展开时先关抽屉、未展开时退回上一页（finish）。
 *
 * <p>AppCompat 的接线是「箭头点击 → onMenuItemSelected(android.R.id.home) →
 * onSupportNavigateUp()」，因此覆写点必须是 {@code onSupportNavigateUp()}；
 * 这里用真实菜单项回调覆盖这条路径，避免再次误覆写 {@code onNavigateUp()}。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class TerminalBackArrowTest {
  private final Context context = RuntimeEnvironment.getApplication();

  private TerminalActivity launchTerminal() throws IOException {
    File rootfs = new File(context.getFilesDir(), "ubox/rootfs");
    File bin = new File(rootfs, "bin");
    assertTrue(bin.mkdirs() || bin.isDirectory());
    assertTrue(new File(rootfs, ".ubox-installed").exists()
        || new File(rootfs, ".ubox-installed").createNewFile());
    assertTrue(new File(rootfs, "bin/bash").exists()
        || new File(rootfs, "bin/bash").createNewFile());
    // 给 bindService 一个空壳 binder，避免 setup() 时 null binder 触发 onServiceConnected 崩溃
    Intent service = new Intent(context, TerminalService.class);
    Shadows.shadowOf((Application) context).setComponentNameAndServiceForBindServiceForIntent(
        service, new ComponentName(context, TerminalService.class),
        new TerminalService().new LocalBinder());
    return Robolectric.buildActivity(TerminalActivity.class).setup().get();
  }

  /** 构造 Toolbar 箭头点击时 AppCompat 投递的 home 菜单项。 */
  private static MenuItem homeItem(Context context) {
    return new ActionMenuItem(context, 0, android.R.id.home, 0, 0, context.getString(R.string.app_name));
  }

  @Test public void 标题栏显示返回箭头() throws IOException {
    TerminalActivity activity = launchTerminal();
    Toolbar toolbar = activity.findViewById(R.id.toolbar);
    assertNotNull(toolbar.getNavigationIcon());
  }

  /** 真实点击路径：home 菜单项回调应触发 onSupportNavigateUp 并退出终端页。 */
  @Test public void 标题栏箭头点击经home菜单项退出终端页() throws IOException {
    TerminalActivity activity = launchTerminal();
    assertTrue(activity.onMenuItemSelected(Window.FEATURE_OPTIONS_PANEL, homeItem(activity)));
    assertTrue(activity.isFinishing());
  }

  /** 抽屉展开时点箭头：不退出终端页（关抽屉交给 DrawerLayout，动画不在 Robolectric 覆盖范围）。 */
  @Test public void 抽屉展开时点箭头不退出终端页() throws IOException {
    TerminalActivity activity = launchTerminal();
    DrawerLayout drawerLayout = activity.findViewById(R.id.root);
    View sessionDrawer = activity.findViewById(R.id.session_drawer);
    drawerLayout.openDrawer(sessionDrawer, false); // 无动画，使打开状态同步生效（测试布置）
    assertTrue(drawerLayout.isDrawerOpen(sessionDrawer));

    assertTrue(activity.onSupportNavigateUp());
    // 核心行为：抽屉开着点箭头不应退出终端页（关抽屉交给 DrawerLayout）
    assertFalse(activity.isFinishing());
  }

  /** 抽屉关闭时点箭头：退回上一页（finish），不能空转。 */
  @Test public void 抽屉关闭时点箭头退出终端页() throws IOException {
    TerminalActivity activity = launchTerminal();
    assertTrue(activity.onSupportNavigateUp());
    assertTrue(activity.isFinishing());
  }
}
