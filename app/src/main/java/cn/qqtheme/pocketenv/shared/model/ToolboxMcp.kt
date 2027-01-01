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
 * MCP 连接器的注册 / 移除脚本生成：把各智能体 CLI 的差异收在一处，供 [Toolbox] 调用。
 */
internal object ToolboxMcp {
    /** MiMoCode 全局配置候选（按优先级：jsonc 覆盖 json，json 覆盖 config.json）。 */
    private val MIMO_CONFIG_PATHS =
        listOf(
            "\$HOME/.config/mimocode/mimocode.jsonc",
            "\$HOME/.config/mimocode/mimocode.json",
            "\$HOME/.config/mimocode/config.json",
        )

    /** MiMoCode 已安装判断：PATH 与安装脚本默认落点二选一。 */
    private const val MIMO_INSTALLED_COND =
        "command -v mimo >/dev/null 2>&1 || [ -x \"\$HOME/.mimocode/bin/mimo\" ]"

    /** Kiro CLI 已安装判断：PATH 与安装脚本默认落点二选一。 */
    private const val KIRO_INSTALLED_COND =
        "command -v kiro-cli >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/kiro-cli\" ]"

    /** Kiro CLI 可执行文件回退解析：优先 PATH，非交互 shell 回退绝对路径。 */
    private const val KIRO_BIN_RESOLVE =
        "kiro_bin=\"\$HOME/.local/bin/kiro-cli\"; command -v kiro-cli >/dev/null 2>&1 && kiro_bin=kiro-cli"

    /** Grok Build 已安装判断：PATH 与安装脚本默认落点二选一。 */
    private const val GROK_INSTALLED_COND =
        "command -v grok >/dev/null 2>&1 || [ -x \"\$HOME/.grok/bin/grok\" ]"

    /** Grok Build 可执行文件回退解析：优先 PATH，非交互 shell 回退绝对路径。 */
    private const val GROK_BIN_RESOLVE =
        "grok_bin=\"\$HOME/.grok/bin/grok\"; command -v grok >/dev/null 2>&1 && grok_bin=grok"

    /** CodeWhale 已安装判断：PATH 与安装脚本默认落点二选一。 */
    private const val CODEWHALE_INSTALLED_COND =
        "command -v codewhale >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/codewhale\" ]"

    /** CodeWhale 可执行文件回退解析：优先 PATH，非交互 shell 回退绝对路径。 */
    private const val CODEWHALE_BIN_RESOLVE =
        "codewhale_bin=\"\$HOME/.local/bin/codewhale\"; " +
            "command -v codewhale >/dev/null 2>&1 && codewhale_bin=codewhale"

    /** 连接器 id → guest 内 MCP 注册名（与各智能体配置/检测脚本共用同一单点）。 */
    private fun mcpRegisterName(connectorId: String): String? =
        when (connectorId) {
            "ai-search-mcp" -> "ai-search"
            "playwright-mcp" -> "playwright"
            "sculta-3d" -> "sculta"
            "gen-image" -> "gen-image"
            "ffmpeg-skill" -> "ffmpeg-skill"
            else -> null
        }

    /** 视频编辑默认存储目录（guest 内绝对路径）。 */
    const val FFMPEG_SKILL_DEFAULT_ROOTS: String = "/root/Movies"

    /** 浏览器自动化 MCP 启动命令：非法或缺省的浏览器/设备回退默认值，保证参数始终合法。 */
    fun playwrightMcpCommand(
        browser: String?,
        device: String?,
    ): String {
        val browserId = browser?.takeIf { it in PLAYWRIGHT_BROWSERS } ?: PLAYWRIGHT_BROWSERS.first()
        val deviceName = device?.takeIf { it in PLAYWRIGHT_DEVICES } ?: DEFAULT_PLAYWRIGHT_DEVICE
        return "playwright mcp --headless --browser=" +
            PLAYWRIGHT_MCP_BROWSERS.getValue(browserId) +
            " --device=\"" + deviceName + "\""
    }

