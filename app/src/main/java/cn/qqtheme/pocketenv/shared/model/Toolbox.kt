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

import cn.qqtheme.pocketenv.shared.util.Shell
import java.util.LinkedHashSet

/**
 * 设置页「软件安装」目录：全部工具的声明与安装/卸载/检测命令生成。
 *
 * <p>纯数据 + 纯函数，无 Android 依赖，可单元测试。[SECTIONS] 是
 * 设置页「环境」标签的分区；AI Agent 与 MCP Server 单列为
 * [AI_AGENT_SECTION] / [MCP_SECTION]（设置页「智能」标签）。
 * 查找、状态检测等跨全部分区的逻辑走 ALL_SECTIONS。新增通用工具加到
 * [SECTIONS]；AI agent 加到 [AI_AGENT_TOOLS]；MCP 连接器加到
 * [MCP_SECTION]，并在 [Toolbox.mcpConfigureScript] 系列方法里维护注册命令。
 */
class Toolbox private constructor() {
    enum class Kind {
        APT,
        NODE,
        NPM,
        UV,
        GO,
        CURL,
        GRADLE,
        ANDROID_SDK,

        /** 应用内置的脚本连接器：无 npm 包，服务脚本随 rootfs 常驻，安装仅校验运行时与脚本存在。 */
        SCRIPT,
    }

