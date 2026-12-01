package dev.ubox.pocketenv.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Git 项目操作的纯逻辑：变更列表查询与解析、暂存并提交的命令拼装、全局身份读写命令。
 *
 * <p>纯字符串 + 纯函数，无 Android 依赖，可单元测试。实际执行由调用方经
 * {@code UbuntuProcess.runScript} 完成，本类只负责生成脚本与解析输出。
 */
public final class GitOps {
  private GitOps() {}

  /** 查询工作区变更（porcelain 格式，每行 {@code XY <path>}，默认不含被 .gitignore 忽略的文件）。 */
  public static String statusScript(String dir) {
    // core.quotepath=false：非 ASCII 路径原样输出，避免八进制转义后无法回传给 git add
    return "cd " + quote(dir) + " && git -c core.quotepath=false status --porcelain";
  }

  /**
   * 解析 {@code git status --porcelain} 输出为变更文件路径列表。
   *
   * <p>每行格式为两列状态 + 空格 + 路径；重命名行形如 {@code R  old -> new}，取新路径；
   * 含特殊字符的路径会被 git 用双引号包裹，去掉首尾引号。空行忽略。
   */
  public static List<String> changedFiles(String porcelain) {
    List<String> files = new ArrayList<>();
    if (porcelain == null) return files;
    for (String line : porcelain.split("\n")) {
      if (line.length() < 4) continue;
      // 前两列是 X/Y 状态，第 3 列是空格；路径从索引 3 起
      String path = line.substring(3);
      int arrow = path.indexOf(" -> ");
      if (arrow >= 0) path = path.substring(arrow + 4);
      path = unquote(path);
      if (!path.isEmpty()) files.add(path);
    }
    return files;
  }

  /** 只暂存勾选的文件并提交：{@code git add -- <files...> && git commit -m <msg>}。 */
  public static String commitScript(String dir, List<String> files, String message) {
    StringBuilder add = new StringBuilder();
    for (String file : files) add.append(' ').append(quote(file));
    return "cd " + quote(dir) + " && git add --" + add + " && git commit -m " + quote(message);
  }

  /**
   * 读取全局 user.name / user.email，输出 {@code name=<值>} / {@code email=<值>} 两行。
   *
   * <p>用 echo + 命令替换：未配置时 git 退出码非 0，直接串联会被当失败且丢失另一项，
   * 加前缀后无论是否配置都能稳定解析。
   */
  public static String configReadScript() {
    return "echo \"name=$(git config --global user.name)\"; "
        + "echo \"email=$(git config --global user.email)\"";
  }

  /** 从 {@link #configReadScript()} 的输出里取出某项值，缺失返回空串。 */
  public static String configValue(String output, String key) {
    String prefix = key + "=";
    if (output == null) return "";
    for (String line : output.split("\n"))
      if (line.startsWith(prefix)) return line.substring(prefix.length()).trim();
    return "";
  }

  /** 写入全局 user.name / user.email；参数为 null 或空则跳过该项。 */
  public static String configWriteScript(String name, String email) {
    List<String> parts = new ArrayList<>();
    if (name != null && !name.isBlank())
      parts.add("git config --global user.name " + quote(name));
    if (email != null && !email.isBlank())
      parts.add("git config --global user.email " + quote(email));
    return String.join(" && ", parts);
  }

  private static String unquote(String value) {
    if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\""))
      return value.substring(1, value.length() - 1);
    return value;
  }

  private static String quote(String value) {
    return "'" + value.replace("'", "'\\''") + "'";
  }
}