    /**
     * 规整视频存储路径：`~` → `/root`，相对路径兜底到 `/root` 下，去掉尾部斜杠；
     * 空输入回落默认目录。
     */
    fun normalizeFfmpegRoots(input: String?): String {
        var path = if (input.isNullOrBlank()) FFMPEG_SKILL_DEFAULT_ROOTS else input.trim()
        if (path.startsWith("~")) path = "/root" + path.substring(1)
        if (!path.startsWith("/")) path = "/root/" + path
        while (path.length > 1 && path.endsWith("/")) path = path.substring(0, path.length - 1)
        return path
    }

    /**
     * 生成连接器的注册脚本。需要额外准备启动器的连接器（gen-image）返回 null。
     * [env] 为注入运行环境变量（如 SEARCH_REGION=cn-zh），经 coreutils `env` 包装进
     * 命令——`--` 之后宿主按 command=env 解析，execvp 语义下各宿主零差异。
     * [prepare] 为注册前的前置脚本（如 playwright-mcp 的主包与浏览器安装），逐行拼接在其前。
     * [browser]、[device] 为浏览器自动化连接器的 `--browser` / `--device` 取值。
     */
    fun connectorConfigScript(
        connectorId: String,
        selected: Set<String>,
        env: List<String> = emptyList(),
        prepare: String = "",
        browser: String? = null,
        device: String? = null,
    ): String? {
        if (connectorId == "ai-search-mcp") {
            // 注册名取短为 ai-search（对齐 sculta 先例）；命令即 npm 全局 bin 本体。
            // env 非空时用 `env KEY=VALUE` 前缀包装（ai-search-mcp 无 env 时 auto 按区域选链）。
            val command = if (env.isEmpty()) "ai-search-mcp" else "env " + env.joinToString(" ") + " ai-search-mcp"
            return mcpConfigureScript(mcpRegisterName(connectorId)!!, command, selected)
        }
        if (connectorId == "playwright-mcp") {
            // 注册名 playwright（官方约定）；命令复用 Playwright 全局 bin 的
            // `playwright mcp` 子命令（>=1.62 主包内置 MCP server），浏览器与 CLI 同一份。
            // `--` 之后的词由各宿主 CLI 解析为 command=playwright args；
            // 必须 --headless——这里只装无头 shell，MCP 默认 headed 会找不到完整 Chromium。
            // --browser / --device 按弹窗选择注入（设备名含空格，用双引号保留为单个 argv）。
            // [prepare] 承载 Playwright 主包与浏览器的安装（连接器自带，不再依赖环境页条目）。
            val registration =
                mcpConfigureScript(mcpRegisterName(connectorId)!!, playwrightMcpCommand(browser, device), selected)
            if (prepare.isEmpty()) return registration
            return prepare + "\n" + registration
        }
        if (connectorId == "sculta-3d") return mcpConfigureScript(mcpRegisterName(connectorId)!!, "sculta-3d-mcp", selected)
        if (connectorId == "ffmpeg-skill") {
            // 全局已装 ffmpeg-skill，直接用 `ffmpeg-skill mcp`；env 非空时注入 FFMPEG_SKILL_ROOTS。
            val command = if (env.isEmpty()) "ffmpeg-skill mcp" else "env " + env.joinToString(" ") + " ffmpeg-skill mcp"
            return mcpConfigureScript(mcpRegisterName(connectorId)!!, command, selected)
        }
        return null
    }

