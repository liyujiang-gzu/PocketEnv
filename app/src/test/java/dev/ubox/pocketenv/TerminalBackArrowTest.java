package dev.ubox.pocketenv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;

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
 * 终端标题栏返回箭头 {@link TerminalActivity#onNavigateUp()} 的行为：
 * 抽屉展开时先关抽屉、未展开时退回上一页（finish）。
 *
 * <p>只测方法逻辑本身——「箭头点击 → onSupportNavigateUp → onNavigateUp」这条 framework 接线由
 * AppCompat 提供，与设置页一致（设置页箭头可用），不在 Robolectric 覆盖范围。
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

  @Test public void 标题栏显示返回箭头() throws IOException {
    TerminalActivity activity = launchTerminal();
    Toolbar toolbar = activity.findViewById(R.id.toolbar);
    assertNotNull(toolbar.getNavigationIcon());
  }

  /** 抽屉展开时点箭头：不退出终端页（抽屉由 DrawerLayout 关闭，动画不在 Robolectric 覆盖范围）。 */
  @Test public void 抽屉展开时点箭头先关抽屉而不是直接退出() throws IOException {
    TerminalActivity activity = launchTerminal();
    DrawerLayout drawerLayout = activity.findViewById(R.id.root);
    View sessionDrawer = activity.findViewById(R.id.session_drawer);
    drawerLayout.openDrawer(sessionDrawer, false); // 无动画，使打开状态同步生效（测试布置）
    assertTrue(drawerLayout.isDrawerOpen(sessionDrawer));

    assertTrue(activity.onNavigateUp());
    // 核心行为：抽屉开着点箭头不应退出终端页（关抽屉交给 DrawerLayout）
    assertFalse(activity.isFinishing());
  }

  /** 抽屉关闭时点箭头：退回上一页（finish），不能空转。 */
  @Test public void 抽屉关闭时点箭头退出终端页() throws IOException {
    TerminalActivity activity = launchTerminal();
    assertTrue(activity.onNavigateUp());
    assertTrue(activity.isFinishing());
  }
}