    /** packages：apt/npm 包名；check：NODE/NPM 用来判断是否已安装的命令名。 */
    class Tool(
        private val id: String,
        private val title: String,
        private val summary: String,
        private val kind: Kind,
        private val packages: Array<out String>,
        private val check: String?,
        private val userData: Array<String>?,
    ) {
        fun id(): String = id

        fun title(): String = title

        fun summary(): String = summary

        fun kind(): Kind = kind

        fun packages(): Array<out String> = packages

        fun check(): String? = check

        fun userData(): Array<String>? = userData

        /** 安装前可选的下载源；空数组表示直接使用内置安装命令。 */
        fun sources(): Array<ToolSource> = ToolSource.forTool(kind, id)

        /**
         * 安装命令。[sourceUrl] 为用户选中的下载源（目录或完整文件地址），为空时
         * 使用脚本内置的国内源顺序；选中的源在 guest 侧优先尝试，失败自动回退。
         */
        fun installCommand(sourceUrl: String? = null): String {
            val source = if (sourceUrl.isNullOrBlank()) "" else " " + Shell.quote(sourceUrl.trim())
            return when (kind) {
                Kind.APT -> "ubox-install apt " + packages.joinToString(" ")
                Kind.NPM ->
                    // 兜底：个别 npm 包的 bin 可能没正确注册进 PATH（装完 command -v 找不到）。
                    // 这里在 npm 装完后补建软链（仅当命令缺失且包内二进制存在时），自带 bin
                    // 的包不会触发，不影响正常安装。
                    run {
                        val bin = check
                        val pkg = packages[0]
                        // 兜底软链路径用 npm 实际落地的包目录名。scoped 包会剥掉 scope（如
                        // @scope/foo 落地为 node_modules/foo），故取最后一个 / 之后的包名部分；
                        // 非 scoped 包该表达式原样返回包名
                        val pkgDir = pkg.substring(pkg.lastIndexOf('/') + 1)
                        "ubox-install npm " +
                            pkg +
                            " && command -v " +
                            bin +
                            " >/dev/null 2>&1 || { f=\$(npm root -g)" +
                            "/" +
                            pkgDir +
                            "/bin/" +
                            bin +
                            "; [ -x \"\$f\" ] && ln -sf \"\$f\" /usr/local/bin/" +
                            bin +
                            " && echo 已为 " +
                            bin +
                            " 创建命令链接" +
                            " || { echo 未找到 " +
                            bin +
                            " 二进制; false; }; }"
                    }
                Kind.UV -> "ubox-install uv" + source
                Kind.GO -> "ubox-install go" + source
                Kind.GRADLE -> "ubox-install gradle" + source
                Kind.ANDROID_SDK -> "ubox-install android-sdk" + source
                Kind.NODE -> "ubox-install node" + source
                Kind.SCRIPT ->
                    "command -v node >/dev/null 2>&1 || { echo '未找到 Node.js，请先在设置页「开发工具」安装 Node.js' >&2; exit 1; }\n" +
                        "[ -f /usr/local/lib/ubox/gen-image-mcp.cjs ] || { echo '未找到 Gen Image 服务脚本，请重装应用'; exit 1; }\n" +
                        "echo 已安装 Gen Image（应用内置服务脚本）"
                Kind.CURL ->
                    // rust 走 ubox-rust：优先使用所选源（默认 rsproxy），下载 rustup 脚本后
                    // 按固定 SHA-256 校验自定义地址，并切国内 dist 源加速工具链下载。
                    if (id == "rust") {
                        "ubox-rust" + source
                    } else {
                        "curl -fsSL " + packages[0] + " | bash"
                    }
                else -> throw IllegalStateException("未处理的安装类型: " + kind)
            }
        }

        fun removeCommand(): String =
            when (kind) {
                Kind.APT -> "ubox-install apt-remove " + packages.joinToString(" ")
                Kind.NPM ->
                    // npm uninstall -g 只清 npm 自己建的 bin 软链；install 阶段的兜底会在
                    // /usr/local/bin/<bin> 补建软链（仅当包没声明 bin 字段时触发），npm 不管它。
                    // 卸载时一并删掉，避免孤儿软链残留。
                    // codebuddy 另在 ~/.local/share/codebuddy 落运行时数据（属本体，非用户配置），
                    // 与 npm 包一并无条件删；用户配置 ~/.codebuddy、~/.workbuddy 交 userData 弹窗决定。
                    // 兜底软链用 ; 而非 &&：npm 卸载失败时也清掉，避免命令指向已删除的二进制
                    // （失败信息仍会打印在终端里）。
                    run {
                        var npmRemove =
                            "ubox-install npm-remove " +
                                packages.joinToString(" ") +
                                " ; rm -f /usr/local/bin/" +
                                check
                        if (id == "codebuddy") {
                            npmRemove += " ; rm -rf \"\$HOME/.local/share/codebuddy\""
                        }
                        if (id == "forma-3d") {
                            // 连接器卸载后撤销各智能体里的 MCP 注册，避免智能体拉起已删除的二进制。
                            npmRemove += " ; " + mcpRemoveScript("forma")
                        }
                        if (id == "gen-image") {
                            // 启动器是绝对路径且可能含 API Key，先于 npm 卸载删除；随后撤销各智能体的注册。
                            npmRemove =
                                "rm -f /usr/local/bin/gen-image-mcp-run ; " +
                                npmRemove +
                                " ; " +
                                mcpRemoveScript("gen-image")
                        }
                        npmRemove
                    }
                Kind.UV ->
                    // uv 直装版把 uv、uvx 都装进 /usr/local/bin；旧官方脚本版装到
                    // ~/.local/bin 并软链 uv，两个落点都要清，避免卸载后残留可执行文件。
                    "rm -f /usr/local/bin/uv /usr/local/bin/uvx" +
                        " \"\$HOME/.local/bin/uv\" \"\$HOME/.local/bin/uvx\"" +
                        " && echo 已卸载 uv"
                Kind.GO ->
                    "rm -rf /usr/local/go /usr/local/bin/go /usr/local/bin/gofmt" +
                        " && echo 已卸载 Go"
                Kind.GRADLE -> "rm -rf /usr/local/gradle /usr/local/bin/gradle" + " && echo 已卸载 Gradle"
                Kind.ANDROID_SDK -> "ubox-install android-sdk remove"
                Kind.CURL ->
                    when (id) {
                        "qwen" ->
                            // qwen 装到 ~/.local/bin/qwen + ~/.local/lib/qwen-code；PATH block 写进 .bashrc，
                            // 无 .bashrc 时兜底写 .bash_profile，两处都清。
                            // 注意：sed 一次传多个文件时，任一文件缺失会报「can't read」并非 0 退出，导致整条
                            // 卸载命令失败；故先用 [ -f ] 只对存在的文件执行，缺失即跳过，sed 真失败仍中断。
                            "rm -f \"\$HOME/.local/bin/qwen\" && rm -rf \"\$HOME/.local/lib/qwen-code\"" +
                                " && for f in \"\$HOME/.bashrc\" \"\$HOME/.bash_profile\"; do" +
                                " if [ -f \"\$f\" ]; then" +
                                " sed -i '/# Qwen Code PATH block begin/,/# Qwen Code PATH block end/d' \"\$f\";" +
                                " fi; done" +
                                " && echo 已卸载 QwenCode"
                        "antigravity" ->
                            // 官方脚本无卸载命令，本体只是 ~/.local/bin/agy 单个二进制（不改 shell 配置）；
                            // 用户数据 ~/.cache/antigravity（含安装 staging）交 userData 弹窗决定是否清理。
                            "rm -f \"\$HOME/.local/bin/agy\" && echo 已卸载 Antigravity CLI"
                        "opencode" ->
                            // 本体卸载：opencode 二进制与后台服务依赖在 ~/.opencode（含 bin），PATH 写进
                            // shell 配置的第一个存在文件（.bashrc/.bash_profile/.profile 等），格式为
                            // 「# opencode」注释 + 紧跟 export PATH 行。候选文件都清，精确匹配这两行避免误删。
                            // 用户数据 ~/.config/opencode 不在此删，交由卸载弹窗按 userData 决定是否清理。
                            // 同 qwen：先用 [ -f ] 过滤存在文件，避免 sed 因某个候选缺失而报错中断整条命令。
                            "rm -rf \"\$HOME/.opencode\"" +
                                " && for f in \"\$HOME/.bashrc\" \"\$HOME/.bash_profile\" \"\$HOME/.profile\"; do" +
                                " if [ -f \"\$f\" ]; then" +
                                " sed -i '/^# opencode\$/{N;/\\nexport PATH=.*\\/\\.opencode\\/bin:\\\$PATH\$/d}' \"\$f\";" +
                                " fi; done" +
                                " && echo 已卸载 OpenCode"
                        "rust" ->
                            // rustup 官方卸载命令优先（清 ~/.cargo、~/.rustup 及 .bashrc 的 PATH 行）；
                            // rustup 不存在或失败时手动兜底删两个目录 + 精确清 .bashrc 的「# Rust」PATH 两行
                            "if [ -x \"\$HOME/.cargo/bin/rustup\" ]; then \"\$HOME/.cargo/bin/rustup\" self uninstall -y; fi" +
                                " ; rm -rf \"\$HOME/.cargo\" \"\$HOME/.rustup\"" +
                                " && sed -i '/^# Rust\$/{N;/\\nexport PATH=/d}' \"\$HOME/.bashrc\"" +
                                " && echo 已卸载 Rust"
                        else ->
                            // 每种 curl 脚本安装的工具安装位置不同，必须显式给出卸载命令，
                            // 兜底抛错以免新工具误用别的工具的卸载逻辑
                            throw IllegalStateException("未处理的 curl 卸载工具: " + id)
                    }
                Kind.NODE ->
                    "rm -rf /usr/local/bin/node /usr/local/bin/npm /usr/local/bin/npx" +
                        " /usr/local/bin/corepack /usr/local/lib/node_modules/npm /usr/local/include/node" +
                        " && echo 已卸载 Node.js"
                Kind.SCRIPT ->
                    // 连接器服务脚本随 rootfs 常驻（每次会话刷新），卸载只清启动器、旧 npm 包残留与各智能体注册。
                    "rm -f /usr/local/bin/gen-image-mcp /usr/local/bin/gen-image-mcp-run" +
                        " ; ubox-install npm-remove gen-image-mcp" +
                        " ; " + mcpRemoveScript("gen-image")
                else -> throw IllegalStateException("未处理的卸载类型: " + kind)
            }

        /**
         * 生成清理用户编译/项目数据的命令（卸载弹窗选「不保留」时拼在 removeCommand 后执行）。
         * userData 里以「:file:」前缀标记的是散文件（如 Claude 的 ~/.claude.json），删除时
         * 用 rm -f 而非 rm -rf；其余按目录 rm -rf。返回 null 表示无用户数据可清理。
         */
        fun dataPurgeCommand(): String? {
            if (userData.isNullOrEmpty()) return null
            val dirs = StringBuilder()
            val files = StringBuilder()
            for (path in userData) {
                if (path.startsWith(FILE_MARKER)) {
                    files.append(" \"").append(path.substring(FILE_MARKER.length)).append("\"")
                } else {
                    dirs.append(" \"").append(path).append("\"")
                }
            }
            val sb = StringBuilder()
            if (dirs.isNotEmpty()) sb.append("rm -rf").append(dirs)
            if (files.isNotEmpty()) {
                if (sb.isNotEmpty()) sb.append(" && ")
                sb.append("rm -f").append(files)
            }
            sb.append(" && echo 已清理用户数据")
            return sb.toString()
        }

        fun statusCheck(): String {
            if (kind == Kind.APT) {
                return "n=\$(dpkg-query -W -f='\${db:Status-Status}\\n' " +
                    packages.joinToString(" ") +
                    " 2>/dev/null | grep -c '^installed\$'); [ \"\$n\" = " +
                    packages.size +
                    " ] && echo " +
                    id +
                    "=1 || echo " +
                    id +
                    "=0"
            }
            if (kind == Kind.UV) {
                // uv 官方脚本装到 ~/.local/bin（不在非交互 shell 的 PATH），补软链前
                // command -v uv 可能找不到，故再回退检查 ~/.local/bin/uv 是否存在。
                return "if command -v uv >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/uv\" ]; " +
                    "then echo " +
                    id +
                    "=1; else echo " +
                    id +
                    "=0; fi"
            }
            if (kind == Kind.GO) {
                // Go tarball 装到 /usr/local/go 并软链 go 到 /usr/local/bin。软链在 PATH 里，
                // command -v go 通常能命中；再回退检查 /usr/local/go/bin/go 兜底。
                return "if command -v go >/dev/null 2>&1 || [ -x /usr/local/go/bin/go ]; " +
                    "then echo " +
                    id +
                    "=1; else echo " +
                    id +
                    "=0; fi"
            }
            if (kind == Kind.GRADLE) {
                // Gradle 解压到 /usr/local/gradle 并软链 gradle 到 /usr/local/bin。软链在
                // PATH 里，command -v gradle 通常能命中；再回退检查实际目录兜底。
                return "if command -v gradle >/dev/null 2>&1 || [ -x /usr/local/gradle/bin/gradle ]; " +
                    "then echo " +
                    id +
                    "=1; else echo " +
                    id +
                    "=0; fi"
            }
            if (kind == Kind.ANDROID_SDK) {
                // SDK 装在 /opt/android-sdk，aapt2 等原生工具在 build-tools 目录里。
                // 直接查固定路径：非交互 shell 不一定加载 /etc/profile.d 的 PATH。
                return "if [ -x /opt/android-sdk/build-tools/36.0.0/aapt2 ]" +
                    " && [ -d /opt/android-sdk/platforms/android-36 ]; " +
                    "then echo " +
                    id +
                    "=1; else echo " +
                    id +
                    "=0; fi"
            }
            if (kind == Kind.SCRIPT) {
                // 脚本连接器随 rootfs 常驻，可用性取决于服务脚本与 Node 运行时是否都在。
                return "[ -f /usr/local/lib/ubox/gen-image-mcp.cjs ] && command -v node >/dev/null 2>&1" +
                    " && echo " +
                    id +
                    "=1 || echo " +
                    id +
                    "=0"
            }
            if (kind == Kind.CURL) {
                // curl 脚本装到各自目录并把该目录写进 .bashrc 的 PATH。非交互 shell 不一定
                // source .bashrc，故再回退检查实际二进制：opencode 在 ~/.opencode/bin，
                // qwen 在 ~/.local/bin，rust（cargo）在 ~/.cargo/bin。
                val curlBin =
                    if (id == "qwen" || id == "antigravity") {
                        "\$HOME/.local/bin"
                    } else if (id == "rust") {
                        "\$HOME/.cargo/bin"
                    } else {
                        "\$HOME/.opencode/bin"
                    }
                return "if command -v " +
                    check +
                    " >/dev/null 2>&1 || [ -x \"" +
                    curlBin +
                    "/" +
                    check +
                    "\" ]; " +
                    "then echo " +
                    id +
                    "=1; else echo " +
                    id +
                    "=0; fi"
            }
            return "command -v " + check + " >/dev/null 2>&1 && echo " + id + "=1 || echo " + id + "=0"
        }

        /**
         * 返回在项目目录里拉起该 agent 的可执行命令片段（调用方在前面拼 cd）。
         *
         * <p>curl 脚本安装的 agent 装在 shell 配置里的目录（opencode 在 ~/.opencode/bin、
         * qwen 在 ~/.local/bin），而项目页的会话经 `/bin/bash -lc` 启动——登录非交互
         * shell 不 source .bashrc，那些目录不在 PATH，裸命令名会 command not found，故用
         * 绝对路径。npm 全局装的 agent 已在 PATH，直接用命令名。未知 curl agent 抛错而非
         * 兜底成 opencode，避免静默拉起错误的程序。
         */
        fun launchCommand(): String? =
            if (kind == Kind.CURL) {
                when (id) {
                    "opencode" -> "\"\$HOME/.opencode/bin/opencode\""
                    "qwen" -> "\"\$HOME/.local/bin/qwen\""
                    "antigravity" -> "\"\$HOME/.local/bin/agy\""
                    else -> throw IllegalStateException("未处理的 curl agent: " + id)
                }
            } else {
                check
            }
    }

