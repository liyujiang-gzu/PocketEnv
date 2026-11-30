package dev.ubox.pocketenv.provider;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.content.pm.ProviderInfo;
import android.database.Cursor;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileNotFoundException;

import dev.ubox.pocketenv.util.SafAccess;

/**
 * 「授权访问 Ubuntu」开关对 SAF 暴露的控制：关闭时隐藏 root、第三方读不到内容；
 * 开启后正常暴露。默认不暴露。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class RootfsProviderTest {
  private Context context;
  private RootfsProvider provider;

  @Before public void setUp() {
    context = RuntimeEnvironment.getApplication();
    provider = new RootfsProvider();
    ProviderInfo info = new ProviderInfo();
    info.authority = RootfsProvider.AUTHORITY;
    info.exported = true; // 匹配 manifest，否则 attachInfo 抛 Provider must be exported
    info.grantUriPermissions = true; // 匹配 manifest，否则 attachInfo 抛 must grantUriPermissions
    // 匹配 manifest 的 android:permission（映射到 provider 保护权限），否则 attachInfo 抛 must be protected by MANAGE_DOCUMENTS
    info.readPermission = "android.permission.MANAGE_DOCUMENTS";
    info.writePermission = "android.permission.MANAGE_DOCUMENTS";
    provider.attachInfo(context, info);
    provider.onCreate();
    // 默认收紧：每个用例先确保标志状态符合预期
    SafAccess.setGranted(context, false);
  }

  @After public void tearDown() {
    SafAccess.setGranted(context, false);
  }

  /** 关闭（默认）：root 隐藏，SAF 客户端枚举不到「口袋环境」。 */
  @Test public void 关闭时queryRoots隐藏root() {
    SafAccess.setGranted(context, false);
    try (Cursor cursor = provider.queryRoots(null)) {
      assertTrue("关闭时应隐藏 root", cursor != null && cursor.getCount() == 0);
    }
  }

  /** 关闭时不只隐藏 root：已缓存 documentId 的客户端读内容应被拒。 */
  @Test public void 关闭时queryDocument拒绝() {
    SafAccess.setGranted(context, false);
    try {
      provider.queryDocument("some/id", null);
      fail("关闭时读内容应被拒");
    } catch (FileNotFoundException expected) {
      // 关闭时第三方读不到内容
    }
  }

  /** 关闭时枚举子目录也应被拒。 */
  @Test public void 关闭时queryChildDocuments拒绝() {
    SafAccess.setGranted(context, false);
    try {
      provider.queryChildDocuments("some/dir", new String[0], (String) null);
      fail("关闭时枚举子目录应被拒");
    } catch (FileNotFoundException expected) {
      // 关闭时第三方读不到内容
    }
  }

  /** 开启后 root 正常暴露，SAF 客户端枚举得到「口袋环境」。 */
  @Test public void 开启时queryRoots暴露root() {
    SafAccess.setGranted(context, true);
    try (Cursor cursor = provider.queryRoots(null)) {
      assertTrue("开启时应暴露 root", cursor != null && cursor.moveToFirst());
    }
  }

  /** 开关真实状态应可回读（与设置页开关一致）。 */
  @Test public void 开关状态可回读() {
    SafAccess.setGranted(context, true);
    assertTrue(SafAccess.granted(context));
    SafAccess.setGranted(context, false);
    assertEquals(false, SafAccess.granted(context));
  }

  /** 开启后第三方可枚举容器内容：真实创建 rootfs + 子文件，枚举得到该子文件。 */
  @Test public void 开启后可枚举容器内容() throws Exception {
    SafAccess.setGranted(context, true);
    // 真实布局：files/ubox/rootfs 是容器根；建一个子文件供枚举
    File rootfsDir = new File(context.getFilesDir(), "ubox/rootfs");
    assertTrue(rootfsDir.mkdirs() || rootfsDir.isDirectory());
    assertTrue(new File(rootfsDir, "hello.txt").createNewFile());
    // projection 传 null，provider 才会用默认 DOCUMENT_COLUMNS（空数组会建出无列 cursor）
    try (Cursor cursor =
        provider.queryChildDocuments(RootfsProvider.ROOT_ID, null, (String) null)) {
      assertNotNull(cursor);
      int nameIdx = cursor.getColumnIndexOrThrow(
          android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME);
      boolean found = false;
      while (cursor.moveToNext()) {
        if ("hello.txt".equals(cursor.getString(nameIdx))) {
          found = true;
        }
      }
      assertTrue("开启后应能枚举到容器子文件 hello.txt", found);
    }
  }
}
