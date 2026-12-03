package dev.ubox.pocketenv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import dev.ubox.pocketenv.ui.compose.license.LicenseComponent;

/** 许可数据源：清单来自 assets，详情正文按组件名组装。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class LicenseSectionTest {
  private final LicenseSection section =
      new LicenseSection(RuntimeEnvironment.getApplication());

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
      assertTrue(body.contains(RuntimeEnvironment.getApplication()
          .getString(R.string.third_party_fulltext_header)));
    }
  }

  @Test public void APP许可正文来自随包资产() {
    String body = section.appLicenseBody();

    assertNotNull(body);
    assertTrue(body.length() > 1000);
    assertFalse(body.contains("未能加载"));
  }

  @Test public void 未知组件给出待核实提示() {
    assertTrue(section.componentBody("不存在的组件")
        .contains(RuntimeEnvironment.getApplication()
            .getString(R.string.third_party_unknown_license)));
  }
}