    class Section(
        private val title: String,
        private vararg val tools: Tool,
    ) {
        fun title(): String = title

        fun tools(): Array<out Tool> = tools
    }

    companion object {
        /** userData 里标记散文件（非目录）的前缀，purge 时用 rm -f 而非 rm -rf。 */
        private const val FILE_MARKER = ":file:"

        /**
         * AI Agent 分区的工具集，单独持有以便 [aiAgents] 按引用取用，
         * 避免用展示标题「AI Agent」作查找键（标题改动会静默失效）。须先于
         * [AI_AGENT_SECTION] 与 [SECTIONS] 初始化。
         */
        private val AI_AGENT_TOOLS =
            arrayOf(
                curlData(
                    "opencode",
                    "OpenCode",
                    "Anomaly · 官方脚本安装（含后台服务依赖）",
                    "https://opencode.ai/v2/install",
                    "opencode",
                    arrayOf("\$HOME/.config/opencode"),
                ),
                npmData(
                    "claude",
                    "Claude Code",
                    "Anthropic · npm @anthropic-ai/claude-code",
                    "claude",
                    arrayOf("\$HOME/.claude", FILE_MARKER + "\$HOME/.claude.json"),
                    "@anthropic-ai/claude-code",
                ),
                npmData(
                    "codex",
                    "Codex CLI",
                    "OpenAI · npm @openai/codex",
                    "codex",
                    arrayOf("\$HOME/.codex"),
                    "@openai/codex",
                ),
                npmData(
                    "gemini",
                    "Gemini CLI",
                    "Google · npm @google/gemini-cli",
                    "gemini",
                    arrayOf("\$HOME/.gemini"),
                    "@google/gemini-cli",
                ),
                curlData(
                    "antigravity",
                    "Antigravity CLI",
                    "Google · 官方脚本安装，个人版（接替 Gemini）",
                    "https://antigravity.google/cli/install.sh",
                    // 用户数据两处：安装 staging 在 ~/.cache/antigravity；运行时（登录后）在
                    // ~/.gemini/antigravity-cli（含 brain，硬编码在二进制里）。注意 ~/.gemini 可能被
                    // Gemini CLI 共用，只能精确删 antigravity-cli 子目录，不可整删 ~/.gemini。
                    "agy",
                    arrayOf("\$HOME/.cache/antigravity", "\$HOME/.gemini/antigravity-cli"),
                ),
                npmData(
                    "copilot",
                    "Copilot CLI",
                    "GitHub · npm @github/copilot",
                    "copilot",
                    arrayOf("\$HOME/.copilot"),
                    "@github/copilot",
                ),
                npmData(
                    "kilo",
                    "Kilo CLI",
                    "Anaconda · npm @kilocode/cli",
                    "kilo",
                    arrayOf("\$HOME/.config/kilo"),
                    "@kilocode/cli",
                ),
                npmData(
                    "codebuddy",
                    "CodeBuddy Code",
                    "Tencent · npm @tencent-ai/codebuddy-code",
                    "codebuddy",
                    arrayOf("\$HOME/.codebuddy", "\$HOME/.workbuddy"),
                    "@tencent-ai/codebuddy-code",
                ),
                curlData(
                    "qwen",
                    "QwenCode",
                    "Alibaba · 官方脚本安装（融合了 Qoder 运行底座）",
                    "https://qwen-code.oss-accelerate.aliyuncs.com/install.sh",
                    "qwen",
                    arrayOf("\$HOME/.qwen"),
                ),
            )

        /** AI Agent 分区（独立持有，设置页「智能」标签页据此渲染，不与 [SECTIONS] 混排）。 */
        @JvmField
        val AI_AGENT_SECTION = Section("AI Agent", *AI_AGENT_TOOLS)

        /** AI Agent 分区里的工具（项目启动页据此列出可用来打开项目的 agent）。 */
        @JvmStatic
        fun aiAgents(): List<Tool> = AI_AGENT_SECTION.tools().toList()

        /**
         * MCP 连接器分区（设置页「智能」标签），独立于 AI Agent。
         *
         * <p>安装只装本体，不自动注册；注册在用户点击「配置」并勾选智能体后执行。
         * 新增连接器需在此追加一项，并在 Toolbox / SettingsController 中提供对应的注册流程。
         *
         * <p>连接器本体有 npm 包（forma-3d）与应用内置脚本（gen-image）两类：后者随
         * rootfs 安装时写入 `/usr/local/lib/ubox/`，安装步骤只校验 Node 与脚本存在。
         */
        @JvmField
        val MCP_SECTION =
            Section(
                "MCP Server",
                script("gen-image", "Gen Image", "OpenAI 兼容生图 · 文生图/改图（可配置模型）"),
                npmData(
                    "forma-3d",
                    "Forma 3D",
                    "3D 模型制作 · 纯 Rust 无头建模引擎（eval/inspect/tx/export）",
                    "forma-3d-mcp",
                    null,
                    "forma-3d",
                ),
            )

        /** 可作为 MCP 宿主的智能体 id，顺序即设置页勾选列表的顺序。 */
        @JvmField
        val MCP_AGENT_IDS: List<String> =
            listOf("opencode", "claude", "codex", "gemini", "antigravity", "copilot", "kilo", "codebuddy", "qwen")

        /** 工具是否属于 MCP 连接器分区。 */
        @JvmStatic
        fun isConnector(id: String): Boolean {
            for (tool in MCP_SECTION.tools()) if (tool.id() == id) return true
            return false
        }

        /**
         * 生成连接器的注册脚本。连接器 id 与 MCP 注册名可能不同，映射集中在此，
         * 避免 Activity 另存一份。需要额外准备启动器的连接器（gen-image）返回 null。
         */
        @JvmStatic
        fun connectorConfigScript(
            connectorId: String,
            selected: Set<String>,
        ): String? {
            if (connectorId == "forma-3d") return mcpConfigureScript("forma", "forma-3d-mcp", selected)
            return null
        }

        /**
         * 按勾选结果配置连接器：勾选的智能体注册，未勾选的移除既有注册。
         *
         * <p>先移除后注册，避免同一次执行里清理掉刚注册的同名项（opencode/kilo
         * 走配置文件删除）。空选择表示只清理、不注册。
         */
        @JvmStatic
        fun mcpConfigureScript(
            name: String,
            command: String,
            selected: Set<String>?,
        ): String {
            val picked = if (selected == null) LinkedHashSet(MCP_AGENT_IDS) else selected
            val script = StringBuilder("found=0; fail=0\n")
            for (id in MCP_AGENT_IDS) if (!picked.contains(id)) script.append(mcpAgentRemoveScript(id, name)).append('\n')
            for (id in MCP_AGENT_IDS) if (picked.contains(id)) script.append(mcpAgentAddScript(id, name, command)).append('\n')
            if (picked.isNotEmpty()) {
                script.append(
                    "if [ \"\$found\" = 0 ]; then echo mcp_no_agents=1; " +
                        "echo 未发现已安装的智能体，跳过连接器配置; fi\n",
                )
            }
            script.append("[ \"\$fail\" = 0 ]")
            return script.toString()
        }

        /** 单个智能体的注册片段；未安装该智能体时跳过。 */
        private fun mcpAgentAddScript(
            id: String,
            name: String,
            command: String,
        ): String =
            when (id) {
                "opencode" ->
                    // 装在 ~/.opencode/bin，非交互 shell 要回退绝对路径；优先写全局配置，
                    // 旧版不支持 --global 时回退项目配置。
                    "if command -v opencode >/dev/null 2>&1 || [ -x \"\$HOME/.opencode/bin/opencode\" ]; then\n" +
                        "  found=1\n" +
                        "  oc=\"\$HOME/.opencode/bin/opencode\"\n" +
                        "  command -v opencode >/dev/null 2>&1 && oc=opencode\n" +
                        "  \"\$oc\" mcp add " +
                        name +
                        " --global -- " +
                        command +
                        " || \"\$oc\" mcp add " +
                        name +
                        " -- " +
                        command +
                        " || fail=1\n" +
                        "fi"
                "claude" ->
                    mcpCliAdd(
                        "command -v claude >/dev/null 2>&1",
                        "claude mcp remove --scope user " + name,
                        "claude mcp add --scope user " + name + " -- " + command,
                    )
                "codex" ->
                    mcpCliAdd(
                        "command -v codex >/dev/null 2>&1",
                        "codex mcp remove " + name,
                        "codex mcp add " + name + " -- " + command,
                    )
                "gemini" ->
                    mcpCliAdd(
                        "command -v gemini >/dev/null 2>&1",
                        "gemini mcp remove --scope user " + name,
                        "gemini mcp add --scope user " + name + " " + command,
                    )
                "antigravity" ->
                    "if command -v agy >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/agy\" ]; then\n" +
                        "  found=1\n" +
                        "  agy_bin=\"\$HOME/.local/bin/agy\"\n" +
                        "  command -v agy >/dev/null 2>&1 && agy_bin=agy\n" +
                        "  \"\$agy_bin\" mcp remove " +
                        name +
                        " >/dev/null 2>&1 || true\n" +
                        "  \"\$agy_bin\" mcp add " +
                        name +
                        " " +
                        command +
                        " || fail=1\n" +
                        "fi"
                "copilot" ->
                    mcpCliAdd(
                        "command -v copilot >/dev/null 2>&1",
                        "copilot mcp remove " + name,
                        "copilot mcp add " + name + " -- " + command,
                    )
                // kilo 无 mcp remove 子命令，add 会更新同名项。
                "kilo" ->
                    "if command -v kilo >/dev/null 2>&1; then\n" +
                        "  found=1\n" +
                        "  kilo mcp add " +
                        name +
                        " -- " +
                        command +
                        " || fail=1\n" +
                        "fi"
                "codebuddy" ->
                    mcpCliAdd(
                        "command -v codebuddy >/dev/null 2>&1",
                        "codebuddy mcp remove --scope user " + name,
                        "codebuddy mcp add --scope user " + name + " -- " + command,
                    )
                "qwen" ->
                    "if command -v qwen >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/qwen\" ]; then\n" +
                        "  found=1\n" +
                        "  qwen_bin=\"\$HOME/.local/bin/qwen\"\n" +
                        "  command -v qwen >/dev/null 2>&1 && qwen_bin=qwen\n" +
                        "  \"\$qwen_bin\" mcp remove --scope user " +
                        name +
                        " >/dev/null 2>&1 || true\n" +
                        "  \"\$qwen_bin\" mcp add --scope user " +
                        name +
                        " " +
                        command +
                        " || fail=1\n" +
                        "fi"
                else -> throw IllegalStateException("未处理的 MCP 智能体: " + id)
            }

        /** 单个智能体的注册移除片段；未安装该智能体时跳过。 */
        private fun mcpAgentRemoveScript(
            id: String,
            name: String,
        ): String =
            when (id) {
                "opencode" ->
                    mcpConfigRemoveScript(
                        name,
                        "\"\$HOME/.config/opencode/opencode.json\" \"\$HOME/.config/opencode/opencode.jsonc\" " +
                            "\"\$HOME/opencode.json\" \"\$HOME/opencode.jsonc\"",
                    )
                "kilo" ->
                    mcpConfigRemoveScript(
                        name,
                        "\"\$HOME/.config/kilo/kilo.json\" \"\$HOME/.config/kilo/kilo.jsonc\" " +
                            "\"\$HOME/.config/kilo/opencode.json\" \"\$HOME/.config/kilo/opencode.jsonc\" " +
                            "\"\$HOME/kilo.json\" \"\$HOME/kilo.jsonc\" " +
                            "\"\$HOME/.kilo/kilo.json\" \"\$HOME/.kilo/kilo.jsonc\"",
                    )
                "claude" ->
                    mcpCliRemove(
                        "command -v claude >/dev/null 2>&1",
                        "claude mcp remove --scope user " + name,
                    )
                "codex" ->
                    mcpCliRemove(
                        "command -v codex >/dev/null 2>&1",
                        "codex mcp remove " + name,
                    )
                "gemini" ->
                    mcpCliRemove(
                        "command -v gemini >/dev/null 2>&1",
                        "gemini mcp remove --scope user " + name,
                    )
                "antigravity" ->
                    "if command -v agy >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/agy\" ]; then " +
                        "agy_bin=\"\$HOME/.local/bin/agy\"; command -v agy >/dev/null 2>&1 && agy_bin=agy; " +
                        "\"\$agy_bin\" mcp remove " +
                        name +
                        " >/dev/null 2>&1 || true; fi"
                "copilot" ->
                    mcpCliRemove(
                        "command -v copilot >/dev/null 2>&1",
                        "copilot mcp remove " + name,
                    )
                "codebuddy" ->
                    mcpCliRemove(
                        "command -v codebuddy >/dev/null 2>&1",
                        "codebuddy mcp remove --scope user " + name,
                    )
                "qwen" ->
                    "if command -v qwen >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/qwen\" ]; then " +
                        "qwen_bin=\"\$HOME/.local/bin/qwen\"; command -v qwen >/dev/null 2>&1 && qwen_bin=qwen; " +
                        "\"\$qwen_bin\" mcp remove --scope user " +
                        name +
                        " >/dev/null 2>&1 || true; fi"
                else -> throw IllegalStateException("未处理的 MCP 智能体: " + id)
            }

        /** CLI 智能体的幂等注册：先 remove 再 add，避免旧配置残留。 */
        private fun mcpCliAdd(
            condition: String,
            removeCmd: String,
            addCmd: String,
        ): String =
            "if " + condition + "; then\n" +
                "  found=1\n" +
                "  " + removeCmd + " >/dev/null 2>&1 || true\n" +
                "  " + addCmd + " || fail=1\n" +
                "fi"

        private fun mcpCliRemove(
            condition: String,
            removeCmd: String,
        ): String = "if " + condition + "; then " + removeCmd + " >/dev/null 2>&1 || true; fi"

        /** opencode/kilo 无 mcp remove：从 JSONC 配置文件里精确删除注册项。 */
        private fun mcpConfigRemoveScript(
            name: String,
            files: String,
        ): String =
            "if command -v node >/dev/null 2>&1; then " +
                "for f in " + files + "; do " +
                "[ -f \"\$f\" ] || continue; " +
                "node /usr/local/lib/ubox/ubox-jsonc.cjs remove \"\$f\" " + name + " || true; " +
                "done; " +
                "else echo 未找到 node，跳过 opencode/kilo 的 MCP 配置清理; fi"

        /**
         * 生成 Gen Image 连接器的完整配置脚本：先写带环境变量的启动器，再按勾选注册到智能体。
         *
         * <p>服务脚本随 rootfs 常驻，配置值通过启动器注入，而非各客户端的 `--env` 参数。
         */
        @JvmStatic
        fun genImageConfigureScript(
            config: GenImageConfig,
            selected: Set<String>?,
        ): String =
            "[ -f /usr/local/lib/ubox/gen-image-mcp.cjs ] || { echo 未找到 Gen Image 服务脚本，请先安装; exit 1; }\n" +
                "mkdir -p /usr/local/bin && cat > /usr/local/bin/gen-image-mcp-run <<'__UBOX_GEN_IMAGE__' || exit 1\n" +
                config.launcherScript() +
                "__UBOX_GEN_IMAGE__\n" +
                "chmod 700 /usr/local/bin/gen-image-mcp-run || exit 1\n" +
                mcpConfigureScript("gen-image", "/usr/local/bin/gen-image-mcp-run", selected)

        /** 从全部智能体移除指定连接器；未安装的智能体跳过，失败静默。 */
        @JvmStatic
        fun mcpRemoveScript(name: String): String {
            val script = StringBuilder()
            for (id in MCP_AGENT_IDS) script.append(mcpAgentRemoveScript(id, name)).append('\n')
            return script.toString().trim()
        }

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

        /** 首装初始化默认安装的工具分组：网络工具、常用命令、Git。 */
        private val ONBOARDING_TOOL_IDS = arrayOf("net", "cli", "git")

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
            return "ubox-install apt " + packages.joinToString(" ")
        }

