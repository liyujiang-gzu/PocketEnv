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
 * Android SDK 工具 id → guest 安装脚本的版本号。
 *
 * <p>36 / 37 是两个独立的安装项（可并存），guest 脚本 `ubox-android-sdk <版本>` 按它
 * 决定装哪套 platform + build-tools；非 SDK 工具不关心版本。
 */
private fun Toolbox.Tool.androidSdkVersion(): String = if (id() == "androidsdk37") "37" else "36"

/** Android SDK 平台目录名：36 为 `android-36`，37 起 API 号带小版本 `android-37.1`。 */
private fun Toolbox.Tool.androidSdkPlatformDir(): String = if (androidSdkVersion() == "37") "android-37.1" else "android-36"

/** Android NDK 版本目录：与 guest 脚本 `ubox-android-ndk` 的 NDK_VER 保持一致（有单测交叉校验）。 */
private const val ANDROID_NDK_VERSION = "31.0.16996043-beta1"

/** Node.js 官方 linux-arm64 tarball 版本号：与 guest 脚本 `ubox-node` 保持一致。 */
private const val NODE_VERSION_22 = "22.24.0"
private const val NODE_VERSION_24 = "24.24.0"
private const val NODE_VERSION_26 = "26.15.1"

/** Node.js 工具 id → 官方 linux-arm64 tarball 版本号。 */
private fun Toolbox.Tool.nodeVersion(): String =
    when (id()) {
        "node24" -> NODE_VERSION_24
        "node26" -> NODE_VERSION_26
        else -> NODE_VERSION_22
    }

/** Python 工具 id → 预编译 CPython 版本号（与 guest 脚本 `ubox-python` 保持一致）。 */
private const val PYTHON_VERSION_312 = "3.12.16"
private const val PYTHON_VERSION_313 = "3.13.18"
private const val PYTHON_VERSION_314 = "3.14.11"
private const val PYTHON_VERSION_315 = "3.15.3"

private fun Toolbox.Tool.pythonVersion(): String =
    when (id()) {
        "python313" -> PYTHON_VERSION_313
        "python314" -> PYTHON_VERSION_314
        "python315" -> PYTHON_VERSION_315
        else -> PYTHON_VERSION_312
    }

/**
 * 安装命令。[sourceUrl] 为用户选中的下载源（目录或完整文件地址），为空时
 * 使用脚本内置的国内源顺序；选中的源在 guest 侧优先尝试，失败自动回退。
 */
