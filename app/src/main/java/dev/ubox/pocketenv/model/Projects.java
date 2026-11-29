package dev.ubox.pocketenv.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 项目启动页的纯逻辑：工作区路径解析、子目录项目枚举、项目类型识别。
 *
 * <p>纯数据 + 纯函数，无 Android 依赖，可单元测试。工作区即 guest 内的一个目录
 * （默认 {@code ~/work/}），其下每个子目录视为一个项目；项目类型按目录内的
 * 标记文件（package.json、go.mod、.git 等）推断，用于在 UI 上标注。
 */
public final class Projects {
  private Projects() {}

  /** 工作区默认路径（guest 内，~ 即 /root）。 */
  public static final String DEFAULT_WORKSPACE = "~/work/";

  /** 一个项目：目录名 + 识别出的类型标签。 */
  public record Project(String name, String type) {}

  /**
   * 标记 → 类型规则，按插入顺序匹配，命中即返回（先具体后通用，.git 兜底排最后）。
   * 值为该类型对应的标记文件名（.git 是目录，其余是文件）。
   */
  private static final Map<String, String[]> RULES = new LinkedHashMap<>();

  static {
    RULES.put("Node.js", new String[] {"package.json"});
    RULES.put("Python", new String[] {"pyproject.toml", "requirements.txt", "setup.py"});
    RULES.put("Go", new String[] {"go.mod", "go.work"});
    RULES.put("Gradle", new String[] {"build.gradle", "build.gradle.kts"});
    RULES.put("Maven", new String[] {"pom.xml"});
    RULES.put("Rust", new String[] {"Cargo.toml"});
    RULES.put("Git 仓库", new String[] {".git"});
  }

  /** 无任何标记命中时的类型标签。 */
  private static final String GENERIC = "通用目录";

  /** 按目录内存在的标记集合推断项目类型。 */
  public static String detectType(Collection<String> markers) {
    for (Map.Entry<String, String[]> rule : RULES.entrySet())
      for (String marker : rule.getValue()) if (markers.contains(marker)) return rule.getKey();
    return GENERIC;
  }

  /**
   * 把用户输入的工作区路径规整为 guest 内绝对路径：~ → /root，去尾部斜杠，
   * 相对路径兜底到 /root 下。空输入回落默认值。
   */
  public static String resolveWorkspace(String input) {
    String path = (input == null || input.isBlank()) ? DEFAULT_WORKSPACE : input.trim();
    if (path.startsWith("~")) path = "/root" + path.substring(1);
    if (!path.startsWith("/")) path = "/root/" + path;
    while (path.length() > 1 && path.endsWith("/")) path = path.substring(0, path.length() - 1);
    return path;
  }

  /**
   * 生成枚举工作区子目录项目的 guest 脚本：确保目录存在，遍历一级非隐藏子目录，
   * 每个输出一行 {@code 标记1,标记2,…|名称}（无标记则标记段为空）。.git 作为目录标记。
   *
   * <p>标记段放在前、目录名放在后，且解析时按第一个 {@code |} 切分：目录名可含
   * {@code |}（Linux 合法），而标记名是固定集合、必不含 {@code |}，故这样取「名字
   * = 第一个 | 之后全部」不会被目录名里的 {@code |} 截断。
   */
  public static String listingScript(String resolvedDir) {
    StringBuilder files = new StringBuilder();
    for (String[] markers : RULES.values())
      for (String marker : markers)
        if (!marker.startsWith(".")) files.append(marker).append(' ');
    String quoted = shellQuote(resolvedDir);
    return "mkdir -p " + quoted + " 2>/dev/null\n"
        + "cd " + quoted + " 2>/dev/null || exit 0\n"
        + "for d in */ ; do\n"
        + "  [ -d \"$d\" ] || continue\n"
        + "  n=\"${d%/}\"\n"
        + "  case \"$n\" in .*) continue ;; esac\n"
        + "  m=\"\"\n"
        + "  for f in " + files.toString().trim() + " ; do\n"
        + "    [ -e \"$d$f\" ] && m=\"$m$f,\"\n"
        + "  done\n"
        + "  [ -d \"$d.git\" ] && m=\"$m.git,\"\n"
        + "  echo \"$m|$n\"\n"
        + "done\n";
  }

  /** 解析枚举脚本输出（仅 标记|名称 行）为项目列表。按第一个 | 切分，名字段取其后全部。 */
  public static List<Project> parse(String output) {
    List<Project> projects = new ArrayList<>();
    if (output == null) return projects;
    for (String line : output.split("\n")) {
      int bar = line.indexOf('|');
      if (bar < 0) continue;
      Set<String> markers = new HashSet<>();
      for (String marker : line.substring(0, bar).split(",")) {
        String trimmed = marker.trim();
        if (!trimmed.isEmpty()) markers.add(trimmed);
      }
      String name = line.substring(bar + 1).trim();
      if (name.isEmpty()) continue;
      projects.add(new Project(name, detectType(markers)));
    }
    return projects;
  }

  private static String shellQuote(String value) {
    return "'" + value.replace("'", "'\\''") + "'";
  }
}
