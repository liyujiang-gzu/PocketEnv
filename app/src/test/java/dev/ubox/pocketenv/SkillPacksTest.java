package dev.ubox.pocketenv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import dev.ubox.pocketenv.model.SkillPacks;

import java.util.List;

import org.junit.Test;

/** 内置技能包：语言选择、安装命令与通用目录检测。 */
public class SkillPacksTest {
  private static List<String> ids(String language) {
    return SkillPacks.forLocale(language).stream().map(SkillPacks.Pack::id).toList();
  }

  @Test public void 中文环境使用中文超能力包() {
    assertEquals(List.of("superpowers_zh", "brooks", "impeccable", "jscpd"), ids("zh"));
  }

  @Test public void 英文环境使用原版超能力包() {
    assertEquals(List.of("superpowers", "brooks", "impeccable", "jscpd"), ids("en"));
  }

  @Test public void 安装命令统一落到通用目录() {
    assertEquals("npx -y superpowers-zh --global --tool codex",
        SkillPacks.installCommand("superpowers_zh"));
    assertEquals("npx -y skills add obra/superpowers --skill '*' -g -a codex -y",
        SkillPacks.installCommand("superpowers"));
    assertEquals("npx -y brooks-lint install agents", SkillPacks.installCommand("brooks"));
    assertEquals("npx -y impeccable install -y --providers=codex --scope=global",
        SkillPacks.installCommand("impeccable"));
    assertEquals("npx -y skills add kucherenko/jscpd --skill jscpd -g -a codex -y",
        SkillPacks.installCommand("jscpd"));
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
