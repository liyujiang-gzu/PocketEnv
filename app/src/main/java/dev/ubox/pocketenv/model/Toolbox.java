package dev.ubox.pocketenv.model;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 设置页「软件安装」目录：全部工具的声明与安装/卸载/检测命令生成。
 *
 * <p>纯数据 + 纯函数，无 Android 依赖，可单元测试。{@link #SECTIONS} 是
 * 设置页「环境」标签的分区；AI Agent 与 MCP Server 单列为
 * {@link #AI_AGENT_SECTION} / {@link #MCP_SECTION}（设置页「智能」标签）。
 * 查找、状态检测等跨全部分区的逻辑走 {@link #ALL_SECTIONS}。新增通用工具加到
 * {@link #SECTIONS}；AI agent 加到 {@link #AI_AGENT_TOOLS}；MCP 连接器加到
 * {@link #MCP_SECTION}，并在 {@link #mcpConfigureScript} 系列方法里维护注册命令。
 */
public final class Toolbox {
  private Toolbox() {}

  /** userData 里标记散文件（非目录）的前缀，purge 时用 rm -f 而非 rm -rf。 */
  private static final String FILE_MARKER = ":file:";

  public enum Kind { APT, NODE, NPM, UV, GO, CURL, GRADLE, ANDROID_SDK }

  /** packages：apt/npm 包名；check：NODE/NPM 用来判断是否已安装的命令名。 */
  public record Tool(String id, String title, String summary, Kind kind, String[] packages, String check,
                     String[] userData) {
    public String installCommand() {
      switch (kind) {
        case APT: return "ubox-install apt " + String.join(" ", packages);
        case NPM:
          // 兜底：个别 npm 包的 bin 可能没正确注册进 PATH（装完 command -v 找不到）。
          // 这里在 npm 装完后补建软链（仅当命令缺失且包内二进制存在时），自带 bin
          // 的包不会触发，不影响正常安装。
          String bin = check, pkg = packages[0];
          // 兜底软链路径用 npm 实际落地的包目录名。scoped 包会剥掉 scope（如
          // @scope/foo 落地为 node_modules/foo），故取最后一个 / 之后的包名部分；
          // 非 scoped 包该表达式原样返回包名
          String pkgDir = pkg.substring(pkg.lastIndexOf('/') + 1);
          return "ubox-install npm " + pkg
              + " && command -v " + bin + " >/dev/null 2>&1 || { f=$(npm root -g)"
              + "/" + pkgDir + "/bin/" + bin
              + "; [ -x \"$f\" ] && ln -sf \"$f\" /usr/local/bin/" + bin
              + " && echo 已为 " + bin + " 创建命令链接"
              + " || { echo 未找到 " + bin + " 二进制; false; }; }";
        case UV: return "ubox-install uv";
        case GO: return "ubox-install go";
        case GRADLE: return "ubox-install gradle";
        case ANDROID_SDK: return "ubox-install android-sdk";
        case CURL:
          // rust 走加固后的镜像安装：脚本取 rsproxy（与 sh.rustup.rs 字节一致），
          // 强制 HTTPS + TLS 1.2 以上，并对瞬断连接自动重试；dist/update root 也切
          // 国内镜像，避免工具链从 static.rust-lang.org 慢速下载。
          // 由 rustup 写入 ~/.cargo/bin 到 shell 配置（新会话即可用 cargo）。
          if (id.equals("rust"))
            return "export RUSTUP_DIST_SERVER=https://rsproxy.cn"
                + " RUSTUP_UPDATE_ROOT=https://rsproxy.cn/rustup;"
                + " curl --proto '=https' --tlsv1.2 -sSf --retry 3 --retry-delay 1 --retry-all-errors "
                + packages[0] + " | bash";
          return "curl -fsSL " + packages[0] + " | bash";
        case NODE: return "ubox-install node";
        default: throw new IllegalStateException("未处理的安装类型: " + kind);
      }
    }

    public String removeCommand() {
      switch (kind) {
        case APT: return "ubox-install apt-remove " + String.join(" ", packages);
        case NPM:
          // npm uninstall -g 只清 npm 自己建的 bin 软链；install 阶段的兜底会在
          // /usr/local/bin/<bin> 补建软链（仅当包没声明 bin 字段时触发），npm 不管它。
          // 卸载时一并删掉，避免孤儿软链残留。
          // codebuddy 另在 ~/.local/share/codebuddy 落运行时数据（属本体，非用户配置），
          // 与 npm 包一并无条件删；用户配置 ~/.codebuddy、~/.workbuddy 交 userData 弹窗决定。
          // 兜底软链用 ; 而非 &&：npm 卸载失败时也清掉，避免命令指向已删除的二进制
          // （失败信息仍会打印在终端里）。
          String npmRemove = "ubox-install npm-remove " + String.join(" ", packages)
              + " ; rm -f /usr/local/bin/" + check;
          if (id.equals("codebuddy"))
            npmRemove += " ; rm -rf \"$HOME/.local/share/codebuddy\"";
          if (id.equals("forma-3d"))
            // 连接器卸载后撤销各智能体里的 MCP 注册，避免智能体拉起已删除的二进制。
            npmRemove += " ; " + mcpRemoveScript("forma");
          if (id.equals("gen-image"))
            // 启动器是绝对路径且可能含 API Key，先于 npm 卸载删除；随后撤销各智能体的注册。
            npmRemove = "rm -f /usr/local/bin/gen-image-mcp-run ; " + npmRemove
                + " ; " + mcpRemoveScript("gen-image");
          return npmRemove;
        case UV: return "rm -f /usr/local/bin/uv \"$HOME/.local/bin/uv\" \"$HOME/.local/bin/uvx\""
            + " && echo 已卸载 uv";
        case GO: return "rm -rf /usr/local/go /usr/local/bin/go /usr/local/bin/gofmt"
            + " && echo 已卸载 Go";
        case GRADLE: return "rm -rf /usr/local/gradle /usr/local/bin/gradle"
            + " && echo 已卸载 Gradle";
        case ANDROID_SDK: return "ubox-install android-sdk remove";
        case CURL:
            return switch (id) {
                case "qwen" ->
                    // qwen 装到 ~/.local/bin/qwen + ~/.local/lib/qwen-code；PATH block 写进 .bashrc，
                    // 无 .bashrc 时兜底写 .bash_profile，两处都清。
                    // 注意：sed 一次传多个文件时，任一文件缺失会报「can't read」并非 0 退出，导致整条
                    // 卸载命令失败；故先用 [ -f ] 只对存在的文件执行，缺失即跳过，sed 真失败仍中断。
                        "rm -f \"$HOME/.local/bin/qwen\" && rm -rf \"$HOME/.local/lib/qwen-code\""
                        + " && for f in \"$HOME/.bashrc\" \"$HOME/.bash_profile\"; do"
                        + " if [ -f \"$f\" ]; then"
                        + " sed -i '/# Qwen Code PATH block begin/,/# Qwen Code PATH block end/d' \"$f\";"
                        + " fi; done"
                        + " && echo 已卸载 QwenCode";
                case "antigravity" ->
                    // 官方脚本无卸载命令，本体只是 ~/.local/bin/agy 单个二进制（不改 shell 配置）；
                    // 用户数据 ~/.cache/antigravity（含安装 staging）交 userData 弹窗决定是否清理。
                        "rm -f \"$HOME/.local/bin/agy\" && echo 已卸载 Antigravity CLI";
                case "opencode" ->
                    // 本体卸载：opencode 二进制与后台服务依赖在 ~/.opencode（含 bin），PATH 写进
                    // shell 配置的第一个存在文件（.bashrc/.bash_profile/.profile 等），格式为
                    // 「# opencode」注释 + 紧跟 export PATH 行。候选文件都清，精确匹配这两行避免误删。
                    // 用户数据 ~/.config/opencode 不在此删，交由卸载弹窗按 userData 决定是否清理。
                    // 同 qwen：先用 [ -f ] 过滤存在文件，避免 sed 因某个候选缺失而报错中断整条命令。
                        "rm -rf \"$HOME/.opencode\""
                        + " && for f in \"$HOME/.bashrc\" \"$HOME/.bash_profile\" \"$HOME/.profile\"; do"
                        + " if [ -f \"$f\" ]; then"
                        + " sed -i '/^# opencode$/{N;/\\nexport PATH=.*\\/\\.opencode\\/bin:\\$PATH$/d}' \"$f\";"
                        + " fi; done"
                        + " && echo 已卸载 OpenCode";
                case "rust" ->
                    // rustup 官方卸载命令优先（清 ~/.cargo、~/.rustup 及 .bashrc 的 PATH 行）；
                    // rustup 不存在或失败时手动兜底删两个目录 + 精确清 .bashrc 的「# Rust」PATH 两行
                        "if [ -x \"$HOME/.cargo/bin/rustup\" ]; then \"$HOME/.cargo/bin/rustup\" self uninstall -y; fi"
                        + " ; rm -rf \"$HOME/.cargo\" \"$HOME/.rustup\""
                        + " && sed -i '/^# Rust$/{N;/\\nexport PATH=/d}' \"$HOME/.bashrc\""
                        + " && echo 已卸载 Rust";
                default ->
                    // 每种 curl 脚本安装的工具安装位置不同，必须显式给出卸载命令，
                    // 兜底抛错以免新工具误用别的工具的卸载逻辑
                        throw new IllegalStateException("未处理的 curl 卸载工具: " + id);
            };
          case NODE: return "rm -rf /usr/local/bin/node /usr/local/bin/npm /usr/local/bin/npx"
            + " /usr/local/bin/corepack /usr/local/lib/node_modules/npm /usr/local/include/node"
            + " && echo 已卸载 Node.js";
        default: throw new IllegalStateException("未处理的卸载类型: " + kind);
      }
    }

    /**
     * 生成清理用户编译/项目数据的命令（卸载弹窗选「不保留」时拼在 removeCommand 后执行）。
     * userData 里以「:file:」前缀标记的是散文件（如 Claude 的 ~/.claude.json），删除时
     * 用 rm -f 而非 rm -rf；其余按目录 rm -rf。返回 null 表示无用户数据可清理。
     */
    public String dataPurgeCommand() {
      if (userData == null || userData.length == 0) return null;
      StringBuilder dirs = new StringBuilder();
      StringBuilder files = new StringBuilder();
      for (String path : userData) {
        if (path.startsWith(FILE_MARKER))
          files.append(" \"").append(path.substring(FILE_MARKER.length())).append("\"");
        else
          dirs.append(" \"").append(path).append("\"");
      }
      StringBuilder sb = new StringBuilder();
      if (!dirs.toString().isEmpty()) sb.append("rm -rf").append(dirs);
      if (!files.toString().isEmpty()) {
        if (!sb.toString().isEmpty()) sb.append(" && ");
        sb.append("rm -f").append(files);
      }
      sb.append(" && echo 已清理用户数据");
      return sb.toString();
    }

    public String statusCheck() {
      if (kind == Kind.APT)
        return "n=$(dpkg-query -W -f='${db:Status-Status}\\n' " + String.join(" ", packages)
            + " 2>/dev/null | grep -c '^installed$'); [ \"$n\" = " + packages.length
            + " ] && echo " + id + "=1 || echo " + id + "=0";
      if (kind == Kind.UV)
        // uv 官方脚本装到 ~/.local/bin（不在非交互 shell 的 PATH），补软链前
        // command -v uv 可能找不到，故再回退检查 ~/.local/bin/uv 是否存在。
        return "if command -v uv >/dev/null 2>&1 || [ -x \"$HOME/.local/bin/uv\" ]; "
            + "then echo " + id + "=1; else echo " + id + "=0; fi";
      if (kind == Kind.GO)
        // Go tarball 装到 /usr/local/go 并软链 go 到 /usr/local/bin。软链在 PATH 里，
        // command -v go 通常能命中；再回退检查 /usr/local/go/bin/go 兜底。
        return "if command -v go >/dev/null 2>&1 || [ -x /usr/local/go/bin/go ]; "
            + "then echo " + id + "=1; else echo " + id + "=0; fi";
      if (kind == Kind.GRADLE)
        // Gradle 解压到 /usr/local/gradle 并软链 gradle 到 /usr/local/bin。软链在
        // PATH 里，command -v gradle 通常能命中；再回退检查实际目录兜底。
        return "if command -v gradle >/dev/null 2>&1 || [ -x /usr/local/gradle/bin/gradle ]; "
            + "then echo " + id + "=1; else echo " + id + "=0; fi";
      if (kind == Kind.ANDROID_SDK)
        // SDK 装在 /opt/android-sdk，aapt2 等原生工具在 build-tools 目录里。
        // 直接查固定路径：非交互 shell 不一定加载 /etc/profile.d 的 PATH。
        return "if [ -x /opt/android-sdk/build-tools/36.0.0/aapt2 ]"
            + " && [ -d /opt/android-sdk/platforms/android-36 ]; "
            + "then echo " + id + "=1; else echo " + id + "=0; fi";
      if (kind == Kind.CURL) {
        // curl 脚本装到各自目录并把该目录写进 .bashrc 的 PATH。非交互 shell 不一定
        // source .bashrc，故再回退检查实际二进制：opencode 在 ~/.opencode/bin，
        // qwen 在 ~/.local/bin，rust（cargo）在 ~/.cargo/bin。
        String curlBin = id.equals("qwen") || id.equals("antigravity") ? "$HOME/.local/bin"
            : id.equals("rust") ? "$HOME/.cargo/bin" : "$HOME/.opencode/bin";
        return "if command -v " + check + " >/dev/null 2>&1 || [ -x \"" + curlBin + "/" + check + "\" ]; "
            + "then echo " + id + "=1; else echo " + id + "=0; fi";
      }
      return "command -v " + check + " >/dev/null 2>&1 && echo " + id + "=1 || echo " + id + "=0";
    }

    /**
     * 返回在项目目录里拉起该 agent 的可执行命令片段（调用方在前面拼 cd）。
     *
     * <p>curl 脚本安装的 agent 装在 shell 配置里的目录（opencode 在 ~/.opencode/bin、
     * qwen 在 ~/.local/bin），而项目页的会话经 {@code /bin/bash -lc} 启动——登录非交互
     * shell 不 source .bashrc，那些目录不在 PATH，裸命令名会 command not found，故用
     * 绝对路径。npm 全局装的 agent 已在 PATH，直接用命令名。未知 curl agent 抛错而非
     * 兜底成 opencode，避免静默拉起错误的程序。
     */
    public String launchCommand() {
        if (Objects.requireNonNull(kind) == Kind.CURL) {
            return switch (id) {
                case "opencode" -> "\"$HOME/.opencode/bin/opencode\"";
                case "qwen" -> "\"$HOME/.local/bin/qwen\"";
                case "antigravity" -> "\"$HOME/.local/bin/agy\"";
                default -> throw new IllegalStateException("未处理的 curl agent: " + id);
            };
        }
        return check;
    }

  }

  public record Section(String title, Tool... tools) {}

  /**
   * AI Agent 分区的工具集，单独持有以便 {@link #aiAgents()} 按引用取用，
   * 避免用展示标题「AI Agent」作查找键（标题改动会静默失效）。须先于
   * {@link #AI_AGENT_SECTION} 与 {@link #SECTIONS} 初始化。
   */
  private static final Tool[] AI_AGENT_TOOLS = {
      curlData("opencode", "OpenCode", "Anomaly · 官方脚本安装（含后台服务依赖）",
          "https://opencode.ai/v2/install", "opencode",
          new String[] {"$HOME/.config/opencode"}),
      npmData("claude", "Claude Code", "Anthropic · npm @anthropic-ai/claude-code", "claude",
          new String[] {"$HOME/.claude", FILE_MARKER + "$HOME/.claude.json"},
          "@anthropic-ai/claude-code"),
      npmData("codex", "Codex CLI", "OpenAI · npm @openai/codex", "codex",
          new String[] {"$HOME/.codex"}, "@openai/codex"),
      npmData("gemini", "Gemini CLI", "Google · npm @google/gemini-cli", "gemini",
          new String[] {"$HOME/.gemini"}, "@google/gemini-cli"),
      curlData("antigravity", "Antigravity CLI", "Google · 官方脚本安装，个人版（接替 Gemini）",
          "https://antigravity.google/cli/install.sh",
          // 用户数据两处：安装 staging 在 ~/.cache/antigravity；运行时（登录后）在
          // ~/.gemini/antigravity-cli（含 brain，硬编码在二进制里）。注意 ~/.gemini 可能被
          // Gemini CLI 共用，只能精确删 antigravity-cli 子目录，不可整删 ~/.gemini。
          "agy", new String[] {"$HOME/.cache/antigravity", "$HOME/.gemini/antigravity-cli"}),
      npmData("copilot", "Copilot CLI", "GitHub · npm @github/copilot", "copilot",
          new String[] {"$HOME/.copilot"}, "@github/copilot"),
      npmData("kilo", "Kilo CLI", "Anaconda · npm @kilocode/cli", "kilo",
          new String[] {"$HOME/.config/kilo"}, "@kilocode/cli"),
      npmData("codebuddy", "CodeBuddy Code", "Tencent · npm @tencent-ai/codebuddy-code",
          "codebuddy",
          new String[] {"$HOME/.codebuddy", "$HOME/.workbuddy"},
          "@tencent-ai/codebuddy-code"),
      curlData("qwen", "QwenCode", "Alibaba · 官方脚本安装（融合了 Qoder 运行底座）",
          "https://qwen-code.oss-accelerate.aliyuncs.com/install.sh",
          "qwen", new String[] {"$HOME/.qwen"})};

  /** AI Agent 分区（独立持有，设置页「智能」标签页据此渲染，不与 {@link #SECTIONS} 混排）。 */
  public static final Section AI_AGENT_SECTION = new Section("AI Agent", AI_AGENT_TOOLS);

  /** AI Agent 分区里的工具（项目启动页据此列出可用来打开项目的 agent）。 */
  public static java.util.List<Tool> aiAgents() {
    return java.util.List.of(AI_AGENT_SECTION.tools());
  }

  /**
   * MCP 连接器分区（设置页「智能」标签），独立于 AI Agent。
   *
   * <p>连接器本体仍是普通 npm 包，复用安装/卸载/状态检测；安装只装包，不自动注册。
   * 注册在用户点击「配置」并勾选智能体后执行。新增连接器需在此追加一项，并在
   * Toolbox / SettingsActivity 中提供对应的注册流程。
   */
  public static final Section MCP_SECTION = new Section("MCP Server",
      npmData("forma-3d", "Forma 3D",
          "3D 模型制作 · 纯 Rust 无头建模引擎（eval/inspect/tx/export）",
          "forma-3d-mcp", null, "forma-3d"),
      npmData("gen-image", "Gen Image",
          "OpenAI 兼容生图 · 文生图/改图（可配置模型）",
          "gen-image-mcp", null, "gen-image-mcp"));

  /** 可作为 MCP 宿主的智能体 id，顺序即设置页勾选列表的顺序。 */
  public static final List<String> MCP_AGENT_IDS = List.of(
      "opencode", "claude", "codex", "gemini", "antigravity", "copilot", "kilo", "codebuddy", "qwen");

  /** 工具是否属于 MCP 连接器分区。 */
  public static boolean isConnector(String id) {
    for (Tool tool : MCP_SECTION.tools())
      if (tool.id().equals(id)) return true;
    return false;
  }

  /**
   * 生成连接器的注册脚本。连接器 id 与 MCP 注册名可能不同，映射集中在此，
   * 避免 Activity 另存一份。需要额外准备启动器的连接器（gen-image）返回 null。
   */
  public static String connectorConfigScript(String connectorId, Set<String> selected) {
    if ("forma-3d".equals(connectorId))
      return mcpConfigureScript("forma", "forma-3d-mcp", selected);
    return null;
  }

  /**
   * 按勾选结果配置连接器：勾选的智能体注册，未勾选的移除既有注册。
   *
   * <p>先移除后注册，避免同一次执行里清理掉刚注册的同名项（opencode/kilo
   * 走配置文件删除）。空选择表示只清理、不注册。
   */
  public static String mcpConfigureScript(String name, String command, Set<String> selected) {
    Set<String> picked = selected == null ? new LinkedHashSet<>(MCP_AGENT_IDS) : selected;
    StringBuilder script = new StringBuilder("found=0; fail=0\n");
    for (String id : MCP_AGENT_IDS)
      if (!picked.contains(id)) script.append(mcpAgentRemoveScript(id, name)).append('\n');
    for (String id : MCP_AGENT_IDS)
      if (picked.contains(id)) script.append(mcpAgentAddScript(id, name, command)).append('\n');
    if (!picked.isEmpty())
      script.append("if [ \"$found\" = 0 ]; then echo mcp_no_agents=1; "
          + "echo 未发现已安装的智能体，跳过连接器配置; fi\n");
    script.append("[ \"$fail\" = 0 ]");
    return script.toString();
  }

  /** 单个智能体的注册片段；未安装该智能体时跳过。 */
  private static String mcpAgentAddScript(String id, String name, String command) {
    switch (id) {
      case "opencode":
        // 装在 ~/.opencode/bin，非交互 shell 要回退绝对路径；优先写全局配置，
        // 旧版不支持 --global 时回退项目配置。
        return "if command -v opencode >/dev/null 2>&1 || [ -x \"$HOME/.opencode/bin/opencode\" ]; then\n"
            + "  found=1\n"
            + "  oc=\"$HOME/.opencode/bin/opencode\"\n"
            + "  command -v opencode >/dev/null 2>&1 && oc=opencode\n"
            + "  \"$oc\" mcp add " + name + " --global -- " + command
            + " || \"$oc\" mcp add " + name + " -- " + command + " || fail=1\n"
            + "fi";
      case "claude":
        return mcpCliAdd("command -v claude >/dev/null 2>&1",
            "claude mcp remove --scope user " + name,
            "claude mcp add --scope user " + name + " -- " + command);
      case "codex":
        return mcpCliAdd("command -v codex >/dev/null 2>&1",
            "codex mcp remove " + name,
            "codex mcp add " + name + " -- " + command);
      case "gemini":
        return mcpCliAdd("command -v gemini >/dev/null 2>&1",
            "gemini mcp remove --scope user " + name,
            "gemini mcp add --scope user " + name + " " + command);
      case "antigravity":
        return "if command -v agy >/dev/null 2>&1 || [ -x \"$HOME/.local/bin/agy\" ]; then\n"
            + "  found=1\n"
            + "  agy_bin=\"$HOME/.local/bin/agy\"\n"
            + "  command -v agy >/dev/null 2>&1 && agy_bin=agy\n"
            + "  \"$agy_bin\" mcp remove " + name + " >/dev/null 2>&1 || true\n"
            + "  \"$agy_bin\" mcp add " + name + " " + command + " || fail=1\n"
            + "fi";
      case "copilot":
        return mcpCliAdd("command -v copilot >/dev/null 2>&1",
            "copilot mcp remove " + name,
            "copilot mcp add " + name + " -- " + command);
      case "kilo":
        // kilo 无 mcp remove 子命令，add 会更新同名项。
        return "if command -v kilo >/dev/null 2>&1; then\n"
            + "  found=1\n"
            + "  kilo mcp add " + name + " -- " + command + " || fail=1\n"
            + "fi";
      case "codebuddy":
        return mcpCliAdd("command -v codebuddy >/dev/null 2>&1",
            "codebuddy mcp remove --scope user " + name,
            "codebuddy mcp add --scope user " + name + " -- " + command);
      case "qwen":
        return "if command -v qwen >/dev/null 2>&1 || [ -x \"$HOME/.local/bin/qwen\" ]; then\n"
            + "  found=1\n"
            + "  qwen_bin=\"$HOME/.local/bin/qwen\"\n"
            + "  command -v qwen >/dev/null 2>&1 && qwen_bin=qwen\n"
            + "  \"$qwen_bin\" mcp remove --scope user " + name + " >/dev/null 2>&1 || true\n"
            + "  \"$qwen_bin\" mcp add --scope user " + name + " " + command + " || fail=1\n"
            + "fi";
      default:
        throw new IllegalStateException("未处理的 MCP 智能体: " + id);
    }
  }

  /** 单个智能体的注册移除片段；未安装该智能体时跳过。 */
  private static String mcpAgentRemoveScript(String id, String name) {
    switch (id) {
      case "opencode":
        return mcpConfigRemoveScript(name,
            "\"$HOME/.config/opencode/opencode.json\" \"$HOME/.config/opencode/opencode.jsonc\" "
                + "\"$HOME/opencode.json\" \"$HOME/opencode.jsonc\"");
      case "kilo":
        return mcpConfigRemoveScript(name,
            "\"$HOME/.config/kilo/kilo.json\" \"$HOME/.config/kilo/kilo.jsonc\" "
                + "\"$HOME/.config/kilo/opencode.json\" \"$HOME/.config/kilo/opencode.jsonc\" "
                + "\"$HOME/kilo.json\" \"$HOME/kilo.jsonc\" "
                + "\"$HOME/.kilo/kilo.json\" \"$HOME/.kilo/kilo.jsonc\"");
      case "claude":
        return mcpCliRemove("command -v claude >/dev/null 2>&1",
            "claude mcp remove --scope user " + name);
      case "codex":
        return mcpCliRemove("command -v codex >/dev/null 2>&1",
            "codex mcp remove " + name);
      case "gemini":
        return mcpCliRemove("command -v gemini >/dev/null 2>&1",
            "gemini mcp remove --scope user " + name);
      case "antigravity":
        return "if command -v agy >/dev/null 2>&1 || [ -x \"$HOME/.local/bin/agy\" ]; then "
            + "agy_bin=\"$HOME/.local/bin/agy\"; command -v agy >/dev/null 2>&1 && agy_bin=agy; "
            + "\"$agy_bin\" mcp remove " + name + " >/dev/null 2>&1 || true; fi";
      case "copilot":
        return mcpCliRemove("command -v copilot >/dev/null 2>&1",
            "copilot mcp remove " + name);
      case "codebuddy":
        return mcpCliRemove("command -v codebuddy >/dev/null 2>&1",
            "codebuddy mcp remove --scope user " + name);
      case "qwen":
        return "if command -v qwen >/dev/null 2>&1 || [ -x \"$HOME/.local/bin/qwen\" ]; then "
            + "qwen_bin=\"$HOME/.local/bin/qwen\"; command -v qwen >/dev/null 2>&1 && qwen_bin=qwen; "
            + "\"$qwen_bin\" mcp remove --scope user " + name + " >/dev/null 2>&1 || true; fi";
      default:
        throw new IllegalStateException("未处理的 MCP 智能体: " + id);
    }
  }

  /** CLI 智能体的幂等注册：先 remove 再 add，避免旧配置残留。 */
  private static String mcpCliAdd(String condition, String removeCmd, String addCmd) {
    return "if " + condition + "; then\n"
        + "  found=1\n"
        + "  " + removeCmd + " >/dev/null 2>&1 || true\n"
        + "  " + addCmd + " || fail=1\n"
        + "fi";
  }

  private static String mcpCliRemove(String condition, String removeCmd) {
    return "if " + condition + "; then " + removeCmd + " >/dev/null 2>&1 || true; fi";
  }

  /** opencode/kilo 无 mcp remove：从 JSONC 配置文件里精确删除注册项。 */
  private static String mcpConfigRemoveScript(String name, String files) {
    return "if command -v node >/dev/null 2>&1; then "
        + "for f in " + files + "; do "
        + "[ -f \"$f\" ] || continue; "
        + "node /usr/local/lib/ubox/ubox-jsonc.cjs remove \"$f\" " + name + " || true; "
        + "done; "
        + "else echo 未找到 node，跳过 opencode/kilo 的 MCP 配置清理; fi";
  }

  /**
   * 生成 Gen Image 连接器的完整配置脚本：先写带环境变量的启动器，再按勾选注册到智能体。
   *
   * <p>配置值通过启动器脚本注入，而非各客户端的 {@code --env} 参数，避免逐个适配差异。
   */
  public static String genImageConfigureScript(GenImageConfig config, Set<String> selected) {
    return "command -v gen-image-mcp >/dev/null 2>&1 || { echo 未找到 gen-image-mcp，请先安装; exit 1; }\n"
        + "mkdir -p /usr/local/bin && cat > /usr/local/bin/gen-image-mcp-run <<'__UBOX_GEN_IMAGE__' || exit 1\n"
        + config.launcherScript()
        + "__UBOX_GEN_IMAGE__\n"
        + "chmod 700 /usr/local/bin/gen-image-mcp-run || exit 1\n"
        + mcpConfigureScript("gen-image", "/usr/local/bin/gen-image-mcp-run", selected);
  }

  /** 从全部智能体移除指定连接器；未安装的智能体跳过，失败静默。 */
  public static String mcpRemoveScript(String name) {
    StringBuilder script = new StringBuilder();
    for (String id : MCP_AGENT_IDS)
      script.append(mcpAgentRemoveScript(id, name)).append('\n');
    return script.toString().trim();
  }

  /** 按 id 查找工具（跨全部分区，含 AI Agent），未找到返回 null。 */
  public static Tool find(String id) {
    for (Section section : ALL_SECTIONS)
      for (Tool tool : section.tools())
        if (tool.id().equals(id)) return tool;
    return null;
  }

  /** 首装初始化默认安装的工具分组：网络工具、常用命令、Git。 */
  private static final String[] ONBOARDING_TOOL_IDS = {"net", "cli", "git"};

  /**
   * 首装初始化安装命令：把常用工具合并成一次 apt 安装。
   *
   * <p>复用 {@link #SECTIONS} 里的包名，避免这里再抄一份清单；合并安装还能省掉
   * 逐组执行时重复的 {@code apt-get update}，并按首次出现顺序去重（如
   * ca-certificates 同时出现在网络工具和 Git 分组）。
   */
  public static String onboardingInstallCommand() {
    Set<String> packages = new LinkedHashSet<>();
    for (String id : ONBOARDING_TOOL_IDS) {
      Tool tool = find(id);
      if (tool == null) throw new IllegalStateException("缺少初始化工具分组: " + id);
      packages.addAll(Arrays.asList(tool.packages()));
    }
    return "ubox-install apt " + String.join(" ", packages);
  }

  private static Tool apt(String id, String title, String summary, String... packages) {
    return new Tool(id, title, summary, Kind.APT, packages, null, null);
  }

  /** apt 包但卸载时可能需连带清理用户数据（如 Maven 的 ~/.m2）。 */
  private static Tool aptData(String id, String title, String summary, String[] userData,
                              String... packages) {
    return new Tool(id, title, summary, Kind.APT, packages, null, userData);
  }

  private static Tool npm(String id, String title, String summary, String bin, String pkg) {
    return npmData(id, title, summary, bin, null, pkg);
  }

  /** npm 包且卸载时可连带清理用户数据（AI agent 的配置/会话目录）。 */
  private static Tool npmData(String id, String title, String summary, String bin,
                              String[] userData, String pkg) {
    return new Tool(id, title, summary, Kind.NPM, new String[] {pkg}, bin, userData);
  }

  private static Tool go() {
    return new Tool("golang", "Go 1.27", "官方 linux-arm64 tarball（golang.google.cn 镜像），含 go、gofmt", Kind.GO, new String[0], "go",
        new String[] {"$HOME/go", "$HOME/.cache/go-build", "$HOME/.config/go"});
  }

  private static Tool gradle() {
    return new Tool("gradle9", "Gradle 9", "官方 9.x 二进制包（腾讯云镜像 + 校验），缺 Java 时自动装 OpenJDK 17", Kind.GRADLE, new String[0], "gradle",
        new String[] {"$HOME/.gradle"});
  }

  private static Tool androidSdk() {
    return new Tool("androidsdk", "Android SDK 36", "platform-36 + build-tools 36.0.0（已适配 arm64）", Kind.ANDROID_SDK, new String[0], null,
        new String[] {"$HOME/.android"});
  }

  /** curl 官方脚本安装（packages[0] = 安装脚本 URL），check = 装完的命令名。 */
  private static Tool curl() {
    return curlData("rust", "Rust", "rustup 镜像脚本装最新稳定版，含 cargo", "https://rsproxy.cn/rustup-init.sh", "cargo", null);
  }

  /** curl 脚本安装且卸载时可连带清理用户数据（AI agent 的配置/会话目录）。 */
  private static Tool curlData(String id, String title, String summary, String url, String bin,
                               String[] userData) {
    return new Tool(id, title, summary, Kind.CURL, new String[] {url}, bin, userData);
  }

  public static final Section[] SECTIONS = {
    new Section(
        "常用工具",
        apt("net", "网络工具", "curl、wget、dig、ifconfig、ping 和 HTTPS 根证书",
            "curl", "wget", "ca-certificates", "dnsutils", "net-tools"),
        apt("cli", "常用命令", "less、htop、tree、zip/unzip、xz、jq、ripgrep、file、tmux",
            "less", "htop", "tree", "zip", "unzip", "xz-utils", "jq", "ripgrep", "file",
            "procps", "tmux"),
        apt("editor", "编辑器", "nano、vim", "nano", "vim")),
    new Section(
        "开发工具",
        apt("git", "Git", "版本管理，AI Agent 改代码基本都需要", "git", "ca-certificates"),
        new Tool("node", "Node.js 22", "官方 linux-arm64 版本，含 npm；大多数 AI Agent 依赖它",
            Kind.NODE, new String[0], "node", null),
        apt("python", "Python 3", "python3、pip、venv；AI 时代吃香的喝辣的", "python3", "python3-pip", "python3-venv"),
        new Tool("uv", "uv", "Astral 出品的高速 Python 包管理器（替代 pip/venv），需先装 Python 3",
            Kind.UV, new String[0], "uv", null),
        apt("build", "C/C++", "gcc、g++、make；原生模块编译工具链", "build-essential"),
        apt("jdk17", "OpenJDK 17", "Java/Kotlin 开发工具包；Gradle 9 运行需要", "openjdk-17-jdk"),
        apt("jdk21", "OpenJDK 21", "Java/Kotlin 开发工具包（LTS 新版）；与 17 可并存", "openjdk-21-jdk"),
        apt("php", "PHP 8", "服务端脚本语言；Web 开发与 CLI 脚本，含常用扩展",
            "php", "php-cli", "php-curl", "php-mbstring", "php-intl", "php-zip", "php-gd", "php-xml"),
        aptData("composer", "Composer 2", "PHP 依赖管理器（apt 自带 2.7）；依赖 PHP CLI，会自动装 PHP",
            new String[] {"$HOME/.composer", "$HOME/.config/composer", "$HOME/.cache/composer"},
            "composer"),
        androidSdk(),
        aptData("maven3", "Maven 3", "Java 项目构建与依赖管理（apt 自带 3.x）",
            new String[] {"$HOME/.m2"}, "maven"),
        gradle(),
        go(),
        curl(
        )),
    new Section(
        "数据库",
        aptData("mysql", "MySQL 8", "关系型数据库；apt 自带，装完需初始化并启动服务",
            new String[] {"/var/lib/mysql"}, "mysql-server-8.0"),
        aptData("postgres", "PostgreSQL 16", "对象关系型数据库；apt 自带，装完需启动服务",
            new String[] {"/var/lib/postgresql"}, "postgresql"),
        aptData("redis", "Redis 7", "内存键值数据库；apt 自带，装完即作为服务运行",
            new String[] {"/var/lib/redis"}, "redis-server")),
  };

  /** 全部分区（含 AI Agent / MCP Server）：查找、状态检测等跨全部分区的逻辑据此遍历。 */
  private static final Section[] ALL_SECTIONS = {
      SECTIONS[0], SECTIONS[1], SECTIONS[2], AI_AGENT_SECTION, MCP_SECTION
  };

  /** 状态检测脚本里 SSH 相关的固定行。 */
  public static final String SSH_STATUS_CHECKS =
          """
                  [ -x /usr/sbin/sshd ] && echo sshd=1 || echo sshd=0
                  echo sshkeys=$(grep -cE '^(ssh-|ecdsa-|sk-)' /root/.ssh/authorized_keys 2>/dev/null || echo 0)
                  awk -F: '$1=="root"{print "sshpw=" (($2 ~ /^[!*]/ || $2 == "") ? 0 : 1)}' /etc/shadow
                  """;

  /** 组装整段状态检测脚本：软件源当前值 + 全部工具 + SSH 状态。 */
  public static String statusScript() {
    StringBuilder script = new StringBuilder();
    script.append("grep -m1 '^URIs:' /etc/apt/sources.list.d/ubuntu.sources 2>/dev/null"
        + " | sed 's/^URIs: */mirror=/'\n");
    // 内核与发行版信息（只读展示）：uname -srm；发行版取 os-release 的 NAME + VERSION
    script.append("echo kernel $(uname -srm)\n");
    script.append("echo distro $(. /etc/os-release 2>/dev/null && echo \"$NAME $VERSION\")\n");
    // npm 源用空格分隔（URL 里含 = ，不能走下面按 = 切分的那套解析）
    script.append("echo npmreg $(npm config get registry 2>/dev/null)\n");
    // PyPI 源读 pip.conf 的 index-url（uv.toml 与之同步，展示以 pip 为准），同样空格分隔
    script.append("echo pypi $(grep -m1 '^index-url' $HOME/.config/pip/pip.conf 2>/dev/null"
        + " | sed 's/^index-url[[:space:]]*=[[:space:]]*//')\n");
    // GO 源读 GOPROXY（切换脚本写入 /etc/profile.d/goproxy.sh），空格分隔避免 URL 里的 =
    script.append("echo goproxy $(grep -m1 '^export GOPROXY' /etc/profile.d/goproxy.sh 2>/dev/null"
        + " | sed -e 's/^export GOPROXY=//' -e 's/,direct$//' -e 's/\"//g')\n");
    for (Section section : ALL_SECTIONS)
      for (Tool tool : section.tools()) script.append(tool.statusCheck()).append('\n');
    script.append(SSH_STATUS_CHECKS);
    return script.toString();
  }

  /** 按行解析状态脚本输出（仅 key=value 行），工具 id → 是否已安装。 */
  public static java.util.Map<String, Boolean> parseInstalled(String output) {
    java.util.Map<String, Boolean> result = new java.util.HashMap<>();
    for (String line : output.split("\n")) {
      int split = line.indexOf('=');
      if (split <= 0) continue;
      String key = line.substring(0, split), value = line.substring(split + 1).trim();
      result.put(key, value.equals("1"));
    }
    return result;
  }

  /**
   * 生成「设置数据库默认用户名 / 密码」的脚本（方案 A：凭据落到 Ubuntu 侧数据库本身）。
   *
   * <p>只在已安装的 MySQL / PostgreSQL 上调用（入口在设置页对应工具行的「配置」）。脚本经
   * proot 以 root 运行，故 MySQL 走 root 的 socket 免密、PostgreSQL 走 peer 认证切到
   * {@code postgres} 系统用户，均无需已知口令即可管理账号。
   *
   * <p>用户名与密码按 SQL 标准把单引号翻倍转义（{@code '} → {@code ''}），杜绝 SQL 注入；
   * 整段 SQL 用带引号的 heredoc（{@code <<'SQL'}）喂给客户端，避免 shell 再做变量展开。
   * 用户已存在时改为改密（幂等），不报错。
   *
   * @param toolId   工具 id，仅支持 {@code mysql} / {@code postgres}
   * @param user     登录用户名（非空）
   * @param password 密码（非空）
   * @return 可直接交给 {@code UbuntuProcess.runScript} 执行的脚本
   * @throws IllegalStateException 传入不支持的数据库类型
   */
  public static String dbUserScript(String toolId, String user, String password) {
    String u = sqlEscape(user), p = sqlEscape(password);
    switch (toolId) {
      case "mysql":
        // root 走 socket 免密；@'localhost' 限本机连接，建用户幂等 + 改密 + 刷新权限
        return "mysql <<'SQL'\n"
            + "CREATE USER IF NOT EXISTS '" + u + "'@'localhost' IDENTIFIED BY '" + p + "';\n"
            + "ALTER USER '" + u + "'@'localhost' IDENTIFIED BY '" + p + "';\n"
            + "FLUSH PRIVILEGES;\n"
            + "SQL\n";
      case "postgres":
        // peer 认证：切到 postgres 系统用户跑 psql；角色存在则改密，否则创建（幂等）。
        // EXECUTE 的字符串用 dollar-quote 包裹：不受单引号影响，密码只需做一层 SQL 转义。
        // 但密码是任意字符串，可能本身就含某个 dollar-quote 定界符（如 $q$、$do$），把包裹
        // 它的字符串提前闭合而产生畸形 SQL。故两层定界符都按实际内容动态挑选不冲突的那个。
        String createSql = "CREATE ROLE \"" + u + "\" WITH LOGIN PASSWORD '" + p + "'";
        String alterSql = "ALTER ROLE \"" + u + "\" WITH PASSWORD '" + p + "'";
        String execTag = pgDollarTag(createSql + alterSql, "q");
        String body =
            "  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '" + u + "') THEN\n"
                + "    EXECUTE " + execTag + createSql + execTag + ";\n"
                + "  ELSE\n"
                + "    EXECUTE " + execTag + alterSql + execTag + ";\n"
                + "  END IF;\n";
        String doTag = pgDollarTag(body, "do");
        return "su postgres -c psql <<'SQL'\n"
            + "DO " + doTag + " BEGIN\n"
            + body
            + "END " + doTag + ";\n"
            + "SQL\n";
      default:
        throw new IllegalStateException("未处理的数据库类型: " + toolId);
    }
  }

  /** SQL 字符串字面量转义：把单引号翻倍（{@code '} → {@code ''}），防注入。 */
  private static String sqlEscape(String value) {
    return value.replace("'", "''");
  }

  /**
   * 为 dollar-quote 挑一个未在 {@code payload} 中出现的定界符，避免包裹被提前闭合。
   *
   * <p>依次尝试 {@code $base$}、{@code $base0$}、{@code $base1$}…，返回第一个不在 payload 里
   * 的。payload 是将被包裹的实际内容（含密码），故结果定界符必然不会在内容中途出现。
   */
  private static String pgDollarTag(String payload, String base) {
    String tag = "$" + base + "$";
    for (int i = 0; payload.contains(tag); i++) tag = "$" + base + i + "$";
    return tag;
  }
}