        private fun apt(
            id: String,
            title: String,
            summary: String,
            vararg packages: String,
        ): Tool = Tool(id, title, summary, Kind.APT, packages, null, null)

        /** apt 包但卸载时可能需连带清理用户数据（如 Maven 的 ~/.m2）。 */
        private fun aptData(
            id: String,
            title: String,
            summary: String,
            userData: Array<String>,
            vararg packages: String,
        ): Tool = Tool(id, title, summary, Kind.APT, packages.copyOf(), null, userData)

        private fun npm(
            id: String,
            title: String,
            summary: String,
            bin: String,
            pkg: String,
        ): Tool = npmData(id, title, summary, bin, null, pkg)

        /** npm 包且卸载时可连带清理用户数据（AI agent 的配置/会话目录）。 */
        private fun npmData(
            id: String,
            title: String,
            summary: String,
            bin: String,
            userData: Array<String>?,
            pkg: String,
        ): Tool = Tool(id, title, summary, Kind.NPM, arrayOf(pkg), bin, userData)

        /** 应用内置生成的脚本连接器（无 npm 包，安装时仅校验运行时与脚本存在）。 */
        private fun script(
            id: String,
            title: String,
            summary: String,
        ): Tool = Tool(id, title, summary, Kind.SCRIPT, emptyArray(), null, null)

