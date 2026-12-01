package dev.ubox.pocketenv.model;

import java.util.regex.Pattern;

/**
 * 「新建项目」的纯逻辑：模板定位、项目名称校验、创建脚本与模板内 package.json 改名。
 *
 * <p>纯函数，无 Android 依赖，可单元测试。模板 zip 打进 APK assets，由调用方在宿主侧
 * 解压到 guest 可见的 staging 目录后，再执行本类生成的脚本把内容搬进工作区并 {@code git init}。
 */
public final class Templates {
  private Templates() {}

  /** Vue 3 模板在 assets 下的相对路径。 */
  public static final String VUE3_ASSET = "template/hello-vue3.zip";

  /** 模板 package.json 里写死的项目名，创建时替换为用户输入。 */
  public static final String VUE3_PLACEHOLDER_NAME = "hello-vue3";

  /** 合法项目名：字母/数字开头，只含字母数字与 . _ -。 */
  private static final Pattern NAME = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]*$");

  /** 项目名称是否合法（用作目录名，兼作 shellQuote 之外的显式防呆）。 */
  public static boolean isValidName(String name) {
    return name != null && NAME.matcher(name).matches();
  }

  /**
   * 生成把 staging 内容搬进工作区的 guest 脚本：建目标目录、拷入 staging 全部内容
   * （含隐藏文件）、删 staging、进目录 {@code git init}。不自动首次提交。
   */
  public static String createScript(String workspaceDir, String name, String stagingGuestDir) {
    String target = quote(workspaceDir + "/" + name);
    String staging = quote(stagingGuestDir);
    // 目标目录已存在则报错退出（防覆盖），并清掉暂存目录，避免残留
    String failIfExists = "[ -e " + target + " ] && { echo "
        + quote("创建失败：目标目录已存在 " + workspaceDir + "/" + name) + "; rm -rf " + staging
        + "; exit 1; }; ";
    return failIfExists
        + "mkdir -p " + target
        + " && cp -a " + quote(stagingGuestDir + "/.") + " " + quote(workspaceDir + "/" + name + "/")
        + " && rm -rf " + staging
        + " && cd " + target
        + " && git init";
  }

  /** 把模板 package.json 里写死的 name 字段替换为用户项目名。 */
  public static String packageJsonWithName(String json, String name) {
    return json.replace("\"name\": \"" + VUE3_PLACEHOLDER_NAME + "\"", "\"name\": \"" + name + "\"");
  }

  private static String quote(String value) {
    return "'" + value.replace("'", "'\\''") + "'";
  }
}
