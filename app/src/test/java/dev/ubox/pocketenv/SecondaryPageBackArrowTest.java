package dev.ubox.pocketenv;

import static org.junit.Assert.assertTrue;
import dev.ubox.pocketenv.activity.SettingsActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * 设置页返回：设置页是 Navigation 3 宿主，根页返回箭头直接退出本页；
 * 许可列表/详情的返回由 NavDisplay 弹栈，见导航层测试。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SecondaryPageBackArrowTest {
  @Test public void 设置页返回箭头退出本页() {
    SettingsActivity activity =
        Robolectric.buildActivity(SettingsActivity.class).create().start().get();
    activity.onBack();
    assertTrue(activity.isFinishing());
  }
}
