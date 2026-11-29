package dev.ubox.pocketenv.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

/** Io 流读写工具：传输计数、多段缓冲、空流边界、UTF-8 解码。 */
public class IoTest {

  @Test public void 空流传输返回0且不写() throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    assertEquals(0, Io.transferTo(new ByteArrayInputStream(new byte[0]), out));
    assertEquals(0, out.size());
  }

  @Test public void 传输复制全部字节含多段缓冲() throws Exception {
    // 超过内部 64KiB 缓冲，强制走多段循环
    byte[] data = new byte[200_000];
    for (int i = 0; i < data.length; i++) data[i] = (byte) (i % 251);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    assertEquals(data.length, Io.transferTo(new ByteArrayInputStream(data), out));
    assertArrayEquals(data, out.toByteArray());
  }

  @Test public void readAllBytes读取完整内容() throws Exception {
    byte[] data = "hello 中文".getBytes(StandardCharsets.UTF_8);
    assertArrayEquals(data, Io.readAllBytes(new ByteArrayInputStream(data)));
  }

  @Test public void readAllBytes空流返回空数组() throws Exception {
    assertArrayEquals(new byte[0], Io.readAllBytes(new ByteArrayInputStream(new byte[0])));
  }

  @Test public void UTF8解码中文() {
    assertEquals("中文", Io.decodeUtf8("中文".getBytes(StandardCharsets.UTF_8)));
  }
}