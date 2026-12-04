package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import dev.ubox.pocketenv.activity.SettingsActivity;
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.content.Intent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Map;

/** 设置页安装状态与 EXTRA_TAB 定位（UI 由 Compose 渲染，这里验证状态模型）。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SettingsGitConfigTest {
  private final Context context = RuntimeEnvironment.getApplication();

  private SettingsActivity launch(int tab) {
    Intent intent = new Intent(context, SettingsActivity.class);
    intent.putExtra(SettingsActivity.EXTRA_TAB, tab);
    // 不进入 resume：Robolectric 无法解析真实 StorageVolume，onResume 会抛异常
    return Robolectric.buildActivity(SettingsActivity.class, intent).create().start().get();
  }

  @Test public void git已装时记录为已安装() {
    SettingsActivity activity = launch(0);
    activity.applyStatus(Map.of("git", true), "", "", "", "", 0);
    assertEquals(Boolean.TRUE, activity.ui.getInstalled().get("git"));
  }

  @Test public void git未装时记录为未安装() {
    SettingsActivity activity = launch(0);
    activity.applyStatus(Map.of("git", false), "", "", "", "", 0);
    assertNull(activity.ui.getInstalled().get("git"));
  }

  @Test public void EXTRA_TAB定位到环境分区() {
    SettingsActivity activity = launch(1);
    assertEquals(1, activity.ui.getTab());
  }
}
