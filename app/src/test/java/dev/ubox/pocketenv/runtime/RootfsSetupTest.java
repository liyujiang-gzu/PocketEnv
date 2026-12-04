package dev.ubox.pocketenv.runtime;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;

/** 首装初始化标记：rootfs 可续跑，重置环境后自动失效。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class RootfsSetupTest {
  private final Context context = RuntimeEnvironment.getApplication();
  private Rootfs rootfs;

  @Before public void setUp() throws IOException {
    rootfs = new Rootfs(context);
    Rootfs.deleteRecursively(rootfs.rootfs);
  }

  private void installFakeRootfs() throws IOException {
    assertTrue(rootfs.rootfs.mkdirs() || rootfs.rootfs.isDirectory());
    new File(rootfs.rootfs, ".ubox-installed").createNewFile();
    File bin = new File(rootfs.rootfs, "bin");
    assertTrue(bin.mkdirs() || bin.isDirectory());
    new File(bin, "bash").createNewFile();
  }

  @Test public void 未标记时不属于初始化待完成() throws IOException {
    installFakeRootfs();
    assertTrue(rootfs.isInstalled());
    assertFalse(rootfs.isSetupPending());
  }

  @Test public void 标记后可续跑_清理后恢复() throws IOException {
    installFakeRootfs();
    rootfs.markSetupPending();
    assertTrue(rootfs.isSetupPending());

    rootfs.clearSetupPending();
    assertFalse(rootfs.isSetupPending());
  }

  @Test public void rootfs未安装时待完成标记不生效() throws IOException {
    rootfs.markSetupPending();
    assertFalse(rootfs.isSetupPending());
  }
}
