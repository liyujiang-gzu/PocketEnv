package dev.ubox.pocketenv.runtime;

import android.content.Context;
import android.system.ErrnoException;
import android.system.Os;
import android.system.StructStat;
import androidx.annotation.Nullable;
import dev.ubox.pocketenv.util.Io;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;

/**
 * Ubuntu rootfs 的目录布局、首次解压和每次启动前的修正。
 *
 * <p>rootfs 外置（不打进 APK），首次启动按需远程下载到应用私有目录；解压自下载好的
 * gzip tarball，不再读取 APK 内置资产。
 */
public final class Rootfs {
  private static final String MARKER = ".ubox-installed";
  /** 600: 所有者读写，组和其他人无权限 -> rw------- */
  private static final int ALL_RWX = 511;
  /** 644: 所有者读写，组和其他人只读 -> rw-r--r-- */
  private static final int OWNER_RW_GROUP_OTHER_R = 420;
  /** 700: 所有者读写执行，组和其他人无权限 -> rwx------ */
  private static final int OWNER_RWX = 448;
  /** 755: 所有者读写执行，组和其他人读执行 -> rwxr-xr-x */
  private static final int OWNER_RWX_GROUP_OTHER_RX = 493;
  /** 777: 所有者、组、其他人均可读写执行 -> rwxrwxrwx */
  private static final int OWNER_RW = 384;
  /** 1777: 粘滞位 + 所有人读写执行 -> rwxrwxrwt */
  private static final int STICKY_ALL_RWX = 1023;

  public final File base, rootfs, lib, tmp;

  public Rootfs(Context context) {
    base = new File(context.getFilesDir(), "ubox");
    rootfs = new File(base, "rootfs");
    lib = new File(base, "lib");
    tmp = new File(base, "tmp");
  }

  public boolean isInstalled() {
    return new File(rootfs, MARKER).isFile() && new File(rootfs, "bin/bash").exists();
  }

  /** 首装初始化（APT 源、常用工具）尚未完成的标记文件名。 */
  private static final String SETUP_MARKER = ".ubox-setup-pending";

  /**
   * rootfs 已解压但初始化未完成：用于应用被杀/重启后回到初始化步骤。
   *
   * <p>老版本升级上来的环境没有这个标记，会直接进项目台，不会被拉去重装工具。
   */
  public boolean isSetupPending() {
    return isInstalled() && new File(rootfs, SETUP_MARKER).isFile();
  }

  /** rootfs 解压完成后调用，标记初始化待完成。 */
  public void markSetupPending() throws IOException {
    write(new File(rootfs, SETUP_MARKER), "1");
  }

  /** 初始化完成或用户跳过后调用；随 rootfs 一起删除，重置环境时自动失效。 */
  public void clearSetupPending() {
    //noinspection ResultOfMethodCallIgnored
    new File(rootfs, SETUP_MARKER).delete();
  }

  public interface Progress {
    public void update(String stage, long done, long total);
  }

  /** 从已下载的 tarball 解压到临时目录，全部完成后再替换，中途失败不会留下半套环境。 */
  public void install(Context context, File tarball, Progress progress) throws IOException {
    File staging = new File(base, "rootfs.staging");
    deleteRecursively(staging);
    if (!staging.mkdirs()) throw new IOException("无法创建 " + staging);

    long total = tarball.length();
    List<String[]> hardlinks = new ArrayList<>();
    List<Object[]> directoryModes = new ArrayList<>();
    try (CountingInputStream counted =
            new CountingInputStream(new BufferedInputStream(new FileInputStream(tarball), 1 << 16));
        TarArchiveInputStream tar =
            new TarArchiveInputStream(new GzipCompressorInputStream(counted))) {
      byte[] buffer = new byte[1 << 16];
      long lastReport = 0;
      TarArchiveEntry entry;
      while ((entry = tar.getNextEntry()) != null) {
        String name = normalize(entry.getName());
        if (name == null) continue;
        File target = new File(staging, name);
        if (entry.isDirectory()) {
          mkdirs(target);
          directoryModes.add(new Object[] {target, entry.getMode()});
        } else if (entry.isSymbolicLink()) {
          String linkTarget = normalize(entry.getLinkName());
          if (linkTarget == null) {
            // symlink 指向绝对路径或 .. 时无法安全解析，跳过该链接而非解压失败
            continue;
          }
          mkdirs(target.getParentFile());
          //noinspection ResultOfMethodCallIgnored
          target.delete();
          symlink(linkTarget, target);
        } else if (entry.isLink()) {
          String linked = normalize(entry.getLinkName());
          if (linked != null) hardlinks.add(new String[] {linked, name});
        } else if (entry.isFile()) {
          mkdirs(target.getParentFile());
          //noinspection ResultOfMethodCallIgnored
          target.delete();
          try (OutputStream out = new FileOutputStream(target)) {
            int n;
            while ((n = tar.read(buffer)) != -1) out.write(buffer, 0, n);
          }
          chmod(target, (entry.getMode() & ALL_RWX) | OWNER_RW);
        }
        // 设备节点、FIFO 在 proot 里由宿主 /dev 提供，直接跳过
        if (counted.count - lastReport > 256 * 1024) {
          lastReport = counted.count;
          progress.update(context.getString(dev.ubox.pocketenv.R.string.settings_install_extracting), counted.count, total);
        }
      }
    }
    progress.update(context.getString(dev.ubox.pocketenv.R.string.settings_install_configuring), total, total);
    for (String[] link : hardlinks) {
      File source = new File(staging, link[0]);
      File target = new File(staging, link[1]);
      mkdirs(target.getParentFile());
      //noinspection ResultOfMethodCallIgnored
      target.delete();
      try {
        Os.link(source.getAbsolutePath(), target.getAbsolutePath());
      } catch (ErrnoException denied) {
        copyFile(source, target);
      }
    }
    for (Object[] directory : directoryModes)
      chmod((File) directory[0], ((Integer) directory[1] & ALL_RWX) | OWNER_RWX);

    configure(staging);
    writeBaseManifest(context, staging);
    write(new File(staging, MARKER), "Ubuntu 24.04");

    deleteRecursively(rootfs);
    if (!staging.renameTo(rootfs)) throw new IOException("无法启用新的 rootfs");
  }

