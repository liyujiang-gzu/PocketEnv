package dev.ubox.pocketenv;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * 设置页及其子页的返回：设置页与许可列表/详情均已迁移 Compose，
 * 返回箭头直接调用 {@code onBack()} 回调，应退出本页。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SecondaryPageBackArrowTest {
  private final Context context = RuntimeEnvironment.getApplication();

  @Test public void 设置页返回箭头退出本页() {
    SettingsActivity activity =
        Robolectric.buildActivity(SettingsActivity.class).create().start().get();
    activity.onBack();
    assertTrue(activity.isFinishing());
  }

  @Test public void 第三方许可页返回箭头退出本页() {
    ThirdPartyActivity activity =
        Robolectric.buildActivity(ThirdPartyActivity.class).create().start().get();
    activity.onBack();
    assertTrue(activity.isFinishing());
  }

  @Test public void 许可详情页返回箭头退出本页() {
    Intent intent = LicenseDetailActivity.intent(context, "标题", "正文");
    LicenseDetailActivity activity =
        Robolectric.buildActivity(LicenseDetailActivity.class, intent).create().start().get();
    activity.onBack();
    assertTrue(activity.isFinishing());
  }
}
