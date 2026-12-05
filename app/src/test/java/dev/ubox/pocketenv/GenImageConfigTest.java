package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.ubox.pocketenv.model.GenImageConfig;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.TimeUnit;

import org.junit.Assume;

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

  /** 真正交给 bash 执行，确认 $、反引号、$( ) 不被展开。 */
  @Test public void 启动器在bash中原样传递特殊字符() throws Exception {
    Assume.assumeTrue(Files.isExecutable(Paths.get("/bin/bash")));
    Path dir = Files.createTempDirectory("gen-image-launcher");
    Path bin = Files.createDirectories(dir.resolve("bin"));
    Path out = dir.resolve("out");
    Path fake = bin.resolve("gen-image-mcp");
    Files.write(fake, ("#!/bin/bash\nprintf '%s\\n' \"$GEN_IMAGE_BASE_URL\" \"$GEN_IMAGE_API_KEY\""
        + " \"$GEN_IMAGE_MODEL\" > '" + out + "'\n").getBytes(StandardCharsets.UTF_8));
    assertTrue(fake.toFile().setExecutable(true));

    String key = "a'b$c`d$(id)";
    Path launcher = dir.resolve("gen-image-mcp-run");
    Files.write(launcher,
        new GenImageConfig("https://x", key, "m1,m2").launcherScript()
            .getBytes(StandardCharsets.UTF_8));

    ProcessBuilder builder = new ProcessBuilder("/bin/bash", launcher.toString());
    builder.redirectErrorStream(true);
    builder.environment().clear();
    builder.environment().put("PATH", bin + ":/usr/bin:/bin");
    Process process = builder.start();
    boolean done = process.waitFor(30, TimeUnit.SECONDS);
    if (!done) process.destroyForcibly();
    assertTrue("启动器执行超时", done);
    assertEquals(0, process.exitValue());
    assertEquals(java.util.Arrays.asList("https://x", key, "m1,m2"),
        Files.readAllLines(out, StandardCharsets.UTF_8));
  }
}