  /** 只在首次安装时写入，之后归用户管理。 */
  private void configure(File root) throws IOException {
    File resolv = new File(root, "etc/resolv.conf");
    //noinspection ResultOfMethodCallIgnored
    resolv.delete(); // 原本是指向 systemd-resolved 的符号链接
    write(resolv, "nameserver 223.5.5.5\nnameserver 8.8.8.8\nnameserver 1.1.1.1\n");
    write(
        new File(root, "etc/hosts"),
        "127.0.0.1 localhost\n::1 localhost ip6-localhost ip6-loopback\n");
    // proot 里没有真正的 setgroups/setuid，apt 降权到 _apt 会失败
    write(
        new File(root, "etc/apt/apt.conf.d/99ubox"),
        "APT::Sandbox::User \"root\";\nAcquire::Retries \"3\";\n");
    File tmpDir = new File(root, "tmp");
    mkdirs(tmpDir);
    chmod(tmpDir, STICKY_ALL_RWX);
  }

  /**
   * 记录 Ubuntu Base 基线文件的类型、大小和 mtime，供增量备份识别被改动的 Base 文件。
   *
   * <p>旧版本环境没有清单时在下次会话启动前按当前状态补生成；此前对 Base 文件的修改
   * 无法追溯，会作为新基线，不会进入本次备份。
   */
  private void writeBaseManifest(Context context, File root) throws IOException {
    StringBuilder out = new StringBuilder();
    Set<String> dirs = new java.util.TreeSet<>();
    for (String path : readAsset(context).split("\n")) {
      path = path.trim();
      if (path.isEmpty()) continue;
      for (int slash = path.indexOf('/'); slash > 0; slash = path.indexOf('/', slash + 1))
        dirs.add(path.substring(0, slash));
      try {
        StructStat stat = Os.lstat(new File(root, path).getAbsolutePath());
        char type;
        if (android.system.OsConstants.S_ISDIR(stat.st_mode)) type = 'd';
        else if (android.system.OsConstants.S_ISLNK(stat.st_mode)) type = 'l';
        else if (android.system.OsConstants.S_ISREG(stat.st_mode)) type = 'f';
        else continue;
        out.append(type).append('\t')
            .append(type == 'd' ? 0 : stat.st_size).append('\t')
            .append(type == 'd' ? 0 : stat.st_mtime).append('\t')
            .append(path).append('\n');
      } catch (ErrnoException missing) {
        // 基线清单与当前环境存在版本差异时，个别路径可能不存在
      }
    }
    for (String dir : dirs) out.append("d\t0\t0\t").append(dir).append('\n');
    write(new File(root, "usr/local/lib/ubox/base-manifest.txt"), out.toString());
  }