        private fun go(): Tool =
            Tool(
                "golang",
                "Go 1.27",
                "官方 linux-arm64 tarball（golang.google.cn 镜像），含 go、gofmt",
                Kind.GO,
                emptyArray(),
                "go",
                arrayOf("\$HOME/go", "\$HOME/.cache/go-build", "\$HOME/.config/go"),
            )

        private fun gradle(): Tool =
            Tool(
                "gradle9",
                "Gradle 9",
                "官方 9.x 二进制包（腾讯云镜像 + 校验），缺 Java 时自动装 OpenJDK 17",
                Kind.GRADLE,
                emptyArray(),
                "gradle",
                arrayOf("\$HOME/.gradle"),
            )

        private fun androidSdk(): Tool =
            Tool(
                "androidsdk",
                "Android SDK 36",
                "platform-36 + build-tools 36.0.0（已适配 arm64）",
                Kind.ANDROID_SDK,
                emptyArray(),
                null,
                arrayOf("\$HOME/.android"),
            )

        /** curl 官方脚本安装（packages[0] = 安装脚本 URL），check = 装完的命令名。 */
        private fun curl(): Tool =
            curlData(
                "rust",
                "Rust",
                "rustup 镜像脚本装最新稳定版，含 cargo",
                "https://rsproxy.cn/rustup-init.sh",
                "cargo",
                null,
            )

