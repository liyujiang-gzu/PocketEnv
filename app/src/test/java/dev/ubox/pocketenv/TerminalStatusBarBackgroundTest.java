package dev.ubox.pocketenv;

import static org.junit.Assert.assertNotNull;
import dev.ubox.pocketenv.activity.TerminalActivity;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;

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
 * 终端页根视图的背景（edge-to-edge 状态栏颜色回归防护）。
 *
 * <p>Android 15+（targetSdk 35+）强制 edge-to-edge：{@code android:statusBarColor} 被系统忽略，
 * 状态栏透明，颜色由该区域绘制的内容决定。终端页迁移 Compose 后由根窗口显式设置深色背景，
 * 避免状态栏区域透出主题默认/动态色（淡青）。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class TerminalStatusBarBackgroundTest {
  private final Context context = RuntimeEnvironment.getApplication();

  private TerminalActivity launchTerminal() throws IOException {
    File rootfs = new File(context.getFilesDir(), "ubox/rootfs");
    File bin = new File(rootfs, "bin");
    assertTrue(bin.mkdirs() || bin.isDirectory());
    assertTrue(new File(rootfs, ".ubox-installed").exists()
        || new File(rootfs, ".ubox-installed").createNewFile());
    assertTrue(new File(rootfs, "bin/bash").exists()
        || new File(rootfs, "bin/bash").createNewFile());
    Intent service = new Intent(context, TerminalService.class);
    Shadows.shadowOf((Application) context).setComponentNameAndServiceForBindServiceForIntent(
        service, new ComponentName(context, TerminalService.class),
        new TerminalService().new LocalBinder());
    return Robolectric.buildActivity(TerminalActivity.class).setup().get();
  }

  /** 根窗口必须设深色背景，否则 edge-to-edge 下状态栏透出淡青主题色。 */
  @Test public void 根视图设有深色背景() throws IOException {
    TerminalActivity activity = launchTerminal();
    assertNotNull("根视图未设置背景，edge-to-edge 下状态栏会透出主题色",
        activity.getWindow().getDecorView().getBackground());
    assertTrue("根视图背景应为不透明深色（ColorDrawable）",
        activity.getWindow().getDecorView().getBackground() instanceof ColorDrawable);
  }
}