  /** 把应用进程的补充组写进 /etc/group，否则 bash 会反复提示 cannot find name for group ID。 */
  private static void addAndroidGroups(File root) throws IOException {
    Set<String> gids = new LinkedHashSet<>();
    try (InputStream in = new FileInputStream("/proc/self/status")) {
      for (String line : new String(Io.readAllBytes(in), StandardCharsets.UTF_8).split("\n"))
        if (line.startsWith("Groups:"))
          for (String gid : line.substring(7).trim().split("\\s+")) if (!gid.isEmpty()) gids.add(gid);
    }
    gids.add(String.valueOf(android.os.Process.myUid() % 100000));
    StringBuilder group = new StringBuilder(), gshadow = new StringBuilder();
    Set<String> known = new java.util.HashSet<>();
    for (String line : read(new File(root, "etc/group")).split("\n")) {
      String[] fields = line.split(":", -1);
      if (fields.length > 2) known.add(fields[2]);
    }
    for (String gid : gids) {
      if (known.contains(gid)) continue;
      group.append("aid_").append(gid).append(":x:").append(gid).append(":root\n");
      gshadow.append("aid_").append(gid).append(":*::root\n");
    }
    append(new File(root, "etc/group"), group.toString());
    append(new File(root, "etc/gshadow"), gshadow.toString());
  }

  /** 每次启动会话前执行：刷新随 APK 更新的脚本和兼容文件。 */
  public void refreshGuestFiles(Context context) throws IOException {
    mkdirs(lib);
    mkdirs(tmp);
    File local = new File(rootfs, "usr/local/bin");
    writeAsset(context, "guest/ubox-mirror", new File(local, "ubox-mirror"), OWNER_RWX_GROUP_OTHER_RX);
    writeAsset(context, "guest/ubox-npm-registry", new File(local, "ubox-npm-registry"), OWNER_RWX_GROUP_OTHER_RX);
    writeAsset(context, "guest/ubox-pypi-mirror", new File(local, "ubox-pypi-mirror"), OWNER_RWX_GROUP_OTHER_RX);
    writeAsset(context, "guest/ubox-goproxy", new File(local, "ubox-goproxy"), OWNER_RWX_GROUP_OTHER_RX);
    writeAsset(context, "guest/ubox-node", new File(local, "ubox-node"), OWNER_RWX_GROUP_OTHER_RX);
    writeAsset(context, "guest/ubox-install", new File(local, "ubox-install"), OWNER_RWX_GROUP_OTHER_RX);
    writeAsset(context, "guest/ubox-android-sdk", new File(local, "ubox-android-sdk"), OWNER_RWX_GROUP_OTHER_RX);
    writeAsset(context, "guest/ubox-sshd", new File(local, "ubox-sshd"), OWNER_RWX_GROUP_OTHER_RX);
    writeAsset(context, "guest/ubox-backup", new File(local, "ubox-backup"), OWNER_RWX_GROUP_OTHER_RX);
    writeAsset(context, "guest/ubox-restore", new File(local, "ubox-restore"), OWNER_RWX_GROUP_OTHER_RX);
    if (new File("/system/bin/ping").exists())
      writeAsset(context, "guest/ping", new File(local, "ping"), OWNER_RWX_GROUP_OTHER_RX);
    writeAsset(
        context, "guest/node-compat.cjs", new File(rootfs, "usr/local/lib/ubox/node-compat.cjs"), OWNER_RW_GROUP_OTHER_R);
    writeAsset(
        context, "guest/ubox-jsonc.cjs", new File(rootfs, "usr/local/lib/ubox/ubox-jsonc.cjs"), OWNER_RW_GROUP_OTHER_R);
    File uboxLib = new File(rootfs, "usr/local/lib/ubox");
    writeAsset(context, "guest/base-files.txt", new File(uboxLib, "base-files.txt"), OWNER_RW_GROUP_OTHER_R);
    writeAsset(context, "guest/base-packages.txt", new File(uboxLib, "base-packages.txt"), OWNER_RW_GROUP_OTHER_R);
    // 旧环境升级后补生成基线清单；新环境在 install 时已生成
    if (!new File(uboxLib, "base-manifest.txt").isFile()) writeBaseManifest(context, rootfs);
    writeAsset(context, "guest/profile.sh", new File(rootfs, "etc/profile.d/ubox.sh"), OWNER_RW_GROUP_OTHER_R);
    writeAsset(context, "guest/motd", new File(rootfs, "etc/ubox-motd"), OWNER_RW_GROUP_OTHER_R);
    // 授权（如存储）后应用会获得新的补充组，每次都补齐
    addAndroidGroups(rootfs);
    writeFakeProc();
  }

  public File fakeProc(String name) {
    return new File(base, "proc/" + name);
  }

  /** Android 8+ 不允许应用读取这些文件，读不到时用假数据绑定过去（与 proot-distro 做法一致）。 */
  private void writeFakeProc() throws IOException {
    write(fakeProc("loadavg"), "0.12 0.07 0.02 2/165 765\n");
    write(
        fakeProc("stat"),
            """
                    cpu  1957 0 2877 93280 262 342 254 87 0 0
                    cpu0 31 0 226 12027 82 10 4 9 0 0
                    intr 63361 0 0 0 0 0 0 0 0 0
                    ctxt 38014093
                    btime 1694292441
                    processes 26442
                    procs_running 1
                    procs_blocked 0
                    softirq 75663 0 5903 6 25375 10774 0 243 11685 0 21677
                    """);
    write(fakeProc("uptime"), "124.08 932.80\n");
    write(fakeProc("version"), "Linux version 6.1.0-ubox (proot) #1 SMP PREEMPT\n");
    write(fakeProc("vmstat"), "nr_free_pages 1743136\nnr_zone_inactive_anon 179281\n");
  }

