package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import dev.ubox.pocketenv.activity.SettingsActivity;

import android.content.Intent;
import android.os.Bundle;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

/** 设置页 tab 在 Activity 重建后保持，避免旋转回到入口指定的初始分区。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SettingsTabStateTest {

  private Intent settingsIntent(int tab) {
    Intent intent = new Intent(RuntimeEnvironment.getApplication(), SettingsActivity.class);
    intent.putExtra(SettingsActivity.EXTRA_TAB, tab);
    return intent;
  }

  @Test
  public void 重建后保留当前tab() {
    Intent intent = settingsIntent(2);
    ActivityController<SettingsActivity> first =
        Robolectric.buildActivity(SettingsActivity.class, intent).create();
    assertEquals(2, first.get().ui.getTab());

    first.get().onSelectTab(1);
    Bundle saved = new Bundle();
    first.saveInstanceState(saved);
    first.destroy();

    ActivityController<SettingsActivity> second =
        Robolectric.buildActivity(SettingsActivity.class, intent).create(saved);
    assertEquals(1, second.get().ui.getTab());
    second.destroy();
  }

  @Test
  public void 无保存状态时使用入口指定tab() {
    ActivityController<SettingsActivity> controller =
        Robolectric.buildActivity(SettingsActivity.class, settingsIntent(2)).create();
    assertEquals(2, controller.get().ui.getTab());
    controller.destroy();
  }
}
