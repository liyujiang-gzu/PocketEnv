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
 * 设置页及其子页的标题栏返回箭头：走 AppCompat 的真实路径
 * {@code onMenuItemSelected(android.R.id.home) → onSupportNavigateUp()}，应退出本页。
 *
 * <p>这些页面此前覆写的是 {@code onNavigateUp()}（不被 Toolbar 调用），箭头依赖
 * manifest 的 parentActivityName 导航到父页；改为覆写 {@code onSupportNavigateUp()}
 * 后统一为 finish，回到实际来源页。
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

  @Test public void 第三方许可页箭头退出本页() {
    ThirdPartyActivity activity =
        Robolectric.buildActivity(ThirdPartyActivity.class).create().start().get();
    assertUpFinishes(activity);
  }

  @Test public void 许可详情页箭头退出本页() {
    Intent intent = LicenseDetailActivity.intent(context, "标题", "正文");
    LicenseDetailActivity activity =
        Robolectric.buildActivity(LicenseDetailActivity.class, intent).create().start().get();
    assertUpFinishes(activity);
  }
}
