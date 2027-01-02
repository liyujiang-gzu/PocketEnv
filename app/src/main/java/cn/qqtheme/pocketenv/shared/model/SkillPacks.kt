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
package cn.qqtheme.pocketenv.shared.model

/**
 * 设置页「智能 → 工作流 / Agent Skills」内置扩展项：语言选择、安装/更新/卸载命令与安装检测。
 *
 * <p>技能包装到通用目录 {@code ~/.agents/skills}，Codex / Copilot 等
 * 读取该目录的 AI Agent 可直接发现；各安装器统一用映射到该目录的通用目标
 * （codex / agents），避免逐个 agent 重复拷贝。全局 npm 工具（HyperFrames）
 * 通过 {@code ubox-install npm} 安装并由命令是否存在判断状态。纯数据 + 纯函数，
 * 无 Android 依赖，可单元测试。
 */
class SkillPacks private constructor() {
    /**
     * id：稳定标识；marker：通用目录下用于判断已安装的技能目录名；
     * dirs：卸载时删除的技能目录，同一技能家族的不同变体共用并集。
     */
    class Pack(
        private val id: String,
        private val marker: String,
        private val dirs: List<String>,
        /**
         * 是否归属设置页「工作流」分区。分类原则：有阶段衔接的进工作流，一次跑完的
         * 进技能包，碰外部系统的进连接器；superpowers 全族是「头脑风暴→计划→实现→
         * 验证→审查→提交」的分阶段工作流，其余技能单次执行完即止，留在技能包分区。
         */
        private val workflow: Boolean = false,
        /** 全局 npm 包名；非空时通过 ubox-install npm 全局安装并按命令是否存在检测，不落 ~/.agents/skills。 */
        private val npmPackage: String? = null,
    ) {
        fun id(): String = id

        fun marker(): String = marker

        fun dirs(): List<String> = dirs

        fun workflow(): Boolean = workflow

        fun npmPackage(): String? = npmPackage
    }