        /** curl 脚本安装且卸载时可连带清理用户数据（AI agent 的配置/会话目录）。 */
        private fun curlData(
            id: String,
            title: String,
            summary: String,
            url: String,
            bin: String,
            userData: Array<String>?,
        ): Tool = Tool(id, title, summary, Kind.CURL, arrayOf(url), bin, userData)

        @JvmField
        val SECTIONS =
            arrayOf(
                Section(
                    "常用工具",
                    apt("net", "网络工具", "curl、wget、dig、ifconfig、ping 和 HTTPS 根证书", "curl", "wget", "ca-certificates", "dnsutils", "net-tools"),
                    apt("cli", "常用命令", "less、htop、tree、zip/unzip、xz、jq、ripgrep、file、tmux", "less", "htop", "tree", "zip", "unzip", "xz-utils", "jq", "ripgrep", "file", "procps", "tmux"),
                    apt("editor", "编辑器", "nano、vim", "nano", "vim"),
                ),
                Section(
                    "开发工具",
                    apt("git", "Git", "版本管理，AI Agent 改代码基本都需要", "git", "ca-certificates"),
                    Tool("node", "Node.js 22", "官方 linux-arm64 版本，含 npm；大多数 AI Agent 依赖它", Kind.NODE, emptyArray(), "node", null),
                    apt("python", "Python 3", "python3、pip、venv；AI 时代吃香的喝辣的", "python3", "python3-pip", "python3-venv"),
                    Tool("uv", "uv", "Astral 出品的高速 Python 包管理器（替代 pip/venv），需先装 Python 3", Kind.UV, emptyArray(), "uv", null),
                    apt("build", "C/C++", "gcc、g++、make；原生模块编译工具链", "build-essential"),
                    apt("jdk17", "OpenJDK 17", "Java/Kotlin 开发工具包；Gradle 9 运行需要", "openjdk-17-jdk"),
                    apt("jdk21", "OpenJDK 21", "Java/Kotlin 开发工具包（LTS 新版）；与 17 可并存", "openjdk-21-jdk"),
                    apt(
                        "php",
                        "PHP 8",
                        "服务端脚本语言；Web 开发与 CLI 脚本，含常用扩展",
                        "php",
                        "php-cli",
                        "php-curl",
                        "php-mbstring",
                        "php-intl",
                        "php-zip",
                        "php-gd",
                        "php-xml",
                    ),
                    aptData(
                        "composer",
                        "Composer 2",
                        "PHP 依赖管理器（apt 自带 2.7）；依赖 PHP CLI，会自动装 PHP",
                        arrayOf("\$HOME/.composer", "\$HOME/.config/composer", "\$HOME/.cache/composer"),
                        "composer",
                    ),
                    androidSdk(),
                    aptData("maven3", "Maven 3", "Java 项目构建与依赖管理（apt 自带 3.x）", arrayOf("\$HOME/.m2"), "maven"),
                    gradle(),
                    go(),
                    curl(),
                ),
                Section(
                    "数据库",
                    aptData(
                        "mysql",
                        "MySQL 8",
                        "关系型数据库；apt 自带，装完需初始化并启动服务",
                        arrayOf("/var/lib/mysql"),
                        "mysql-server-8.0",
                    ),
                    aptData(
                        "postgres",
                        "PostgreSQL 16",
                        "对象关系型数据库；apt 自带，装完需启动服务",
                        arrayOf("/var/lib/postgresql"),
                        "postgresql",
                    ),
                    aptData(
                        "redis",
                        "Redis 7",
                        "内存键值数据库；apt 自带，装完即作为服务运行",
                        arrayOf("/var/lib/redis"),
                        "redis-server",
                    ),
                ),
            )