    /**
     * 按勾选结果配置连接器：勾选的智能体注册，未勾选的移除既有注册。
     *
     * <p>先移除后注册，避免同一次执行里清理掉刚注册的同名项（opencode/kilo/mimo
     * 走配置文件删除）。空选择表示只清理、不注册。
     */
    fun mcpConfigureScript(
        name: String,
        command: String,
        selected: Set<String>?,
    ): String {
        val picked = if (selected == null) LinkedHashSet(Toolbox.MCP_AGENT_IDS) else selected
        val script = StringBuilder("found=0; fail=0\n")
        for (id in Toolbox.MCP_AGENT_IDS) if (!picked.contains(id)) script.append(mcpAgentRemoveScript(id, name)).append('\n')
        for (id in Toolbox.MCP_AGENT_IDS) if (picked.contains(id)) script.append(mcpAgentAddScript(id, name, command)).append('\n')
        if (picked.isNotEmpty()) {
            script.append(
                "if [ \"\$found\" = 0 ]; then echo mcp_no_agents=1; " +
                    "echo 未发现已安装的编程智能体，跳过连接器配置; fi\n",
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
            "kiro" ->
                // Kiro CLI 的 `kiro-cli mcp add/remove` 写 global 级配置（~/.kiro/settings/mcp.json）。
                "if " + KIRO_INSTALLED_COND + "; then\n" +
                    "  found=1\n" +
                    "  " + KIRO_BIN_RESOLVE + "\n" +
                    "  \"\$kiro_bin\" mcp remove --name " +
                    name +
                    " --scope global >/dev/null 2>&1 || true\n" +
                    "  " +
                    kiroMcpAddCommand(name, command) +
                    " || fail=1\n" +
                    "fi"
            "grok" ->
                // Grok Build 的 `grok mcp add/remove` 默认写 user 级配置（~/.grok/config.toml）。
                "if " + GROK_INSTALLED_COND + "; then\n" +
                    "  found=1\n" +
                    "  " + GROK_BIN_RESOLVE + "\n" +
                    "  \"\$grok_bin\" mcp remove " +
                    name +
                    " >/dev/null 2>&1 || true\n" +
                    "  \"\$grok_bin\" mcp add " +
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
            // qoder 双版本：入口软链在 ~/.local/bin（非交互 shell 回退绝对路径），
            // MCP 走官方 `mcp add/remove --scope user`（user 级配置 ~/.qoder[-cn]/settings.json）。
            "qodercn" ->
                mcpCliAdd(
                    "command -v qoderclicn >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/qoderclicn\" ]",
                    "qoder_mcp_bin=\"\$HOME/.local/bin/qoderclicn\"; command -v qoderclicn >/dev/null 2>&1 && qoder_mcp_bin=qoderclicn; \"\$qoder_mcp_bin\" mcp remove --scope user " +
                        name,
                    "qoder_mcp_bin=\"\$HOME/.local/bin/qoderclicn\"; command -v qoderclicn >/dev/null 2>&1 && qoder_mcp_bin=qoderclicn; \"\$qoder_mcp_bin\" mcp add --scope user " +
                        name +
                        " -- " +
                        command,
                )
            "qodercli" ->
                mcpCliAdd(
                    "command -v qodercli >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/qodercli\" ]",
                    "qoder_mcp_bin=\"\$HOME/.local/bin/qodercli\"; command -v qodercli >/dev/null 2>&1 && qoder_mcp_bin=qodercli; \"\$qoder_mcp_bin\" mcp remove --scope user " +
                        name,
                    "qoder_mcp_bin=\"\$HOME/.local/bin/qodercli\"; command -v qodercli >/dev/null 2>&1 && qoder_mcp_bin=qodercli; \"\$qoder_mcp_bin\" mcp add --scope user " +
                        name +
                        " -- " +
                        command,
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
            "mimo" ->
                // MiMoCode 的 `mimo mcp add` 仅交互式，直接写全局 JSONC 配置（mcp.<name>）。
                "if " + MIMO_INSTALLED_COND + "; then\n" +
                    "  found=1\n" +
                    "  if command -v node >/dev/null 2>&1; then\n" +
                    "    " + mimoConfigTargetScript() + "\n" +
                    "    node /usr/local/lib/ubox/ubox-jsonc.cjs add \"\$f\" " +
                    name +
                    " " +
                    Shell.quote(mimoMcpEntryJson(command)) +
                    " || fail=1\n" +
                    "  else\n" +
                    "    echo 未找到 node，无法写入 MiMoCode MCP 配置 >&2\n" +
                    "    fail=1\n" +
                    "  fi\n" +
                    "fi"
            "codewhale" ->
                "if " + CODEWHALE_INSTALLED_COND + "; then\n" +
                    "  found=1\n" +
                    "  " + CODEWHALE_BIN_RESOLVE + "\n" +
                    "  \"\$codewhale_bin\" mcp remove " +
                    name +
                    " >/dev/null 2>&1 || true\n" +
                    "  " +
                    codewhaleMcpAddCommand(name, command) +
                    " || fail=1\n" +
                    "fi"
            "pi" ->
                // Pi 管理式安装在 ~/.pi/agent（入口在 ~/.pi/agent/bin），非交互 shell 要回退绝对路径。
                "if command -v pi >/dev/null 2>&1 || [ -x \"\$HOME/.pi/agent/bin/pi\" ]; then\n" +
                    "  found=1\n" +
                    "  pi_bin=\"\$HOME/.pi/agent/bin/pi\"\n" +
                    "  command -v pi >/dev/null 2>&1 && pi_bin=pi\n" +
                    "  \"\$pi_bin\" mcp remove " +
                    name +
                    " >/dev/null 2>&1 || true\n" +
                    "  \"\$pi_bin\" mcp add " +
                    name +
                    " -- " +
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
            "kiro" ->
                "if " + KIRO_INSTALLED_COND + "; then " +
                    KIRO_BIN_RESOLVE + "; " +
                    "\"\$kiro_bin\" mcp remove --name " +
                    name +
                    " --scope global >/dev/null 2>&1 || true; fi"
            "grok" ->
                "if " + GROK_INSTALLED_COND + "; then " +
                    GROK_BIN_RESOLVE + "; " +
                    "\"\$grok_bin\" mcp remove " +
                    name +
                    " >/dev/null 2>&1 || true; fi"
            "codebuddy" ->
                mcpCliRemove(
                    "command -v codebuddy >/dev/null 2>&1",
                    "codebuddy mcp remove --scope user " + name,
                )
            // qoder 双版本：同 add，回退 ~/.local/bin 入口软链。
            "qodercn" ->
                mcpCliRemove(
                    "command -v qoderclicn >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/qoderclicn\" ]",
                    "qoder_mcp_bin=\"\$HOME/.local/bin/qoderclicn\"; command -v qoderclicn >/dev/null 2>&1 && qoder_mcp_bin=qoderclicn; \"\$qoder_mcp_bin\" mcp remove --scope user " +
                        name,
                )
            "qodercli" ->
                mcpCliRemove(
                    "command -v qodercli >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/qodercli\" ]",
                    "qoder_mcp_bin=\"\$HOME/.local/bin/qodercli\"; command -v qodercli >/dev/null 2>&1 && qoder_mcp_bin=qodercli; \"\$qoder_mcp_bin\" mcp remove --scope user " +
                        name,
                )
            "qwen" ->
                "if command -v qwen >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/qwen\" ]; then " +
                    "qwen_bin=\"\$HOME/.local/bin/qwen\"; command -v qwen >/dev/null 2>&1 && qwen_bin=qwen; " +
                    "\"\$qwen_bin\" mcp remove --scope user " +
                    name +
                    " >/dev/null 2>&1 || true; fi"
            "mimo" ->
                mcpConfigRemoveScript(name, quotedPaths(MIMO_CONFIG_PATHS))
            "codewhale" ->
                "if " + CODEWHALE_INSTALLED_COND + "; then " +
                    CODEWHALE_BIN_RESOLVE + "; " +
                    "\"\$codewhale_bin\" mcp remove " +
                    name +
                    " >/dev/null 2>&1 || true; fi"
            "pi" ->
                "if command -v pi >/dev/null 2>&1 || [ -x \"\$HOME/.pi/agent/bin/pi\" ]; then " +
                    "pi_bin=\"\$HOME/.pi/agent/bin/pi\"; command -v pi >/dev/null 2>&1 && pi_bin=pi; " +
                    "\"\$pi_bin\" mcp remove " +
                    name +
                    " >/dev/null 2>&1 || true; fi"
            else -> throw IllegalStateException("未处理的 MCP 智能体: " + id)
        }

    /** Kiro CLI 的 MCP 注册命令：把 `command` 拆成 `--command` 与重复的 `--args`。 */
    private fun kiroMcpAddCommand(
        name: String,
        command: String,
    ): String {
        val parts = Shell.words(command)
        val args = parts.drop(1).joinToString("") { " --args=" + Shell.quote(it) }
        return "\"\$kiro_bin\" mcp add --name " +
            name +
            " --command " +
            Shell.quote(parts.firstOrNull().orEmpty()) +
            args +
            " --scope global"
    }

    /** CodeWhale 的 MCP 注册命令：把 `command` 拆成可执行文件与 `--arg=` 参数。 */
    private fun codewhaleMcpAddCommand(
        name: String,
        command: String,
    ): String {
        val parts = Shell.words(command)
        val args = parts.drop(1).joinToString("") { " --arg=" + Shell.quote(it) }
        return "\"\$codewhale_bin\" mcp add " +
            name +
            " --command=" +
            Shell.quote(parts.firstOrNull().orEmpty()) +
            args
    }

    /** 把路径列表转成带双引号的 shell 文件列表。 */
    private fun quotedPaths(paths: List<String>): String = paths.joinToString(" ") { "\"" + it + "\"" }

    /** 选择 MiMoCode 全局配置目标：优先已有 jsonc/json/config.json，默认 mimocode.json。 */
    private fun mimoConfigTargetScript(): String =
        "f=\"\$HOME/.config/mimocode/mimocode.json\"; for c in " +
            quotedPaths(MIMO_CONFIG_PATHS) +
            "; do if [ -f \"\$c\" ]; then f=\"\$c\"; break; fi; done"

    /** MiMoCode 的 MCP 配置项：command 拆成 token 数组写入 `mcp.<name>`。 */
    private fun mimoMcpEntryJson(command: String): String {
        val parts = Shell.words(command)
        return "{\"type\":\"local\",\"command\":[" + parts.joinToString(",") { jsonString(it) } + "]}"
    }

    private fun jsonString(value: String): String =
        buildString {
            append('"')
            for (ch in value) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(ch)
                }
            }
            append('"')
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

    /** opencode/kilo/mimo 无 mcp remove：从 JSONC 配置文件里精确删除注册项。 */
    private fun mcpConfigRemoveScript(
        name: String,
        files: String,
    ): String =
        "if command -v node >/dev/null 2>&1; then " +
            "for f in " + files + "; do " +
            "[ -f \"\$f\" ] || continue; " +
            "node /usr/local/lib/ubox/ubox-jsonc.cjs remove \"\$f\" " + name + " || true; " +
            "done; " +
            "else echo 未找到 node，跳过 MCP 配置清理; fi"

    /** Gen Image 启动器路径：启动器带环境变量，各智能体统一注册这个文件。 */
    const val GEN_IMAGE_LAUNCHER = "/usr/local/bin/gen-image-mcp-run"

    /**
     * 只写 Gen Image 启动器，不碰智能体注册。
     *
     * <p>启动器只由设置页「配置」写入，rootfs 重置或误删后智能体启动即 `spawn ENOENT`；
     * 用已保存配置单独重写启动器即可恢复，已有的注册无需重建。
     */
    fun genImageLauncherScript(config: GenImageConfig): String =
        "[ -f /usr/local/lib/ubox/gen-image-mcp.cjs ] || { echo 未找到 Gen Image 服务脚本，请先安装; exit 1; }\n" +
            "mkdir -p /usr/local/bin && cat > " +
            GEN_IMAGE_LAUNCHER +
            " <<'__UBOX_GEN_IMAGE__' || exit 1\n" +
            config.launcherScript() +
            "__UBOX_GEN_IMAGE__\n" +
            "chmod 700 " +
            GEN_IMAGE_LAUNCHER +
            " || exit 1\n" +
            "echo 已写入 Gen Image 启动器"

    /**
     * 生成 Gen Image 连接器的完整配置脚本：先写带环境变量的启动器，再按勾选注册到智能体。
     *
     * <p>服务脚本随 rootfs 常驻，配置值通过启动器注入，而非各客户端的 `--env` 参数。
     */
    fun genImageConfigureScript(
        config: GenImageConfig,
        selected: Set<String>?,
    ): String =
        genImageLauncherScript(config) +
            "\n" +
            mcpConfigureScript("gen-image", GEN_IMAGE_LAUNCHER, selected)

    /** 从全部智能体移除指定连接器；未安装的智能体跳过，失败静默。 */
    fun mcpRemoveScript(name: String): String {
        val script = StringBuilder()
        for (id in Toolbox.MCP_AGENT_IDS) script.append(mcpAgentRemoveScript(id, name)).append('\n')
        return script.toString().trim()
    }

    /**
     * 连接器注册检测脚本入口：按连接器 id 取注册名后生成检测脚本。
     * 对每个已安装智能体输出 `<id>=1`（MCP 配置已含该连接器）或 `<id>=0`（未注册），
     * 未安装的智能体不输出——供多选弹窗推断默认勾选。
     */
    fun mcpDetectScript(connectorId: String): String? {
        val name = mcpRegisterName(connectorId) ?: return null
        val script = StringBuilder()
        for (id in Toolbox.MCP_AGENT_IDS) script.append(mcpAgentDetectScript(id, name)).append('\n')
        return script.toString().trim()
    }

    /** 连接器注册检测脚本主体：对每个已安装智能体输出注册状态键值。 */
    private fun mcpDetectScriptByName(name: String): String {
        val script = StringBuilder()
        for (id in Toolbox.MCP_AGENT_IDS) script.append(mcpAgentDetectScript(id, name)).append('\n')
        return script.toString().trim()
    }

    /** 单个智能体的注册检测片段；未安装该智能体时不输出（弹窗按未安装跳过）。 */
    private fun mcpAgentDetectScript(
        id: String,
        name: String,
    ): String =
        when (id) {
            "opencode" ->
                mcpConfigDetectScript(
                    id,
                    name,
                    "\"\$HOME/.config/opencode/opencode.json\" \"\$HOME/.config/opencode/opencode.jsonc\" " +
                        "\"\$HOME/opencode.json\" \"\$HOME/opencode.jsonc\"",
                    "command -v opencode >/dev/null 2>&1 || [ -x \"\$HOME/.opencode/bin/opencode\" ]",
                )
            "kilo" ->
                mcpConfigDetectScript(
                    id,
                    name,
                    "\"\$HOME/.config/kilo/kilo.json\" \"\$HOME/.config/kilo/kilo.jsonc\" " +
                        "\"\$HOME/.config/kilo/opencode.json\" \"\$HOME/.config/kilo/opencode.jsonc\" " +
                        "\"\$HOME/kilo.json\" \"\$HOME/kilo.jsonc\" " +
                        "\"\$HOME/.kilo/kilo.json\" \"\$HOME/.kilo/kilo.jsonc\"",
                    "command -v kilo >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/kilo\" ]",
                )
            "claude" -> mcpCliDetectScript(id, name, "claude", "command -v claude >/dev/null 2>&1")
            "codex" -> mcpCliDetectScript(id, name, "codex", "command -v codex >/dev/null 2>&1")
            "copilot" -> mcpCliDetectScript(id, name, "copilot", "command -v copilot >/dev/null 2>&1")
            "kiro" ->
                "if " + KIRO_INSTALLED_COND + "; then " +
                    KIRO_BIN_RESOLVE + "; " +
                    "if \"\$kiro_bin\" mcp list global 2>/dev/null | grep -qw " +
                    name +
                    "; then echo " +
                    id +
                    "=1; else echo " +
                    id +
                    "=0; fi; fi"
            "grok" ->
                "if " + GROK_INSTALLED_COND + "; then " +
                    GROK_BIN_RESOLVE + "; " +
                    "if \"\$grok_bin\" mcp list 2>/dev/null | grep -qw " +
                    name +
                    "; then echo " +
                    id +
                    "=1; else echo " +
                    id +
                    "=0; fi; fi"
            "codebuddy" -> mcpCliDetectScript(id, name, "codebuddy", "command -v codebuddy >/dev/null 2>&1")
            "antigravity" ->
                mcpCliDetectScript(
                    id,
                    name,
                    "agy",
                    "command -v agy >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/agy\" ]",
                )
            "qodercn" ->
                mcpCliDetectScript(
                    id,
                    name,
                    "qoderclicn",
                    "command -v qoderclicn >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/qoderclicn\" ]",
                )
            "qodercli" ->
                mcpCliDetectScript(
                    id,
                    name,
                    "qodercli",
                    "command -v qodercli >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/qodercli\" ]",
                )
            "qwen" ->
                mcpCliDetectScript(
                    id,
                    name,
                    "qwen",
                    "command -v qwen >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/qwen\" ]",
                )
            "mimo" ->
                mcpConfigDetectScript(
                    id,
                    name,
                    quotedPaths(MIMO_CONFIG_PATHS),
                    MIMO_INSTALLED_COND,
                )
            "codewhale" ->
                "if " + CODEWHALE_INSTALLED_COND + "; then " +
                    CODEWHALE_BIN_RESOLVE + "; " +
                    "if \"\$codewhale_bin\" mcp list 2>/dev/null | grep -qw " +
                    name +
                    "; then echo " +
                    id +
                    "=1; else echo " +
                    id +
                    "=0; fi; fi"
            "pi" ->
                "if command -v pi >/dev/null 2>&1 || [ -x \"\$HOME/.pi/agent/bin/pi\" ]; then " +
                    "pi_bin=\"\$HOME/.pi/agent/bin/pi\"; command -v pi >/dev/null 2>&1 && pi_bin=pi; " +
                    "if \"\$pi_bin\" mcp list 2>/dev/null | grep -qw " +
                    name +
                    "; then echo " +
                    id +
                    "=1; else echo " +
                    id +
                    "=0; fi; fi"
            else -> throw IllegalStateException("未处理的 MCP 智能体: " + id)
        }

    /** CLI 智能体检测：已安装时 `mcp list` 输出里查注册名，输出 `<id>=1/0`。 */
    private fun mcpCliDetectScript(
        id: String,
        name: String,
        cli: String,
        installedCond: String,
    ): String =
        "if " + installedCond + "; then " +
            "if " + cli + " mcp list 2>/dev/null | grep -qw " + name + "; then echo " + id + "=1; " +
            "else echo " + id + "=0; fi; fi"

    /** 配置文件型检测（opencode/kilo）：任一配置文件含带引号的注册名（JSON 键）即已注册。 */
    private fun mcpConfigDetectScript(
        id: String,
        name: String,
        files: String,
        installedCond: String,
    ): String =
        "if " + installedCond + "; then " +
            "if grep -qs \"\\\"" + name + "\\\"\" " + files + "; then echo " + id + "=1; " +
            "else echo " + id + "=0; fi; fi"
}
