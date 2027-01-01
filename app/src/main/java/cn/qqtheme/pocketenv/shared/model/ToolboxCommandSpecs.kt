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
 * 单个工具的专属命令契约：同一工具的安装/更新/卸载/状态/启动行为集中在一处。
 *
 * <p>未声明的操作回退到 [ToolboxCommand.kt] 中按 [Toolbox.Kind] 的通用实现；
 * 新增工具或修改某工具路径时只改对应条目，避免在多个 `when` 分支间同步。
 */
internal class ToolCommandSpec(
    val install: ((Toolbox.Tool, String) -> String)? = null,
    val update: ((Toolbox.Tool) -> String)? = null,
    val remove: ((Toolbox.Tool) -> String)? = null,
    val status: ((Toolbox.Tool) -> String)? = null,
    val launch: ((Toolbox.Tool) -> String)? = null,
    /** ACP 模式启动命令（guest 内执行，stdio JSON-RPC 服务端）；不支持 ACP 的智能体为 null。 */
    val acp: ((Toolbox.Tool) -> String)? = null,
)

/** 工具 id → 专属命令契约；顺序无关，查找由 id 直接命中。 */
internal val TOOL_COMMAND_SPECS: Map<String, ToolCommandSpec> =
    mapOf(
        "playwright-mcp" to
            ToolCommandSpec(
                install = { tool, _ ->
                    // 复用 Playwright 主包（>=1.62 自带 `playwright mcp`）；无头浏览器在「配置」里按需下载
                    "command -v node >/dev/null 2>&1 || { echo '未找到 Node.js，请先在设置页「语言运行时」安装 Node.js' >&2; exit 1; }\n" +
                        "ubox-install npm-install playwright\n" +
                        "echo 已安装 Playwright（无头浏览器在「配置」里按需下载）"
                },
                remove = { tool ->
                    // 卸载主包并清理已下载的无头浏览器缓存，再撤销各智能体的 MCP 注册；
                    // chrome 软链仅在指向缓存目录时清理，不误伤指向他处的链接
                    "ubox-install npm-remove playwright ; rm -rf \"" + PLAYWRIGHT_CACHE_DIR + "\"" +
                        " ; [ -L " +
                        PLAYWRIGHT_CHROME_LINK +
                        " ] && { case \"\$(readlink " +
                        PLAYWRIGHT_CHROME_LINK +
                        " 2>/dev/null)\" in \"" + PLAYWRIGHT_CACHE_DIR + "/\"*) rm -f " +
                        PLAYWRIGHT_CHROME_LINK +
                        ";; esac; }" +
                        " ; " + Toolbox.mcpRemoveScript("playwright")
                },
                status = { tool ->
                    // 复用环境页 Playwright：可用性 = playwright 命令是否存在（CLI 与浏览器同一份）。
                    "command -v playwright >/dev/null 2>&1 && echo " + tool.id() + "=1 || echo " + tool.id() + "=0"
                },
            ),
        "gen-image" to
            ToolCommandSpec(
                install = { _, _ ->
                    "command -v node >/dev/null 2>&1 || { echo '未找到 Node.js，请先在设置页「语言运行时」安装 Node.js' >&2; exit 1; }\n" +
                        "[ -f /usr/local/lib/ubox/gen-image-mcp.cjs ] || { echo '未找到 Gen Image 服务脚本，请重装应用'; exit 1; }\n" +
                        "echo 已安装 Gen Image（应用内置服务脚本）"
                },
                remove = { _ ->
                    // 连接器服务脚本随 rootfs 常驻（每次会话刷新），卸载只清启动器、旧 npm 包残留与各智能体注册。
                    "rm -f /usr/local/bin/gen-image-mcp " + ToolboxMcp.GEN_IMAGE_LAUNCHER +
                        " ; ubox-install npm-remove gen-image-mcp" +
                        " ; " + Toolbox.mcpRemoveScript("gen-image")
                },
                status = { tool ->
                    // 启动器只由「配置」写入，缺失时智能体启动即 spawn ENOENT。
                    "[ -f /usr/local/lib/ubox/gen-image-mcp.cjs ] && command -v node >/dev/null 2>&1" +
                        " && [ -x " + ToolboxMcp.GEN_IMAGE_LAUNCHER + " ]" +
                        " && echo " + tool.id() + "=1 || echo " + tool.id() + "=0"
                },
            ),
        "dsh" to
            ToolCommandSpec(
                install = { _, _ ->
                    // DeepSeek Harness 要求 Node ^24.22.3 || >=26.13.1，环境页默认的 Node 22 不满足。
                    // 先确保已装足版本的 Node，再走官方 npm 安装命令（--omit=optional 跳过移动端不需要的可选依赖）。
                    "ubox-install node " + ToolboxVersions.nodeVersion("node24") + "\n" +
                        "npm --yes --loglevel info install --global --omit=optional @deepseek-ai/dsh@latest"
                },
                // ACP profile 由 dsh 首次启动时按随附模板自动初始化（~/.dsh/profiles/acp）。
                acp = { _ -> "dsh --profile acp" },
            ),
        "codebuddy" to
            ToolCommandSpec(
                remove = { tool ->
                    // codebuddy 另在 ~/.local/share/codebuddy 落运行时数据（属本体，非用户配置），
                    // 与 npm 包一并无条件删；用户配置 ~/.codebuddy、~/.workbuddy 交 userData 弹窗决定。
                    tool.npmRemoveBaseCommand() + " ; rm -rf \"\$HOME/.local/share/codebuddy\""
                },
            ),
        "ai-search-mcp" to
            ToolCommandSpec(
                remove = { tool ->
                    // 连接器卸载后撤销各智能体里的 MCP 注册，避免智能体拉起已删除的命令。
                    tool.npmRemoveBaseCommand() + " ; " + Toolbox.mcpRemoveScript("ai-search")
                },
            ),
        "sculta-3d" to
            ToolCommandSpec(
                remove = { tool ->
                    // 连接器卸载后撤销各智能体里的 MCP 注册，避免智能体拉起已删除的二进制。
                    // 旧版 forma-3d 已改名，顺带撤销旧注册并移除旧包与遗留软链。
                    tool.npmRemoveBaseCommand() +
                        " ; " + Toolbox.mcpRemoveScript("sculta") +
                        " ; " + Toolbox.mcpRemoveScript("forma") +
                        " ; ubox-install npm-remove forma-3d ; rm -f /usr/local/bin/forma-3d-mcp"
                },
            ),
        "ffmpeg-skill" to
            ToolCommandSpec(
                install = { tool, _ ->
                    // ffmpeg-skill 依赖 FFmpeg 6.1+；系统未装时先补 ffmpeg，再装 npm 包。
                    "if ! command -v ffmpeg >/dev/null 2>&1; then " + Toolbox.FFMPEG_INSTALL_COMMAND + " || exit 1; fi\n" +
                        tool.npmInstallCommand()
                },
                remove = { tool ->
                    // 卸载 npm 包并撤销各智能体里的 MCP 注册；ffmpeg 为共享系统工具，不卸载。
                    tool.npmRemoveBaseCommand() + " ; " + Toolbox.mcpRemoveScript("ffmpeg-skill")
                },
            ),
        "opencode" to
            ToolCommandSpec(
                update = { _ -> "opencode upgrade" },
                remove = { _ ->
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
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.opencode/bin") },
                launch = { _ -> "\"\$HOME/.opencode/bin/opencode\"" },
                acp = { _ -> "\"\$HOME/.opencode/bin/opencode\" acp" },
            ),
        "qodercn" to
            ToolCommandSpec(
                update = { _ -> "qoderclicn update" },
                remove = { _ ->
                    // 官方脚本落点：版本化二进制在 ~/.qoder-cn/bin/qoderclicn/，入口软链在
                    // ~/.local/bin/qoderclicn，qodercn 调度脚本在 ~/.qoder-cn/entry/。shell 配置里
                    // 有两段：QODER_DISPATCHER_PATH 整块，与「# Added by … install」+ 紧跟的
                    // export PATH 行。候选文件都清、精确匹配避免误删；用户数据 ~/.qoder-cn
                    // 交卸载弹窗按 userData 决定是否清理。
                    "rm -rf \"\$HOME/.qoder-cn/bin/qoderclicn\" \"\$HOME/.qoder-cn/entry\"" +
                        " && rm -f \"\$HOME/.local/bin/qoderclicn\"" +
                        " && for f in \"\$HOME/.bashrc\" \"\$HOME/.bash_profile\" \"\$HOME/.profile\"; do" +
                        " if [ -f \"\$f\" ]; then" +
                        " sed -i '/# QODER_DISPATCHER_PATH v1/,/# END QODER_DISPATCHER_PATH v1/d' \"\$f\";" +
                        " sed -i '/^# Added by qoder.* install$/{N;/\\nexport PATH=\"\\\$PATH:\\\$HOME\\/.local\\/bin\"$/d}' \"\$f\";" +
                        " fi; done" +
                        " && echo 已卸载 Qoder CLI"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.local/bin") },
                launch = { _ -> "\"\$HOME/.local/bin/qoderclicn\"" },
            ),
        "qodercli" to
            ToolCommandSpec(
                update = { _ -> "qodercli update" },
                remove = { _ ->
                    // 同 qodercn：本体在 ~/.qoder/bin/qodercli/ 与 ~/.qoder/entry/，入口软链在
                    // ~/.local/bin/qodercli；shell 配置清 QODER_DISPATCHER_PATH 块与 Added by 行。
                    // 用户数据 ~/.qoder 交卸载弹窗按 userData 决定是否清理。
                    "rm -rf \"\$HOME/.qoder/bin/qodercli\" \"\$HOME/.qoder/entry\"" +
                        " && rm -f \"\$HOME/.local/bin/qodercli\"" +
                        " && for f in \"\$HOME/.bashrc\" \"\$HOME/.bash_profile\" \"\$HOME/.profile\"; do" +
                        " if [ -f \"\$f\" ]; then" +
                        " sed -i '/# QODER_DISPATCHER_PATH v1/,/# END QODER_DISPATCHER_PATH v1/d' \"\$f\";" +
                        " sed -i '/^# Added by qoder.* install$/{N;/\\nexport PATH=\"\\\$PATH:\\\$HOME\\/.local\\/bin\"$/d}' \"\$f\";" +
                        " fi; done" +
                        " && echo 已卸载 Qoder CLI"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.local/bin") },
                launch = { _ -> "\"\$HOME/.local/bin/qodercli\"" },
            ),
        "trae" to
            ToolCommandSpec(
                update = { _ -> "traecli update" },
                remove = { _ ->
                    // 官方脚本落点：版本化释放在 ~/.local/share/traecli（releases + current 软链），
                    // 可见命令是 ~/.local/bin 下的 traex 与兼容名（coco/traecli/trae-cli/trae-agent/ta，
                    // 全部软链到 current/traex）。非交互安装不写 shell 配置，无需清 PATH 行；
                    // 用户数据 ~/.trae 交卸载弹窗按 userData 决定是否清理。
                    "for n in traex coco traecli trae-cli trae-agent ta; do rm -f \"\$HOME/.local/bin/\$n\"; done" +
                        " && rm -rf \"\$HOME/.local/share/traecli\"" +
                        " && echo 已卸载 Trae CLI"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.local/bin") },
                launch = { _ -> "\"\$HOME/.local/bin/traecli\"" },
            ),
        "codewhale" to
            ToolCommandSpec(
                install = { tool, _ ->
                    // CodeWhale 官方安装脚本：按官方口径静默下载后交给 bash 执行。
                    "curl -fsSL " + tool.packages()[0] + " | bash"
                },
                update = { _ -> "codewhale update" },
                remove = { _ ->
                    // 官方安装脚本默认落 ~/.local/bin/codewhale 与兼容入口 codew；优先调用自带卸载，
                    // 失败时兜底清二进制与 PATH 标记块；用户数据 ~/.codewhale 交卸载弹窗决定。
                    "if command -v codewhale >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/codewhale\" ]; then " +
                        "codewhale_bin=\"\$HOME/.local/bin/codewhale\"; command -v codewhale >/dev/null 2>&1 && codewhale_bin=codewhale; " +
                        "\"\$codewhale_bin\" uninstall --yes >/dev/null 2>&1 || true; fi" +
                        " ; rm -f \"\$HOME/.local/bin/codewhale\" \"\$HOME/.local/bin/codew\" \"\$HOME/.local/bin/.codewhale-install.sha256\"" +
                        " && for f in \"\$HOME/.bashrc\" \"\$HOME/.bash_profile\" \"\$HOME/.profile\"; do" +
                        " if [ -f \"\$f\" ]; then" +
                        " sed -i '/^# >>> codewhale PATH >>>\$/,/^# <<< codewhale PATH <<<\$/d' \"\$f\";" +
                        " fi; done" +
                        " && echo 已卸载 CodeWhale"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.local/bin") },
                launch = { _ -> "\"\$HOME/.local/bin/codewhale\"" },
            ),
        "kiro" to
            ToolCommandSpec(
                install = { tool, _ ->
                    // Kiro CLI 官方安装脚本：按官方口径静默下载后交给 bash 执行。
                    "curl -fsSL " + tool.packages()[0] + " | bash"
                },
                update = { _ -> "kiro-cli update" },
                remove = { _ ->
                    // 官方提供 kiro-cli uninstall（移除二进制并退出登录，保留 ~/.kiro）；
                    // 失败时兜底清三个二进制与 PATH 标记块；~/.kiro 用户数据交卸载弹窗决定。
                    "if command -v kiro-cli >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/kiro-cli\" ]; then " +
                        "kiro_bin=\"\$HOME/.local/bin/kiro-cli\"; command -v kiro-cli >/dev/null 2>&1 && kiro_bin=kiro-cli; " +
                        "\"\$kiro_bin\" uninstall >/dev/null 2>&1 || true; fi" +
                        " ; rm -f \"\$HOME/.local/bin/kiro-cli\" \"\$HOME/.local/bin/kiro-cli-chat\" \"\$HOME/.local/bin/kiro-cli-term\"" +
                        " && for f in \"\$HOME/.bashrc\" \"\$HOME/.bash_profile\" \"\$HOME/.profile\"" +
                        " \"\$HOME/.zshrc\" \"\$HOME/.config/fish/config.fish\"; do" +
                        " if [ -f \"\$f\" ]; then" +
                        " sed -i '/^# >>> kiro.* PATH >>>\$/,/^# <<< kiro.* PATH <<<\$/d' \"\$f\";" +
                        " fi; done" +
                        " && echo 已卸载 Kiro CLI"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.local/bin") },
                launch = { _ -> "\"\$HOME/.local/bin/kiro-cli\"" },
            ),
        "grok" to
            ToolCommandSpec(
                install = { tool, _ ->
                    // Grok Build 官方安装脚本：按官方口径静默下载后交给 bash 执行。
                    "curl -fsSL " + tool.packages()[0] + " | bash"
                },
                update = { _ -> "grok update" },
                remove = { _ ->
                    // 官方无卸载命令：清安装产物、指向 ~/.grok/bin 的 PATH 软链与 shell 标记块；
                    // ~/.grok 下配置/会话等用户数据交卸载弹窗按 userData 决定是否清理。
                    "rm -rf \"\$HOME/.grok/bin\" \"\$HOME/.grok/downloads\" \"\$HOME/.grok/completions\"" +
                        " && for p in \"\$HOME/.local/bin/grok\" \"\$HOME/.local/bin/agent\" \"\$HOME/.local/bin/gork\"" +
                        " /usr/local/bin/grok /usr/local/bin/agent /usr/local/bin/gork; do" +
                        " if [ -L \"\$p\" ]; then" +
                        " case \"\$(readlink \"\$p\" 2>/dev/null)\" in \"\$HOME/.grok/bin/\"*) rm -f \"\$p\";; esac;" +
                        " fi; done" +
                        " && for f in \"\$HOME/.bashrc\" \"\$HOME/.bash_profile\" \"\$HOME/.profile\"" +
                        " \"\$HOME/.zshrc\" \"\$HOME/.config/fish/config.fish\"; do" +
                        " if [ -f \"\$f\" ]; then" +
                        " sed -i '/^# >>> grok installer >>>\$/,/^# <<< grok installer <<<\$/d' \"\$f\";" +
                        " fi; done" +
                        " && rm -f \"\$HOME/.config/fish/completions/grok.fish\"" +
                        " && echo 已卸载 Grok Build"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.grok/bin") },
                launch = { _ -> "\"\$HOME/.grok/bin/grok\"" },
            ),
        "qwen" to
            ToolCommandSpec(
                remove = { _ ->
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
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.local/bin") },
                launch = { _ -> "\"\$HOME/.local/bin/qwen\"" },
            ),
        "mimo" to
            ToolCommandSpec(
                install = { tool, _ ->
                    // MiMoCode 官方安装脚本：按官方口径静默下载后交给 bash 执行。
                    "curl -fsSL " + tool.packages()[0] + " | bash"
                },
                update = { _ -> "mimo upgrade" },
                remove = { _ ->
                    // 官方安装脚本落 ~/.mimocode/bin/mimo，PATH 写为「# mimocode」+ 紧跟 export PATH 两行；
                    // 无独立卸载命令，手动清本体与 PATH 标记块；用户数据（config/data/cache/state）交卸载弹窗决定。
                    "rm -rf \"\$HOME/.mimocode\"" +
                        " && for f in \"\$HOME/.bashrc\" \"\$HOME/.bash_profile\" \"\$HOME/.profile\"" +
                        " \"\$HOME/.config/bash/.bashrc\" \"\$HOME/.config/bash/.bash_profile\"; do" +
                        " if [ -f \"\$f\" ]; then" +
                        " sed -i '/^# mimocode\$/{N;/\\nexport PATH=.*\\/\\.mimocode\\/bin:\\\$PATH\$/d}' \"\$f\";" +
                        " fi; done" +
                        " && echo 已卸载 MiMoCode"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.mimocode/bin") },
                launch = { _ -> "\"\$HOME/.mimocode/bin/mimo\"" },
            ),
        "antigravity" to
            ToolCommandSpec(
                remove = { _ ->
                    // 官方脚本无卸载命令，本体只是 ~/.local/bin/agy 单个二进制（不改 shell 配置）；
                    // 用户数据 ~/.cache/antigravity（含安装 staging）交 userData 弹窗决定是否清理。
                    "rm -f \"\$HOME/.local/bin/agy\" && echo 已卸载 Antigravity CLI"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.local/bin") },
                launch = { _ -> "\"\$HOME/.local/bin/agy\"" },
            ),
        "open-code-review" to
            ToolCommandSpec(
                install = { tool, _ ->
                    // Open Code Review 的官方安装脚本按 POSIX sh 设计（文档安装命令为 | sh）；
                    // 终端执行时用 --progress-bar 显示脚本下载进度，去掉 -s 让 HTTP 错误原因也可见。
                    "curl -fL --progress-bar " + tool.packages()[0] + " | sh"
                },
                remove = { _ ->
                    // 官方脚本（OCR_INSTALL_DIR 默认 /usr/local/bin）只落单个二进制 ocr，
                    // 不改 shell 配置；运行时数据 ~/.ocr 交 userData 弹窗决定是否清理。
                    "rm -f /usr/local/bin/ocr && echo 已卸载 Open Code Review"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.opencode/bin") },
            ),
        "ainovel-cli" to
            ToolCommandSpec(
                install = { tool, _ ->
                    // 创作智能体官方安装脚本按 POSIX sh 设计。
                    "curl -fL --progress-bar " + tool.packages()[0] + " | sh"
                },
                remove = { _ ->
                    // 仅清理本体二进制；运行时数据 ~/.ainovel 交卸载弹窗决定是否清理。
                    "rm -f /usr/local/bin/ainovel-cli \"\$HOME/.local/bin/ainovel-cli\" && echo 已卸载 ainovel-cli"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.opencode/bin") },
            ),
        "rust" to
            ToolCommandSpec(
                install = { _, source ->
                    // rust 走 ubox-rust：优先使用所选源（默认 rsproxy），下载 rustup 脚本后
                    // 按固定 SHA-256 校验自定义地址，并切国内 dist 源加速工具链下载。
                    "ubox-rust" + source
                },
                remove = { _ ->
                    // rustup 官方卸载命令优先（清 ~/.cargo、~/.rustup 及 .bashrc 的 PATH 行）；
                    // rustup 不存在或失败时手动兜底删两个目录 + 精确清 .bashrc 的「# Rust」PATH 两行
                    "if [ -x \"\$HOME/.cargo/bin/rustup\" ]; then \"\$HOME/.cargo/bin/rustup\" self uninstall -y; fi" +
                        " ; rm -rf \"\$HOME/.cargo\" \"\$HOME/.rustup\"" +
                        " && sed -i '/^# Rust\$/{N;/\\nexport PATH=/d}' \"\$HOME/.bashrc\"" +
                        " && echo 已卸载 Rust"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.cargo/bin") },
            ),
        "aster" to
            ToolCommandSpec(
                install = { _, source ->
                    // 官方 arm64 预编译包：guest 侧按所选源 → GitHub 直连的顺序回退，
                    // 并校验固定 SHA-256；所选源在终端命令里透传。
                    "ubox-install aster" + source
                },
                remove = { _ ->
                    // 官方预编译包只落 /usr/local/bin/aster 单个二进制，无运行时数据。
                    "rm -f /usr/local/bin/aster && echo 已卸载 Aster"
                },
                status = { tool -> tool.curlStatusCommand("/usr/local/bin") },
            ),
        "pnpm" to
            ToolCommandSpec(
                install = { _, _ ->
                    // 官方安装脚本（独立版，无需另装 Node）内部已执行 pnpm setup；它写进 rc 的 PATH 在非交互 shell 不生效，
                    // 补 [PNPM_BIN_LINK] 软链（复用 uv 经验）；按二进制候选定位刚装的 pnpm，
                    // 同链安装 pnpr 插件（--loglevel info 输出详细安装日志）。
                    // proot link2symlink 会把硬链接映射到 /.l2s，使 /proc/self/exe 泄漏为 /.l2s 路径；
                    // 安装与插件安装显式使用 copy 模式，并把全局配置持久化，避免后续项目安装再走硬链接。
                    "curl -fsSL --progress-bar https://get.pnpm.io/install.sh | PNPM_CONFIG_PACKAGE_IMPORT_METHOD=copy sh -" +
                        "\npn=\$(ls -d " +
                        PNPM_BIN_CANDIDATES.joinToString(" ") { "\"" + it + "\"" } +
                        " 2>/dev/null | head -n 1)" +
                        "\nif [ -n \"\$pn\" ]; then ln -sf \"\$pn\" " + PNPM_BIN_LINK +
                        " && PNPM_CONFIG_PACKAGE_IMPORT_METHOD=copy \"\$pn\" add -g @pnpm/pnpr --loglevel info" +
                        " && \"\$pn\" config set --global package-import-method copy" +
                        " && echo 已安装 pnpm（含 pnpr 插件）;" +
                        " else echo 未找到 pnpm 二进制; fi"
                },
                update = { _ -> "pnpm self-update" },
                remove = { _ ->
                    // 官方卸载口径：删 PNPM_HOME 目录（pnpr 全局插件在其中，一并清掉）；
                    // 再删补建的软链；官方脚本遗留的 rc PATH 行无害，不动 rc。
                    "rm -rf " + PNPM_HOME_CANDIDATES.joinToString(" ") { "\"" + it + "\"" } +
                        " ; rm -f " + PNPM_BIN_LINK + " && echo 已卸载 pnpm"
                },
                status = { _ ->
                    // 复用 uv 经验：非交互 shell 里 command -v 可能不命中，按二进制候选回退
                    "if command -v pnpm >/dev/null 2>&1 || " +
                        PNPM_BIN_CANDIDATES.joinToString(" || ") { "[ -x \"" + it + "\" ]" } +
                        "; then echo pnpm=1; else echo pnpm=0; fi"
                },
            ),
        "pi" to
            ToolCommandSpec(
                install = { tool, _ ->
                    // Pi 官方安装脚本：按官方口径静默下载后交给 sh 执行。
                    "curl -fsSL " + tool.packages()[0] + " | sh"
                },
                update = { _ -> "pi update" },
                remove = { _ ->
                    // 官方脚本默认管理式安装：安装根在 ~/.pi/agent/install，入口软链在
                    // ~/.pi/agent/bin/pi；同时清理旧版 npm 全局入口。
                    "rm -rf \"\$HOME/.pi/agent/install\" \"\$HOME/.pi/agent/bin/pi\"" +
                        " ; rm -f /usr/local/bin/pi \"\$HOME/.local/bin/pi\"" +
                        " && echo 已卸载 Pi"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.pi/agent/bin") },
            ),
        "gitea" to
            ToolCommandSpec(
                install = { tool, _ ->
                    // 官方无安装脚本：下载 arm64 单二进制（版本升级需同步 Toolbox 里的 url），
                    // 落 /usr/local/bin 并以 --version 自检可执行；运行数据目录待真机验证后补 userData。
                    // 安装命令在终端里执行：--progress-bar 打印下载进度，去掉 -s 让 HTTP/网络错误原因也可见，
                    // 下载前后各留一行提示，避免长时间静默让人误以为卡死。
                    "echo '开始下载 Gitea（官方 arm64 二进制）…' &&\n" +
                        "curl -fL --progress-bar " + tool.packages()[0] + " -o /usr/local/bin/gitea &&\n" +
                        "chmod +x /usr/local/bin/gitea &&\n" +
                        "echo '正在校验可执行文件…' &&\n" +
                        "gitea --version &&\n" +
                        "ls -lh /usr/local/bin/gitea &&\n" +
                        "echo 已安装 Gitea"
                },
                remove = { _ ->
                    // 本体只是 /usr/local/bin/gitea 单个二进制；运行数据目录（首次运行时自选
                    // WORK_PATH）待真机验证后按需补 userData 弹窗清理。
                    "rm -f /usr/local/bin/gitea && echo 已卸载 Gitea"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.opencode/bin") },
            ),
        "mkcert" to
            ToolCommandSpec(
                remove = { _ ->
                    // 官方预编译包落 /usr/local/bin/mkcert 单二进制，无运行时数据。
                    "rm -f /usr/local/bin/mkcert && echo 已卸载 mkcert"
                },
                status = { tool -> tool.curlStatusCommand("\$HOME/.opencode/bin") },
            ),
    )
