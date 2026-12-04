package dev.ubox.pocketenv.runtime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.IOException;

import org.junit.Test;

/**
 * {@link Proot#ensureSuccess} 的退出码校验：非零视为失败并携带输出，零视为成功。
 *
 * <p>纯 JVM 单测（不依赖 proot 二进制/rootfs），验证「命令失败必须上抛、不能静默当成功」。
 */
public class ProotExitTest {

  @Test public void 退出码零不抛错() throws Exception {
    Proot.ensureSuccess(0, "ok");
  }

  @Test public void 退出码非零抛出IOException() {
    IOException error = assertThrows(IOException.class, () -> Proot.ensureSuccess(1, "boom"));
    assertEquals("命令失败（退出码 1）: boom", error.getMessage());
  }

  @Test public void 退出码非零且无输出_消息仅含退出码() {
    IOException error = assertThrows(IOException.class, () -> Proot.ensureSuccess(2, "   "));
    assertEquals("命令失败（退出码 2）", error.getMessage());
  }

  @Test public void 退出码非零多行输出_消息含完整输出() {
    IOException error = assertThrows(IOException.class,
        () -> Proot.ensureSuccess(127, "line1\nline2"));
    assertEquals("命令失败（退出码 127）: line1\nline2", error.getMessage());
  }
}
