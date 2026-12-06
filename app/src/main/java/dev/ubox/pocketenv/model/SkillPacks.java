package dev.ubox.pocketenv.model;

import java.util.List;

/**
 * 设置页「智能 → Agent Skills」内置技能包：语言选择、安装命令、卸载命令与安装检测。
 *
 * <p>全部安装到通用目录 {@code ~/.agents/skills}，Codex / Gemini / Copilot 等
 * 读取该目录的 AI Agent 可直接发现；各安装器统一用映射到该目录的通用目标
 * （codex / agents），避免逐个 agent 重复拷贝。纯数据 + 纯函数，无 Android
 * 依赖，可单元测试。
 */
public final class SkillPacks {
  private SkillPacks() {}

  /**
   * id：稳定标识；marker：通用目录下用于判断已安装的技能目录名；
   * dirs：该技能包装到通用目录下的全部技能目录，卸载时逐个删除。
   */
  public record Pack(String id, String marker, List<String> dirs) {}

  /** 原版 superpowers 的全部技能目录（obra/superpowers/skills）。 */
  private static final List<String> SUPERPOWERS_DIRS =
      List.of(
          "brainstorming",
          "diagnosing-superpowers",
          "dispatching-parallel-agents",
          "executing-plans",
          "finishing-a-development-branch",
          "receiving-code-review",
          "requesting-code-review",
          "subagent-driven-development",
          "systematic-debugging",
          "test-driven-development",
          "using-git-worktrees",
          "using-superpowers",
          "verification-before-completion",
          "writing-plans",
          "writing-skills");

  /** 中文版在原版基础上多出中文专用技能与 mcp-builder / workflow-runner。 */
  private static final List<String> SUPERPOWERS_ZH_DIRS =
      List.of(
          "brainstorming",
          "chinese-code-review",
          "chinese-commit-conventions",
          "chinese-documentation",
          "chinese-git-workflow",
          "diagnosing-superpowers",
          "dispatching-parallel-agents",
          "executing-plans",
          "finishing-a-development-branch",
          "mcp-builder",
          "receiving-code-review",
          "requesting-code-review",
          "subagent-driven-development",
          "systematic-debugging",
          "test-driven-development",
          "using-git-worktrees",
          "using-superpowers",
          "verification-before-completion",
          "workflow-runner",
          "writing-plans",
          "writing-skills");

  /** brooks-lint 的技能目录，其中 _shared 只被 brooks 系列引用。 */
  private static final List<String> BROOKS_DIRS =
      List.of(
          "_shared",
          "brooks-audit",
          "brooks-debt",
          "brooks-health",
          "brooks-review",
          "brooks-sweep",
          "brooks-test",
          "brooks-verify");

  private static final Pack SUPERPOWERS =
      new Pack("superpowers", "brainstorming", SUPERPOWERS_DIRS);
  private static final Pack SUPERPOWERS_ZH =
      new Pack("superpowers_zh", "brainstorming", SUPERPOWERS_ZH_DIRS);
  private static final Pack BROOKS = new Pack("brooks", "brooks-review", BROOKS_DIRS);
  private static final Pack IMPECCABLE = new Pack("impeccable", "impeccable", List.of("impeccable"));
  private static final Pack JSCPD = new Pack("jscpd", "jscpd", List.of("jscpd"));

  private static final List<Pack> ALL =
      List.of(SUPERPOWERS, SUPERPOWERS_ZH, BROOKS, IMPECCABLE, JSCPD);

  /** 英文环境用原版 superpowers，中文环境用 superpowers-zh；其余三个语言无关。 */
  public static List<Pack> forLocale(String language) {
    boolean zh = language != null && language.startsWith("zh");
    return List.of(zh ? SUPERPOWERS_ZH : SUPERPOWERS, BROOKS, IMPECCABLE, JSCPD);
  }

  /**
   * 确保 Node.js 可用：技能包安装器统一走 {@code npx}，但设置页直接调用 npx 不会像
   * {@code ubox-install npm} 那样自动补装 Node。这里先探测 npx，缺失时安装；安装失败则
   * 因 {@code &&} 短路，不再执行后面的 npx，避免报一堆看不懂的错。
   */
  private static final String NODE_GUARD =
      "command -v npx >/dev/null 2>&1 || { echo '==> 未检测到 Node.js，先安装'; ubox-install node; }";

  /** 安装命令：统一落到通用目录 {@code ~/.agents/skills}，执行前确保 Node.js 已安装。 */
  public static String installCommand(String id) {
    return NODE_GUARD + " && " + npxCommand(id);
  }

  private static String npxCommand(String id) {
    switch (id) {
      case "superpowers":
        // 原版 superpowers 无单行 npx 安装器，走 skills CLI 装整套技能到通用目录
        return "npx --yes --loglevel info skills add obra/superpowers --skill '*' -g -a codex -y";
      case "superpowers_zh":
        // Codex 的全局目录就是 ~/.agents/skills（与其它开放 agent 共用）
        return "npx --yes --loglevel info superpowers-zh --global --tool codex";
      case "brooks":
        return "npx --yes --loglevel info brooks-lint install agents";
      case "impeccable":
        return "npx --yes --loglevel info impeccable install -y --providers=codex --scope=global";
      case "jscpd":
        return "npx --yes --loglevel info skills add kucherenko/jscpd --skill jscpd -g -a codex -y";
      default:
        throw new IllegalArgumentException("未知技能包: " + id);
    }
  }

  /**
   * 卸载命令：直接删除该技能包装到通用目录下的技能目录。
   *
   * <p>brooks / impeccable 未提供卸载命令，superpowers-zh 的卸载同样只是删目录；
   * 统一走 rm 既不依赖 Node，也能覆盖全部安装器。
   */
  public static String uninstallCommand(String id) {
    StringBuilder command = new StringBuilder("rm -rf");
    for (String dir : pack(id).dirs()) {
      command.append(" \"$HOME/.agents/skills/").append(dir).append("\"");
    }
    return command.toString();
  }

  private static Pack pack(String id) {
    for (Pack pack : ALL) {
      if (pack.id().equals(id)) {
        return pack;
      }
    }
    throw new IllegalArgumentException("未知技能包: " + id);
  }

  /** 安装检测脚本：每行输出 {@code skill_<id>=1/0}，供设置页状态解析。 */
  public static String statusScript() {
    StringBuilder script = new StringBuilder();
    for (Pack pack : ALL) {
      String dir = "$HOME/.agents/skills/" + pack.marker();
      script.append("[ -d \"").append(dir).append("\" ] && echo skill_")
          .append(pack.id()).append("=1 || echo skill_").append(pack.id()).append("=0\n");
    }
    return script.toString();
  }
}
