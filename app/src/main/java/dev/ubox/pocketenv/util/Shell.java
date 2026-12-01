package dev.ubox.pocketenv.util;

/** shell 参数拼接的统一工具，避免各处自行转义导致策略漂移。 */
public final class Shell {
  private Shell() {}

  /** 用 POSIX 单引号包裹参数，内部的 {@code '} 转义为 {@code '\''}。 */
  public static String quote(String value) {
    return "'" + value.replace("'", "'\\''") + "'";
  }
}
