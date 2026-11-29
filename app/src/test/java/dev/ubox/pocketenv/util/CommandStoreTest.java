package dev.ubox.pocketenv.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class CommandStoreTest {

  @Test
  public void 编码空列表为空数组() {
    assertEquals("[]", CommandStore.encode(List.of()));
  }

  @Test
  public void 编码单条命令() {
    assertEquals("[\"cd ~/work/PocketEnv\"]", CommandStore.encode(List.of("cd ~/work/PocketEnv")));
  }

  @Test
  public void 编码多条命令() {
    assertEquals(
        "[\"ls\",\"pwd\"]", CommandStore.encode(List.of("ls", "pwd")));
  }

  @Test
  public void 编码转义引号反斜杠换行() {
    String encoded = CommandStore.encode(List.of("echo \"hi\"", "a\\\\b", "x\ny"));
    assertEquals("[\"echo \\\"hi\\\"\",\"a\\\\\\\\b\",\"x\\ny\"]", encoded);
  }

  @Test
  public void 编码解码往返保持命令() {
    List<String> commands = List.of("cd ~/work/PocketEnv", "echo \"quoted\"", "a\\b", "x\ny", "中文");
    assertEquals(commands, CommandStore.decode(CommandStore.encode(commands)));
  }

  @Test
  public void 解码null返回空() {
    assertTrue(CommandStore.decode(null).isEmpty());
  }

  @Test
  public void 解码空字符串返回空() {
    assertTrue(CommandStore.decode("").isEmpty());
    assertTrue(CommandStore.decode("  ").isEmpty());
  }

  @Test
  public void 解码坏JSON返回空() {
    assertTrue(CommandStore.decode("[1,2]").isEmpty());
    assertTrue(CommandStore.decode("{\"a\":1}").isEmpty());
    assertTrue(CommandStore.decode("[\"unterminated").isEmpty());
    assertTrue(CommandStore.decode("[\\\"bad").isEmpty());
    // 前段合法、后段非法：不得返回部分结果，须整体回退为空
    assertTrue(CommandStore.decode("[\"a\", bad]").isEmpty());
    assertTrue(CommandStore.decode("[\"a\", 1]").isEmpty());
    assertTrue(CommandStore.decode("[\"a\", \"b\"").isEmpty());
  }

  @Test
  public void 解码转义还原() {
    assertEquals(List.of("a\"b"), CommandStore.decode("[\"a\\\"b\"]"));
    assertEquals(List.of("a\\b"), CommandStore.decode("[\"a\\\\b\"]"));
    assertEquals(List.of("x\ny"), CommandStore.decode("[\"x\\ny\"]"));
  }

  @Test
  public void 编解码控制字符往返() {
    // 退格/换页/回车/制表与小于 0x20 的 unicode 转义都要正确往返
    String cmd = "a\bb\fc\rd\te\u0001f";
    assertEquals(List.of(cmd), CommandStore.decode(CommandStore.encode(List.of(cmd))));
  }

  @Test
  public void 解码unicode转义还原() {
    assertEquals(List.of("a\u0001b"), CommandStore.decode("[\"a\\u0001b\"]"));
  }

  @Test
  public void 解码末尾悬空反斜杠返回空() {
    assertTrue(CommandStore.decode("[\"a\\").isEmpty());
  }

  @Test
  public void 解码未知转义返回空() {
    assertTrue(CommandStore.decode("[\"a\\x\"]").isEmpty());
  }

  @Test
  public void 解码斜杠转义还原() {
    assertEquals(List.of("a/b"), CommandStore.decode("[\"a\\/b\"]"));
  }

  @Test
  public void 解码非法unicode转义返回空() {
    assertTrue(CommandStore.decode("[\"a\\uZZZZ\"]").isEmpty());
  }
}
