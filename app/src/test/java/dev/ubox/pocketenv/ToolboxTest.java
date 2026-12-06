package dev.ubox.pocketenv;

import dev.ubox.pocketenv.model.GenImageConfig;
import dev.ubox.pocketenv.model.Toolbox;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Assume;
import org.junit.Test;

/** 工具目录的命令生成：安装/卸载/检测脚本的关键形态回归。 */
public class ToolboxTest {
  /** 全部分区（含 AI Agent / MCP Server）：与 Toolbox.ALL_SECTIONS 同构。 */
  private static Toolbox.Section[] allSections() {
    return new Toolbox.Section[] {
        Toolbox.SECTIONS[0], Toolbox.SECTIONS[1], Toolbox.SECTIONS[2],
        Toolbox.AI_AGENT_SECTION, Toolbox.MCP_SECTION
    };
  }

  private static Toolbox.Tool tool(String id) {
    for (Toolbox.Section section : allSections())
      for (Toolbox.Tool tool : section.tools())
        if (tool.id().equals(id)) return tool;
    throw new IllegalArgumentException("无此工具: " + id);
  }

  private static Set<String> allAgents() {
    return new LinkedHashSet<>(Toolbox.MCP_AGENT_IDS);
  }

  @Test public void apt安装命令包含全部包名() {
    Toolbox.Tool net = tool("net");
    assertEquals("ubox-install apt curl wget ca-certificates dnsutils net-tools",
        net.installCommand());
  }

  @Test public void 初始化命令合并三组并去重() {
    // 网络工具 + 常用命令 + Git 合成一次 apt 安装；ca-certificates 重复出现只保留一次
    assertEquals("ubox-install apt curl wget ca-certificates dnsutils net-tools"
            + " less htop tree zip unzip xz-utils jq ripgrep file procps tmux git",
        Toolbox.onboardingInstallCommand());
  }

  @Test public void apt卸载走apt_remove() {
    assertTrue(tool("net").removeCommand().startsWith("ubox-install apt-remove "));
  }

  @Test public void npm卸载清兜底软链() {
    // install 阶段兜底会在 /usr/local/bin/<bin> 补建软链，卸载必须一并清掉
    String command = tool("claude").removeCommand();
    assertTrue(command.startsWith("ubox-install npm-remove "));
    assertTrue(command.contains("rm -f /usr/local/bin/claude"));
  }

  @Test public void go卸载含config目录且用户数据可清理() {
    // Go 卸载本体 + 用户数据含 ~/.config/go
    assertTrue(tool("golang").removeCommand().contains("/usr/local/go"));
    String purge = tool("golang").dataPurgeCommand();
    assertTrue(purge.contains("$HOME/.config/go"));
    assertTrue(purge.contains("$HOME/go"));
    assertTrue(purge.contains("$HOME/.cache/go-build"));
    // 工具本体卸载不含用户数据，两者由弹窗决定是否拼接
    assertFalse(tool("golang").removeCommand().contains(".config/go"));
  }

  @Test public void 无用户数据的工具dataPurge返回null() {
    assertNull(tool("net").dataPurgeCommand());
    assertNull(tool("rust").dataPurgeCommand());
  }

  @Test public void maven用户数据指向m2() {
    assertTrue(tool("maven3").dataPurgeCommand().contains("$HOME/.m2"));
  }

  @Test public void npm安装带软链兜底() {
    String command = tool("claude").installCommand();
    assertTrue(command.startsWith("ubox-install npm @anthropic-ai/claude-code"));
    // 兜底软链必须存在
    assertTrue(command.contains("ln -sf"));
    // 找不到二进制时必须返回非 0，避免安装失败被当成成功
    assertTrue(command.contains("|| { echo 未找到 claude 二进制; false; }"));
  }

  @Test public void curl安装直接跑脚本() {
    assertEquals("curl -fsSL https://opencode.ai/v2/install | bash",
        tool("opencode").installCommand());
  }

  @Test public void rust走镜像加固安装且卸载兜底() {
    // 安装：脚本走 rsproxy（与官方字节一致），强制 HTTPS + TLS 1.2 以上，
    // 对瞬断连接自动重试；dist/update root 也切镜像，避免工具链从境外站慢速下载。
    assertEquals("export RUSTUP_DIST_SERVER=https://rsproxy.cn"
            + " RUSTUP_UPDATE_ROOT=https://rsproxy.cn/rustup;"
            + " curl --proto '=https' --tlsv1.2 -sSf --retry 3 --retry-delay 1 --retry-all-errors"
            + " https://rsproxy.cn/rustup-init.sh | bash",
        tool("rust").installCommand());
    // 状态检测：回退检查 ~/.cargo/bin/cargo
    assertTrue(tool("rust").statusCheck().contains("$HOME/.cargo/bin/cargo"));
    // 卸载：优先 rustup 官方卸载，兜底删 ~/.cargo 与 ~/.rustup
    String remove = tool("rust").removeCommand();
    assertTrue(remove.contains("rustup\" self uninstall -y"));
    assertTrue(remove.contains("$HOME/.cargo"));
    assertTrue(remove.contains("$HOME/.rustup"));
  }

