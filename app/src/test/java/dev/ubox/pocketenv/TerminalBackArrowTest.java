package dev.ubox.pocketenv;

import static org.junit.Assert.assertFalse;
import dev.ubox.pocketenv.activity.TerminalActivity;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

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
 * 终端页返回行为：抽屉展开时先关抽屉、未展开时退回上一页（finish）。
 *
 * <p>外壳已迁移 Compose，抽屉状态由 {@link TerminalActivity#ui} 承载，
 * 这里直接验证 Activity 的回调语义（Compose 侧手势同步走同一 setDrawerOpen）。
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

  /** 抽屉展开时点箭头：不退出终端页，改为关闭抽屉。 */
  @Test public void 抽屉展开时点箭头不退出终端页() throws IOException {
    TerminalActivity activity = launchTerminal();
    activity.onDrawerChanged(true);
    assertTrue(activity.ui.getDrawerOpen());

    assertTrue(activity.onSupportNavigateUp());
    assertFalse(activity.isFinishing());
    assertFalse(activity.ui.getDrawerOpen());
  }

  /** 抽屉关闭时点箭头：退回上一页（finish），不能空转。 */
  @Test public void 抽屉关闭时点箭头退出终端页() throws IOException {
    TerminalActivity activity = launchTerminal();
    assertTrue(activity.onSupportNavigateUp());
    assertTrue(activity.isFinishing());
  }

  /** Compose 返回回调与系统返回键共用同一入口。 */
  @Test public void 返回回调关闭展开的抽屉() throws IOException {
    TerminalActivity activity = launchTerminal();
    activity.onDrawerChanged(true);

    activity.onBack();
    assertFalse(activity.isFinishing());
    assertFalse(activity.ui.getDrawerOpen());
  }
}
