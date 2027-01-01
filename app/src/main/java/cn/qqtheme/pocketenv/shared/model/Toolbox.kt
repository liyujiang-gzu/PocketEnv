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

import java.util.LinkedHashSet
import java.util.Locale

/**
 * 设置页「软件安装」目录：全部工具的声明与安装/卸载/检测命令生成。
 *
 * <p>纯数据 + 纯函数，无 Android 依赖，可单元测试。[SECTIONS] 是
 * 设置页「环境」标签的分区；AI Agent 与 MCP Server 单列为
 * [AGENT_OS_SECTION] / [AI_AGENT_SECTION] / [OTHER_AGENT_SECTION] / [MCP_SECTION]（设置页「智能」标签）。
 * 查找、状态检测等跨全部分区的逻辑走 ALL_SECTIONS。新增通用工具加到
 * [SECTIONS]；智能体按归属加到运行时/编程/其他三个分组（分区归属由 [AGENT_SECTIONS] 决定）；MCP 连接器加到
 * [MCP_SECTION]，并在 [Toolbox.mcpConfigureScript] 系列方法里维护注册命令。
 * [Tool] 的安装/卸载/清理/状态/启动命令生成见 ToolboxCommand.kt。
 */
class Toolbox private constructor() {
    enum class Kind {
        APT,
        NODE,
        PYTHON,
        NPM,
        UV,
        GO,

        /** `go install` 安装的 Go 模块（如 Garble）：依赖已装 Go，产物落到 GOBIN。 */
        GO_INSTALL,

        CURL,
        GRADLE,
        ANDROID_SDK,

        /** Android NDK 直装项：下载官方 arm64 宿主包并解到 `$ANDROID_HOME/ndk`。 */
        ANDROID_NDK,

        /** 应用内置的脚本连接器：无 npm 包，服务脚本随 rootfs 常驻，安装仅校验运行时与脚本存在。 */
        SCRIPT,

        /** 占位条目：安装能力尚未开放，点击安装只提示「开发中，敬请期待」。 */
        COMING_SOON,

        /** 凭据配置入口：无安装物，卡片只保留「配置」按钮（HTTPS 凭据按固定主机编辑）。 */
        CREDENTIALS,
    }

    /** packages：apt/npm 包名；check：NODE/NPM 用来判断是否已安装的命令名。 */
    class Tool(
        private val id: String,
        /** 标题的 string 资源 key，由 UI 层映射到资源 id。 */
        private val titleKey: String,
        /** 简介的 string 资源 key，由 UI 层映射到资源 id。 */
        private val summaryKey: String,
        private val kind: Kind,
        private val packages: Array<out String>,
        private val check: String?,
        private val userData: Array<String>?,
        /** 仅在该界面语言下展示（如 zh / en）；null 表示始终展示。 */
        private val language: String? = null,
    ) {
        fun id(): String = id

        /**
         * 该工具是否应在当前界面语言下展示；language 为 null 时不按语言过滤。
         *
         * <p>语言限定为 zh 的条目只在中文 locale 展示；语言限定为 en 的条目在任意非中文
         * locale 兜底展示（国际版作为默认），避免 de/ja 等系统语言下双版本都被隐藏——
         * 界面字符串已回落英文，但语言限定若是精确匹配就会漏掉这些 locale。
         */
        fun visibleForLanguage(language: String?): Boolean {
            val required = this.language ?: return true
            if (language == null) return true
            val locale = language.lowercase(Locale.ROOT)
            return if (required == "zh") locale.startsWith("zh") else !locale.startsWith("zh")
        }

        fun titleKey(): String = titleKey

        fun summaryKey(): String = summaryKey

        fun kind(): Kind = kind

        /** 该工具是否通过 npm 安装并因此依赖 Node.js。 */
        fun needsNode(): Boolean = kind == Kind.NPM

        fun packages(): Array<out String> = packages

        fun check(): String? = check

        fun userData(): Array<String>? = userData

        /** 安装前可选的下载源；空数组表示直接使用内置安装命令。 */
        fun sources(): Array<ToolSource> = ToolSource.forTool(kind, id)
    }

    class Section(
        /** 分区标题的 string 资源 key，由 UI 层映射到资源 id。 */
        private val titleKey: String,
        private vararg val tools: Tool,
    ) {
        fun titleKey(): String = titleKey

        fun tools(): Array<out Tool> = tools
    }

    /** 多版本工具分组：环境页把成员收进一张可折叠的分组卡，默认折叠；单成员分组用于预留给后续版本共存。 */
    class VersionGroup(
        /** 组标题的 string 资源 key，由 UI 层映射到资源 id。 */
        private val titleKey: String,
        private val toolIds: Array<out String>,
    ) {
        fun titleKey(): String = titleKey

        fun toolIds(): Array<out String> = toolIds
    }

