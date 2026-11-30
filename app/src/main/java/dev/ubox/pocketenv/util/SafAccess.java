package dev.ubox.pocketenv.util;

import android.content.Context;
import android.content.SharedPreferences;

import dev.ubox.pocketenv.runtime.SshManager;
/**
 * 「授权访问 Ubuntu」开关的状态：决定是否把容器（rootfs）文件通过 SAF 暴露给第三方应用。
 *
 * <p>与「授权访问 /sdcard」不同，这是纯软件控制，无需跳系统页：provider 各查询入口回读本开关，
 * 关闭即隐藏 root、第三方读不到内容。默认不暴露（收紧）。只管第三方 SAF 可见性，
 * 不影响 proot/终端对文件的读写（那些走 Rootfs 内部路径，不经 SAF）。
 *
 * <p>沿用 {@link SshManager} 的集中 prefs 文件 {@code ubox}，不另建 prefs 各处漂移。
 * 编解码用纯 Java 实现，不依赖框架。
 */
public final class SafAccess {
  static final String PREFS = "ubox";
  static final String PREF_SAF_ACCESS = "saf_access";
  /** 默认不暴露容器文件给第三方。 */
  static final boolean DEFAULT = false;

  private SafAccess() {}

  /** 读开关真实状态；无 prefs 时为默认值。供 provider 各查询入口先调。 */
  public static boolean granted(Context context) {
    if (context == null) return DEFAULT;
    SharedPreferences prefs =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    return prefs.getBoolean(PREF_SAF_ACCESS, DEFAULT);
  }

  /** 写开关真实状态；写后 provider 即时生效。 */
  public static void setGranted(Context context, boolean granted) {
    if (context == null) return;
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putBoolean(PREF_SAF_ACCESS, granted).apply();
  }
}
