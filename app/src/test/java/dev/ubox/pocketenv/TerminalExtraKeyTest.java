package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;

import dev.ubox.pocketenv.activity.TerminalActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * 终端底部额外按键的「标签 → keyCode」映射。
 *
 * <p>回归防护：箭头 ←↓↑→ 标签必须与 {@code TerminalScreen} 的 ROW2 完全一致（无空格）。
 * 曾因 Activity 侧 case 写成 {@code " ← "}（带空格）导致方向键点击落入 default 被静默忽略。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class TerminalExtraKeyTest {

  /** 方向键标签（无空格）映射到对应 DPAD 键值。 */
  @Test public void 方向键标签映射到DPAD键值() {
    assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, TerminalActivity.extraKeyKeyCode("←"));
    assertEquals(KeyEvent.KEYCODE_DPAD_DOWN, TerminalActivity.extraKeyKeyCode("↓"));
    assertEquals(KeyEvent.KEYCODE_DPAD_UP, TerminalActivity.extraKeyKeyCode("↑"));
    assertEquals(KeyEvent.KEYCODE_DPAD_RIGHT, TerminalActivity.extraKeyKeyCode("→"));
  }

  /** 其余直接发送按键的标签映射正确。 */
  @Test public void 其他按键标签映射正确() {
    assertEquals(KeyEvent.KEYCODE_ESCAPE, TerminalActivity.extraKeyKeyCode("ESC"));
    assertEquals(KeyEvent.KEYCODE_TAB, TerminalActivity.extraKeyKeyCode("TAB"));
    assertEquals(KeyEvent.KEYCODE_ENTER, TerminalActivity.extraKeyKeyCode("ENTER"));
    assertEquals(KeyEvent.KEYCODE_DEL, TerminalActivity.extraKeyKeyCode("BKSPACE"));
    assertEquals(KeyEvent.KEYCODE_FORWARD_DEL, TerminalActivity.extraKeyKeyCode("DEL"));
    assertEquals(KeyEvent.KEYCODE_MOVE_HOME, TerminalActivity.extraKeyKeyCode("HOME"));
    assertEquals(KeyEvent.KEYCODE_MOVE_END, TerminalActivity.extraKeyKeyCode("END"));
  }

  /** 带空格的箭头标签（历史 bug 写法）不应匹配任何键值，避免误判已修复。 */
  @Test public void 带空格的箭头标签不匹配键值() {
    assertEquals(-1, TerminalActivity.extraKeyKeyCode(" ← "));
    assertEquals(-1, TerminalActivity.extraKeyKeyCode(" ↓ "));
    assertEquals(-1, TerminalActivity.extraKeyKeyCode(" ↑ "));
    assertEquals(-1, TerminalActivity.extraKeyKeyCode(" → "));
  }

  /** 修饰键与 Ctrl 组合键不属于「直接发送按键」组，返回 -1。 */
  @Test public void 修饰键与组合键不属于直接发送组() {
    assertEquals(-1, TerminalActivity.extraKeyKeyCode("SHIFT"));
    assertEquals(-1, TerminalActivity.extraKeyKeyCode("CTRL"));
    assertEquals(-1, TerminalActivity.extraKeyKeyCode("ALT"));
    assertEquals(-1, TerminalActivity.extraKeyKeyCode("CLEAR"));
    assertEquals(-1, TerminalActivity.extraKeyKeyCode("SIGINT"));
    assertTrue(TerminalActivity.extraKeyKeyCode("UNKNOWN") == -1);
  }
}