        /** 全部分区（含 AI Agent / MCP Server）：查找、状态检测等跨全部分区的逻辑据此遍历。 */
        private val ALL_SECTIONS = arrayOf(SECTIONS[0], SECTIONS[1], SECTIONS[2], AI_AGENT_SECTION, MCP_SECTION)

        /** 状态检测脚本里 SSH 相关的固定行。 */
        @JvmField
        val SSH_STATUS_CHECKS =
            """
            [ -x /usr/sbin/sshd ] && echo sshd=1 || echo sshd=0
            echo sshkeys=$(grep -cE '^(ssh-|ecdsa-|sk-)' /root/.ssh/authorized_keys 2>/dev/null || echo 0)
            grep -qE '^root:[^!*:]' /etc/shadow 2>/dev/null && echo sshpw=1 || echo sshpw=0
            """.trimIndent()

        /** 组装整段状态检测脚本：软件源当前值 + 全部工具 + SSH 状态。 */
        @JvmStatic
        fun statusScript(): String {
            val script = StringBuilder()
            script.append(
                "grep -m1 '^URIs:' /etc/apt/sources.list.d/ubuntu.sources 2>/dev/null" +
                    " | sed 's/^URIs: */mirror=/'\n",
            )
            // 内核与发行版信息（只读展示）：uname -srm；发行版取 os-release 的 NAME + VERSION
            script.append("echo kernel \$(uname -srm)\n")
            script.append("echo distro \$(. /etc/os-release 2>/dev/null && echo \"\$NAME \$VERSION\")\n")
            // npm 源用空格分隔（URL 里含 = ，不能走下面按 = 切分的那套解析）
            script.append("echo npmreg \$(npm config get registry 2>/dev/null)\n")
            // PyPI 源读 pip.conf 的 index-url（uv.toml 与之同步，展示以 pip 为准），同样空格分隔
            script.append(
                "echo pypi \$(grep -m1 '^index-url' \$HOME/.config/pip/pip.conf 2>/dev/null" +
                    " | sed 's/^index-url[[:space:]]*=[[:space:]]*//')\n",
            )
            // GO 源读 GOPROXY（切换脚本写入 /etc/profile.d/goproxy.sh），空格分隔避免 URL 里的 =
            script.append(
                "echo goproxy \$(grep -m1 '^export GOPROXY' /etc/profile.d/goproxy.sh 2>/dev/null" +
                    " | sed -e 's/^export GOPROXY=//' -e 's/,direct\$//' -e 's/\"//g')\n",
            )
            for (section in ALL_SECTIONS) {
                for (tool in section.tools()) {
                    script.append(tool.statusCheck()).append('\n')
                }
            }
            script.append(SSH_STATUS_CHECKS)
            return script.toString()
        }

