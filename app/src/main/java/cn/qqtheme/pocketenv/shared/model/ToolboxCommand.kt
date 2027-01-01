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

/** 把用户选中的下载源转成命令后缀；空/空白返回空串。 */
internal fun sourceArg(sourceUrl: String?): String = if (sourceUrl.isNullOrBlank()) "" else " " + Shell.quote(sourceUrl.trim())

/** 全局 npm 安装命令：装完后对未注册 bin 的包补建 `/usr/local/bin` 软链。 */
internal fun npmInstallCommand(
    pkg: String,
    bin: String,
): String {
    // 兜底软链路径用 npm 实际落地的包目录名。scoped 包会剥掉 scope（如
    // @scope/foo 落地为 node_modules/foo），故取最后一个 / 之后的包名部分；
    // 非 scoped 包该表达式原样返回包名
    val pkgDir = pkg.substring(pkg.lastIndexOf('/') + 1)
    return "ubox-install npm " +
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

/** npm 安装命令：装完后对未注册 bin 的包补建 `/usr/local/bin` 软链。 */
internal fun Toolbox.Tool.npmInstallCommand(): String = npmInstallCommand(packages()[0], check() ?: packages()[0])

/** 全局 npm 卸载基础命令：清包与 install 阶段补建的软链。 */
internal fun npmRemoveCommand(
    packageNames: List<String>,
    bin: String,
): String = "ubox-install npm-remove " + packageNames.joinToString(" ") + " ; rm -f /usr/local/bin/" + bin

/** npm 卸载基础命令：清包与 install 阶段补建的软链。 */
internal fun Toolbox.Tool.npmRemoveBaseCommand(): String = npmRemoveCommand(packages().toList(), check() ?: packages()[0])

/** 工具命令状态检测片段：有 PATH 命令或回退二进制目录即视为已安装。 */
internal fun Toolbox.Tool.curlStatusCommand(binDir: String): String =
    "if command -v " +
        check() +
        " >/dev/null 2>&1 || [ -x \"" +
        binDir +
        "/" +
        check() +
        "\" ]; " +
        "then echo " +
        id() +
        "=1; else echo " +
        id() +
        "=0; fi"

/**
 * 安装命令。[sourceUrl] 为用户选中的下载源（目录或完整文件地址），为空时
 * 使用脚本内置的国内源顺序；Node.js / Python 选中后只使用该源不切换兜底，
 * 其余直装工具优先尝试选中的源，失败自动回退。
 */
fun Toolbox.Tool.installCommand(sourceUrl: String? = null): String {
    val source = sourceArg(sourceUrl)
    TOOL_COMMAND_SPECS[id()]?.install?.let { return it(this, source) }
    return defaultInstallCommand(source)
}

/** 未声明专属契约的工具按安装类型走通用安装命令。 */
private fun Toolbox.Tool.defaultInstallCommand(source: String): String =
    when (kind()) {
        Toolbox.Kind.APT -> "ubox-install apt " + packages().joinToString(" ")
        Toolbox.Kind.NPM -> npmInstallCommand()
        Toolbox.Kind.UV -> "ubox-install uv" + source
        Toolbox.Kind.GO -> "ubox-install go" + source
        Toolbox.Kind.GO_INSTALL ->
            // 产物落 /usr/local/bin（已在 PATH），避免 ~/go/bin 未进 PATH 导致装完找不到命令。
            "command -v go >/dev/null 2>&1 || { echo '未找到 Go，请先在设置页「语言运行时」安装 Go' >&2; exit 1; }\n" +
                "GOBIN=/usr/local/bin go install " + packages()[0] + "@latest"
        Toolbox.Kind.GRADLE -> "ubox-install gradle" + source
        Toolbox.Kind.ANDROID_SDK -> "ubox-install android-sdk " + androidSdkVersion() + source
        Toolbox.Kind.ANDROID_NDK -> "ubox-install android-ndk" + source
        Toolbox.Kind.NODE -> "ubox-install node " + ToolboxVersions.nodeVersion(id()) + source
        Toolbox.Kind.PYTHON -> "ubox-install python " + ToolboxVersions.pythonVersion(id()) + source
        Toolbox.Kind.SCRIPT ->
            "command -v node >/dev/null 2>&1 || { echo '未找到 Node.js，请先在设置页「语言运行时」安装 Node.js' >&2; exit 1; }\n" +
                "[ -f /usr/local/lib/ubox/gen-image-mcp.cjs ] || { echo '未找到 Gen Image 服务脚本，请重装应用'; exit 1; }\n" +
                "echo 已安装 Gen Image（应用内置服务脚本）"
        Toolbox.Kind.CURL ->
            // 官方安装脚本默认按 bash 执行；需要 POSIX sh 或直装二进制的工具在专属契约中覆盖。
            "curl -fL --progress-bar " + packages()[0] + " | bash"
        Toolbox.Kind.COMING_SOON -> throw IllegalStateException("工具尚未开放安装: " + id())
        else -> throw IllegalStateException("未处理的安装类型: " + kind())
    }

/** 更新命令：优先使用工具自带的更新子命令，未提供时回退为重新执行安装命令。 */
fun Toolbox.Tool.updateCommand(): String = TOOL_COMMAND_SPECS[id()]?.update?.invoke(this) ?: installCommand()

/**
 * 安装前先探测：已安装则打印跳过提示并成功退出，未安装才执行 [installCommand]。
 *
 * <p>供安装向导的 Node.js / Python 使用，避免用户已经装好运行时仍重复安装。
 * Node.js / Python 以任意可用运行时（`node -v` / `python3 --version`）为准，
 * 不要求匹配设置页默认版本。
 */
fun Toolbox.Tool.installIfMissingCommand(): String {
    val installed =
        when (kind()) {
            Toolbox.Kind.NODE -> "node -v >/dev/null 2>&1"
            Toolbox.Kind.PYTHON -> "python3 --version >/dev/null 2>&1"
            else -> "{ " + statusCheck() + "; } | grep -q '^" + id() + "=1$'"
        }
    return "if " + installed + "; then echo '已安装，跳过'; else " + installCommand() + "; fi"
}

/** Playwright 支持的浏览器（配置菜单、下载命令与安装状态检测共用同一取值域）。 */
internal val PLAYWRIGHT_BROWSERS = listOf("chromium", "firefox", "webkit")

/** Playwright MCP `--browser` 参数取值：内部 chromium 在 MCP CLI 中对应 chrome。 */
internal val PLAYWRIGHT_MCP_BROWSERS = mapOf("chromium" to "chrome", "firefox" to "firefox", "webkit" to "webkit")

/** 浏览器自动化 MCP 支持的设备名称（`--device` 参数）。 */
internal val PLAYWRIGHT_DEVICES =
    listOf(
        "iPhone 15",
        "iPhone 15 Pro Max",
        "iPad Pro 11",
        "Pixel 7",
        "Desktop Chrome",
        "Desktop Firefox",
        "Desktop Safari",
    )

/** 设备名称下拉默认值。 */
internal val DEFAULT_PLAYWRIGHT_DEVICE = PLAYWRIGHT_DEVICES.first()

/** Chromium 无头 shell 的 PATH 入口软链：让按「系统 chrome」探测的自动化流程识别为已安装。 */
internal const val PLAYWRIGHT_CHROME_LINK = "/usr/local/bin/chrome"

/** Playwright 无头浏览器缓存根目录（shell 文本）：状态检测、卸载清理与 chrome 软链共用同一来源。 */
internal const val PLAYWRIGHT_CACHE_DIR = "\$HOME/.cache/ms-playwright"

/** pnpm 独立版安装根目录候选（shell 文本）：官方脚本默认 `~/.local/share/pnpm` 与 v10 旧布局 `~/.pnpm`。 */
internal val PNPM_HOME_CANDIDATES = listOf("\$HOME/.local/share/pnpm", "\$HOME/.pnpm")

/** pnpm 二进制候选：v11+ 软链进 `home/bin`、v10 直落 `home` 下，安装定位、状态探测与卸载清理共用。 */
internal val PNPM_BIN_CANDIDATES =
    PNPM_HOME_CANDIDATES.flatMap { home ->
        listOf(home + "/bin/pnpm", home + "/pnpm")
    }

/** pnpm 的 PATH 入口软链（复用 uv 经验：官方脚本写的 rc PATH 在非交互 shell 不生效）。 */
internal const val PNPM_BIN_LINK = "/usr/local/bin/pnpm"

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
 * Chromium 装完补建 [PLAYWRIGHT_CHROME_LINK] 软链，指向最新无头 shell 二进制。
 */
fun playwrightBrowserInstallCommand(
    browser: String,
    mirrorHost: String?,
): String {
    // browser 直接拼进 shell 命令，白名单外的值一律拒绝（当前输入域封闭，防未来扩大时注入）
    check(browser in PLAYWRIGHT_BROWSER_WHITELIST) { "未支持的 Playwright 浏览器: " + browser }
    val env = if (mirrorHost.isNullOrBlank()) "" else "PLAYWRIGHT_DOWNLOAD_HOST=" + Shell.quote(mirrorHost) + " "
    val channel = if (browser == "chromium") "--only-shell " else ""
    val command = env + "playwright install --with-deps " + channel + browser
    if (browser != "chromium") return command
    // 按「系统 chrome」探测是否可用的自动化流程（部分浏览器技能 / E2E 工具）需要 PATH 里有 chrome：
    // 无头 shell 落地后取最新 revision 的二进制建软链；只接管 [PLAYWRIGHT_CHROME_LINK] 这一个落点。
    // 两个候选名（headless shell 现行名与旧命名）分列两个 glob，不用 bash 花括号展开，POSIX sh 可用。
    // [ -e ] 跟随链接：槽位为空或悬空才接管，不覆盖用户自装的有效 chrome。
    return command +
        " && { b=\$(ls -d \"" + PLAYWRIGHT_CACHE_DIR + "\"/chromium_headless_shell-*/chrome-linux/headless_shell" +
        " \"" + PLAYWRIGHT_CACHE_DIR + "\"/chromium_headless_shell-*/chrome-linux/chrome 2>/dev/null | sort -V | tail -n 1);" +
        " if [ -n \"\$b\" ]; then" +
        " if [ -e " + PLAYWRIGHT_CHROME_LINK + " ]; then echo chrome 槽位已占用，跳过创建软链;" +
        " else ln -sf \"\$b\" " + PLAYWRIGHT_CHROME_LINK + " && echo 已为 chrome 创建命令链接; fi;" +
        " else echo 未找到 Chromium 无头 shell 二进制; fi; }"
}

/**
 * 按浏览器卸载命令（配置弹窗行内「卸载」用）：只清理该浏览器缓存目录，
 * Chromium 额外清理指向缓存的 [PLAYWRIGHT_CHROME_LINK] 软链，不动其他浏览器与主包。
 */
fun playwrightBrowserRemoveCommand(browser: String): String {
    check(browser in PLAYWRIGHT_BROWSER_WHITELIST) { "未支持的 Playwright 浏览器: " + browser }
    val prefixes = if (browser == "chromium") listOf("chromium-", "chromium_headless_shell-") else listOf("$browser-")
    val targets = prefixes.joinToString(" ") { "\"" + PLAYWRIGHT_CACHE_DIR + "/" + it + "\"*" }
    val chromeLink = if (browser == "chromium") playwrightChromeLinkCleanup() else ""
    return "rm -rf " + targets + chromeLink + " && echo 已卸载 " + browser
}

/** 仅在软链指向 Playwright 缓存时清理 chrome 入口，避免误伤用户自装的有效 chrome。 */
internal fun playwrightChromeLinkCleanup(): String =
    " ; [ -L " + PLAYWRIGHT_CHROME_LINK + " ] && { case \"\$(readlink " + PLAYWRIGHT_CHROME_LINK +
        " 2>/dev/null)\" in \"" + PLAYWRIGHT_CACHE_DIR + "/\"*) rm -f " + PLAYWRIGHT_CHROME_LINK + ";; esac; }"

fun Toolbox.Tool.removeCommand(): String {
    TOOL_COMMAND_SPECS[id()]?.remove?.let { return it(this) }
    return defaultRemoveCommand()
}

/** 未声明专属契约的工具按安装类型走通用卸载命令。 */
private fun Toolbox.Tool.defaultRemoveCommand(): String =
    when (kind()) {
        Toolbox.Kind.APT -> "ubox-install apt-remove " + packages().joinToString(" ")
        Toolbox.Kind.NPM -> npmRemoveBaseCommand()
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
        Toolbox.Kind.NODE -> "ubox-install node " + ToolboxVersions.nodeVersion(id()) + " remove"
        Toolbox.Kind.PYTHON -> "ubox-install python " + ToolboxVersions.pythonVersion(id()) + " remove"
        Toolbox.Kind.SCRIPT ->
            // 连接器服务脚本随 rootfs 常驻（每次会话刷新），卸载只清启动器、旧 npm 包残留与各智能体注册。
            "rm -f /usr/local/bin/gen-image-mcp " + ToolboxMcp.GEN_IMAGE_LAUNCHER +
                " ; ubox-install npm-remove gen-image-mcp" +
                " ; " + Toolbox.mcpRemoveScript("gen-image")
        Toolbox.Kind.CURL ->
            // 每种 curl 脚本安装的工具安装位置不同，必须显式给出卸载命令，
            // 兜底抛错以免新工具误用别的工具的卸载逻辑
            throw IllegalStateException("未处理的 curl 卸载工具: " + id())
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
    TOOL_COMMAND_SPECS[id()]?.status?.let { return it(this) }
    return defaultStatusCheck()
}

/** 未配置专属 [ToolCommandSpec] 时按 [Toolbox.Kind] 查表生成状态检测脚本；表内无该 kind 时按 [Toolbox.Tool.check] 命令名兜底。 */
private fun Toolbox.Tool.defaultStatusCheck(): String =
    DEFAULT_STATUS_CHECKS[kind()]?.invoke(this)
        ?: "command -v " + check() + " >/dev/null 2>&1 && echo " + id() + "=1 || echo " + id() + "=0"

/** 默认状态检测脚本表（`Kind` → 脚本生成函数），与 `TOOL_COMMAND_SPECS` 的按 id 覆写互补。 */
private val DEFAULT_STATUS_CHECKS: Map<Toolbox.Kind, (Toolbox.Tool) -> String> =
    mapOf(
        // 安装能力未开放，状态恒为未安装，避免向 guest 下发空命令
        Toolbox.Kind.COMING_SOON to { tool -> "echo " + tool.id() + "=0" },
        // 凭据配置入口无安装物，状态恒为未安装
        Toolbox.Kind.CREDENTIALS to { tool -> "echo " + tool.id() + "=0" },
        Toolbox.Kind.APT to ::aptStatusCheck,
        // uv 官方脚本装到 ~/.local/bin（不在非交互 shell 的 PATH），补软链前
        // command -v uv 可能找不到，故再回退检查 ~/.local/bin/uv 是否存在。
        Toolbox.Kind.UV to { tool -> pathStatusCheck(tool, "uv", "\"\$HOME/.local/bin/uv\"") },
        // Go tarball 装到 /usr/local/go 并软链 go 到 /usr/local/bin。软链在 PATH 里，
        // command -v go 通常能命中；再回退检查 /usr/local/go/bin/go 兜底。
        Toolbox.Kind.GO to { tool -> pathStatusCheck(tool, "go", "/usr/local/go/bin/go") },
        // Gradle 解压到 /usr/local/gradle 并软链 gradle 到 /usr/local/bin。软链在
        // PATH 里，command -v gradle 通常能命中；再回退检查实际目录兜底。
        Toolbox.Kind.GRADLE to { tool -> pathStatusCheck(tool, "gradle", Toolbox.GRADLE_HOME + "/bin/gradle") },
        // 每个版本装在独立目录，可并存；同时兼容旧版直接解压到 /usr/local 的安装。
        Toolbox.Kind.NODE to ::nodeStatusCheck,
        // 每个版本装在独立目录，可并存；同时兼容手动安装到 PATH 的同版本 python3。
        Toolbox.Kind.PYTHON to ::pythonStatusCheck,
        // SDK 装在 /opt/android-sdk，aapt2 等原生工具在 build-tools 目录里。
        // 直接查固定路径：非交互 shell 不一定加载 /etc/profile.d 的 PATH。
        Toolbox.Kind.ANDROID_SDK to ::androidSdkStatusCheck,
        // NDK 装在 $ANDROID_HOME/ndk/<版本>，arm64 宿主工具链在 prebuilt/linux-arm64。
        Toolbox.Kind.ANDROID_NDK to { tool ->
            singlePathStatusCheck(tool, "/opt/android-sdk/ndk/${ToolboxVersions.ANDROID_NDK}/toolchains/llvm/prebuilt/linux-arm64/bin/clang")
        },
        // 脚本连接器随 rootfs 常驻，可用性取决于服务脚本与 Node 运行时是否都在；
        // gen-image 另需启动器存在——启动器只由「配置」写入，缺失时智能体启动即 spawn ENOENT。
        Toolbox.Kind.SCRIPT to ::scriptStatusCheck,
        // curl 脚本装到各自目录并把该目录写进 .bashrc 的 PATH。非交互 shell 不一定
        // source .bashrc，故再回退检查实际二进制：opencode 在 ~/.opencode/bin，
        // qwen 在 ~/.local/bin，rust（cargo）在 ~/.cargo/bin。
        Toolbox.Kind.CURL to ::curlStatusCheck,
    )

/** apt 工具：按包名逐个查询 dpkg 状态，全部 installed 才算已安装。 */
private fun aptStatusCheck(tool: Toolbox.Tool): String =
    "n=\$(dpkg-query -W -f='\${db:Status-Status}\\n' " +
        tool.packages().joinToString(" ") +
        " 2>/dev/null | grep -c '^installed\$'); [ \"\$n\" = " +
        tool.packages().size +
        " ] && echo " +
        tool.id() +
        "=1 || echo " +
        tool.id() +
        "=0"

/** 生成「条件成立输出 `<id>=1`，否则输出 `<id>=0`」的 shell 片段。 */
private fun statusFlag(
    tool: Toolbox.Tool,
    condition: String,
): String = "if " + condition + "; then echo " + tool.id() + "=1; else echo " + tool.id() + "=0; fi"

/** 「PATH 命中 [binary] 或回退路径 [fallbackPath] 可执行即已安装」的状态检测脚本。 */
private fun pathStatusCheck(
    tool: Toolbox.Tool,
    binary: String,
    fallbackPath: String,
): String = statusFlag(tool, "command -v " + binary + " >/dev/null 2>&1 || [ -x " + fallbackPath + " ]")

/** 「固定路径 [path] 可执行即已安装」的状态检测脚本。 */
private fun singlePathStatusCheck(
    tool: Toolbox.Tool,
    path: String,
): String = statusFlag(tool, "[ -x " + path + " ]")

/** Node 版本工具：按版本目录探测，并兼容 PATH 上同版本的 node。 */
private fun nodeStatusCheck(tool: Toolbox.Tool): String {
    val version = ToolboxVersions.nodeVersion(tool.id())
    return statusFlag(
        tool,
        "[ -x /opt/node/v$version/bin/node ]" +
            " || { command -v node >/dev/null 2>&1 && [ \"\$(node -v 2>/dev/null)\" = \"v$version\" ]; }",
    )
}

/** Python 版本工具：按版本目录探测，并兼容 PATH 上同版本的 python3。 */
private fun pythonStatusCheck(tool: Toolbox.Tool): String {
    val version = ToolboxVersions.pythonVersion(tool.id())
    return statusFlag(
        tool,
        "[ -x /opt/python/v$version/bin/python3 ]" +
            " || { command -v python3 >/dev/null 2>&1 && [ \"\$(python3 --version 2>/dev/null)\" = \"Python $version\" ]; }",
    )
}

/** Android SDK：build-tools 的 aapt2 与对应 platforms 目录都存在才算已安装。 */
private fun androidSdkStatusCheck(tool: Toolbox.Tool): String {
    val bt = tool.androidSdkVersion() + ".0.0"
    return statusFlag(
        tool,
        "[ -x /opt/android-sdk/build-tools/$bt/aapt2 ]" +
            " && [ -d /opt/android-sdk/platforms/${tool.androidSdkPlatformDir()} ]",
    )
}

/** 脚本连接器：服务脚本、Node 运行时与 gen-image 启动器都存在才算已安装。 */
private fun scriptStatusCheck(tool: Toolbox.Tool): String =
    "[ -f /usr/local/lib/ubox/gen-image-mcp.cjs ] && command -v node >/dev/null 2>&1" +
        " && [ -x " + ToolboxMcp.GEN_IMAGE_LAUNCHER + " ]" +
        " && echo " +
        tool.id() +
        "=1 || echo " +
        tool.id() +
        "=0"

/** curl 安装类工具：按各自落盘目录回退检查实际二进制（opencode/qwen/rust/pi 各不相同）。 */
private fun curlStatusCheck(tool: Toolbox.Tool): String {
    val curlBin =
        when (tool.id()) {
            "qwen", "antigravity" -> "\$HOME/.local/bin"
            "rust" -> "\$HOME/.cargo/bin"
            "pi" -> "\$HOME/.pi/agent/bin"
            else -> "\$HOME/.opencode/bin"
        }
    return tool.curlStatusCommand(curlBin)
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
fun Toolbox.Tool.launchCommand(): String? {
    TOOL_COMMAND_SPECS[id()]?.launch?.let { return it(this) }
    if (kind() == Toolbox.Kind.CURL) throw IllegalStateException("未处理的 curl agent: " + id())
    return check()
}

/**
 * 返回该智能体的 ACP 模式启动命令（guest 内 stdio JSON-RPC 服务端，由派活工作台拉起）。
 *
 * <p>不支持 ACP 的智能体返回 null；命令经 `/bin/bash -lc` 执行，故 curl 装的
 * opencode 同样用绝对路径。
 */
fun Toolbox.Tool.acpLaunchCommand(): String? = TOOL_COMMAND_SPECS[id()]?.acp?.invoke(this)
