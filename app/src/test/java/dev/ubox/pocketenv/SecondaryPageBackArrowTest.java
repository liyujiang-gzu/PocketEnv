package dev.ubox.pocketenv;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.view.MenuItem;
import android.view.Window;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.menu.ActionMenuItem;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * 设置页及其子页的返回：设置页走 AppCompat 真实的标题栏 home 路径
 * {@code onMenuItemSelected(android.R.id.home) → onSupportNavigateUp()}；
 * 许可列表/详情已迁移 Compose，返回箭头直接调用 {@code onBack()} 回调。
 * 两条路径都应退出本页。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SecondaryPageBackArrowTest {
  private final Context context = RuntimeEnvironment.getApplication();

  /** 构造 Toolbar 箭头点击时 AppCompat 投递的 home 菜单项。 */
  private static MenuItem homeItem(Context context) {
    return new ActionMenuItem(context, 0, android.R.id.home, 0, 0, context.getString(R.string.app_name));
  }

  private static void assertUpFinishes(AppCompatActivity activity) {
    assertTrue(activity.onMenuItemSelected(Window.FEATURE_OPTIONS_PANEL, homeItem(activity)));
    assertTrue(activity.isFinishing());
  }

  @Test public void 设置页箭头退出本页() {
    SettingsActivity activity =
        Robolectric.buildActivity(SettingsActivity.class).create().start().get();
    assertUpFinishes(activity);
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