fun Toolbox.Tool.installCommand(sourceUrl: String? = null): String {
    val source = if (sourceUrl.isNullOrBlank()) "" else " " + Shell.quote(sourceUrl.trim())
    return when (kind()) {
        Toolbox.Kind.APT -> "ubox-install apt " + packages().joinToString(" ")
        Toolbox.Kind.NPM ->
            // 兜底：个别 npm 包的 bin 可能没正确注册进 PATH（装完 command -v 找不到）。
            // 这里在 npm 装完后补建软链（仅当命令缺失且包内二进制存在时），自带 bin
            // 的包不会触发，不影响正常安装。
            run {
                val bin = check()
                val pkg = packages()[0]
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
        Toolbox.Kind.UV -> "ubox-install uv" + source
        Toolbox.Kind.GO -> "ubox-install go" + source
        Toolbox.Kind.GO_INSTALL ->
            // 产物落 /usr/local/bin（已在 PATH），避免 ~/go/bin 未进 PATH 导致装完找不到命令。
            "command -v go >/dev/null 2>&1 || { echo '未找到 Go，请先在设置页「语言运行时」安装 Go' >&2; exit 1; }\n" +
                "GOBIN=/usr/local/bin go install " + packages()[0] + "@latest"
        Toolbox.Kind.GRADLE -> "ubox-install gradle" + source
        Toolbox.Kind.ANDROID_SDK -> "ubox-install android-sdk " + androidSdkVersion() + source
        Toolbox.Kind.ANDROID_NDK -> "ubox-install android-ndk" + source
        Toolbox.Kind.NODE -> "ubox-install node " + nodeVersion() + source
        Toolbox.Kind.PYTHON -> "ubox-install python " + pythonVersion() + source
        Toolbox.Kind.SCRIPT ->
            when (id()) {
                "playwright-mcp" ->
                    // 复用 Playwright 主包（>=1.62 自带 `playwright mcp`）；无头浏览器在「配置」里按需下载
                    "command -v node >/dev/null 2>&1 || { echo '未找到 Node.js，请先在设置页「语言运行时」安装 Node.js' >&2; exit 1; }\n" +
                        "ubox-install npm-install playwright\n" +
                        "echo 已安装 Playwright（无头浏览器在「配置」里按需下载）"
                else ->
                    "command -v node >/dev/null 2>&1 || { echo '未找到 Node.js，请先在设置页「语言运行时」安装 Node.js' >&2; exit 1; }\n" +
                        "[ -f /usr/local/lib/ubox/gen-image-mcp.cjs ] || { echo '未找到 Gen Image 服务脚本，请重装应用'; exit 1; }\n" +
                        "echo 已安装 Gen Image（应用内置服务脚本）"
            }
        Toolbox.Kind.CURL ->
            // rust 走 ubox-rust：优先使用所选源（默认 rsproxy），下载 rustup 脚本后
            // 按固定 SHA-256 校验自定义地址，并切国内 dist 源加速工具链下载。
            if (id() == "rust") {
                "ubox-rust" + source
            } else if (id() == "just") {
                // 官方 arm64 预编译包：guest 侧按所选源 → GitHub 直连的顺序回退，
                // 并校验固定 SHA-256；所选源在终端命令里透传。
                "ubox-install just" + source
            } else if (id() == "pi") {
                // Pi CLI 官方安装脚本：按官方口径静默下载后交给 sh 执行。
                "curl -fsSL " + packages()[0] + " | sh"
            } else if (id() == "gitea") {
                // 官方无安装脚本：下载 arm64 单二进制（版本升级需同步 Toolbox 里的 url），
                // 落 /usr/local/bin 并以 --version 自检可执行；运行数据目录待真机验证后补 userData。
                // 安装命令在终端里执行：--progress-bar 打印下载进度，去掉 -s 让 HTTP/网络错误原因也可见，
                // 下载前后各留一行提示，避免长时间静默让人误以为卡死。
                "echo '开始下载 Gitea（官方 arm64 二进制）…' &&\n" +
                    "curl -fL --progress-bar " + packages()[0] + " -o /usr/local/bin/gitea &&\n" +
                    "chmod +x /usr/local/bin/gitea &&\n" +
                    "echo '正在校验可执行文件…' &&\n" +
                    "gitea --version &&\n" +
                    "ls -lh /usr/local/bin/gitea &&\n" +
                    "echo 已安装 Gitea"
            } else {
                // Open Code Review 的官方安装脚本按 POSIX sh 设计（文档安装命令为 | sh）；
                // 终端执行时用 --progress-bar 显示脚本下载进度，去掉 -s 让 HTTP 错误原因也可见。
                // 官方文档给的就是 `| sh`（POSIX sh 脚本），按官方口径用 sh 执行
                val shell = if (id() == "open-code-review" || id() == "ainovel-cli") "sh" else "bash"
                "curl -fL --progress-bar " + packages()[0] + " | " + shell
            }
        Toolbox.Kind.COMING_SOON -> throw IllegalStateException("工具尚未开放安装: " + id())
        else -> throw IllegalStateException("未处理的安装类型: " + kind())
    }
}

/** 更新命令：优先使用工具自带的更新子命令，未提供时回退为重新执行安装命令。 */
fun Toolbox.Tool.updateCommand(): String =
    when (id()) {
        "opencode" -> "opencode update"
        "pi" -> "pi update"
        else -> installCommand()
    }

/**
 * 安装前先探测：已安装则打印跳过提示并成功退出，未安装才执行 [installCommand]。
 *
 * <p>供安装向导的 Node.js / Python 使用，避免用户已经装好运行时仍重复安装。
 */
fun Toolbox.Tool.installIfMissingCommand(): String =
    "if { " + statusCheck() + "; } | grep -q '^" + id() + "=1$'; then " +
        "echo '已安装，跳过'; else " + installCommand() + "; fi"

/** Playwright 支持的浏览器（配置菜单、下载命令与安装状态检测共用同一取值域）。 */
internal val PLAYWRIGHT_BROWSERS = listOf("chromium", "firefox", "webkit")

private val PLAYWRIGHT_BROWSER_WHITELIST = PLAYWRIGHT_BROWSERS.toSet()

/**
 * 无头浏览器下载命令：先确保 Playwright 主包已安装（否则 `playwright install` 找不到命令），
 * 再按所选浏览器与下载源安装。
 */
fun playwrightBrowserDownloadCommand(
    browser: String,
    mirrorHost: String?,
): String =
    "command -v playwright >/dev/null 2>&1 || ubox-install npm-install playwright\n" +
        playwrightBrowserInstallCommand(browser, mirrorHost)

/**
 * Playwright 浏览器安装命令（配置入口用）：安装只装 CLI，浏览器按「浏览器 × 源」在此下载。
 * [mirrorHost] 为镜像地址（npmmirror），空/blank 走官方 CDN；--with-deps 用 apt 补系统库，guest 里是 root。
 * 统一跑无头自动化：Chromium 只装无头 shell（--only-shell，完整版在 arm64 上有兼容风险，见
 * docs/pitfalls/playwright-arm64-chromium.md）；Firefox/WebKit 无独立 shell 组件，运行时默认无头。
 */
fun playwrightBrowserInstallCommand(
    browser: String,
    mirrorHost: String?,
): String {
    // browser 直接拼进 shell 命令，白名单外的值一律拒绝（当前输入域封闭，防未来扩大时注入）
    check(browser in PLAYWRIGHT_BROWSER_WHITELIST) { "未支持的 Playwright 浏览器: " + browser }
    val env = if (mirrorHost.isNullOrBlank()) "" else "PLAYWRIGHT_DOWNLOAD_HOST=" + Shell.quote(mirrorHost) + " "
    val channel = if (browser == "chromium") "--only-shell " else ""
    return env + "playwright install --with-deps " + channel + browser
}

fun Toolbox.Tool.removeCommand(): String =
    when (kind()) {
        Toolbox.Kind.APT -> "ubox-install apt-remove " + packages().joinToString(" ")
        Toolbox.Kind.NPM ->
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
                        packages().joinToString(" ") +
                        " ; rm -f /usr/local/bin/" +
                        check()
                if (id() == "codebuddy") {
                    npmRemove += " ; rm -rf \"\$HOME/.local/share/codebuddy\""
                }
                if (id() == "ai-search-mcp") {
                    // 连接器卸载后撤销各智能体里的 MCP 注册，避免智能体拉起已删除的命令。
                    npmRemove += " ; " + Toolbox.mcpRemoveScript("ai-search")
                }
                if (id() == "sculta-3d") {
                    // 连接器卸载后撤销各智能体里的 MCP 注册，避免智能体拉起已删除的二进制。
                    // 旧版 forma-3d 已改名，顺带撤销旧注册并移除旧包与遗留软链。
                    npmRemove += " ; " + Toolbox.mcpRemoveScript("sculta")
                    npmRemove += " ; " + Toolbox.mcpRemoveScript("forma")
                    npmRemove += " ; ubox-install npm-remove forma-3d ; rm -f /usr/local/bin/forma-3d-mcp"
                }
                if (id() == "gen-image") {
                    // 启动器是绝对路径且可能含 API Key，先于 npm 卸载删除；随后撤销各智能体的注册。
                    npmRemove =
                        "rm -f " + ToolboxMcp.GEN_IMAGE_LAUNCHER + " ; " +
                        npmRemove +
                        " ; " +
                        Toolbox.mcpRemoveScript("gen-image")
                }
                npmRemove
            }
        Toolbox.Kind.UV ->
            // uv 直装版把 uv、uvx 都装进 /usr/local/bin；旧官方脚本版装到
            // ~/.local/bin 并软链 uv，两个落点都要清，避免卸载后残留可执行文件。
            "rm -f /usr/local/bin/uv /usr/local/bin/uvx" +
                " \"\$HOME/.local/bin/uv\" \"\$HOME/.local/bin/uvx\"" +
                " && echo 已卸载 uv"
        Toolbox.Kind.GO ->
            "rm -rf /usr/local/go /usr/local/bin/go /usr/local/bin/gofmt" +
                " && echo 已卸载 Go"
        Toolbox.Kind.GO_INSTALL -> "rm -f /usr/local/bin/" + check() + " && echo 已卸载 Garble"
        Toolbox.Kind.GRADLE -> "rm -rf " + Toolbox.GRADLE_HOME + " /usr/local/bin/gradle" + " && echo 已卸载 Gradle"
        Toolbox.Kind.ANDROID_SDK -> "ubox-install android-sdk " + androidSdkVersion() + " remove"
        Toolbox.Kind.ANDROID_NDK -> "ubox-install android-ndk remove"
        Toolbox.Kind.CURL ->
            when (id()) {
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
                "open-code-review" ->
                    // 官方脚本（OCR_INSTALL_DIR 默认 /usr/local/bin）只落单个二进制 ocr，
                    // 不改 shell 配置；运行时数据 ~/.ocr 交 userData 弹窗决定是否清理。
                    "rm -f /usr/local/bin/ocr && echo 已卸载 Open Code Review"
                "gitea" ->
                    // 本体只是 /usr/local/bin/gitea 单个二进制；运行数据目录（首次运行时自选
                    // WORK_PATH）待真机验证后按需补 userData 弹窗清理。
                    "rm -f /usr/local/bin/gitea && echo 已卸载 Gitea"
                "just" ->
                    // 官方预编译包只落 /usr/local/bin/just 单个二进制，无运行时数据。
                    "rm -f /usr/local/bin/just && echo 已卸载 Just"
                "pi" ->
                    // 官方脚本默认管理式安装：安装根在 ~/.pi/agent/install，入口软链在
                    // ~/.pi/agent/bin/pi；同时清理旧版 npm 全局入口。
                    "rm -rf \"\$HOME/.pi/agent/install\" \"\$HOME/.pi/agent/bin/pi\"" +
                        " ; rm -f /usr/local/bin/pi \"\$HOME/.local/bin/pi\"" +
                        " && echo 已卸载 Pi"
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
                    throw IllegalStateException("未处理的 curl 卸载工具: " + id())
            }
        Toolbox.Kind.NODE -> "ubox-install node " + nodeVersion() + " remove"
        Toolbox.Kind.PYTHON -> "ubox-install python " + pythonVersion() + " remove"
        Toolbox.Kind.SCRIPT ->
            when (id()) {
                "playwright-mcp" ->
                    // 卸载主包并清理已下载的无头浏览器缓存，再撤销各智能体的 MCP 注册
                    "ubox-install npm-remove playwright ; rm -rf \"\$HOME/.cache/ms-playwright\"" +
                        " ; " + Toolbox.mcpRemoveScript("playwright")
                else ->
                    // 连接器服务脚本随 rootfs 常驻（每次会话刷新），卸载只清启动器、旧 npm 包残留与各智能体注册。
                    "rm -f /usr/local/bin/gen-image-mcp " + ToolboxMcp.GEN_IMAGE_LAUNCHER +
                        " ; ubox-install npm-remove gen-image-mcp" +
                        " ; " + Toolbox.mcpRemoveScript("gen-image")
            }
        else -> throw IllegalStateException("未处理的卸载类型: " + kind())
    }

