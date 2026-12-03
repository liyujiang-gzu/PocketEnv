package dev.ubox.pocketenv.runtime;

import android.content.Context;
import dev.ubox.pocketenv.model.Templates;
import dev.ubox.pocketenv.runtime.Rootfs;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 把 APK assets 里的项目模板 zip 解压到 guest 可见的暂存目录，供创建脚本搬进工作区。
 *
 * <p>基础 rootfs 只带 {@code tar}、不带 {@code unzip}，故不能靠 guest 侧解压；改由宿主
 * Java 直接解压到 rootfs 内的 {@code /root/.pocketenv-new/<token>}（guest 路径），创建
 * 脚本再把内容 {@code cp} 进工作区。解压后顺带把 package.json 的 name 改成项目名。
 */
public final class TemplateImport {
  private TemplateImport() {}

  /** 暂存目录（相对 rootfs 根，即 guest 的 /root/.pocketenv-new）。 */
  private static final String STAGING_ROOT = "root/.pocketenv-new";

  /**
   * 解压 assets/asset 到暂存目录，返回 guest 可见的暂存路径（如 /root/.pocketenv-new/t1）。
   *
   * @param token 唯一标识（调用方生成），避免并发同名
   */
  public static String extract(Context context, Rootfs rootfs, String asset, String token,
      String projectName) throws IOException {
    File staging = new File(rootfs.rootfs, STAGING_ROOT + "/" + token);
    Rootfs.deleteRecursively(staging);
    if (!staging.mkdirs() && !staging.isDirectory()) throw new IOException("无法创建模板暂存目录");

    try {
      try (InputStream raw = context.getAssets().open(asset);
          ZipInputStream zip = new ZipInputStream(raw)) {
        ZipEntry entry;
        while ((entry = zip.getNextEntry()) != null) {
          String entryName = Rootfs.normalize(entry.getName());
          if (entryName == null) continue; // 拒绝 .. 与绝对路径，防御性校验
          File target = new File(staging, entryName);
          if (entry.isDirectory()) {
            //noinspection ResultOfMethodCallIgnored
            target.mkdirs();
            continue;
          }
          File parent = target.getParentFile();
          if (parent != null) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
          }
          try (OutputStream out = new FileOutputStream(target)) {
            copy(zip, out);
          }
        }
      }

      File pkg = new File(staging, "package.json");
      if (pkg.isFile()) {
        String content = read(pkg);
        write(pkg, Templates.packageJsonWithName(content, projectName));
      }
    } catch (IOException | RuntimeException e) {
      // 解压失败清掉半成品暂存目录，避免残留
      Rootfs.deleteRecursively(staging);
      throw e;
    }
    return "/" + STAGING_ROOT + "/" + token;
  }

  private static void copy(InputStream in, OutputStream out) throws IOException {
    byte[] buffer = new byte[8192];
    int read;
    while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
  }

  private static String read(File file) throws IOException {
    try (InputStream in = new FileInputStream(file)) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      copy(in, out);
        //noinspection CharsetObjectCanBeUsed
        return out.toString(StandardCharsets.UTF_8.name());
    }
  }

  private static void write(File file, String text) throws IOException {
    try (OutputStream out = new FileOutputStream(file)) {
      out.write(text.getBytes(StandardCharsets.UTF_8));
    }
  }
}
