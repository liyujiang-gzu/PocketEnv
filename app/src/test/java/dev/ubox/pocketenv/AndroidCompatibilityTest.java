package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.ubox.pocketenv.util.AndroidCompat;
import dev.ubox.pocketenv.util.Io;
import org.junit.Test;

public class AndroidCompatibilityTest {

  @Test
  public void 管理全部存储权限只在API30及以上可用() {
    assertFalse(AndroidCompat.supportsManagedExternalStorage(29));
    assertTrue(AndroidCompat.supportsManagedExternalStorage(30));
  }

  @Test
  public void 特殊前台服务类型只在API34及以上可用() {
    assertFalse(AndroidCompat.supportsSpecialForegroundService(33));
    assertTrue(AndroidCompat.supportsSpecialForegroundService(34));
  }

  @Test
  public void 三参数前台服务只在API29及以上可用() {
    assertFalse(AndroidCompat.supportsForegroundServiceType(28));
    assertTrue(AndroidCompat.supportsForegroundServiceType(29));
  }

  @Test
  public void UTF8解码支持中文和所有支持的Android版本() {
    assertEquals(
        "中文",
        Io.decodeUtf8(new byte[] {-28, -72, -83, -26, -106, -121}));
  }
}