  @Test public void 数据库分区三项且用户数据指向var_lib() {
    Toolbox.Section db = null;
    for (Toolbox.Section s : Toolbox.SECTIONS)
      if (s.title().equals("数据库")) db = s;
    assertNotNull(db);
    assertEquals(3, db.tools().length);
    assertEquals("mysql", db.tools()[0].id());
    assertEquals("postgres", db.tools()[1].id());
    assertEquals("redis", db.tools()[2].id());
    // 三者都走 apt 卸载 + 可清理 /var/lib 数据目录
    assertTrue(db.tools()[0].dataPurgeCommand().contains("/var/lib/mysql"));
    assertTrue(db.tools()[1].dataPurgeCommand().contains("/var/lib/postgresql"));
    assertTrue(db.tools()[2].dataPurgeCommand().contains("/var/lib/redis"));
  }

  @Test public void 状态检测输出键值对() {
    String check = tool("git").statusCheck();
    // 输出必须以 id=1 / id=0 结尾，供 SettingsActivity 解析
    assertTrue(check.endsWith("echo git=1 || echo git=0"));
  }

  @Test public void AI分区独立且find跨全部分区() {
    // AI Agent 单列为 AI_AGENT_SECTION，不在 SECTIONS 里；find 跨全部分区可命中
    assertEquals("AI Agent", Toolbox.AI_AGENT_SECTION.title());
    assertEquals(9, Toolbox.AI_AGENT_SECTION.tools().length);
    for (Toolbox.Section s : Toolbox.SECTIONS)
      assertFalse("AI 分区不应混入环境标签", s.title().equals("AI Agent"));
    // AI agent 与通用工具都能按 id 找到
    assertNotNull(Toolbox.find("claude"));
    assertNotNull(Toolbox.find("git"));
  }

  @Test public void aiAgents取自独立分区() {
    assertEquals(Toolbox.AI_AGENT_SECTION.tools().length, Toolbox.aiAgents().size());
  }

  @Test public void MCP分区独立且连接器走npm安装() {
    assertEquals("MCP Server", Toolbox.MCP_SECTION.title());
    assertEquals(2, Toolbox.MCP_SECTION.tools().length);
    for (Toolbox.Section s : Toolbox.SECTIONS)
      assertFalse("MCP 分区不应混入环境标签", s.title().equals("MCP Server"));
    Toolbox.Tool forma = tool("forma-3d");
    assertTrue(forma.installCommand().startsWith("ubox-install npm forma-3d"));
    assertTrue(forma.statusCheck().contains("command -v forma-3d-mcp"));
    // 安装只装包，不自动注册；注册由设置页按勾选的智能体触发
    assertFalse(forma.installCommand().contains("mcp add"));
    assertTrue(Toolbox.isConnector("forma-3d"));
    assertTrue(Toolbox.isConnector("gen-image"));
    assertFalse(Toolbox.isConnector("git"));
    assertTrue(Toolbox.connectorConfigScript("forma-3d", Set.of("claude"))
        .contains("claude mcp add"));
    assertNull("gen-image 需先写启动器", Toolbox.connectorConfigScript("gen-image", Set.of("claude")));
    assertNotNull(Toolbox.find("forma-3d"));

    Toolbox.Tool gen = tool("gen-image");
    assertTrue(gen.installCommand().startsWith("ubox-install npm gen-image-mcp"));
    assertTrue(gen.statusCheck().contains("command -v gen-image-mcp"));

    String generic = Toolbox.mcpConfigureScript(
        "gen-image", "/usr/local/bin/gen-image-mcp-run", allAgents());
    assertTrue(generic.contains("mcp add gen-image -- /usr/local/bin/gen-image-mcp-run"));
    assertTrue(generic.contains("mcp remove"));
    assertTrue(generic.contains("if [ \"$found\" = 0 ]; then echo mcp_no_agents=1;"));

    GenImageConfig cfg = new GenImageConfig("https://x", "k", "m");
    String script = Toolbox.genImageConfigureScript(cfg, allAgents());
    assertTrue(script.contains("cat > /usr/local/bin/gen-image-mcp-run"));
    assertTrue(script.contains("chmod 700 /usr/local/bin/gen-image-mcp-run"));
    assertTrue(script.contains("export GEN_IMAGE_BASE_URL='https://x'"));
    assertTrue(script.contains("mcp add gen-image -- /usr/local/bin/gen-image-mcp-run"));

    // 写启动器失败必须中止，且注册前确认二进制存在
    assertTrue(script.contains(
        "cat > /usr/local/bin/gen-image-mcp-run <<'__UBOX_GEN_IMAGE__' || exit 1"));
    assertTrue(script.contains("chmod 700 /usr/local/bin/gen-image-mcp-run || exit 1"));
    assertTrue(script.contains("command -v gen-image-mcp >/dev/null 2>&1 ||"));

    // 卸载时清理启动器与各智能体的注册，避免智能体拉起已删除的启动器
    String remove = gen.removeCommand();
    assertTrue(remove.contains("rm -f /usr/local/bin/gen-image-mcp-run"));
    assertTrue(remove.contains("mcp remove --scope user gen-image"));

    // forma-3d 连接器卸载同样撤销各智能体的注册
    String formaRemove = forma.removeCommand();
    assertTrue(formaRemove.startsWith("ubox-install npm-remove forma-3d"));
    assertTrue(formaRemove.contains("rm -f /usr/local/bin/forma-3d-mcp"));
    assertTrue(formaRemove.contains("mcp remove forma"));
    // opencode / kilo 没有 mcp remove 子命令：改从配置里精确删除，覆盖全局与项目位置
    assertTrue(formaRemove.contains("ubox-jsonc.cjs remove"));
    assertTrue(formaRemove.contains("\"$HOME/.config/opencode/opencode.json\""));
    assertTrue(formaRemove.contains("\"$HOME/.config/kilo/kilo.json\""));
    assertFalse(formaRemove.contains("\"$oc\" mcp remove"));
    assertFalse(formaRemove.contains("kilo mcp remove"));
  }

