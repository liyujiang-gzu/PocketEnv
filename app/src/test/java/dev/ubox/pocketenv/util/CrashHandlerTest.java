package dev.ubox.pocketenv.util;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 崩溃日志格式化：必须包含线程名、异常类型/消息与堆栈。 */
public class CrashHandlerTest {

  @Test
  public void 格式化包含线程异常与堆栈() {
    RuntimeException ex = new RuntimeException("boom");
    String text = CrashHandler.format(Thread.currentThread(), ex);

    assertTrue(text.contains("线程: " + Thread.currentThread().getName()));
    assertTrue(text.contains("java.lang.RuntimeException: boom"));
    assertTrue(text.contains("CrashHandlerTest"));
  }
}
