package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

/** 真机冒烟：入口页能在设备上完成启动（Splash、Compose、资源加载均不崩溃）。 */
@RunWith(AndroidJUnit4.class)
public class AppLaunchInstrumentedTest {

  @Test
  public void 入口页可启动并处于前台() {
    try (ActivityScenario<ProjectActivity> scenario =
        ActivityScenario.launch(ProjectActivity.class)) {
      scenario.onActivity(activity -> {
        assertNotNull(activity);
        assertFalse("入口页不应启动后立即结束", activity.isFinishing());
        assertFalse("入口页不应在启动阶段被销毁", activity.isDestroyed());
      });
      assertEquals(Lifecycle.State.RESUMED, scenario.getState());
    }
  }
}