  @Test public void MCP配置覆盖全部已安装智能体且可重复执行() {
    String script = Toolbox.mcpConfigureScript("forma", "forma-3d-mcp", allAgents());
    String add = "forma-3d-mcp";
    // opencode 装在 ~/.opencode/bin，非交互 shell 要回退绝对路径；
    // 优先写全局配置，旧版不支持 --global 时回退项目配置
    assertTrue(script.contains("oc=\"$HOME/.opencode/bin/opencode\""));
    assertTrue(script.contains("\"$oc\" mcp add forma --global -- " + add));
    assertTrue(script.contains("\"$oc\" mcp add forma -- " + add));
    // 其余智能体先 remove 再 add，保证重复执行不残留旧配置
    for (String agent : new String[] {"claude", "codex", "gemini", "copilot", "codebuddy"})
      assertTrue(agent + " 缺少幂等 remove", script.contains(agent + " mcp remove"));
    assertTrue(script.contains("\"$agy_bin\" mcp remove forma"));
    assertTrue(script.contains("\"$qwen_bin\" mcp remove --scope user forma"));
    assertTrue(script.contains("claude mcp add --scope user forma -- " + add));
    assertTrue(script.contains("codex mcp add forma -- " + add));
    assertTrue(script.contains("gemini mcp add --scope user forma " + add));
    assertTrue(script.contains("\"$agy_bin\" mcp add forma " + add));
    assertTrue(script.contains("copilot mcp add forma -- " + add));
    assertTrue(script.contains("kilo mcp add forma -- " + add));
    assertTrue(script.contains("codebuddy mcp add --scope user forma -- " + add));
    assertTrue(script.contains("\"$qwen_bin\" mcp add --scope user forma " + add));
    // 未安装任何智能体时跳过并输出标记，单家失败不影响其余，最终汇总为失败退出
    assertTrue(script.contains("if [ \"$found\" = 0 ]; then echo mcp_no_agents=1;"));
    assertTrue(script.contains("未发现已安装的智能体"));
    assertTrue(script.contains("[ \"$fail\" = 0 ]"));
  }

