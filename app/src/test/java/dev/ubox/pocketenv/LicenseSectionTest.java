package dev.ubox.pocketenv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import dev.ubox.pocketenv.ui.LicenseSection;
import dev.ubox.pocketenv.ui.compose.license.LicenseComponent;

/** 许可数据源：清单来自 assets，详情正文按组件名组装。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class LicenseSectionTest {
  /** 木兰宽松许可证全文远大于该阈值，用于区分「加载成功」与「加载失败的兜底文案」。 */
  private static final int APP_LICENSE_MIN_LENGTH = 1000;

  private final Context context = RuntimeEnvironment.getApplication();
  private final LicenseSection section = new LicenseSection(context);

  @Test public void 首次访问从资产加载许可清单() {
    assertNull(section.state().getLoadError());
    assertFalse(section.state().getComponents().isEmpty());
    assertTrue(section.state().getComponents().get(0).getName().length() > 0);
  }

  @Test public void 组件详情包含许可与全文() {
    LicenseComponent first = section.state().getComponents().get(0);

    String body = section.componentBody(first.getName());

    assertTrue(body.contains(first.getLicense()));
    if (first.getLicenseFile() != null) {
      assertTrue(body.contains(context.getString(R.string.third_party_fulltext_header)));
    }
  }

  @Test public void APP许可正文来自随包资产() {
    String body = section.appLicenseBody();

    assertNotNull(body);
    assertTrue(body.length() > APP_LICENSE_MIN_LENGTH);
    assertFalse(body.startsWith(context.getString(R.string.settings_app_license_load_failed, "")));
  }

  @Test public void 未知组件给出待核实提示() {
    assertTrue(section.componentBody("不存在的组件")
        .contains(context.getString(R.string.third_party_unknown_license)));
  }
}
