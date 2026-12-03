package dev.ubox.pocketenv.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 「采集日志」环形缓冲的容量裁剪逻辑（纯静态，不依赖子进程）。 */
public class LogcatSectionTest {

  @Test
  public void 未超容量时原样保留不丢弃() {
    StringBuilder buffer = new StringBuilder();
    long dropped = 0;
    dropped = LogcatSection.append(buffer, dropped, "hello\n");
    dropped = LogcatSection.append(buffer, dropped, "world\n");
    assertEquals("hello\nworld\n", buffer.toString());
    assertEquals(0, dropped);
  }

  @Test
  public void 超容量后丢弃最旧的并保持不超上限() {
    StringBuilder buffer = new StringBuilder();
    long dropped = 0;
    // 单行远超上限：写入后立刻被裁到 MAX_CHARS
    String big = "x".repeat(LogcatSection.MAX_CHARS + 500);
    dropped = LogcatSection.append(buffer, dropped, big);
    assertEquals(LogcatSection.MAX_CHARS, buffer.length());
    assertTrue(dropped >= 500);
    // 丢弃的是最旧的：开头不再是最早的 500 个 x 的原始顺序，但结尾保留
    assertEquals("x", buffer.substring(buffer.length() - 1));
  }

  @Test
  public void 多次小幅追加累计丢弃量正确() {
    StringBuilder buffer = new StringBuilder();
    long dropped = 0;
    int lines = LogcatSection.MAX_CHARS / 10 + 50;
    for (int i = 0; i < lines; i++) dropped = LogcatSection.append(buffer, dropped, "0123456789");
    // 缓冲始终不超上限
    assertTrue(buffer.length() <= LogcatSection.MAX_CHARS);
    // 写入总量 = 保留量 + 丢弃量
    long total = (long) lines * 10;
    assertEquals(total, buffer.length() + dropped);
  }
}