  @Test public void MCP配置只注册勾选的智能体并清理未勾选者() {
    String script = Toolbox.mcpConfigureScript("forma", "forma-3d-mcp",
        new java.util.LinkedHashSet<>(java.util.List.of("claude", "kilo")));
    assertTrue("勾选的 claude 应注册", script.contains("claude mcp add --scope user forma -- forma-3d-mcp"));
    assertTrue("勾选的 kilo 应注册", script.contains("kilo mcp add forma -- forma-3d-mcp"));
    assertFalse("未勾选的 copilot 不应注册", script.contains("copilot mcp add forma"));
    assertFalse("未勾选的 opencode 不应注册", script.contains("mcp add forma --global"));
    // 未勾选的 CLI 智能体移除既有注册
    assertTrue(script.contains("codex mcp remove forma"));
    assertTrue(script.contains("copilot mcp remove forma"));
    // 未勾选的 opencode 走配置文件删除；勾选的 kilo 不走清理，避免误删刚注册的项
    assertTrue(script.contains("ubox-jsonc.cjs remove"));
    assertTrue(script.contains("\"$HOME/.config/opencode/opencode.json\""));
    assertFalse(script.contains("\"$HOME/.config/kilo/kilo.json\""));
  }

  @Test public void MCP未勾选任何智能体时只清理不注册() {
    String script = Toolbox.mcpConfigureScript("forma", "forma-3d-mcp", java.util.Set.of());
    assertFalse(script.contains("mcp add"));
    assertTrue(script.contains("codex mcp remove forma"));
    assertTrue(script.contains("ubox-jsonc.cjs remove"));
    // 空选择是有意的“全部取消”，不应误报未发现智能体
    assertFalse(script.contains("mcp_no_agents=1"));
  }

  @Test public void MCP脚本在各种勾选组合下语法有效() throws Exception {
    Assume.assumeTrue(Files.isExecutable(Paths.get("/bin/bash")));
    List<Set<String>> cases = List.of(
        Set.of(),
        Set.of("opencode"),
        Set.of("kilo", "qwen"),
        new LinkedHashSet<>(Toolbox.MCP_AGENT_IDS));
    for (Set<String> selected : cases) {
      assertEquals("勾选 " + selected + " 时生成的脚本语法应有效", 0,
          bashSyntaxCheck(Toolbox.mcpConfigureScript("forma", "forma-3d-mcp", selected)));
    }
    assertEquals(0, bashSyntaxCheck(Toolbox.mcpRemoveScript("forma")));
    assertEquals(0, bashSyntaxCheck(Toolbox.genImageConfigureScript(
        new GenImageConfig("https://x", "k", "m"), Set.of("claude"))));
  }

  private static int bashSyntaxCheck(String script) throws Exception {
    Process process = new ProcessBuilder("/bin/bash", "-n").start();
    process.getOutputStream().write(script.getBytes(StandardCharsets.UTF_8));
    process.getOutputStream().close();
    boolean done = process.waitFor(30, TimeUnit.SECONDS);
    if (!done) process.destroyForcibly();
    assertTrue("bash -n 超时", done);
    return process.exitValue();
  }

  @Test public void 安装只装包不自动注册连接器() throws Exception {
    Assume.assumeTrue(Files.isExecutable(Paths.get("/bin/bash")));
    Path dir = Files.createTempDirectory("forma-mcp-test");
    Path home = Files.createDirectory(dir.resolve("home"));
    Path log = dir.resolve("copilot.log");

    int failed = runMcpInstall(dir.resolve("fail-bin"), home,
        "#!/bin/bash\nexit 1\n", false);
    assertTrue("安装失败应返回非 0", failed != 0);
    assertFalse("安装失败不应调用智能体配置", Files.exists(log));

    int ok = runMcpInstall(dir.resolve("ok-bin"), home,
        "#!/bin/bash\nexit 0\n", true);
    assertEquals("安装成功应返回 0", 0, ok);
    assertFalse("安装成功也不应自动注册，注册由用户配置时勾选",
        Files.exists(log));
  }

  /** 在受限 PATH/HOME 下运行一次安装命令，返回退出码。 */
  private static int runMcpInstall(Path bin, Path home, String installer, boolean withBinary)
      throws Exception {
    Files.createDirectories(bin);
    writeScript(bin.resolve("ubox-install"), installer);
    writeScript(bin.resolve("npm"),
        "#!/bin/bash\necho " + bin.getParent().resolve("npmroot") + "\n");
    writeScript(bin.resolve("copilot"),
        "#!/bin/bash\necho CALLED \"$@\" >> " + bin.getParent().resolve("copilot.log") + "\n");
    if (withBinary) writeScript(bin.resolve("forma-3d-mcp"), "#!/bin/bash\nexit 0\n");
    ProcessBuilder builder =
        new ProcessBuilder("/bin/bash", "-c", tool("forma-3d").installCommand());
    builder.redirectErrorStream(true);
    builder.environment().clear();
    builder.environment().put("PATH", bin.toString());
    builder.environment().put("HOME", home.toString());
    Process process = builder.start();
    boolean done = process.waitFor(30, TimeUnit.SECONDS);
    if (!done) process.destroyForcibly();
    assertTrue("命令超时", done);
    return process.exitValue();
  }