/**
 * 生成清理用户编译/项目数据的命令（卸载弹窗选「不保留」时拼在 removeCommand 后执行）。
 * userData 里以「:file:」前缀标记的是散文件（如 Claude 的 ~/.claude.json），删除时
 * 用 rm -f 而非 rm -rf；其余按目录 rm -rf。返回 null 表示无用户数据可清理。
 */
fun Toolbox.Tool.dataPurgeCommand(): String? {
    val data = userData() ?: return null
    if (data.isEmpty()) return null
    val dirs = StringBuilder()
    val files = StringBuilder()
    for (path in data) {
        if (path.startsWith(Toolbox.FILE_MARKER)) {
            files.append(" \"").append(path.substring(Toolbox.FILE_MARKER.length)).append("\"")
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

fun Toolbox.Tool.statusCheck(): String {
    if (kind() == Toolbox.Kind.COMING_SOON) {
        // 安装能力未开放，状态恒为未安装，避免向 guest 下发空命令
        return "echo " + id() + "=0"
    }
    if (kind() == Toolbox.Kind.CREDENTIALS) {
        // 凭据配置入口无安装物，状态恒为未安装
        return "echo " + id() + "=0"
    }
    if (kind() == Toolbox.Kind.APT) {
        return "n=\$(dpkg-query -W -f='\${db:Status-Status}\\n' " +
            packages().joinToString(" ") +
            " 2>/dev/null | grep -c '^installed\$'); [ \"\$n\" = " +
            packages().size +
            " ] && echo " +
            id() +
            "=1 || echo " +
            id() +
            "=0"
    }
    if (kind() == Toolbox.Kind.UV) {
        // uv 官方脚本装到 ~/.local/bin（不在非交互 shell 的 PATH），补软链前
        // command -v uv 可能找不到，故再回退检查 ~/.local/bin/uv 是否存在。
        return "if command -v uv >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/uv\" ]; " +
            "then echo " +
            id() +
            "=1; else echo " +
            id() +
            "=0; fi"
    }
    if (kind() == Toolbox.Kind.GO) {
        // Go tarball 装到 /usr/local/go 并软链 go 到 /usr/local/bin。软链在 PATH 里，
        // command -v go 通常能命中；再回退检查 /usr/local/go/bin/go 兜底。
        return "if command -v go >/dev/null 2>&1 || [ -x /usr/local/go/bin/go ]; " +
            "then echo " +
            id() +
            "=1; else echo " +
            id() +
            "=0; fi"
    }
    if (kind() == Toolbox.Kind.GRADLE) {
        // Gradle 解压到 /usr/local/gradle 并软链 gradle 到 /usr/local/bin。软链在
        // PATH 里，command -v gradle 通常能命中；再回退检查实际目录兜底。
        return "if command -v gradle >/dev/null 2>&1 || [ -x " + Toolbox.GRADLE_HOME + "/bin/gradle ]; " +
            "then echo " +
            id() +
            "=1; else echo " +
            id() +
            "=0; fi"
    }
    if (kind() == Toolbox.Kind.NODE) {
        // 每个版本装在独立目录，可并存；同时兼容旧版直接解压到 /usr/local 的安装。
        val version = nodeVersion()
        return "if [ -x /opt/node/v$version/bin/node ]" +
            " || { command -v node >/dev/null 2>&1 && [ \"\$(node -v 2>/dev/null)\" = \"v$version\" ]; }; " +
            "then echo " +
            id() +
            "=1; else echo " +
            id() +
            "=0; fi"
    }
    if (kind() == Toolbox.Kind.PYTHON) {
        // 每个版本装在独立目录，可并存；同时兼容手动安装到 PATH 的同版本 python3。
        val version = pythonVersion()
        return "if [ -x /opt/python/v$version/bin/python3 ]" +
            " || { command -v python3 >/dev/null 2>&1 && [ \"\$(python3 --version 2>/dev/null)\" = \"Python $version\" ]; }; " +
            "then echo " +
            id() +
            "=1; else echo " +
            id() +
            "=0; fi"
    }
    if (kind() == Toolbox.Kind.ANDROID_SDK) {
        // SDK 装在 /opt/android-sdk，aapt2 等原生工具在 build-tools 目录里。
        // 直接查固定路径：非交互 shell 不一定加载 /etc/profile.d 的 PATH。
        val bt = androidSdkVersion() + ".0.0"
        return "if [ -x /opt/android-sdk/build-tools/$bt/aapt2 ]" +
            " && [ -d /opt/android-sdk/platforms/${androidSdkPlatformDir()} ]; " +
            "then echo " +
            id() +
            "=1; else echo " +
            id() +
            "=0; fi"
    }
    if (kind() == Toolbox.Kind.ANDROID_NDK) {
        // NDK 装在 $ANDROID_HOME/ndk/<版本>，arm64 宿主工具链在 prebuilt/linux-arm64。
        return "if [ -x /opt/android-sdk/ndk/$ANDROID_NDK_VERSION/toolchains/llvm/prebuilt/linux-arm64/bin/clang ]; " +
            "then echo " +
            id() +
            "=1; else echo " +
            id() +
            "=0; fi"
    }
    if (kind() == Toolbox.Kind.SCRIPT) {
        if (id() == "playwright-mcp") {
            // 复用环境页 Playwright：可用性 = playwright 命令是否存在（CLI 与浏览器同一份）。
            return "command -v playwright >/dev/null 2>&1 && echo " + id() + "=1 || echo " + id() + "=0"
        }
        // 脚本连接器随 rootfs 常驻，可用性取决于服务脚本与 Node 运行时是否都在；
        // gen-image 另需启动器存在——启动器只由「配置」写入，缺失时智能体启动即 spawn ENOENT。
        val launcher = if (id() == "gen-image") " && [ -x " + ToolboxMcp.GEN_IMAGE_LAUNCHER + " ]" else ""
        return "[ -f /usr/local/lib/ubox/gen-image-mcp.cjs ] && command -v node >/dev/null 2>&1" +
            launcher +
            " && echo " +
            id() +
            "=1 || echo " +
            id() +
            "=0"
    }
    if (kind() == Toolbox.Kind.CURL) {
        // curl 脚本装到各自目录并把该目录写进 .bashrc 的 PATH。非交互 shell 不一定
        // source .bashrc，故再回退检查实际二进制：opencode 在 ~/.opencode/bin，
        // qwen 在 ~/.local/bin，rust（cargo）在 ~/.cargo/bin。
        val curlBin =
            if (id() == "qwen" || id() == "antigravity") {
                "\$HOME/.local/bin"
            } else if (id() == "rust") {
                "\$HOME/.cargo/bin"
            } else if (id() == "just") {
                "/usr/local/bin"
            } else if (id() == "pi") {
                "\$HOME/.pi/agent/bin"
            } else {
                "\$HOME/.opencode/bin"
            }
        return "if command -v " +
            check() +
            " >/dev/null 2>&1 || [ -x \"" +
            curlBin +
            "/" +
            check() +
            "\" ]; " +
            "then echo " +
            id() +
            "=1; else echo " +
            id() +
            "=0; fi"
    }
    return "command -v " + check() + " >/dev/null 2>&1 && echo " + id() + "=1 || echo " + id() + "=0"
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
fun Toolbox.Tool.launchCommand(): String? =
    if (kind() == Toolbox.Kind.CURL) {
        when (id()) {
            "opencode" -> "\"\$HOME/.opencode/bin/opencode\""
            "qwen" -> "\"\$HOME/.local/bin/qwen\""
            "antigravity" -> "\"\$HOME/.local/bin/agy\""
            else -> throw IllegalStateException("未处理的 curl agent: " + id())
        }
    } else {
        check()
    }
