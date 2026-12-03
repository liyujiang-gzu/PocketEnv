package dev.ubox.pocketenv.runtime;

import dev.ubox.pocketenv.R;
import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;

/**
 * 下载 Ubuntu rootfs tarball：内置源（国内高校与云镜像，按国内访问速度排序）逐个尝试，
 * 也可由用户提供自定义绝对下载地址；下载完成后做 SHA256 校验，不匹配则删除并报错，
 * 绝不把损坏的 rootfs 解压进环境。
 *
 * <p>rootfs 外置（不打进 APK），首次启动按需下载一次，缓存到应用私有目录，解压成功后即
 * 删除 tarball 释放空间。
 *
 * <p>自定义地址的 SHA256 由用户按需提供：填写时同样校验，留空则跳过校验和比对，
 * 由界面明确提示风险并信任用户显式提供的来源。
 */
public final class RootfsDownloader {
  /** 下载进度回调：done/total 为当前已下载字节数与 tarball 总大小。 */
  public interface Progress {
    void update(long done, long total);
  }

  /** 一个内置下载源：显示名资源 + URL + 预期 SHA256（Ubuntu Base 发布时固定）。 */
  public static final class Source {
    /** 显示名的 string 资源 id（如 source_tuna），用 context.getString 取本地化文案。 */
    public final int nameRes;
    public final String url, sha256;

    Source(int nameRes, String url, String sha256) {
      this.nameRes = nameRes;
      this.url = url;
      this.sha256 = sha256;
    }

    /** 本地化显示名。 */
    public String name(Context context) {
      return context.getString(nameRes);
    }
  }

  private static final String SHA256 =
      "a91d5a93010193712d346d761372b7c9db6dfcf093893161c64ca107f05914f2";

  /** 内置源：国内高校与云镜像优先，按国内访问体验排序，官方源最后兜底；文件同源同哈希。 */
  public static final Source[] SOURCES = {
    new Source(
        R.string.source_qlu,
        "https://mirrors.qlu.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/"
            + "ubuntu-base-24.04.5-base-arm64.tar.gz",
        SHA256),
    new Source(
        R.string.source_nju,
        "https://mirrors.nju.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/"
            + "ubuntu-base-24.04.5-base-arm64.tar.gz",
        SHA256),
    new Source(
        R.string.source_nyist,
        "https://mirror.nyist.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/"
            + "ubuntu-base-24.04.5-base-arm64.tar.gz",
        SHA256),
    new Source(
        R.string.source_tuna,
        "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/"
            + "ubuntu-base-24.04.5-base-arm64.tar.gz",
        SHA256),
    new Source(
        R.string.source_huawei,
        "https://repo.huaweicloud.com/ubuntu-cdimage/ubuntu-base/releases/24.04/release/"
            + "ubuntu-base-24.04.5-base-arm64.tar.gz",
        SHA256),
    new Source(
        R.string.source_aliyun,
        "https://mirrors.aliyun.com/ubuntu-cdimage/ubuntu-base/releases/24.04/release/"
            + "ubuntu-base-24.04.5-base-arm64.tar.gz",
        SHA256),
    new Source(
        R.string.source_official,
        "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/"
            + "ubuntu-base-24.04.5-base-arm64.tar.gz",
        SHA256),
  };

  private static final int CONNECT_TIMEOUT_MS = 15_000;
  private static final int READ_TIMEOUT_MS = 30_000;

  private final Context context;

  public RootfsDownloader(Context context) {
    this.context = context.getApplicationContext();
  }

