/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */
package cn.qqtheme.pocketenv

import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.installCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 技能包清单：按语言选包、安装/更新/卸载命令与状态脚本。 */
class SkillPacksTest {
    private fun ids(language: String): List<String> = SkillPacks.forLocale(language).map { it.id() }

    private fun pack(
        language: String,
        id: String,
    ): SkillPacks.Pack = SkillPacks.forLocale(language).first { it.id() == id }

    @Test
    fun `中文环境使用中文超能力包`() {
        assertEquals(listOf("superpowers_zh", "hyperframes", "brooks", "impeccable", "jscpd", "grilling"), ids("zh"))
    }

    @Test
    fun `英文环境使用原版超能力包`() {
        assertEquals(listOf("superpowers", "hyperframes", "brooks", "impeccable", "jscpd", "grilling"), ids("en"))
    }

    @Test
    fun `安装命令统一落到通用目录`() {
        assertTrue(
            SkillPacks
                .installCommand("superpowers_zh")
                .endsWith("npx --yes --loglevel info superpowers-zh --global --tool codex"),
        )
        assertTrue(
            SkillPacks
                .installCommand("superpowers")
                .endsWith("npx --yes --loglevel info skills add obra/superpowers --skill '*' --global --agent codex --yes"),
        )
        assertTrue(
            SkillPacks
                .installCommand("brooks")
                .endsWith("npx --yes --loglevel info brooks-lint install agents"),
        )
        assertTrue(
            SkillPacks
                .installCommand("impeccable")
                .endsWith("npx --yes --loglevel info impeccable install --yes --providers=codex --scope=global"),
        )
        assertTrue(
            SkillPacks
                .installCommand("jscpd")
                .endsWith("npx --yes --loglevel info skills add kucherenko/jscpd --skill jscpd --global --agent codex --yes"),
        )
        assertTrue(
            SkillPacks
                .installCommand("grilling")
                .endsWith("npx --yes --loglevel info skills add https://github.com/mattpocock/skills --skill grilling --global --agent codex --yes"),
        )
    }

    @Test
    fun `安装命令执行前确保 Node 已安装`() {
        val command = SkillPacks.installCommand("brooks")
        assertTrue(command.startsWith("command -v npx >/dev/null 2>&1 || {"))
        assertTrue(command.contains("ubox-install node"))
        assertTrue(command.contains("&& npx --yes --loglevel info brooks-lint install agents"))
    }

    @Test
    fun `HyperFrames 复用全局 npm 安装更新与卸载`() {
        val install = SkillPacks.installCommand("hyperframes")
        assertTrue(install.startsWith("ubox-install npm hyperframes"))
        assertTrue(install.contains("command -v hyperframes"))
        assertEquals(install, SkillPacks.updateCommand("hyperframes"))
        assertEquals(
            "ubox-install npm-remove hyperframes ; rm -f /usr/local/bin/hyperframes",
            SkillPacks.uninstallCommand("hyperframes"),
        )
    }

    @Test
    fun `更新命令按各安装器的更新能力生成`() {
        // skills CLI 自带 update：只更新全局技能并跳过交互确认
        assertTrue(
            SkillPacks
                .updateCommand("superpowers")
                .endsWith("npx --yes --loglevel info skills update --global --yes"),
        )
        assertTrue(
            SkillPacks
                .updateCommand("jscpd")
                .endsWith("npx --yes --loglevel info skills update --global --yes"),
        )
        assertTrue(
            SkillPacks
                .updateCommand("grilling")
                .endsWith("npx --yes --loglevel info skills update --global --yes"),
        )
        // 安装器无 update 子命令：官方口径是重跑安装即更新
        assertTrue(
            SkillPacks
                .updateCommand("superpowers_zh")
                .endsWith("npx --yes --loglevel info superpowers-zh --global --tool codex"),
        )
        assertTrue(
            SkillPacks
                .updateCommand("brooks")
                .endsWith("npx --yes --loglevel info brooks-lint install agents"),
        )
        // impeccable 走官方当前推荐的 update（skills update 是仍受支持的旧命名空间）
        assertTrue(
            SkillPacks
                .updateCommand("impeccable")
                .endsWith("npx --yes --loglevel info impeccable update"),
        )
    }

    @Test
    fun `更新命令执行前确保 Node 已安装`() {
        val command = SkillPacks.updateCommand("impeccable")
        assertTrue(command.startsWith("command -v npx >/dev/null 2>&1 || {"))
        assertTrue(command.contains("ubox-install node"))
        assertTrue(command.contains("&& npx --yes --loglevel info impeccable update"))
    }

    @Test
    fun `卸载命令删除通用目录下的技能目录`() {
        // superpowers-zh 自带官方卸载：按其技能清单清理全局目录，匹配 --global 安装
        assertEquals(
            "npx --yes --loglevel info superpowers-zh --global --uninstall",
            SkillPacks.uninstallCommand("superpowers_zh"),
        )
        assertTrue(SkillPacks.uninstallCommand("superpowers").contains("\"\$HOME/.agents/skills/diagnosing-superpowers\""))
        // 同族并集：英文版卸载也覆盖中文版专属目录，避免切换语言后残留
        assertTrue(SkillPacks.uninstallCommand("superpowers").contains("\"\$HOME/.agents/skills/workflow-runner\""))
        assertTrue(SkillPacks.uninstallCommand("brooks").contains("\"\$HOME/.agents/skills/brooks-review\""))
        assertTrue(SkillPacks.uninstallCommand("impeccable").contains("\"\$HOME/.agents/skills/impeccable\""))
        assertTrue(SkillPacks.uninstallCommand("jscpd").contains("\"\$HOME/.agents/skills/jscpd\""))
        assertTrue(SkillPacks.uninstallCommand("grilling").contains("\"\$HOME/.agents/skills/grilling\""))
    }

    @Test
    fun `卸载目录覆盖各包完整技能集合`() {
        val zh = pack("zh", "superpowers_zh")
        val en = pack("en", "superpowers")
        // 中英文版视为同一族，共用并集目录，避免切换语言后卸载残留
        assertEquals(zh.dirs(), en.dirs())
        assertEquals(21, zh.dirs().size)
        assertTrue(
            zh.dirs().containsAll(
                listOf(
                    "chinese-code-review",
                    "chinese-commit-conventions",
                    "chinese-documentation",
                    "chinese-git-workflow",
                    "mcp-builder",
                    "workflow-runner",
                ),
            ),
        )
        assertEquals(8, pack("zh", "brooks").dirs().size)
        assertTrue(pack("zh", "brooks").dirs().contains("_shared"))
        assertEquals(listOf("impeccable"), pack("zh", "impeccable").dirs())
        assertEquals(listOf("jscpd"), pack("zh", "jscpd").dirs())
        assertEquals(listOf("grilling"), pack("zh", "grilling").dirs())
    }

    @Test
    fun `状态脚本检查通用目录标记`() {
        val script = SkillPacks.statusScript()
        assertTrue(script.contains("\"\$HOME/.agents/skills/brainstorming\""))
        assertTrue(script.contains("skill_superpowers=1"))
        assertTrue(script.contains("skill_superpowers_zh=1"))
        assertTrue(script.contains("skill_brooks=1"))
        assertTrue(script.contains("skill_impeccable=1"))
        assertTrue(script.contains("skill_jscpd=1"))
        assertTrue(script.contains("skill_grilling=1"))
        assertTrue(script.contains("command -v hyperframes >/dev/null 2>&1 && echo skill_hyperframes=1"))
    }
}
