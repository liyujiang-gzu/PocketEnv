package dev.ubox.pocketenv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.widget.Toolbar;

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
import java.util.concurrent.atomic.AtomicBoolean;

/** 终端标题栏返回箭头：与物理返回键共用一套「抽屉优先」的返回逻辑。 */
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

  @Test public void 点箭头交给返回键回调处理而不是直接退出() throws IOException {
    TerminalActivity activity = launchTerminal();
    AtomicBoolean handled = new AtomicBoolean(false);
    // 代表「抽屉已展开」时启用的回调：箭头必须走 dispatcher，不能像设置页那样直接 finish
    activity.getOnBackPressedDispatcher().addCallback(activity, new OnBackPressedCallback(true) {
      @Override public void handleOnBackPressed() {
        handled.set(true);
      }
    });

    assertTrue(activity.onNavigateUp());
    assertTrue(handled.get());
    assertFalse(activity.isFinishing());
  }

  @Test public void 抽屉关闭时点箭头退出终端页() throws IOException {
    TerminalActivity activity = launchTerminal();
    assertTrue(activity.onNavigateUp());
    assertTrue(activity.isFinishing());
  }
}
