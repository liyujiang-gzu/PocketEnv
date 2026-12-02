package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import dev.ubox.pocketenv.ui.compose.license.LicenseComponent;

/** 第三方许可列表：启动时从 assets 加载清单，点击条目跳详情页。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ThirdPartyActivityTest {
  @Test public void 启动时从资产加载许可清单() {
    ThirdPartyActivity activity =
        Robolectric.buildActivity(ThirdPartyActivity.class).setup().get();

    assertNull(activity.ui.getLoadError());
    assertFalse(activity.ui.getComponents().isEmpty());
    assertTrue(activity.ui.getComponents().get(0).getName().length() > 0);
  }

  @Test public void 点击组件携带标题与正文打开详情页() {
    ThirdPartyActivity activity =
        Robolectric.buildActivity(ThirdPartyActivity.class).setup().get();
    LicenseComponent first = activity.ui.getComponents().get(0);

    activity.onComponentClick(first);
    Intent intent = Shadows.shadowOf(activity).getNextStartedActivity();

    assertNotNull(intent);
    assertEquals(LicenseDetailActivity.class.getName(), intent.getComponent().getClassName());
    assertEquals(first.getName(), intent.getStringExtra(LicenseDetailActivity.EXTRA_TITLE));
    assertTrue(intent.getStringExtra(LicenseDetailActivity.EXTRA_BODY)
        .contains(activity.getString(R.string.third_party_license_label)));
  }
}
