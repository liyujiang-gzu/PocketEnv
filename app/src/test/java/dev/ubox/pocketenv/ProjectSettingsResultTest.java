package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import dev.ubox.pocketenv.activity.SettingsActivity;
import dev.ubox.pocketenv.activity.ProjectActivity;
import dev.ubox.pocketenv.activity.TerminalActivity;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;

import dev.ubox.pocketenv.runtime.Rootfs;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;

import java.io.File;
import java.io.IOException;

/** 项目页进设置页安装：设置页通过 result 回传命令，项目页必须消费并交给终端执行。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ProjectSettingsResultTest {
  private final Context context = RuntimeEnvironment.getApplication();

  /** 暴露 onActivityResult 以模拟设置页回传；重置只计数，不真正删除文件。 */
  public static class ResultProjectActivity extends ProjectActivity {
    int resetCount;

    @Override
    public void resetEnvironment() {
      resetCount++;
    }

    void deliver(int requestCode, int resultCode, Intent data) {
      onActivityResult(requestCode, resultCode, data);
    }
  }

  /** 暴露 onActivityResult，走真实重置逻辑以验证文件删除。 */
  public static class PlainProjectActivity extends ProjectActivity {
    void deliver(int requestCode, int resultCode, Intent data) {
      onActivityResult(requestCode, resultCode, data);
    }
  }

  private void fakeInstalled() throws IOException {
    File rootfs = new File(context.getFilesDir(), "ubox/rootfs");
    File bin = new File(rootfs, "bin");
    assertTrue(bin.mkdirs() || bin.isDirectory());
    assertTrue(new File(rootfs, ".ubox-installed").exists()
        || new File(rootfs, ".ubox-installed").createNewFile());
    assertTrue(new File(rootfs, "bin/bash").exists()
        || new File(rootfs, "bin/bash").createNewFile());
  }

  /** 打开设置页并返回注册时分配的 requestCode，供模拟 result 回传。 */
  private int openSettings(ProjectActivity activity) {
    activity.onOpenSettings();
    ShadowActivity.IntentForResult started =
        Shadows.shadowOf(activity).getNextStartedActivityForResult();
    assertNotNull(started);
    assertEquals(SettingsActivity.class.getName(), started.intent.getComponent().getClassName());
    return started.requestCode;
  }

  @Test public void 从项目页打开设置页会等待结果() throws IOException {
    fakeInstalled();
    ProjectActivity activity = Robolectric.buildActivity(ProjectActivity.class).setup().get();
    openSettings(activity);
  }

  @Test public void 设置页回传安装命令会启动终端执行() throws IOException {
    fakeInstalled();
    ActivityController<ResultProjectActivity> controller =
        Robolectric.buildActivity(ResultProjectActivity.class).setup();
    ResultProjectActivity activity = controller.get();
    int requestCode = openSettings(activity);
    Intent data = new Intent()
        .putExtra(SettingsActivity.EXTRA_NAME, "安装 Node.js")
        .putExtra(SettingsActivity.EXTRA_COMMAND, "ubox-install nodejs");
    activity.deliver(requestCode, Activity.RESULT_OK, data);
    Intent started = Shadows.shadowOf(activity).getNextStartedActivity();
    assertNotNull(started);
    assertEquals(TerminalActivity.class.getName(), started.getComponent().getClassName());
    assertEquals("ubox-install nodejs", started.getStringExtra(TerminalActivity.EXTRA_COMMAND));
    // 进入终端后项目页保留在返回栈：从终端返回可回到项目页
    assertFalse(activity.isFinishing());
  }

  @Test public void 设置页回传重置标志会触发项目页重置() throws IOException {
    fakeInstalled();
    ResultProjectActivity activity =
        Robolectric.buildActivity(ResultProjectActivity.class).setup().get();
    int requestCode = openSettings(activity);
    activity.deliver(requestCode, Activity.RESULT_OK,
        new Intent().putExtra(SettingsActivity.EXTRA_RESET, true));
    assertEquals(1, activity.resetCount);
  }

  @Test public void 项目页重置会删除rootfs回到安装态() throws IOException, InterruptedException {
    fakeInstalled();
    PlainProjectActivity activity =
        Robolectric.buildActivity(PlainProjectActivity.class).setup().get();
    assertTrue(new Rootfs(activity).isInstalled());
    int requestCode = openSettings(activity);
    activity.deliver(requestCode, Activity.RESULT_OK,
        new Intent().putExtra(SettingsActivity.EXTRA_RESET, true));
    long deadline = System.currentTimeMillis() + 3000;
    while (new Rootfs(activity).isInstalled() && System.currentTimeMillis() < deadline)
      Thread.sleep(20);
    assertFalse(new Rootfs(activity).isInstalled());
  }
}