    companion object {
        /**
         * superpowers 中英文版共用同一族技能目录（中文版是英文版的超集）。
         * 英文版卸载按并集删除，覆盖中文版专属目录，避免切换语言后残留；
         * 中文版走官方 --global --uninstall（按其上游清单清理）。清单对应上游
         * 安装器内容，上游增删技能时需同步更新。
         */
        private val SUPERPOWERS_DIRS =
            listOf(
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
                "writing-skills",
            )

        /** brooks-lint 的技能目录，其中 _shared 只被 brooks 系列引用。 */
        private val BROOKS_DIRS =
            listOf(
                "_shared",
                "brooks-audit",
                "brooks-debt",
                "brooks-health",
                "brooks-review",
                "brooks-sweep",
                "brooks-test",
                "brooks-verify",
            )

        private const val HYPERFRAMES = "hyperframes"

        /** 合规审查技能包 id；中文从 Gitee 仓库下载，英文从 GitHub 仓库下载。 */
        const val COMPLIANCE_REVIEW_ID = "compliance-review"

        private const val COMPLIANCE_REVIEW_SKILL_PATH = ".agents/skills/$COMPLIANCE_REVIEW_ID/SKILL.md"
        private const val COMPLIANCE_REVIEW_GITEE_URL = "https://gitee.com/li_yu_jiang/PocketEnv/raw/main/$COMPLIANCE_REVIEW_SKILL_PATH"
        private const val COMPLIANCE_REVIEW_GITHUB_URL = "https://raw.githubusercontent.com/liyujiang-gzu/PocketEnv/main/$COMPLIANCE_REVIEW_SKILL_PATH"

        private val SUPERPOWERS = Pack("superpowers", "brainstorming", SUPERPOWERS_DIRS, workflow = true)
        private val SUPERPOWERS_ZH = Pack("superpowers_zh", "brainstorming", SUPERPOWERS_DIRS, workflow = true)
        private val HYPERFRAMES_PACK = Pack(HYPERFRAMES, HYPERFRAMES, emptyList(), workflow = true, npmPackage = HYPERFRAMES)
        private val BROOKS = Pack("brooks", "brooks-review", BROOKS_DIRS)
        private val IMPECCABLE = Pack("impeccable", "impeccable", listOf("impeccable"))
        private val JSCPD = Pack("jscpd", "jscpd", listOf("jscpd"))
        private val GRILLING = Pack("grilling", "grilling", listOf("grilling"))
        private val COMPLIANCE_REVIEW = Pack(COMPLIANCE_REVIEW_ID, COMPLIANCE_REVIEW_ID, listOf(COMPLIANCE_REVIEW_ID))

        private val ALL =
            listOf(
                SUPERPOWERS,
                SUPERPOWERS_ZH,
                HYPERFRAMES_PACK,
                BROOKS,
                IMPECCABLE,
                JSCPD,
                GRILLING,
                COMPLIANCE_REVIEW,
            )

        /** 英文环境用原版 superpowers，中文环境用 superpowers-zh；HyperFrames 等其余项语言无关。 */
        @JvmStatic
        fun forLocale(language: String?): List<Pack> {
            val zh = language != null && language.startsWith("zh")
            return listOf(
                if (zh) SUPERPOWERS_ZH else SUPERPOWERS,
                HYPERFRAMES_PACK,
                BROOKS,
                IMPECCABLE,
                JSCPD,
                GRILLING,
                COMPLIANCE_REVIEW,
            )
        }

        /**
         * 确保 Node.js 可用：技能包安装/更新统一走 {@code npx}，但设置页直接调用 npx 不会像
         * {@code ubox-install npm} 那样自动补装 Node。这里先探测 npx，缺失时安装；安装失败则
         * 因 {@code &&} 短路，不再执行后面的 npx，避免报一堆看不懂的错。
         */
        private const val NODE_GUARD =
            "command -v npx >/dev/null 2>&1 || { echo '==> 未检测到 Node.js，先安装'; ubox-install node; }"

        /**
         * 安装命令：技能包走 npx，执行前确保 Node.js 已安装；全局 npm 工具复用
         * {@code ubox-install npm}（自动补齐 Node.js 并统一日志/源设置）；合规审查按语言
         * 从 Gitee（中文）/ GitHub（英文）仓库下载 SKILL.md 到通用目录。
         */
        @JvmStatic
        fun installCommand(
            id: String,
            language: String? = null,
        ): String =
            when {
                id == HYPERFRAMES -> npmInstallCommand(HYPERFRAMES, HYPERFRAMES)
                id == COMPLIANCE_REVIEW_ID -> complianceDownloadCommand(language)
                else -> NODE_GUARD + " && " + npxCommand(id)
            }

        /** 下载最新 SKILL.md 覆盖到通用技能目录；安装与更新共用。 */
        private fun complianceDownloadCommand(language: String?): String {
            val url = if (language != null && language.startsWith("zh")) COMPLIANCE_REVIEW_GITEE_URL else COMPLIANCE_REVIEW_GITHUB_URL
            val dir = "\$HOME/.agents/skills/$COMPLIANCE_REVIEW_ID"
            return "echo '==> 即将开始安装 $COMPLIANCE_REVIEW_ID' && mkdir -p \"$dir\" && curl -fsSL " +
                url + " -o \"$dir/SKILL.md\" && echo '==> $COMPLIANCE_REVIEW_ID 安装完成'"
        }

        private fun npxCommand(id: String): String =
            when (id) {
                "superpowers" ->
                    // 原版 superpowers 无单行 npx 安装器，走 skills CLI 装整套技能到通用目录
                    "npx --yes --loglevel info skills add obra/superpowers --skill '*' --global --agent codex --yes"
                "superpowers_zh" ->
                    // Codex 的全局目录就是 ~/.agents/skills（与其它开放 agent 共用）
                    "npx --yes --loglevel info superpowers-zh --global --tool codex"
                "brooks" -> "npx --yes --loglevel info brooks-lint install agents"
                "impeccable" -> "npx --yes --loglevel info impeccable install --yes --providers=codex --scope=global"
                "jscpd" -> "npx --yes --loglevel info skills add kucherenko/jscpd --skill jscpd --global --agent codex --yes"
                "grilling" -> "npx --yes --loglevel info skills add https://github.com/mattpocock/skills --skill grilling --global --agent codex --yes"
                else -> throw IllegalArgumentException("未知技能包: " + id)
            }

        /**
         * 更新命令：按各安装器的真实能力生成，统一用完整长参数，执行前确保 Node.js 已安装。
         *
         * <p>superpowers / jscpd / grilling 走 skills CLI 的 {@code update --global --yes}；
         * superpowers-zh / brooks 的安装器无 update 子命令，官方口径是重跑安装即更新；
         * impeccable 走官方当前推荐的 {@code update}；HyperFrames 复用全局 npm 安装以升级到最新版；
         * 合规审查重新下载最新 SKILL.md；{@code skills update} 是仍受支持的旧命名空间。
         */
        @JvmStatic
        fun updateCommand(
            id: String,
            language: String? = null,
        ): String =
            when {
                id == HYPERFRAMES -> installCommand(id)
                id == COMPLIANCE_REVIEW_ID -> complianceDownloadCommand(language)
                else ->
                    NODE_GUARD + " && " +
                        when (id) {
                            "superpowers", "jscpd", "grilling" -> "npx --yes --loglevel info skills update --global --yes"
                            "superpowers_zh", "brooks" -> npxCommand(id)
                            "impeccable" -> "npx --yes --loglevel info impeccable update"
                            else -> throw IllegalArgumentException("未知技能包: " + id)
                        }
            }

        /**
         * 卸载命令：优先用安装器自带的卸载能力，否则删除该技能包（同族变体取并集）
         * 在通用目录下的技能目录。
         *
         * <p>superpowers-zh 自带 {@code --global --uninstall}（按其技能清单清理全局目录，
         * 与本应用的 {@code --global --tool codex} 安装方式匹配）；HyperFrames 复用
         * {@code ubox-install npm-remove}；brooks / impeccable 未提供卸载命令，统一走 rm
         * 既不依赖 Node，也能覆盖全部安装器。
         */
        @JvmStatic
        fun uninstallCommand(id: String): String {
            if (id == "superpowers_zh") {
                return "npx --yes --loglevel info superpowers-zh --global --uninstall"
            }
            if (id == HYPERFRAMES) {
                return npmRemoveCommand(listOf(HYPERFRAMES), HYPERFRAMES)
            }
            val command = StringBuilder("rm -rf")
            for (dir in pack(id).dirs()) {
                command.append(" \"\$HOME/.agents/skills/").append(dir).append("\"")
            }
            return command.toString()
        }

        private fun pack(id: String): Pack {
            for (pack in ALL) {
                if (pack.id() == id) return pack
            }
            throw IllegalArgumentException("未知技能包: " + id)
        }

        /** 安装检测脚本：每行输出 {@code skill_<id>=1/0}，供设置页状态解析。 */
        @JvmStatic
        fun statusScript(): String {
            val script = StringBuilder()
            for (pack in ALL) {
                val id = pack.id()
                val npmPackage = pack.npmPackage()
                if (npmPackage != null) {
                    script
                        .append("command -v ")
                        .append(npmPackage)
                        .append(" >/dev/null 2>&1 && echo ")
                        .append(StatusKeys.SKILL_PREFIX)
                        .append(id)
                        .append("=1 || echo ")
                        .append(StatusKeys.SKILL_PREFIX)
                        .append(id)
                        .append("=0\n")
                    continue
                }
                val dir = "\$HOME/.agents/skills/" + pack.marker()
                script
                    .append("[ -d \"")
                    .append(dir)
                    .append("\" ] && echo ")
                    .append(StatusKeys.SKILL_PREFIX)
                    .append(id)
                    .append("=1 || echo ")
                    .append(StatusKeys.SKILL_PREFIX)
                    .append(id)
                    .append("=0\n")
            }
            return script.toString()
        }
    }
}
