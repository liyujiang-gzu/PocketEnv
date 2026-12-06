package dev.ubox.pocketenv.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import dev.ubox.pocketenv.ui.compose.components.Snack;

import org.junit.Test;

/** 瞬时反馈中枢：普通投递与带确认按钮投递的行为锁定。 */
public class SnackbarMixinTest {

  @Test public void 普通投递不携带确认按钮() {
    SnackbarMixin mixin = new SnackbarMixin();
    mixin.show("提示", false);

    Snack snack = mixin.lastSnack();
    assertEquals("提示", snack.getMessage());
    assertNull(snack.getActionLabel());
    assertNull(snack.getOnAction());
  }

  @Test public void 带确认按钮投递保留标签且确认后执行动作() {
    SnackbarMixin mixin = new SnackbarMixin();
    final boolean[] ran = {false};
    mixin.show("确认清屏 Ctrl+L？", false, "确认", () -> ran[0] = true);

    Snack snack = mixin.lastSnack();
    assertEquals("确认清屏 Ctrl+L？", snack.getMessage());
    assertEquals("确认", snack.getActionLabel());

    snack.getOnAction().invoke();
    assertTrue(ran[0]);
  }
}