    companion object {
        /** userData 里标记散文件（非目录）的前缀，purge 时用 rm -f 而非 rm -rf。 */
        internal const val FILE_MARKER = ":file:"

        /** Open Code Review 的 id：它是代码审查 CLI，不作为项目启动器或安装向导的智能体选项。 */
        private const val OPEN_CODE_REVIEW_ID = "open-code-review"

        /** 创作智能体：ainovel-cli（voocel，写长篇小说）。 */
        private const val AINOVEL_CLI_ID = "ainovel-cli"

        /**
         * 智能体基底分组：为编程智能体提供运行底座，不参与项目启动；Pi 支持作为 MCP 宿主。
         */
        private val AGENT_OS_TOOLS =
            arrayOf(
                npmData(
                    "dsh",
                    "tool_dsh_title",
                    "tool_dsh_summary",
                    "dsh",
                    arrayOf("\$HOME/.dsh"),
                    "@deepseek-ai/dsh",
                ),
                curlData(
                    "pi",
                    "tool_pi_title",
                    "tool_pi_summary",
                    "https://pi.dev/install.sh",
                    "pi",
                    arrayOf("\$HOME/.pi"),
                ),
            )

        /** 编程智能体分组：可启动项目，也可作为 MCP 连接器注册宿主。 */
        private val CODING_AGENT_TOOLS =
            arrayOf(
                curlData(
                    "opencode",
                    "tool_opencode_title",
                    "tool_opencode_summary",
                    "https://opencode.ai/v2/install",
                    "opencode",
                    arrayOf(
                        "\$HOME/.config/opencode",
                        "\$HOME/.local/share/opencode",
                        "\$HOME/.cache/opencode",
                        "\$HOME/.local/state/opencode",
                    ),
                ),
                npmData(
                    "claude",
                    "tool_claude_title",
                    "tool_claude_summary",
                    "claude",
                    arrayOf("\$HOME/.claude", FILE_MARKER + "\$HOME/.claude.json"),
                    "@anthropic-ai/claude-code",
                ),
                npmData(
                    "codex",
                    "tool_codex_title",
                    "tool_codex_summary",
                    "codex",
                    arrayOf("\$HOME/.codex"),
                    "@openai/codex",
                ),
                curlData(
                    "antigravity",
                    "tool_antigravity_title",
                    "tool_antigravity_summary",
                    "https://antigravity.google/cli/install.sh",
                    // 用户数据两处：安装 staging 在 ~/.cache/antigravity；运行时（登录后）在
                    // ~/.gemini/antigravity-cli（含 brain，硬编码在二进制里）。注意 ~/.gemini 可能被
                    // 其他 Google 工具共用，只能精确删 antigravity-cli 子目录，不可整删 ~/.gemini。
                    "agy",
                    arrayOf("\$HOME/.cache/antigravity", "\$HOME/.gemini/antigravity-cli"),
                ),
                npmData(
                    "copilot",
                    "tool_copilot_title",
                    "tool_copilot_summary",
                    "copilot",
                    arrayOf("\$HOME/.copilot", "\$HOME/.cache/copilot"),
                    "@github/copilot",
                ),
                npmData(
                    "kilo",
                    "tool_kilo_title",
                    "tool_kilo_summary",
                    "kilo",
                    arrayOf(
                        "\$HOME/.config/kilo",
                        "\$HOME/.local/share/kilo",
                        "\$HOME/.cache/kilo",
                        "\$HOME/.local/state/kilo",
                    ),
                    "@kilocode/cli",
                ),
                curlData(
                    "kiro",
                    "tool_kiro_title",
                    "tool_kiro_summary",
                    "https://cli.kiro.dev/install",
                    "kiro-cli",
                    arrayOf("\$HOME/.kiro"),
                ),
                curlData(
                    "grok",
                    "tool_grok_title",
                    "tool_grok_summary",
                    "https://x.ai/cli/install.sh",
                    "grok",
                    arrayOf("\$HOME/.grok"),
                ),
                npmData(
                    "codebuddy",
                    "tool_codebuddy_title",
                    "tool_codebuddy_summary",
                    "codebuddy",
                    arrayOf("\$HOME/.codebuddy", "\$HOME/.workbuddy"),
                    "@tencent-ai/codebuddy-code",
                ),
                curlData(
                    "qodercn",
                    "tool_qodercn_title",
                    "tool_qodercn_summary",
                    "https://static.qoder.com.cn/qoder-cli-cn/install.sh",
                    "qoderclicn",
                    // ~/.qodersec 为 qodersec 插件固定目录，中英文版共用
                    arrayOf("\$HOME/.qoder-cn", "\$HOME/.qodersec"),
                    language = "zh",
                ),
                curlData(
                    "qodercli",
                    "tool_qodercli_title",
                    "tool_qodercli_summary",
                    "https://qoder.com/install",
                    "qodercli",
                    // ~/.qodersec 是 qodersec 安全扫描插件的固定目录（env 不可改），双版本共用
                    arrayOf("\$HOME/.qoder", "\$HOME/.qodersec"),
                    language = "en",
                ),
                curlData(
                    "trae",
                    "tool_trae_title",
                    "tool_trae_summary",
                    "https://trae.cn/trae-cli/install.sh",
                    "traecli",
                    arrayOf("\$HOME/.trae"),
                ),
                curlData(
                    "qwen",
                    "tool_qwen_title",
                    "tool_qwen_summary",
                    "https://qwen-code.oss-accelerate.aliyuncs.com/install.sh",
                    "qwen",
                    arrayOf("\$HOME/.qwen"),
                ),
                curlData(
                    "mimo",
                    "tool_mimo_title",
                    "tool_mimo_summary",
                    "https://mimo.xiaomi.com/install",
                    "mimo",
                    // 与 opencode/kilo 同属 opencode 系：配置/数据/缓存/状态四个 XDG 目录
                    arrayOf(
                        "\$HOME/.config/mimocode",
                        "\$HOME/.local/share/mimocode",
                        "\$HOME/.cache/mimocode",
                        "\$HOME/.local/state/mimocode",
                    ),
                ),
                curlData(
                    "codewhale",
                    "tool_codewhale_title",
                    "tool_codewhale_summary",
                    "https://codewhale.net/install.sh",
                    "codewhale",
                    arrayOf("\$HOME/.codewhale"),
                ),
            )

        /** 业务智能体分组：代码审查、长篇小说创作等非编程启动器 CLI。 */
        private val OTHER_AGENT_TOOLS =
            arrayOf(
                curlData(
                    OPEN_CODE_REVIEW_ID,
                    "tool_open_code_review_title",
                    "tool_open_code_review_summary",
                    "https://open-codereview.ai/install.sh",
                    "ocr",
                    arrayOf("\$HOME/.ocr"),
                ),
                curlData(
                    AINOVEL_CLI_ID,
                    "tool_ainovel_title",
                    "tool_ainovel_summary",
                    "https://raw.githubusercontent.com/voocel/ainovel-cli/main/scripts/install.sh",
                    "ainovel-cli",
                    arrayOf("\$HOME/.ainovel"),
                ),
            )

        /** 智能体基底分区：置于编程智能体之前。 */
        @JvmField
        val AGENT_OS_SECTION = Section("settings_section_agent_os", *AGENT_OS_TOOLS)

        /** 编程智能体分区（独立持有，设置页「智能」标签页据此渲染，不与 [SECTIONS] 混排）。 */
        @JvmField
        val AI_AGENT_SECTION = Section("settings_section_ai_agents", *CODING_AGENT_TOOLS)

        /** 业务智能体分区：与编程智能体分区互斥。 */
        @JvmField
        val OTHER_AGENT_SECTION = Section("settings_section_other_agents", *OTHER_AGENT_TOOLS)

        /** 智能页智能体分区的渲染顺序：智能体基底、编程智能体、业务智能体。 */
        @JvmField
        val AGENT_SECTIONS = arrayOf(AGENT_OS_SECTION, AI_AGENT_SECTION, OTHER_AGENT_SECTION)

        /** 全部智能体（运行时 + 编程智能体 + 业务智能体）：状态检测与安装计数用全集。 */
        @JvmStatic
        fun aiAgents(language: String? = null): List<Tool> =
            (AGENT_OS_TOOLS + CODING_AGENT_TOOLS + OTHER_AGENT_TOOLS)
                .filter { it.visibleForLanguage(language) }

        /**
         * 可作为项目启动器的编程智能体：只取编程智能体分组，
         * 排除智能体基底与业务智能体，供项目菜单与安装向导使用。
         */
        @JvmStatic
        fun projectAgents(language: String? = null): List<Tool> = CODING_AGENT_TOOLS.filter { it.visibleForLanguage(language) }

        /**
         * MCP 连接器分区（设置页「智能」标签），独立于 AI Agent。
         *
         * <p>安装只装本体，不自动注册；注册在用户点击「配置」并勾选智能体后执行。
         * 新增连接器需在此追加一项，并在 Toolbox / SettingsController 中提供对应的注册流程。
         *
         * <p>连接器本体有 npm 包（ai-search-mcp、sculta-3d、ffmpeg-skill）、应用内置脚本（gen-image）与复用
         * 环境页工具（playwright-mcp 复用 Playwright >=1.62 主包自带的 `playwright mcp`）三类：
         * gen-image 随 rootfs 安装时写入 `/usr/local/lib/ubox/`，安装步骤只校验 Node 与脚本存在。
         */
        @JvmField
        val MCP_SECTION =
            Section(
                "settings_section_mcp",
                script("gen-image", "tool_gen_image_title", "tool_gen_image_summary"),
                npmData(
                    "ai-search-mcp",
                    "tool_ai_search_mcp_title",
                    "tool_ai_search_mcp_summary",
                    "ai-search-mcp",
                    null,
                    "ai-search-mcp",
                ),
                script("playwright-mcp", "tool_playwright_mcp_title", "tool_playwright_mcp_summary"),
                npmData(
                    "ffmpeg-skill",
                    "tool_ffmpeg_skill_title",
                    "tool_ffmpeg_skill_summary",
                    "ffmpeg-skill",
                    null,
                    "ffmpeg-skill",
                ),
                npmData(
                    "sculta-3d",
                    "tool_sculta_3d_title",
                    "tool_sculta_3d_summary",
                    "sculta-3d-mcp",
                    null,
                    "sculta-3d",
                ),
            )

        /** 可作为 MCP 宿主的智能体 id（含编程智能体与智能体基底中的 Pi），顺序即设置页勾选列表的顺序。 */
        @JvmField
        val MCP_AGENT_IDS: List<String> =
            listOf("opencode", "claude", "codex", "antigravity", "copilot", "pi", "kilo", "kiro", "grok", "codebuddy", "qodercn", "qodercli", "qwen", "mimo", "codewhale")

        /** MCP 宿主智能体清单（与 [MCP_AGENT_IDS] 同源，供连接器勾选列表使用）。 */
        @JvmStatic
        fun mcpAgents(language: String? = null): List<Tool> = MCP_AGENT_IDS.mapNotNull { find(it) }.filter { it.visibleForLanguage(language) }

        /** 支持 ACP（Agent Client Protocol）的智能体 id，顺序即派活页智能体选择列表的顺序。
         * 派生自 [TOOL_COMMAND_SPECS] 中声明了 [acp] 命令的智能体，避免重复维护。 */
        @JvmField
        val ACP_AGENT_IDS: List<String> =
            TOOL_COMMAND_SPECS.entries
                .filter { it.value.acp != null }
                .map { it.key }
                .toList()

        /** ACP 智能体清单（与 [ACP_AGENT_IDS] 同源，供派活页选择）。 */
        @JvmStatic
        fun acpAgents(language: String? = null): List<Tool> = ACP_AGENT_IDS.mapNotNull { find(it) }.filter { it.visibleForLanguage(language) }

        /** 工具是否属于 MCP 连接器分区。 */
        @JvmStatic
        fun isConnector(id: String): Boolean {
            for (tool in MCP_SECTION.tools()) if (tool.id() == id) return true
            return false
        }

        /** MCP 连接器注册脚本生成，实现见 [ToolboxMcp]。 */
        @JvmStatic
        fun connectorConfigScript(
            connectorId: String,
            selected: Set<String>,
            env: List<String> = emptyList(),
            prepare: String = "",
            browser: String? = null,
            device: String? = null,
        ): String? = ToolboxMcp.connectorConfigScript(connectorId, selected, env, prepare, browser, device)

        @JvmStatic
        fun mcpConfigureScript(
            name: String,
            command: String,
            selected: Set<String>?,
        ): String = ToolboxMcp.mcpConfigureScript(name, command, selected)

        /** Gen Image 启动器路径（rootfs 内绝对路径）：guest 脚本写入位置与宿主侧自愈共用这一份。 */
        @JvmStatic
        fun genImageLauncherPath(): String = ToolboxMcp.GEN_IMAGE_LAUNCHER

        /** Gen Image 启动器脚本生成（只写启动器，不注册智能体），实现见 [ToolboxMcp]。 */
        @JvmStatic
        fun genImageLauncherScript(config: GenImageConfig): String = ToolboxMcp.genImageLauncherScript(config)

        @JvmStatic
        fun genImageConfigureScript(
            config: GenImageConfig,
            selected: Set<String>?,
        ): String = ToolboxMcp.genImageConfigureScript(config, selected)

        @JvmStatic
        fun mcpRemoveScript(name: String): String = ToolboxMcp.mcpRemoveScript(name)

        /** 连接器注册检测脚本：输出各已安装智能体的 `<id>=1/0`（MCP 配置是否含该连接器）。 */
        fun mcpDetectScript(connectorId: String): String? = ToolboxMcp.mcpDetectScript(connectorId)

        /** 状态检测与解析，实现见 [ToolboxStatus]。 */
        @JvmStatic
        fun statusScript(): String = ToolboxStatus.statusScript()

        @JvmStatic
        fun parseInstalled(output: String): Map<String, Boolean> = ToolboxStatus.parseInstalled(output)

        /** 数据库账号脚本生成，实现见 [ToolboxDb]。 */
        @JvmStatic
        fun dbUserScript(
            toolId: String,
            user: String,
            password: String,
        ): String = ToolboxDb.dbUserScript(toolId, user, password)

        /** Git 工具的 id：需要直接定位该工具的调用方统一引用它，避免在多个模块重复字面量。 */
        const val GIT_ID = "git"

        /** FFmpeg 安装命令：连接器安装与配置弹窗的下载图标共用。 */
        internal const val FFMPEG_INSTALL_COMMAND = "ubox-install apt ffmpeg"

        /** Gradle 解压目录：安装脚本落到这里并软链到 /usr/local/bin/gradle，检测方统一引用。 */
        const val GRADLE_HOME = "/usr/local/gradle"

        /** Gradle 工具的 id：预检与安装状态检测共用同一键，避免字面量漂移。 */
        const val GRADLE_ID = "gradle9"

        /** 按 id 查找工具（跨全部分区，含 AI Agent），未找到返回 null。 */
        @JvmStatic
        fun find(id: String): Tool? {
            for (section in ALL_SECTIONS) {
                for (tool in section.tools()) {
                    if (tool.id() == id) return tool
                }
            }
            return null
        }

        /** 按 id 查找工具，缺失即抛出带 id 的异常：调用方需要「一定存在」的工具时用它，替代 `find(id)!!`。 */
        @JvmStatic
        fun require(id: String): Tool = find(id) ?: throw IllegalStateException("未找到工具：$id")

        /** 首装初始化默认安装的工具分组：常用命令、网络命令、Git。 */
        private val ONBOARDING_TOOL_IDS = arrayOf("net", "cli", GIT_ID)

        /**
         * 首装初始化安装命令：把常用工具合并成一次 apt 安装。
         *
         * <p>复用 [SECTIONS] 里的包名，避免这里再抄一份清单；合并安装还能省掉
         * 逐组执行时重复的 `apt-get update`，并按首次出现顺序去重（如
         * ca-certificates 同时出现在网络工具和 Git 分组）。
         */
        @JvmStatic
        fun onboardingInstallCommand(): String {
            val packages = LinkedHashSet<String>()
            for (id in ONBOARDING_TOOL_IDS) {
                val tool = find(id) ?: throw IllegalStateException("缺少初始化工具分组: " + id)
                packages.addAll(tool.packages().asIterable())
            }
            val list = packages.joinToString(" ")
            // 逐个包探测：已安装的不再交给 apt，避免首次安装时重复升级/下载；
            // 全部就绪直接跳过，只有缺失的包才触发一次 apt-get update + install。
            return "missing=\"\"\n" +
                "for p in " + list + "; do\n" +
                "  if dpkg-query -W -f='\${db:Status-Status}' \"\$p\" 2>/dev/null | grep -q '^installed\$'; then\n" +
                "    echo \"\$p 已安装，跳过\"\n" +
                "  else\n" +
                "    missing=\"\$missing \$p\"\n" +
                "  fi\n" +
                "done\n" +
                "[ -z \"\$missing\" ] && { echo '所需命令已全部安装'; exit 0; }\n" +
                "ubox-install apt \$missing"
        }

        private fun apt(
            id: String,
            titleKey: String,
            summaryKey: String,
            vararg packages: String,
        ): Tool = Tool(id, titleKey, summaryKey, Kind.APT, packages, null, null)

        /** apt 包但卸载时可能需连带清理用户数据（如 Maven 的 ~/.m2）。 */
        private fun aptData(
            id: String,
            titleKey: String,
            summaryKey: String,
            userData: Array<String>,
            vararg packages: String,
        ): Tool = Tool(id, titleKey, summaryKey, Kind.APT, packages.copyOf(), null, userData)

        private fun npm(
            id: String,
            titleKey: String,
            summaryKey: String,
            bin: String,
            pkg: String,
        ): Tool = npmData(id, titleKey, summaryKey, bin, null, pkg)

        /** npm 包且卸载时可连带清理用户数据（AI agent 的配置/会话目录）。 */
        private fun npmData(
            id: String,
            titleKey: String,
            summaryKey: String,
            bin: String,
            userData: Array<String>?,
            pkg: String,
        ): Tool = Tool(id, titleKey, summaryKey, Kind.NPM, arrayOf(pkg), bin, userData)

        /** 应用内置生成的脚本连接器（无 npm 包，安装时仅校验运行时与脚本存在）。 */
        private fun script(
            id: String,
            titleKey: String,
            summaryKey: String,
        ): Tool = Tool(id, titleKey, summaryKey, Kind.SCRIPT, emptyArray(), null, null)

        private fun go(): Tool =
            Tool(
                "golang",
                "tool_golang_title",
                "tool_golang_summary",
                Kind.GO,
                emptyArray(),
                "go",
                arrayOf("\$HOME/go", "\$HOME/.cache/go-build", "\$HOME/.config/go"),
            )

        /** go install 安装的 Go 模块（packages[0] = 模块路径，check = 装完的命令名）。 */
        private fun goInstall(
            id: String,
            titleKey: String,
            summaryKey: String,
            module: String,
            bin: String,
        ): Tool = Tool(id, titleKey, summaryKey, Kind.GO_INSTALL, arrayOf(module), bin, null)

        private fun gradle(): Tool =
            Tool(
                GRADLE_ID,
                "tool_gradle9_title",
                "tool_gradle9_summary",
                Kind.GRADLE,
                emptyArray(),
                "gradle",
                arrayOf("\$HOME/.gradle"),
            )

        /** Android SDK 直装项：36 / 37 各自独立，[id] 决定 guest 侧安装的版本（见 ToolboxCommand）。 */
        private fun androidSdk(
            id: String,
            titleKey: String,
            summaryKey: String,
        ): Tool =
            Tool(
                id,
                titleKey,
                summaryKey,
                Kind.ANDROID_SDK,
                emptyArray(),
                null,
                arrayOf("\$HOME/.android"),
            )

        /** Android NDK 直装项：官方 r31 beta1 起提供 linux-arm64 宿主包，版本由 guest 脚本固定。 */
        private fun androidNdk(): Tool =
            Tool(
                "androidndk",
                "tool_androidndk_title",
                "tool_androidndk_summary",
                Kind.ANDROID_NDK,
                emptyArray(),
                null,
                null,
            )

        /** curl 官方脚本安装（packages[0] = 安装脚本 URL），check = 装完的命令名。 */
        private fun curl(): Tool =
            curlData(
                "rust",
                "tool_rust_title",
                "tool_rust_summary",
                "https://rsproxy.cn/rustup-init.sh",
                "cargo",
                null,
            )

        /** curl 脚本安装且卸载时可连带清理用户数据（AI agent 的配置/会话目录）。 */
        private fun curlData(
            id: String,
            titleKey: String,
            summaryKey: String,
            url: String,
            bin: String,
            userData: Array<String>?,
            language: String? = null,
        ): Tool = Tool(id, titleKey, summaryKey, Kind.CURL, arrayOf(url), bin, userData, language)

        /** 常用工具分区 key：常用命令、网络命令与 Git 配置卡。 */
        internal const val SECTION_COMMON_KEY = "section_common"

        /** 语言运行时分区 key。 */
        internal const val SECTION_LANGUAGE_KEY = "section_language"

        /** 构建与包管理分区 key。 */
        internal const val SECTION_BUILD_KEY = "section_build"

        /** 客户端开发分区 key：Android SDK/NDK、MinGW 与 Flutter。 */
        internal const val SECTION_CLIENT_KEY = "section_client"

        /** 数据库分区 key。 */
        internal const val SECTION_DB_KEY = "section_db"

        /** 部署与运维分区 key：DNS/证书与自动化部署、CI 运行器等。 */
        internal const val SECTION_DEPLOY_KEY = "section_deploy"

        /** 版本控制分区 key：Git 客户端与自托管 Git 服务。 */
        internal const val SECTION_VCS_KEY = "section_vcs"

        @JvmField
        val SECTIONS =
            arrayOf(
                Section(
                    SECTION_COMMON_KEY,
                    apt("sys", "tool_sys_title", "tool_sys_summary", "lsof", "htop", "procps", "strace", "tmux", "screen"),
                    apt("cli", "tool_cli_title", "tool_cli_summary", "less", "tree", "zip", "unzip", "xz-utils", "jq", "yq", "fzf", "ripgrep", "fd-find", "file"),
                    apt("net", "tool_net_title", "tool_net_summary", "curl", "wget", "ca-certificates", "dnsutils", "net-tools"),
                    apt("edit", "tool_edit_title", "tool_edit_summary", "vim", "neovim", "micro"),
                ),
                Section(
                    SECTION_VCS_KEY,
                    apt("git", "tool_git_title", "tool_git_summary", "git", "ca-certificates"),
                    // 凭据配置入口：HTTPS 凭据按固定主机编辑，无安装物
                    Tool("gitee", "tool_gitee_title", "tool_gitee_summary", Kind.CREDENTIALS, emptyArray(), null, null),
                    Tool("github", "tool_github_title", "tool_github_summary", Kind.CREDENTIALS, emptyArray(), null, null),
                    curlData(
                        "gitea",
                        "tool_gitea_title",
                        "tool_gitea_summary",
                        "https://dl.gitea.com/gitea/28.5.0/gitea-28.5.0-linux-arm64",
                        "gitea",
                        null,
                    ),
                    Tool("forgejo", "tool_forgejo_title", "tool_forgejo_summary", Kind.COMING_SOON, emptyArray(), null, null),
                ),
                Section(
                    SECTION_LANGUAGE_KEY,
                    Tool("node", "tool_node_title", "tool_node_summary", Kind.NODE, emptyArray(), "node", null),
                    Tool("node24", "tool_node24_title", "tool_node24_summary", Kind.NODE, emptyArray(), "node", null),
                    Tool("node26", "tool_node26_title", "tool_node26_summary", Kind.NODE, emptyArray(), "node", null),
                    Tool("python", "tool_python_title", "tool_python_summary", Kind.PYTHON, emptyArray(), "python3", null),
                    Tool("python313", "tool_python313_title", "tool_python313_summary", Kind.PYTHON, emptyArray(), "python3", null),
                    Tool("python314", "tool_python314_title", "tool_python314_summary", Kind.PYTHON, emptyArray(), "python3", null),
                    Tool("python315", "tool_python315_title", "tool_python315_summary", Kind.PYTHON, emptyArray(), "python3", null),
                    apt("build", "tool_build_title", "tool_build_summary", "gcc", "g++", "libc6-dev"),
                    apt("jdk17", "tool_jdk17_title", "tool_jdk17_summary", "openjdk-17-jdk"),
                    apt("jdk21", "tool_jdk21_title", "tool_jdk21_summary", "openjdk-21-jdk"),
                    apt(
                        "php",
                        "tool_php_title",
                        "tool_php_summary",
                        "php",
                        "php-cli",
                        "php-curl",
                        "php-mbstring",
                        "php-intl",
                        "php-zip",
                        "php-gd",
                        "php-xml",
                    ),
                    go(),
                    curl(),
                ),
                Section(
                    SECTION_BUILD_KEY,
                    Tool("uv", "tool_uv_title", "tool_uv_summary", Kind.UV, emptyArray(), "uv", null),
                    Tool("pnpm", "tool_pnpm_title", "tool_pnpm_summary", Kind.CURL, emptyArray(), "pnpm", null),
                    apt("make", "tool_make_title", "tool_make_summary", "make"),
                    Tool("aster", "tool_aster_title", "tool_aster_summary", Kind.CURL, emptyArray(), "aster", null),
                    aptData(
                        "composer",
                        "tool_composer_title",
                        "tool_composer_summary",
                        arrayOf("\$HOME/.composer", "\$HOME/.config/composer", "\$HOME/.cache/composer"),
                        "composer",
                    ),
                    aptData("maven3", "tool_maven3_title", "tool_maven3_summary", arrayOf("\$HOME/.m2"), "maven"),
                    gradle(),
                ),
                Section(
                    SECTION_CLIENT_KEY,
                    androidSdk("androidsdk", "tool_androidsdk_title", "tool_androidsdk_summary"),
                    androidSdk("androidsdk37", "tool_androidsdk37_title", "tool_androidsdk37_summary"),
                    androidNdk(),
                    Tool("mingw", "tool_mingw_title", "tool_mingw_summary", Kind.COMING_SOON, emptyArray(), null, null),
                    Tool("flutter", "tool_flutter_title", "tool_flutter_summary", Kind.COMING_SOON, emptyArray(), null, null),
                ),
                Section(
                    SECTION_DB_KEY,
                    // MySQL 5.7 官方仓库无 arm64 包，先占位；与 MySQL 8 同组折叠
                    Tool("mysql57", "tool_mysql57_title", "tool_mysql57_summary", Kind.COMING_SOON, emptyArray(), null, null),
                    aptData(
                        "mysql",
                        "tool_mysql_title",
                        "tool_mysql_summary",
                        arrayOf("/var/lib/mysql"),
                        "mysql-server-8.0",
                    ),
                    aptData(
                        "postgres",
                        "tool_postgres_title",
                        "tool_postgres_summary",
                        arrayOf("/var/lib/postgresql"),
                        "postgresql",
                    ),
                    aptData(
                        "redis",
                        "tool_redis_title",
                        "tool_redis_summary",
                        arrayOf("/var/lib/redis"),
                        "redis-server",
                    ),
                    Tool("neo4j", "tool_neo4j_title", "tool_neo4j_summary", Kind.COMING_SOON, emptyArray(), null, null),
                    Tool("mongodb", "tool_mongodb_title", "tool_mongodb_summary", Kind.COMING_SOON, emptyArray(), null, null),
                    Tool("rustfs", "tool_rustfs_title", "tool_rustfs_summary", Kind.COMING_SOON, emptyArray(), null, null),
                    Tool("opensearch", "tool_opensearch_title", "tool_opensearch_summary", Kind.COMING_SOON, emptyArray(), null, null),
                ),
                Section(
                    SECTION_DEPLOY_KEY,
                    apt("dnsmasq", "tool_dnsmasq_title", "tool_dnsmasq_summary", "dnsmasq"),
                    curlData(
                        "mkcert",
                        "tool_mkcert_title",
                        "tool_mkcert_summary",
                        "https://github.com/FiloSottile/mkcert/releases/download/v1.4.4/mkcert-v1.4.4-linux-arm64",
                        "mkcert",
                        null,
                    ),
                    Tool("pyinfra", "tool_pyinfra_title", "tool_pyinfra_summary", Kind.COMING_SOON, emptyArray(), null, null),
                    Tool("ansible", "tool_ansible_title", "tool_ansible_summary", Kind.COMING_SOON, emptyArray(), null, null),
                    Tool("woodpecker", "tool_woodpecker_title", "tool_woodpecker_summary", Kind.COMING_SOON, emptyArray(), null, null),
                    Tool("rehearse", "tool_rehearse_title", "tool_rehearse_summary", Kind.COMING_SOON, emptyArray(), null, null),
                    Tool("actrun", "tool_actrun_title", "tool_actrun_summary", Kind.COMING_SOON, emptyArray(), null, null),
                ),
            )

        /** 网络服务分区 key：环境页网络服务分区与工具目录共用，避免自定义服务行与工具分区漂移。 */
        internal const val SECTION_NETWORK_KEY = "section_network"

        /** 网络服务分区内的可安装工具：仅 nginx（HTTP 服务），SSH/FTP/frp 由设置页自定义服务行承载。 */
        @JvmField
        val NETWORK_SECTION =
            Section(
                SECTION_NETWORK_KEY,
                apt("nginx", "tool_nginx_title", "tool_nginx_summary", "nginx"),
            )

        /** 全部分区（含网络服务工具 / AI Agent / MCP Server）：查找、状态检测等跨全部分区的逻辑据此遍历。 */
        internal val ALL_SECTIONS =
            arrayOf(*SECTIONS, NETWORK_SECTION, AGENT_OS_SECTION, AI_AGENT_SECTION, OTHER_AGENT_SECTION, MCP_SECTION)

        /** 多版本工具分组：组内工具在环境页折叠为一张卡，成员须存在于 [SECTIONS]；单成员分组预留后续版本。 */
        @JvmField
        val VERSION_GROUPS =
            arrayOf(
                VersionGroup("group_openjdk", arrayOf("jdk17", "jdk21")),
                VersionGroup("group_android_sdk", arrayOf("androidsdk", "androidsdk37")),
                VersionGroup("group_android_ndk", arrayOf("androidndk")),
                VersionGroup("group_node", arrayOf("node", "node24", "node26")),
                VersionGroup("group_python", arrayOf("python", "python313", "python314", "python315")),
                VersionGroup("group_php", arrayOf("php")),
                VersionGroup("group_go", arrayOf("golang")),
                VersionGroup("group_mysql", arrayOf("mysql57", "mysql")),
            )

        /** 按工具 id 找所属版本分组；未分组返回 null。 */
        @JvmStatic
        fun groupOf(toolId: String): VersionGroup? {
            for (group in VERSION_GROUPS) {
                if (toolId in group.toolIds()) return group
            }
            return null
        }

        /** 状态检测脚本里 SSH 相关的固定行。 */
        @JvmField
        val SSH_STATUS_CHECKS =
            """
            [ -x /usr/sbin/sshd ] && echo sshd=1 || echo sshd=0
            echo ${StatusKeys.SSHKEYS}=$(grep -cE '^(ssh-|ecdsa-|sk-)' /root/.ssh/authorized_keys 2>/dev/null || echo 0)
            grep -qE '^root:[^!*:]' /etc/shadow 2>/dev/null && echo sshpw=1 || echo sshpw=0
            """.trimIndent()
    }
}
