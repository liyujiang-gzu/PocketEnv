package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * 应用内「许可协议」页读取的是 {@code assets/licenses/MulanPSL-2.0.txt}，
 * 该文件是从仓库根 {@code LICENSE} 拷贝来的。此测试防止两份文本漂移。
 */
public class AppLicenseAssetTest {
  @Test public void 应用许可资产与仓库LICENSE一致() throws IOException {
    File asset = find("src/main/assets/licenses/MulanPSL-2.0.txt",
        "app/src/main/assets/licenses/MulanPSL-2.0.txt");
    File license = find("../LICENSE", "LICENSE");

    assertTrue("缺少应用许可资产 assets/licenses/MulanPSL-2.0.txt", asset.isFile());
    assertTrue("缺少仓库根 LICENSE", license.isFile());

    String assetText = read(asset);
    String licenseText = read(license);
    assertTrue("许可文本不应为空", assetText.trim().length() > 0);
    assertEquals("assets 中的许可文本与仓库 LICENSE 不一致，请重新拷贝", licenseText, assetText);
  }

  /** 读文本并把行尾统一成 LF：两文件的行尾可能因 git 规范化不同而不同。 */
  private static String read(File file) throws IOException {
    return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)
        .replace("\r\n", "\n");
  }

  /** 单元测试工作目录可能是模块目录或仓库根，按候选路径依次查找。 */
  private static File find(String... candidates) {
    for (String path : candidates) {
      File file = new File(path);
      if (file.isFile()) return file;
    }
    return new File(candidates[0]);
  }
}
