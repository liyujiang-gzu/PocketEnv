package dev.ubox.pocketenv.runtime;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * 真机端到端：proot + rootfs + JNI 能真正执行 guest 命令。
 *
 * <p>需要设备上已完成 rootfs 安装（至少启动应用跑完首次安装），否则跳过。
 * 模拟器必须能运行 arm64-only APK。
 */
@RunWith(AndroidJUnit4.class)
public class ProotTerminalInstrumentedTest {

  @Test
  public void 已安装rootfs时可执行guest命令() throws Exception {
    Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    assumeTrue("需要先在真机完成 rootfs 安装", new Rootfs(context).isInstalled());
    String output =
        UbuntuProcess.runScript(context, "echo ubox-instrumented", UbuntuProcess.timeoutMs(60));
    assertTrue("proot 应输出 guest 命令结果：" + output, output.contains("ubox-instrumented"));
  }
}
