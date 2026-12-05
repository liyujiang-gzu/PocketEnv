package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.ubox.pocketenv.model.GenImageConfig;
import org.junit.Test;

public class GenImageConfigTest {
  @Test public void 去除首尾空白与地址尾斜杠() {
    GenImageConfig cfg = new GenImageConfig(" https://api.example/ ", " key ", " m1,m2 ");
    assertEquals("https://api.example", cfg.baseUrl());
    assertEquals("key", cfg.apiKey());
    assertEquals("m1,m2", cfg.models());
  }

  @Test public void 三项齐全才算完整() {
    assertTrue(new GenImageConfig("https://x", "k", "m").isComplete());
    assertFalse(new GenImageConfig("", "k", "m").isComplete());
    assertFalse(new GenImageConfig("https://x", " ", "m").isComplete());
    assertFalse(new GenImageConfig("https://x", "k", "").isComplete());
  }

  @Test public void 启动器导出三个变量并执行二进制() {
    String script = new GenImageConfig("https://x", "k", "m1,m2").launcherScript();
    assertTrue(script.contains("export GEN_IMAGE_BASE_URL='https://x'"));
    assertTrue(script.contains("export GEN_IMAGE_API_KEY='k'"));
    assertTrue(script.contains("export GEN_IMAGE_MODEL='m1,m2'"));
    assertTrue(script.contains("export GEN_IMAGE_AUTO_FALLBACK='true'"));
    assertTrue(script.contains("exec gen-image-mcp \"$@\""));
    assertFalse(script.contains("GEMINI"));
  }

  @Test public void 特殊字符按单引号转义() {
    String script = new GenImageConfig("https://x", "a'b$c`d", "m").launcherScript();
    assertTrue(script.contains("export GEN_IMAGE_API_KEY='a'\\''b$c`d'"));
  }
}