  private static void writeScript(Path path, String body) throws Exception {
    Files.write(path, body.getBytes(StandardCharsets.UTF_8));
    assertTrue("无法设置可执行: " + path, path.toFile().setExecutable(true));
  }

  @Test public void 每个工具id唯一() {
    java.util.Set<String> ids = new java.util.HashSet<>();
    for (Toolbox.Section section : allSections())
      for (Toolbox.Tool tool : section.tools())
        assertTrue("重复 id: " + tool.id(), ids.add(tool.id()));
  }

  @Test public void 状态脚本包含全部工具与SSH检测() {
    String script = Toolbox.statusScript();
    for (Toolbox.Section section : allSections())
      for (Toolbox.Tool tool : section.tools())
        assertTrue("缺少 " + tool.id(), script.contains(tool.statusCheck()));
    assertTrue(script.contains("sshd=1"));
    assertTrue(script.contains("sshpw="));
    assertFalse(script.isEmpty());
  }

  @Test public void 解析状态输出() {
    java.util.Map<String, Boolean> installed = Toolbox.parseInstalled(
        "git=1\nnode=0\nsshkeys=3\nmirror=mirrors.tuna.tsinghua.edu.cn\n");
    assertEquals(true, installed.get("git"));
    assertEquals(false, installed.get("node"));
    // 非布尔键也会进 map，但值不是 1 时为 false
    assertEquals(false, installed.get("sshkeys"));
  }

  @Test public void AI卸载均提供用户数据清理() {
    // 需求：所有 AI agent 卸载都弹窗询问是否保留用户数据，故每个都须配 userData（purge 非 null）
    String[] agents = {"opencode", "claude", "codex", "gemini", "antigravity", "copilot", "codebuddy",
        "qwen", "kilo"};
    for (String id : agents)
      assertNotNull(id + " 未配用户数据目录", tool(id).dataPurgeCommand());
  }

  @Test public void AI用户数据指向各自配置目录() {
    // 各 agent purge 指向官方真实数据目录（~/.local/ 下的归本体，不在此）
    assertTrue(tool("opencode").dataPurgeCommand().contains("$HOME/.config/opencode"));
    assertTrue(tool("codex").dataPurgeCommand().contains("$HOME/.codex"));
    assertTrue(tool("gemini").dataPurgeCommand().contains("$HOME/.gemini"));
    assertTrue(tool("copilot").dataPurgeCommand().contains("$HOME/.copilot"));
    assertTrue(tool("qwen").dataPurgeCommand().contains("$HOME/.qwen"));
    assertTrue(tool("kilo").dataPurgeCommand().contains("$HOME/.config/kilo"));
  }

  @Test public void kilo走npm安装且命令为kilo() {
    Toolbox.Tool kilo = tool("kilo");
    assertTrue(kilo.installCommand().startsWith("ubox-install npm @kilocode/cli"));
    assertTrue(kilo.statusCheck().contains("command -v kilo"));
    assertTrue(kilo.removeCommand().contains("rm -f /usr/local/bin/kilo"));
  }

  @Test public void claude清理含散文件claude点json() {
    // Claude 除 ~/.claude 目录外还有散文件 ~/.claude.json，purge 须用 rm -f 覆盖
    String purge = tool("claude").dataPurgeCommand();
    assertTrue(purge.contains("rm -rf \"$HOME/.claude\""));
    assertTrue(purge.contains("rm -f \"$HOME/.claude.json\""));
  }

  @Test public void codebuddy清理含workbuddy且本体含localShare() {
    // codebuddy 用户数据含 ~/.codebuddy 与 ~/.workbuddy；~/.local/share/codebuddy 属本体
    String purge = tool("codebuddy").dataPurgeCommand();
    assertTrue(purge.contains("$HOME/.codebuddy"));
    assertTrue(purge.contains("$HOME/.workbuddy"));
    assertTrue(tool("codebuddy").removeCommand().contains("$HOME/.local/share/codebuddy"));
  }

  @Test public void 本体卸载不连带删AI用户数据目录() {
    // 本体卸载只删二进制/服务依赖，用户数据目录留给弹窗决定；opencode 本体删 ~/.opencode
    // 但不删 ~/.config/opencode
    String remove = tool("opencode").removeCommand();
    assertTrue(remove.contains("$HOME/.opencode"));
    assertFalse(remove.contains("$HOME/.config/opencode"));
  }

