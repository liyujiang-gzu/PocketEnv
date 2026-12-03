package dev.ubox.pocketenv.model;

import android.text.TextUtils;
import dev.ubox.pocketenv.util.Shell;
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

  /**
   * 查询工作区变更（porcelain v1 的 {@code -z} 格式，NUL 分隔且路径不做引号转义）。
   *
   * <p>用 {@code -z} 而非按行输出：含换行/引号/反斜杠的路径在普通格式下会被 C 风格
   * 转义，回传给 {@code git add} 时无法还原；{@code -z} 直接给原始字节，原样回传即可。
   * 默认不含被 .gitignore 忽略的文件。
   */
  public static String statusScript(String dir) {
    return "cd " + Shell.quote(dir) + " && git status --porcelain -z";
  }

  /**
   * 解析 {@code git status --porcelain -z} 输出为变更文件路径列表。
   *
   * <p>每项格式为两列状态 + 空格 + 路径，以 NUL 分隔；重命名/复制项是
   * {@code XY new\0old\0}，取新路径并跳过紧随其后的旧路径。空项忽略。
   */
  public static List<String> changedFiles(String porcelain) {
    List<String> files = new ArrayList<>();
    if (porcelain == null || porcelain.isEmpty()) return files;
    String[] entries = porcelain.split("\0", -1);
    for (int i = 0; i < entries.length; i++) {
      String entry = entries[i];
      if (entry.length() < 4) continue;
      String path = entry.substring(3);
      char x = entry.charAt(0), y = entry.charAt(1);
      // -z 下重命名/复制的旧路径作为下一项单独出现，跳过它
      if (x == 'R' || x == 'C' || y == 'R' || y == 'C') i++;
      if (!TextUtils.isEmpty(path)) files.add(path);
    }
    return files;
  }

  /**
   * 只暂存勾选的文件并提交：{@code git add -- <files…> && git commit -m <msg> -- <files…>}。
   *
   * <p>commit 末尾必须再限定路径，否则会把索引里此前已暂存、但用户未勾选的文件一并提交。
   */
  public static String commitScript(String dir, List<String> files, String message) {
    StringBuilder paths = new StringBuilder();
    for (String file : files) paths.append(' ').append(Shell.quote(file));
    return "cd " + Shell.quote(dir) + " && git add --" + paths
        + " && git commit -m " + Shell.quote(message) + " --" + paths;
  }

  /**
   * 读取全局 user.name / user.email / init.defaultBranch，输出 {@code name=<值>} /
   * {@code email=<值>} / {@code branch=<值>} 三行。
   *
   * <p>用 echo + 命令替换：未配置时 git 退出码非 0，直接串联会被当失败且丢失其余项，
   * 加前缀后无论是否配置都能稳定解析。
   */
  public static String configReadScript() {
    return "echo \"name=$(git config --global user.name)\"; "
        + "echo \"email=$(git config --global user.email)\"; "
        + "echo \"branch=$(git config --global init.defaultBranch)\"";
  }

  /** 从 {@link #configReadScript()} 的输出里取出某项值，缺失返回空串。 */
  public static String configValue(String output, String key) {
    String prefix = key + "=";
    if (output == null) return "";
    for (String line : output.split("\n"))
      if (line.startsWith(prefix)) return line.substring(prefix.length()).trim();
    return "";
  }

  /**
   * 写入全局 user.name / user.email / init.defaultBranch；参数为 null 或空则跳过该项。
   *
   * <p>{@code branch} 对应 {@code init.defaultBranch}，决定 {@code git init}
   * 新建仓库时的默认分支名。
   */
  public static String configWriteScript(String name, String email, String branch) {
    List<String> parts = new ArrayList<>();
    if (name != null && !name.isBlank())
      parts.add("git config --global user.name " + Shell.quote(name));
    if (email != null && !email.isBlank())
      parts.add("git config --global user.email " + Shell.quote(email));
    if (branch != null && !branch.isBlank())
      parts.add("git config --global init.defaultBranch " + Shell.quote(branch));
    return String.join(" && ", parts);
  }

  /**
   * 查询最近提交历史，每条一行：{@code <说明> <日期> <作者>}（不含 hash）。
   *
   * <p>用单行 {@code %s}（subject，git 已去掉换行）等单行占位符，输出可直接逐行展示。
   * 空仓库（尚无提交）时 git 退出码非 0，加 {@code 2>/dev/null || true} 吞掉错误、
   * 返回空输出，由调用方判空给出「暂无提交」提示。
   */
  public static String logScript(String dir) {
    return "cd " + Shell.quote(dir) + " && git log -n 30"
        + " --pretty=format:'%s %ad %an' --date=short 2>/dev/null || true";
  }
}
