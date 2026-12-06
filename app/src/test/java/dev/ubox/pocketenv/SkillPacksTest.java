package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import dev.ubox.pocketenv.model.SkillPacks;

import java.util.List;

import org.junit.Test;

/** 内置技能包：语言选择、安装/卸载命令与通用目录检测。 */
public class SkillPacksTest {
  private static List<String> ids(String language) {
    return SkillPacks.forLocale(language).stream().map(SkillPacks.Pack::id).toList();
  }

  private static SkillPacks.Pack pack(String language, String id) {
    return SkillPacks.forLocale(language).stream()
        .filter(p -> p.id().equals(id))
        .findFirst()
        .orElseThrow();
  }

  @Test public void 中文环境使用中文超能力包() {
    assertEquals(List.of("superpowers_zh", "brooks", "impeccable", "jscpd"), ids("zh"));
  }

  @Test public void 英文环境使用原版超能力包() {
    assertEquals(List.of("superpowers", "brooks", "impeccable", "jscpd"), ids("en"));
  }

  @Test public void 安装命令统一落到通用目录() {
    assertTrue(SkillPacks.installCommand("superpowers_zh")
        .endsWith("npx --yes --loglevel info superpowers-zh --global --tool codex"));
    assertTrue(SkillPacks.installCommand("superpowers")
        .endsWith("npx --yes --loglevel info skills add obra/superpowers --skill '*' -g -a codex -y"));
    assertTrue(SkillPacks.installCommand("brooks")
        .endsWith("npx --yes --loglevel info brooks-lint install agents"));
    assertTrue(SkillPacks.installCommand("impeccable")
        .endsWith("npx --yes --loglevel info impeccable install -y --providers=codex --scope=global"));
    assertTrue(SkillPacks.installCommand("jscpd")
        .endsWith("npx --yes --loglevel info skills add kucherenko/jscpd --skill jscpd -g -a codex -y"));
  }

  @Test public void 安装命令执行前确保Node已安装() {
    String command = SkillPacks.installCommand("brooks");
    assertTrue(command.startsWith("command -v npx >/dev/null 2>&1 || {"));
    assertTrue(command.contains("ubox-install node"));
    assertTrue(command.contains("&& npx --yes --loglevel info brooks-lint install agents"));
  }

  @Test public void 卸载命令删除通用目录下的技能目录() {
    assertTrue(SkillPacks.uninstallCommand("superpowers_zh")
        .contains("\"$HOME/.agents/skills/brainstorming\""));
    assertTrue(SkillPacks.uninstallCommand("superpowers_zh")
        .contains("\"$HOME/.agents/skills/chinese-code-review\""));
    assertTrue(SkillPacks.uninstallCommand("superpowers")
        .contains("\"$HOME/.agents/skills/diagnosing-superpowers\""));
    // 同族并集：英文版卸载也覆盖中文版专属目录，避免切换语言后残留
    assertTrue(SkillPacks.uninstallCommand("superpowers")
        .contains("\"$HOME/.agents/skills/workflow-runner\""));
    assertTrue(SkillPacks.uninstallCommand("brooks")
        .contains("\"$HOME/.agents/skills/brooks-review\""));
    assertTrue(SkillPacks.uninstallCommand("impeccable")
        .contains("\"$HOME/.agents/skills/impeccable\""));
    assertTrue(SkillPacks.uninstallCommand("jscpd")
        .contains("\"$HOME/.agents/skills/jscpd\""));
  }

  @Test public void 卸载目录覆盖各包完整技能集合() {
    SkillPacks.Pack zh = pack("zh", "superpowers_zh");
    SkillPacks.Pack en = pack("en", "superpowers");
    // 中英文版视为同一族，共用并集目录，避免切换语言后卸载残留
    assertEquals(zh.dirs(), en.dirs());
    assertEquals(21, zh.dirs().size());
    assertTrue(zh.dirs().containsAll(List.of(
        "chinese-code-review",
        "chinese-commit-conventions",
        "chinese-documentation",
        "chinese-git-workflow",
        "mcp-builder",
        "workflow-runner")));
    assertEquals(8, pack("zh", "brooks").dirs().size());
    assertTrue(pack("zh", "brooks").dirs().contains("_shared"));
    assertEquals(List.of("impeccable"), pack("zh", "impeccable").dirs());
    assertEquals(List.of("jscpd"), pack("zh", "jscpd").dirs());
  }

  @Test public void 状态脚本检查通用目录标记() {
    String script = SkillPacks.statusScript();
    assertTrue(script.contains("\"$HOME/.agents/skills/brainstorming\""));
    assertTrue(script.contains("skill_superpowers=1"));
    assertTrue(script.contains("skill_superpowers_zh=1"));
    assertTrue(script.contains("skill_brooks=1"));
    assertTrue(script.contains("skill_impeccable=1"));
    assertTrue(script.contains("skill_jscpd=1"));
  }
}