  @Test public void 卸载只对存在的shell配置执行sed() {
    // sed 一次传多个文件时，任一缺失会报 can't read 并非 0 退出，令整条卸载命令失败。
    // qwen 与 opencode 都必须先 [ -f ] 过滤，才交给 sed。
    for (String id : new String[] {"qwen", "opencode"}) {
      String remove = tool(id).removeCommand();
      assertTrue(id + " 缺少 [ -f ] 存在性过滤", remove.contains("if [ -f \"$f\" ]; then"));
      assertTrue(id + " 未清理 .bashrc", remove.contains("\"$HOME/.bashrc\""));
      assertTrue(id + " 卸载后未输出成功提示", remove.endsWith("&& echo 已卸载 QwenCode")
          || remove.endsWith("&& echo 已卸载 OpenCode"));
    }
  }

  // ---------------------------------------------------------------- 未覆盖分支补全

  @Test public void 脚本安装类的安装命令为固定脚本() {
    assertEquals("ubox-install node", tool("node").installCommand());
    assertEquals("ubox-install uv", tool("uv").installCommand());
    assertEquals("ubox-install go", tool("golang").installCommand());
    assertEquals("ubox-install gradle", tool("gradle9").installCommand());
    assertEquals("ubox-install android-sdk", tool("androidsdk").installCommand());
  }

  @Test public void 脚本安装类的卸载命令显式清理各自目录() {
    assertTrue(tool("uv").removeCommand().contains("rm -f /usr/local/bin/uv"));
    assertTrue(tool("golang").removeCommand().contains("/usr/local/go"));
    assertTrue(tool("gradle9").removeCommand().contains("/usr/local/gradle"));
    assertTrue(tool("androidsdk").removeCommand().contains("ubox-install android-sdk remove"));
    assertTrue(tool("node").removeCommand().contains("rm -rf /usr/local/bin/node"));
  }

  @Test public void curl卸载未识别工具抛错() {
    // 新 curl 工具若没显式配卸载命令，必须报错而非误用别人的卸载逻辑
    Toolbox.Tool unknown = new Toolbox.Tool("newtool", "t", "s",
        Toolbox.Kind.CURL, new String[] {"https://x/install.sh"}, "x", null);
    try {
      unknown.removeCommand();
      org.junit.Assert.fail("应当抛出未处理的 curl 卸载异常");
    } catch (IllegalStateException expected) {
      // 预期
    }
  }

  // ---------------------------------------------------------- launchCommand（项目页「用 agent 打开」）

  @Test public void curlAgent_launchUsesAbsBin() {
    // curl 安装的 opencode/qwen 在非交互登录 shell 的 PATH 之外，必须用绝对路径
    assertEquals("\"$HOME/.opencode/bin/opencode\"", tool("opencode").launchCommand());
    assertEquals("\"$HOME/.local/bin/qwen\"", tool("qwen").launchCommand());
  }

  @Test public void npmAgent_launchUsesCheck() {
    // npm 全局安装的 agent 已在 PATH，直接用命令名
    assertEquals("claude", tool("claude").launchCommand());
    assertEquals("codex", tool("codex").launchCommand());
  }

  @Test public void antigravity走脚本安装且launch用absBin() {
    // Google Antigravity CLI 官方脚本把本体落到 ~/.local/bin/agy，命令名 agy
    Toolbox.Tool tool = tool("antigravity");
    assertEquals("curl -fsSL https://antigravity.google/cli/install.sh | bash",
        tool.installCommand());
    assertEquals("\"$HOME/.local/bin/agy\"", tool.launchCommand());
    // 用户数据指向官方 staging 缓存目录 + 运行时数据目录 ~/.gemini/antigravity-cli（含 brain）
    String purge = tool("antigravity").dataPurgeCommand();
    assertTrue(purge.contains("$HOME/.cache/antigravity"));
    assertTrue(purge.contains("$HOME/.gemini/antigravity-cli"));
    // 精确删 antigravity-cli 子目录，不可整删共用的 ~/.gemini
    assertFalse(purge.contains("rm -rf \"$HOME/.gemini\""));
    // 本体卸载删 ~/.local/bin/agy，但不连带删任一用户数据
    String remove = tool("antigravity").removeCommand();
    assertTrue(remove.contains("rm -f \"$HOME/.local/bin/agy\""));
    assertFalse(remove.contains("$HOME/.cache/antigravity"));
    assertFalse(remove.contains("$HOME/.gemini/antigravity-cli"));
  }