        /** 按行解析状态脚本输出（仅 key=value 行），工具 id → 是否已安装。 */
        @JvmStatic
        fun parseInstalled(output: String): Map<String, Boolean> {
            val result = HashMap<String, Boolean>()
            for (line in output.split("\n")) {
                val split = line.indexOf('=')
                if (split <= 0) continue
                val key = line.substring(0, split)
                val value = line.substring(split + 1).trim()
                result[key] = value == "1"
            }
            return result
        }

        /**
         * 生成「设置数据库默认用户名 / 密码」的脚本（方案 A：凭据落到 Ubuntu 侧数据库本身）。
         *
         * <p>只在已安装的 MySQL / PostgreSQL 上调用（入口在设置页对应工具行的「配置」）。脚本经
         * proot 以 root 运行，故 MySQL 走 root 的 socket 免密、PostgreSQL 走 peer 认证切到
         * `postgres` 系统用户，均无需已知口令即可管理账号。
         *
         * <p>用户名与密码按 SQL 标准把单引号翻倍转义（`'` → `''`），杜绝 SQL 注入；
         * 整段 SQL 用带引号的 heredoc（`<<'SQL'`）喂给客户端，避免 shell 再做变量展开。
         * 用户已存在时改为改密（幂等），不报错。
         *
         * @param toolId 工具 id，仅支持 `mysql` / `postgres`
         * @param user 登录用户名（非空）
         * @param password 密码（非空）
         * @return 可直接交给 `UbuntuProcess.runScript` 执行的脚本
         * @throws IllegalStateException 传入不支持的数据库类型
         */
        @JvmStatic
        fun dbUserScript(
            toolId: String,
            user: String,
            password: String,
        ): String {
            val u = sqlEscape(user)
            val p = sqlEscape(password)
            return when (toolId) {
                "mysql" ->
                    // root 走 socket 免密；@'localhost' 限本机连接，建用户幂等 + 改密 + 刷新权限
                    "mysql <<'SQL'\n" +
                        "CREATE USER IF NOT EXISTS '" +
                        u +
                        "'@'localhost' IDENTIFIED BY '" +
                        p +
                        "';\n" +
                        "ALTER USER '" +
                        u +
                        "'@'localhost' IDENTIFIED BY '" +
                        p +
                        "';\n" +
                        "FLUSH PRIVILEGES;\n" +
                        "SQL\n"
                "postgres" ->
                    // peer 认证：切到 postgres 系统用户跑 psql；角色存在则改密，否则创建（幂等）。
                    // EXECUTE 的字符串用 dollar-quote 包裹：不受单引号影响，密码只需做一层 SQL 转义。
                    // 但密码是任意字符串，可能本身就含某个 dollar-quote 定界符（如 $q$、$do$），把包裹
                    // 它的字符串提前闭合而产生畸形 SQL。故两层定界符都按实际内容动态挑选不冲突的那个。
                    run {
                        val createSql = "CREATE ROLE \"" + u + "\" WITH LOGIN PASSWORD '" + p + "'"
                        val alterSql = "ALTER ROLE \"" + u + "\" WITH PASSWORD '" + p + "'"
                        val execTag = pgDollarTag(createSql + alterSql, "q")
                        val body =
                            "  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '" +
                                u +
                                "') THEN\n" +
                                "    EXECUTE " +
                                execTag +
                                createSql +
                                execTag +
                                ";\n" +
                                "  ELSE\n" +
                                "    EXECUTE " +
                                execTag +
                                alterSql +
                                execTag +
                                ";\n" +
                                "  END IF;\n"
                        val doTag = pgDollarTag(body, "do")
                        "su postgres -c psql <<'SQL'\n" +
                            "DO " +
                            doTag +
                            " BEGIN\n" +
                            body +
                            "END " +
                            doTag +
                            ";\n" +
                            "SQL\n"
                    }
                else -> throw IllegalStateException("未处理的数据库类型: " + toolId)
            }
        }

        /** SQL 字符串字面量转义：把单引号翻倍（`'` → `''`），防注入。 */
        private fun sqlEscape(value: String): String = value.replace("'", "''")

        /**
         * 为 dollar-quote 挑一个未在 [payload] 中出现的定界符，避免包裹被提前闭合。
         *
         * <p>依次尝试 `$base$`、`$base0$`、`$base1$`…，返回第一个不在 payload 里
         * 的。payload 是将被包裹的实际内容（含密码），故结果定界符必然不会在内容中途出现。
         */
        private fun pgDollarTag(
            payload: String,
            base: String,
        ): String {
            var tag = '$' + base + '$'
            var i = 0
            while (payload.contains(tag)) {
                tag = '$' + base + i + '$'
                i++
            }
            return tag
        }
    }
}
