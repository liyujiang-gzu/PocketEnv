package dev.ubox.pocketenv.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** CommandStore 的 SharedPreferences 持久化行为（Robolectric 提供 Android Context）。 */
@RunWith(RobolectricTestRunner.class)
// 环境 JVM 为 Java 17，Robolectric 测 SDK 36 需要 Java 21；SharedPreferences 行为与 SDK 无关，限定 35 即可
@Config(sdk = 35)
public class CommandStoreRobolectricTest {

  private CommandStore store;

  @Before
  public void setUp() {
    store = new CommandStore(RuntimeEnvironment.getApplication());
  }

  @Test
  public void 初始命令列表为空() {
    assertTrue(store.load().isEmpty());
  }

  @Test
  public void 保存后可原样读回() {
    store.save(List.of("ls", "cd ~/work/PocketEnv"));
    assertEquals(List.of("ls", "cd ~/work/PocketEnv"), store.load());
  }

  @Test
  public void 保存空列表清空已有命令() {
    store.save(List.of("a"));
    store.save(List.of());
    assertTrue(store.load().isEmpty());
  }

  @Test
  public void 坏持久化数据回退为空() {
    // 用真实键写入坏数据，避免复制常量导致改名后测试假绿
    RuntimeEnvironment.getApplication()
        .getSharedPreferences(CommandStore.PREF, Context.MODE_PRIVATE)
        .edit()
        .putString(CommandStore.KEY, "[\"a\", bad]")
        .commit();
    assertTrue(store.load().isEmpty());
  }
}