  /**
   * 下载并校验 rootfs tarball，返回本地文件。
   *
   * <p>优先尝试用户自定义地址（如有），其次用户选定的内置源，最后其余内置源兜底；逐个
   * 下载到 .part 临时文件，校验通过后才重命名为最终文件。所有源均不可达时抛
   * {@link IOException}。
   *
   * @param preferredSource 用户选定的内置源下标（{@link #SOURCES}）；越界时从头开始
   * @param customUrl       用户输入的绝对下载地址；非空时优先使用
   * @param customSha256    自定义地址的可选 SHA256；为空时跳过校验
   */
  public File download(
      int preferredSource, String customUrl, String customSha256, Progress progress)
      throws IOException {
    File cache = new File(context.getCacheDir(), "ubuntu-rootfs.tarball");
    File partial = new File(cache.getPath() + ".part");
    IOException lastError = null;

    for (Attempt attempt : attempts(preferredSource, customUrl, customSha256)) {
      try {
        downloadOne(attempt.url, partial, progress);
        if (attempt.sha256 != null) verify(partial, attempt.sha256);
        if (cache.exists()) {
          //noinspection ResultOfMethodCallIgnored
          cache.delete();
        }
        if (!partial.renameTo(cache)) throw new IOException("无法保存下载的 rootfs");
        return cache;
      } catch (IOException error) {
        lastError = error;
        //noinspection ResultOfMethodCallIgnored
        partial.delete(); // 换下一个源重新下，不残留半截数据
      }
    }
    throw new IOException("下载 Ubuntu rootfs 失败："
        + (lastError != null ? lastError.getMessage() : "所有下载源均不可达"));
  }

  /** 组装待尝试的下载源：自定义地址优先，其次选定源，最后其余内置源兜底。 */
  private List<Attempt> attempts(int preferredSource, String customUrl, String customSha256) {
    List<Attempt> list = new ArrayList<>();
    if (customUrl != null && !customUrl.trim().isEmpty()) {
      // 用户可自行提供 SHA256；留空表示信任该来源并跳过校验
      list.add(new Attempt(customUrl.trim(), normalizeSha256(customSha256)));
    }
    if (preferredSource >= 0 && preferredSource < SOURCES.length) {
      Source source = SOURCES[preferredSource];
      list.add(new Attempt(source.url, source.sha256));
    }
    for (int i = 0; i < SOURCES.length; i++) {
      if (i == preferredSource) continue;
      list.add(new Attempt(SOURCES[i].url, SOURCES[i].sha256));
    }
    return list;
  }

  /** 空白校验值视为未填写；其余去首尾空白后交给校验逻辑。 */
  private static String normalizeSha256(String value) {
    if (value == null) return null;
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private static final class Attempt {
    final String url, sha256;

    Attempt(String url, String sha256) {
      this.url = url;
      this.sha256 = sha256;
    }
  }

  /** 下载单个地址到 partial 文件，回调已下载字节数。 */
  private void downloadOne(String url, File partial, Progress progress) throws IOException {
    HttpURLConnection connection = open(url);
    try {
      int code = connection.getResponseCode();
      if (code != HttpURLConnection.HTTP_OK)
        throw new IOException("HTTP " + code + " 来自 " + host(url));
      long total = connection.getContentLengthLong();
      try (InputStream in = new java.io.BufferedInputStream(connection.getInputStream(), 1 << 16);
          OutputStream out = new FileOutputStream(partial)) {
        byte[] buffer = new byte[1 << 16];
        long done = 0;
        long lastReport = 0;
        int n;
        while ((n = in.read(buffer)) != -1) {
          out.write(buffer, 0, n);
          done += n;
          if (progress != null && done - lastReport > 256 * 1024) {
            lastReport = done;
            progress.update(done, total);
          }
        }
        if (total > 0 && done != total)
          throw new IOException("下载不完整：" + done + "/" + total + " 字节");
      }
    } finally {
      connection.disconnect();
    }
  }

  private static HttpURLConnection open(String url) throws IOException {
    HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
    connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
    connection.setReadTimeout(READ_TIMEOUT_MS);
    connection.setInstanceFollowRedirects(true);
    connection.setRequestProperty("User-Agent", "PocketEnv-rootfs");
    return connection;
  }

  /** 校验已下载文件的整体 SHA256 与预期值一致。 */
  private static void verify(File file, String expected) throws IOException {
    MessageDigest digest;
    try {
      digest = MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException impossible) {
      throw new IOException("缺少 SHA-256");
    }
    try (InputStream in = new FileInputStream(file)) {
      byte[] buffer = new byte[1 << 16];
      int n;
      while ((n = in.read(buffer)) != -1) digest.update(buffer, 0, n);
    }
    StringBuilder hex = new StringBuilder();
    for (byte b : digest.digest()) hex.append(String.format("%02x", b));
    if (!hex.toString().equalsIgnoreCase(expected))
      throw new IOException("SHA256 校验失败（下载源可能被篡改或下载不完整）");
  }

  private static String host(String url) {
    try {
      return new URL(url).getHost();
    } catch (IOException error) {
      return url;
    }
  }
}
