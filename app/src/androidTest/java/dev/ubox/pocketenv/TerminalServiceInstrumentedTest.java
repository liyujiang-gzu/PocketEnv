package dev.ubox.pocketenv;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import dev.ubox.pocketenv.runtime.TerminalService;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * 真机验证前台服务：设置页绑定 TerminalService 时服务应创建，页面销毁后应解绑并停止。
 * 不创建终端会话，避免依赖 rootfs。
 */
@RunWith(AndroidJUnit4.class)
public class TerminalServiceInstrumentedTest {

  @Test
  public void 设置页绑定前台服务并在退出后销毁() {
    try (ActivityScenario<SettingsActivity> scenario =
        ActivityScenario.launch(SettingsActivity.class)) {
      TerminalService service = awaitInstance();
      assertNotNull("设置页应绑定并创建 TerminalService", service);
      assertTrue("未创建会话时服务应为空", service.sessions().isEmpty());
    }
    assertTrue("解绑后服务应销毁", awaitDestroyed());
  }

  private static TerminalService awaitInstance() {
    for (int i = 0; i < 100; i++) {
      TerminalService service = TerminalService.instance();
      if (service != null) return service;
      SystemClock.sleep(50);
    }
    return null;
  }

  private static boolean awaitDestroyed() {
    for (int i = 0; i < 100; i++) {
      if (TerminalService.instance() == null) return true;
      SystemClock.sleep(50);
    }
    return false;
  }
}
