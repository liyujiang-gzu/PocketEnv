package dev.ubox.pocketenv;

import dev.ubox.pocketenv.model.Toolbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 工具目录的命令生成：安装/卸载/检测脚本的关键形态回归。 */
public class ToolboxTest {
  private static Toolbox.Tool tool(String id) {
    for (Toolbox.Section section : Toolbox.SECTIONS)
      for (Toolbox.Tool tool : section.tools())
        if (tool.id().equals(id)) return tool;
    throw new IllegalArgumentException("无此工具: " + id);
  }

  @Test public void apt安装命令包含全部包名() {
    Toolbox.Tool net = tool("net");
    assertEquals("ubox-install apt curl wget ca-certificates dnsutils net-tools",
        net.installCommand());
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

  @Test public void 每个工具id唯一() {
    java.util.Set<String> ids = new java.util.HashSet<>();
    for (Toolbox.Section section : Toolbox.SECTIONS)
      for (Toolbox.Tool tool : section.tools())
        assertTrue("重复 id: " + tool.id(), ids.add(tool.id()));
  }

  @Test public void 状态脚本包含全部工具与SSH检测() {
    String script = Toolbox.statusScript();
    for (Toolbox.Section section : Toolbox.SECTIONS)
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
    // 用户数据指向官方 staging 缓存目录 + 运行时数据目录 ~/.gemini/antigravity（含 brain）
    String purge = tool("antigravity").dataPurgeCommand();
    assertTrue(purge.contains("$HOME/.cache/antigravity"));
    assertTrue(purge.contains("$HOME/.gemini/antigravity"));
    // 精确删 antigravity 子目录，不可整删共用的 ~/.gemini
    assertFalse(purge.contains("rm -rf \"$HOME/.gemini\""));
    // 本体卸载删 ~/.local/bin/agy，但不连带删任一用户数据
    String remove = tool("antigravity").removeCommand();
    assertTrue(remove.contains("rm -f \"$HOME/.local/bin/agy\""));
    assertFalse(remove.contains("$HOME/.cache/antigravity"));
    assertFalse(remove.contains("$HOME/.gemini/antigravity"));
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
}
