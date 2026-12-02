package dev.ubox.pocketenv.runtime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import dev.ubox.pocketenv.R;

/** 内置 rootfs 下载源：顺序、文件名与哈希一致，确保六个镜像可互相兜底。 */
public class RootfsSourcesTest {
  @Test public void 内置源按序为六所高校与云镜像并官方兜底() {
    assertEquals(7, RootfsDownloader.SOURCES.length);
    int[] expected = {
        R.string.source_qlu,
        R.string.source_nju,
        R.string.source_nyist,
        R.string.source_tuna,
        R.string.source_huawei,
        R.string.source_ustc,
        R.string.source_official,
    };
    for (int i = 0; i < expected.length; i++) {
      assertEquals(expected[i], RootfsDownloader.SOURCES[i].nameRes);
    }
  }

  @Test public void 所有内置源指向同一rootfs且哈希一致() {
    String sha = RootfsDownloader.SOURCES[0].sha256;
    for (RootfsDownloader.Source source : RootfsDownloader.SOURCES) {
      assertTrue(source.url, source.url.startsWith("https://"));
      assertTrue(source.url, source.url.endsWith(
          "/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz"));
      assertEquals(source.url, sha, source.sha256);
    }
  }
}