  public void delete() throws IOException {
    deleteRecursively(new File(base, "rootfs.staging"));
    deleteRecursively(rootfs);
  }

  // ---------------------------------------------------------------- 工具方法

  /** 去掉 ./ 前缀，拒绝绝对路径和 ..，防止解压到 rootfs 外面。 */
  public static String normalize(String name) {
    while (name.startsWith("./")) name = name.substring(2);
    while (name.startsWith("/")) name = name.substring(1);
    if (name.endsWith("/")) name = name.substring(0, name.length() - 1);
    if (name.isEmpty() || name.equals(".")) return null;
    for (String part : name.split("/")) if (part.equals("..")) return null;
    return name;
  }

  public static void deleteRecursively(File file) throws IOException {
    if (!file.exists() && !isSymlink(file)) return;
    if (file.isDirectory() && !isSymlink(file)) {
      //noinspection ResultOfMethodCallIgnored
      file.setWritable(true);
      //noinspection ResultOfMethodCallIgnored
      file.setExecutable(true);
      File[] children = file.listFiles();
      if (children != null) for (File child : children) deleteRecursively(child);
    }
    if (!file.delete() && (file.exists() || isSymlink(file)))
      throw new IOException("无法删除 " + file);
  }

  private static boolean isSymlink(File file) {
    try {
      return android.system.OsConstants.S_ISLNK(Os.lstat(file.getAbsolutePath()).st_mode);
    } catch (ErrnoException missing) {
      return false;
    }
  }

  private static void mkdirs(@Nullable File directory) throws IOException {
    if (directory == null) return;
    if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory())
      throw new IOException("无法创建目录 " + directory);
  }

  private static void symlink(String target, File link) throws IOException {
    try {
      Os.symlink(target, link.getAbsolutePath());
    } catch (ErrnoException error) {
      throw new IOException("创建符号链接失败 " + link + " -> " + target, error);
    }
  }

  private static void chmod(File file, int mode) {
    try {
      Os.chmod(file.getAbsolutePath(), mode);
    } catch (ErrnoException ignored) {
      // 权限位不是致命问题，保持默认即可
    }
  }

  private static void copyFile(File source, File target) throws IOException {
    try (InputStream in = new FileInputStream(source);
        OutputStream out = new FileOutputStream(target)) {
      Io.transferTo(in, out);
    }
    chmod(target, source.canExecute() ? OWNER_RWX_GROUP_OTHER_RX : OWNER_RW_GROUP_OTHER_R);
  }

  private static String read(File file) {
    try (InputStream in = new FileInputStream(file)) {
      return new String(Io.readAllBytes(in), StandardCharsets.UTF_8);
    } catch (IOException missing) {
      return "";
    }
  }

  private static void write(File file, String text) throws IOException {
    mkdirs(file.getParentFile());
    //noinspection ResultOfMethodCallIgnored
    file.delete();
    try (OutputStream out = new FileOutputStream(file)) {
      out.write(text.getBytes(StandardCharsets.UTF_8));
    }
  }

  private static void append(File file, String text) throws IOException {
    if (text.isEmpty()) return;
    try (OutputStream out = new FileOutputStream(file, true)) {
      out.write(text.getBytes(StandardCharsets.UTF_8));
    }
  }

  private static String readAsset(Context context) throws IOException {
    try (InputStream in = context.getAssets().open("guest/base-files.txt")) {
      return new String(Io.readAllBytes(in), StandardCharsets.UTF_8).trim();
    }
  }

  private static void writeAsset(Context context, String asset, File target, int mode)
      throws IOException {
    mkdirs(target.getParentFile());
    //noinspection ResultOfMethodCallIgnored
    target.delete();
    try (InputStream in = context.getAssets().open(asset);
        OutputStream out = new FileOutputStream(target)) {
      Io.transferTo(in, out);
    }
    chmod(target, mode);
  }

  private static final class CountingInputStream extends FilterInputStream {
    long count;

    CountingInputStream(InputStream in) {
      super(in);
    }

    @Override
    public int read() throws IOException {
      int b = super.read();
      if (b != -1) count++;
      return b;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
      int n = super.read(b, off, len);
      if (n > 0) count += n;
      return n;
    }

    @Override
    public long skip(long n) throws IOException {
      long skipped = super.skip(n);
      count += skipped;
      return skipped;
    }
  }
}