  @Test public void curlUnknown_launchThrows_notFallbackOpencode() {
    // 未知 curl agent 不能兜底成 opencode，必须报错
    Toolbox.Tool unknown = new Toolbox.Tool("newtool", "t", "s",
        Toolbox.Kind.CURL, new String[] {"https://x/install.sh"}, "x", null);
    try {
      unknown.launchCommand();
      org.junit.Assert.fail("应当抛出未处理的 curl agent 异常");
    } catch (IllegalStateException expected) {
      // 预期
    }
  }

  // ---------------------------------------------------------- dbUserScript（数据库默认用户/密码）

  @Test public void mysql用户脚本走socket免密并含建用户与改密() {
    String script = Toolbox.dbUserScript("mysql", "app", "secret");
    // root 经 socket 免密连 mysql，建用户（幂等）+ 改密 + 刷新权限
    assertTrue(script.contains("mysql "));
    assertTrue(script.contains("CREATE USER IF NOT EXISTS 'app'@'localhost'"));
    assertTrue(script.contains("ALTER USER 'app'@'localhost' IDENTIFIED BY"));
    assertTrue(script.contains("'secret'"));
    assertTrue(script.contains("FLUSH PRIVILEGES"));
  }

  @Test public void pgsql用户脚本以postgres系统用户跑psql() {
    String script = Toolbox.dbUserScript("postgres", "app", "secret");
    // peer 认证：root 切到 postgres 系统用户跑 psql，建角色（幂等）+ 改密
    assertTrue(script.contains("postgres"));
    assertTrue(script.contains("psql"));
    assertTrue(script.contains("app"));
    assertTrue(script.contains("secret"));
    assertTrue(script.contains("LOGIN"));
  }

  @Test public void 数据库密码单引号按SQL标准翻倍转义() {
    // 防注入：密码里的 ' 必须转成 ''，不能裸拼进 SQL
    String mysql = Toolbox.dbUserScript("mysql", "app", "p'a'ss");
    assertTrue(mysql.contains("'p''a''ss'"));
    assertFalse(mysql.contains("'p'a'ss'"));
    String pg = Toolbox.dbUserScript("postgres", "app", "p'a'ss");
    assertTrue(pg.contains("'p''a''ss'"));
  }

  @Test public void 数据库用户名也做SQL转义() {
    String script = Toolbox.dbUserScript("mysql", "a'pp", "secret");
    assertTrue(script.contains("'a''pp'@'localhost'"));
  }

  @Test public void pgsql的EXECUTE用dollar_quote包裹避免引号叠加() {
    // plpgsql 的 EXECUTE 字符串若用单引号包裹，密码里 SQL 转义出的 '' 会与 plpgsql 的
    // 引号翻倍叠加，产生畸形 SQL。改用 dollar-quote（$q$…$q$）后，密码只需一层 SQL 转义。
    String script = Toolbox.dbUserScript("postgres", "app", "p'a'ss");
    assertTrue("EXECUTE 字符串必须用 $q$ 包裹", script.contains("EXECUTE $q$"));
    assertTrue(script.contains("$q$;"));
    // 密码在 EXECUTE 内只做一层 SQL 转义，不被二次翻倍
    assertTrue(script.contains("PASSWORD 'p''a''ss'$q$"));
    assertFalse("plpgsql 单引号包裹会二次翻倍", script.contains("''''"));
  }

  @Test public void pgsql密码含EXECUTE定界符时自动换用不冲突的定界符() {
    // 密码本身含 $q$ 时，沿用固定定界符会被提前闭合而产生畸形 SQL；实现须按内容换定界符。
    // 期望：EXECUTE 改用 $q0$，密码原样保留、开闭定界符配对，不再被密码里的 $q$ 截断。
    String script = Toolbox.dbUserScript("postgres", "app", "S3cure$q$x");
    assertTrue(script.contains(
        "EXECUTE $q0$CREATE ROLE \"app\" WITH LOGIN PASSWORD 'S3cure$q$x'$q0$;"));
  }

  @Test public void pgsql密码含DO定界符时自动换用不冲突的定界符() {
    // 密码含 $do$ 时，外层 DO 块会被提前闭合；DO 定界符同样须按内容动态挑选。
    String script = Toolbox.dbUserScript("postgres", "app", "x$do$y");
    assertTrue(script.contains("DO $do0$ BEGIN"));
    assertTrue(script.contains("END $do0$;"));
    // EXECUTE 定界符未受牵连（本例密码不含 $q$），密码完整闭合
    assertTrue(script.contains("PASSWORD 'x$do$y'$q$;"));
  }

