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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertEquals(listOf("superpowers_zh", "hyperframes", "brooks", "impeccable", "jscpd", "grilling", "compliance-review"), ids("zh"))
    }

    @Test
    fun `英文环境使用原版超能力包`() {
        assertEquals(listOf("superpowers", "hyperframes", "brooks", "impeccable", "jscpd", "grilling", "compliance-review"), ids("en"))
    }

    @Test
    fun `合规审查按语言从对应仓库下载最新技能文件`() {
        val zhInstall = SkillPacks.installCommand(SkillPacks.COMPLIANCE_REVIEW_ID, "zh")
        assertTrue("中文应从 Gitee 下载", zhInstall.contains("https://gitee.com/li_yu_jiang/PocketEnv/raw/main/.agents/skills/compliance-review/SKILL.md"))
        assertFalse("中文不应从 GitHub 下载", zhInstall.contains("github"))
        assertTrue("应保存到通用技能目录", zhInstall.contains("\"\$HOME/.agents/skills/compliance-review/SKILL.md\""))
        assertTrue("安装前应打印开始日志", zhInstall.startsWith("echo '==> 即将开始安装 compliance-review'"))
        assertTrue("安装后应打印完成日志", zhInstall.endsWith("echo '==> compliance-review 安装完成'"))
        assertFalse("合规审查不走 npx", zhInstall.contains("npx"))
        val enInstall = SkillPacks.installCommand(SkillPacks.COMPLIANCE_REVIEW_ID, "en")
        assertTrue("英文应从 GitHub 下载", enInstall.contains("https://raw.githubusercontent.com/liyujiang-gzu/PocketEnv/main/.agents/skills/compliance-review/SKILL.md"))
        assertFalse("英文不应从 Gitee 下载", enInstall.contains("gitee"))
        assertEquals("更新应重新获取中文最新内容", zhInstall, SkillPacks.updateCommand(SkillPacks.COMPLIANCE_REVIEW_ID, "zh"))
        assertEquals("更新应重新获取英文最新内容", enInstall, SkillPacks.updateCommand(SkillPacks.COMPLIANCE_REVIEW_ID, "en"))
        assertEquals("rm -rf \"\$HOME/.agents/skills/compliance-review\"", SkillPacks.uninstallCommand(SkillPacks.COMPLIANCE_REVIEW_ID))
    }

    @Test
    fun `安装命令统一落到通用目录`() {
        val contracts =
            mapOf(
                "superpowers_zh" to listOf("superpowers-zh", "--global", "--tool codex"),
                "superpowers" to listOf("skills add", "obra/superpowers", "--global", "--agent codex"),
                "brooks" to listOf("brooks-lint", "install", "agents"),
                "impeccable" to listOf("impeccable", "install", "--providers=codex", "--scope=global"),
                "jscpd" to listOf("skills add", "kucherenko/jscpd", "--skill", "jscpd", "--global"),
                "grilling" to listOf("skills add", "mattpocock/skills", "--skill", "grilling", "--global"),
            )
        for ((id, expectedTokens) in contracts) {
            val command = SkillPacks.installCommand(id)
            assertTrue("$id 安装命令不能为空", command.isNotBlank())
            for (token in expectedTokens) {
                assertTrue("$id 安装命令应包含 $token", command.contains(token))
            }
        }
    }

    @Test
    fun `安装命令执行前确保 Node 已安装`() {
        val npxPacks = listOf("superpowers_zh", "superpowers", "brooks", "impeccable", "jscpd", "grilling")
        for (id in npxPacks) {
            val command = SkillPacks.installCommand(id)
            assertTrue("$id 安装前应探测 npx", command.contains("command -v npx"))
            val nodeIndex = command.indexOf("ubox-install node")
            assertTrue("$id 安装前应确保 Node 已安装", nodeIndex >= 0)
            assertTrue("$id 应先安装 Node 再执行 npx", nodeIndex < command.lastIndexOf("npx"))
        }
    }

    @Test
    fun `HyperFrames 复用全局 npm 安装更新与卸载`() {
        val install = SkillPacks.installCommand("hyperframes")
        assertTrue("应通过全局 npm 安装", install.contains("ubox-install npm"))
        assertTrue("应安装 hyperframes", install.contains("hyperframes"))
        assertTrue("应检测 hyperframes 命令", install.contains("command -v hyperframes"))
        assertEquals("更新应复用安装以升级到最新版", install, SkillPacks.updateCommand("hyperframes"))
        val uninstall = SkillPacks.uninstallCommand("hyperframes")
        assertTrue("卸载应移除 npm 包", uninstall.contains("npm-remove") && uninstall.contains("hyperframes"))
        assertTrue("卸载应清理全局命令", uninstall.contains("/usr/local/bin/hyperframes"))
    }

    @Test
    fun `更新命令按各安装器的更新能力生成`() {
        // skills CLI 自带 update：只更新全局技能
        for (id in listOf("superpowers", "jscpd", "grilling")) {
            val update = SkillPacks.updateCommand(id)
            assertTrue("$id 应使用原生 skills update", update.contains("skills update"))
            assertTrue("$id 更新应面向全局", update.contains("--global"))
            assertFalse("$id 更新不应重装技能", update.contains("skills add"))
        }
        // 安装器无 update 子命令：官方口径是重跑安装即更新
        for (id in listOf("superpowers_zh", "brooks")) {
            assertEquals("$id 无原生 update，应重装即更新", SkillPacks.installCommand(id), SkillPacks.updateCommand(id))
        }
        // impeccable 走官方当前推荐的 update
        val impeccableUpdate = SkillPacks.updateCommand("impeccable")
        assertTrue("impeccable 应使用原生 update", impeccableUpdate.contains("impeccable") && impeccableUpdate.contains("update"))
        assertFalse("impeccable 更新不应重装", impeccableUpdate.contains("impeccable install"))
    }

    @Test
    fun `更新命令执行前确保 Node 已安装`() {
        val npxPacks = listOf("superpowers_zh", "superpowers", "brooks", "impeccable", "jscpd", "grilling")
        for (id in npxPacks) {
            val command = SkillPacks.updateCommand(id)
            assertTrue("$id 更新前应探测 npx", command.contains("command -v npx"))
            val nodeIndex = command.indexOf("ubox-install node")
            assertTrue("$id 更新前应确保 Node 已安装", nodeIndex >= 0)
            assertTrue("$id 应先安装 Node 再执行 npx", nodeIndex < command.lastIndexOf("npx"))
        }
        assertTrue("impeccable 更新应执行原生 update", SkillPacks.updateCommand("impeccable").contains("impeccable update"))
    }

    @Test
    fun `卸载命令删除通用目录下的技能目录`() {
        // superpowers-zh 自带官方卸载：按其技能清单清理全局目录，匹配 --global 安装
        val zhUninstall = SkillPacks.uninstallCommand("superpowers_zh")
        assertTrue(
            "superpowers_zh 应调用官方卸载",
            zhUninstall.contains("superpowers-zh") && zhUninstall.contains("--global") && zhUninstall.contains("uninstall"),
        )
        assertTrue(SkillPacks.uninstallCommand("superpowers").contains("\"\$HOME/.agents/skills/diagnosing-superpowers\""))
        // 同族并集：英文版卸载也覆盖中文版专属目录，避免切换语言后残留
        assertTrue(SkillPacks.uninstallCommand("superpowers").contains("\"\$HOME/.agents/skills/workflow-runner\""))
        assertTrue(SkillPacks.uninstallCommand("brooks").contains("\"\$HOME/.agents/skills/brooks-review\""))
        assertTrue(SkillPacks.uninstallCommand("impeccable").contains("\"\$HOME/.agents/skills/impeccable\""))
        assertTrue(SkillPacks.uninstallCommand("jscpd").contains("\"\$HOME/.agents/skills/jscpd\""))
        assertTrue(SkillPacks.uninstallCommand("grilling").contains("\"\$HOME/.agents/skills/grilling\""))
        assertTrue(SkillPacks.uninstallCommand("compliance-review").contains("\"\$HOME/.agents/skills/compliance-review\""))
    }

    @Test
    fun `卸载目录覆盖各包完整技能集合`() {
        val zh = pack("zh", "superpowers_zh")
        val en = pack("en", "superpowers")
        // 中英文版视为同一族，共用并集目录，避免切换语言后卸载残留
        assertEquals(zh.dirs(), en.dirs())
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
        assertTrue(
            "brooks 应覆盖共享目录与各审查技能",
            pack("zh", "brooks").dirs().containsAll(listOf("_shared", "brooks-audit", "brooks-review", "brooks-verify")),
        )
        assertEquals(listOf("impeccable"), pack("zh", "impeccable").dirs())
        assertEquals(listOf("jscpd"), pack("zh", "jscpd").dirs())
        assertEquals(listOf("grilling"), pack("zh", "grilling").dirs())
        assertEquals(listOf("compliance-review"), pack("zh", "compliance-review").dirs())
    }

    @Test
    fun `状态脚本检查通用目录标记`() {
        val script = SkillPacks.statusScript()
        assertTrue("状态脚本应检查通用技能目录", script.contains("\$HOME/.agents/skills/"))
        assertTrue(script.contains("\$HOME/.agents/skills/brainstorming"))
        val allIds = (SkillPacks.forLocale("zh") + SkillPacks.forLocale("en")).map { it.id() }.distinct()
        for (id in allIds) {
            assertTrue("状态脚本应输出 $id 已安装", script.contains("skill_$id=1"))
            assertTrue("状态脚本应输出 $id 未安装", script.contains("skill_$id=0"))
        }
        assertTrue("HyperFrames 状态检测应检查命令", script.contains("command -v hyperframes"))
        assertTrue("合规审查状态检测应检查技能目录", script.contains("\$HOME/.agents/skills/compliance-review"))
    }
}
