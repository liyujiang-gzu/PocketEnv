package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import dev.ubox.pocketenv.activity.TerminalActivity;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** 会话显示名格式：无标题文字「会话N」，有标题文字「N. 名称 · 标题」。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35) // 与 CommandStoreRobolectricTest 一致：SDK 36 需 Java 21，钉 35 规避
public class SessionLabelTest {

  private static Context ctx() {
    return RuntimeEnvironment.getApplication();
  }

  @Test public void 默认会话无标题显示会话编号() {
    assertEquals(ctx().getString(R.string.terminal_session_unnamed, 1),
        TerminalActivity.sessionLabel(ctx(), 1, null, null));
  }

  @Test public void 默认会话有标题只显示编号和标题() {
    assertEquals("2. bash", TerminalActivity.sessionLabel(ctx(), 2, null, "bash"));
  }

  @Test public void 自定义名称无标题显示编号和名称() {
    assertEquals("3. 安装 curl", TerminalActivity.sessionLabel(ctx(), 3, "安装 curl", null));
  }

  @Test public void 自定义名称有标题显示编号名称和标题() {
    assertEquals("3. 安装 curl · bash", TerminalActivity.sessionLabel(ctx(), 3, "安装 curl", "bash"));
  }

  @Test public void 空标题视为无标题() {
    assertEquals(ctx().getString(R.string.terminal_session_unnamed, 4),
        TerminalActivity.sessionLabel(ctx(), 4, null, ""));
  }

  @Test public void 自定义名称配空标题只显示名称() {
    assertEquals("5. 卸载 vim", TerminalActivity.sessionLabel(ctx(), 5, "卸载 vim", ""));
  }
}