  @Test public void JSONC配置删除只移除目标键并保留注释() throws Exception {
    Assume.assumeTrue("需要 node 运行配置清理脚本",
        Files.isExecutable(Paths.get("/usr/bin/node"))
            || Files.isExecutable(Paths.get("/usr/local/bin/node")));
    File helper = findAsset("src/main/assets/guest/ubox-jsonc.cjs",
        "app/src/main/assets/guest/ubox-jsonc.cjs");
    assertTrue("缺少 ubox-jsonc.cjs", helper.isFile());

    // opencode v2：mcp.servers.<name>，含注释与尾逗号
    Path v2 = Files.createTempFile("mcp-v2", ".jsonc");
    Files.write(v2, ("{\n  // 保留注释\n  \"mcp\": {\"servers\": {\n"
        + "    \"forma\": {\"type\": \"local\", \"command\": [\"forma-3d-mcp\"]},\n"
        + "    \"other\": {\"type\": \"local\", \"command\": [\"x\"]},\n"
        + "  }},\n}\n").getBytes(StandardCharsets.UTF_8));
    assertEquals(0, runNode(helper, v2, "forma"));
    String v2Text = new String(Files.readAllBytes(v2), StandardCharsets.UTF_8);
    assertFalse(v2Text.contains("\"forma\""));
    assertTrue(v2Text.contains("\"other\""));
    assertTrue(v2Text.contains("// 保留注释"));

    // kilo / 旧版 opencode：mcp.<name>，目标键位于末尾
    Path v1 = Files.createTempFile("mcp-v1", ".json");
    Files.write(v1, ("{\"mcp\":{\"other\":{},\"forma\":{\"type\":\"local\"}}}")
        .getBytes(StandardCharsets.UTF_8));
    assertEquals(0, runNode(helper, v1, "forma"));
    String v1Text = new String(Files.readAllBytes(v1), StandardCharsets.UTF_8);
    assertFalse(v1Text.contains("\"forma\""));
    assertEquals("{\"mcp\":{\"other\":{}}}", v1Text);
  }

  @Test public void MCP卸载对opencode和kilo改走配置清理() throws Exception {
    Assume.assumeTrue("需要 bash", Files.isExecutable(Paths.get("/bin/bash")));
    Path dir = Files.createTempDirectory("mcp-remove-test");
    Path home = Files.createDirectory(dir.resolve("home"));
    Path bin = Files.createDirectory(dir.resolve("bin"));
    Path log = dir.resolve("node.log");
    writeScript(bin.resolve("node"), "#!/bin/bash\necho \"$@\" >> " + log + "\n");
    Files.createDirectories(home.resolve(".config/opencode"));
    Files.createDirectories(home.resolve(".config/kilo"));
    Files.write(home.resolve(".config/opencode/opencode.json"), "{}".getBytes(StandardCharsets.UTF_8));
    Files.write(home.resolve(".config/kilo/kilo.json"), "{}".getBytes(StandardCharsets.UTF_8));

    ProcessBuilder builder = new ProcessBuilder("/bin/bash", "-c", Toolbox.mcpRemoveScript("forma"));
    builder.redirectErrorStream(true);
    builder.environment().clear();
    builder.environment().put("PATH", bin + ":/usr/bin:/bin");
    builder.environment().put("HOME", home.toString());
    assertEquals(0, builder.start().waitFor());

    // 只对存在的配置文件调用清理脚本，参数为 remove <file> forma
    String calls = new String(Files.readAllBytes(log), StandardCharsets.UTF_8);
    assertTrue(calls.contains("remove " + home.resolve(".config/opencode/opencode.json") + " forma"));
    assertTrue(calls.contains("remove " + home.resolve(".config/kilo/kilo.json") + " forma"));
    assertFalse("不存在的配置文件不应触发清理",
        calls.contains(home.resolve(".config/kilo/kilo.jsonc").toString()));
  }

  private static int runNode(File helper, Path file, String name) throws Exception {
    ProcessBuilder builder = new ProcessBuilder(
        "node", helper.getAbsolutePath(), "remove", file.toString(), name);
    builder.redirectErrorStream(true);
    return builder.start().waitFor();
  }

  /** 单元测试工作目录可能是模块目录或仓库根，按候选路径依次查找。 */
  private static File findAsset(String... candidates) {
    for (String path : candidates) {
      File file = new File(path);
      if (file.isFile()) return file;
    }
    return new File(candidates[0]);
  }

  @Test public void 未知数据库类型抛错() {
    try {
      Toolbox.dbUserScript("redis", "app", "secret");
      org.junit.Assert.fail("应当抛出未处理的数据库类型异常");
    } catch (IllegalStateException expected) {
      // 预期
    }
  }
}
