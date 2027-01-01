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

import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.ToolboxMcp
import cn.qqtheme.pocketenv.shared.model.acpLaunchCommand
import cn.qqtheme.pocketenv.shared.model.installCommand
import cn.qqtheme.pocketenv.shared.model.installIfMissingCommand
import cn.qqtheme.pocketenv.shared.model.launchCommand
import cn.qqtheme.pocketenv.shared.model.removeCommand
import cn.qqtheme.pocketenv.shared.model.statusCheck
import cn.qqtheme.pocketenv.shared.model.updateCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** 工具目录的关键形态回归：分组结构、安装/初始化命令、状态检测与连接器识别。 */
class ToolboxTest {
    private fun tool(id: String): Toolbox.Tool = Toolbox.find(id) ?: throw IllegalArgumentException("无此工具: $id")

    private fun sectionOf(id: String): Toolbox.Section = Toolbox.SECTIONS.first { section -> section.tools().any { it.id() == id } }

    @Test
    fun `ACP 智能体清单包含 opencode 与 dsh 且启动命令正确`() {
        assertEquals(setOf("opencode", "dsh"), Toolbox.acpAgents().map { it.id() }.toSet())
        assertEquals("\"\$HOME/.opencode/bin/opencode\" acp", tool("opencode").acpLaunchCommand())
        assertEquals("dsh --profile acp", tool("dsh").acpLaunchCommand())
    }

    private fun assertStatusContract(
        tool: Toolbox.Tool,
        expectedBinary: String? = null,
    ) {
        val status = tool.statusCheck()
        assertTrue("${tool.id()} 状态检测应输出 ${tool.id()}=1", status.contains("echo ${tool.id()}=1"))
        assertTrue("${tool.id()} 状态检测应输出 ${tool.id()}=0", status.contains("echo ${tool.id()}=0"))
        if (expectedBinary != null) {
            assertTrue("${tool.id()} 状态检测应检查 $expectedBinary", status.contains(expectedBinary))
        }
    }

    private fun assertInstallContract(
        tool: Toolbox.Tool,
        vararg expectedTokens: String,
    ) {
        val command = tool.installCommand()
        assertTrue("${tool.id()} 应能生成安装命令", command.isNotBlank())
        for (token in expectedTokens) {
            assertTrue("${tool.id()} 安装命令应包含 $token", command.contains(token))
        }
    }

    private fun assertRemoveContract(
        tool: Toolbox.Tool,
        vararg expectedTokens: String,
    ) {
        val command = tool.removeCommand()
        assertTrue("${tool.id()} 应能生成卸载命令", command.isNotBlank())
        for (token in expectedTokens) {
            assertTrue("${tool.id()} 卸载命令应包含 $token", command.contains(token))
        }
    }

    private fun assertComingSoon(tool: Toolbox.Tool) {
        val status = tool.statusCheck()
        assertTrue("${tool.id()} 应恒为未安装", status.contains("echo ${tool.id()}=0"))
        assertFalse("${tool.id()} 不应被判定为已安装", status.contains("${tool.id()}=1"))
        assertTrue("${tool.id()} 不应提供安装命令", runCatching { tool.installCommand() }.isFailure)
    }

    @Test
    fun `apt 安装命令包含全部包名`() {
        val net = tool("net")
        assertInstallContract(net, "apt", "curl", "wget", "ca-certificates", "dnsutils", "net-tools")
    }

    @Test
    fun `初始化命令合并三组并去重`() {
        // 常用命令 + 网络命令 + Git 合成一次安装清单；ca-certificates 重复出现只保留一次
        val command = Toolbox.onboardingInstallCommand()
        val packages =
            listOf(
                "curl",
                "wget",
                "ca-certificates",
                "dnsutils",
                "net-tools",
                "less",
                "tree",
                "zip",
                "unzip",
                "xz-utils",
                "jq",
                "yq",
                "fzf",
                "ripgrep",
                "fd-find",
                "file",
                "git",
            )
        for (pkg in packages) {
            assertTrue("初始化命令应包含 $pkg", command.contains(pkg))
        }
        assertEquals("ca-certificates 应去重", 1, Regex("\\bca-certificates\\b").findAll(command).count())
        assertTrue("应按包探测是否已安装", command.contains("dpkg-query"))
        assertTrue("只安装缺失的包", command.contains("ubox-install apt"))
    }

    @Test
    fun `git 状态检测输出键值对`() {
        assertStatusContract(tool("git"), "git")
    }

    @Test
    fun `环境页分区顺序与工具归属`() {
        assertEquals(
            "环境页分区顺序",
            listOf("sys", "git", "node", "uv", "androidsdk", "mysql57", "dnsmasq"),
            Toolbox.SECTIONS.map { it.tools().first().id() },
        )
        assertEquals(
            "常用工具依次为系统命令、文件命令、网络命令与编辑命令",
            listOf("sys", "cli", "net", "edit"),
            Toolbox.SECTIONS[0].tools().map { it.id() },
        )
        assertEquals(
            "版本工具依次为 Git、Gitee、GitHub、Gitea、Forgejo",
            listOf("git", "gitee", "github", "gitea", "forgejo"),
            Toolbox.SECTIONS[1].tools().map { it.id() },
        )
        val build = sectionOf("uv").tools().map { it.id() }
        assertTrue("uv 应归入构建与包管理", "uv" in build)
        assertTrue(
            "Android SDK 应归入客户端开发",
            sectionOf("androidsdk").tools().map { it.id() }.containsAll(listOf("androidsdk", "androidsdk37")),
        )
    }

    /** 环境页工具卡归属契约：同一工具至多属于一个分区，跨分区重复即 UI 缺陷。 */
    @Test
    fun `工具 id 在环境页各分区不重复`() {
        val seen = mutableMapOf<String, MutableList<String>>()
        for (section in Toolbox.SECTIONS + Toolbox.NETWORK_SECTION) {
            for (tool in section.tools()) {
                seen.getOrPut(tool.id()) { mutableListOf() }.add(section.titleKey())
            }
        }
        val duplicated = seen.filterValues { it.size > 1 }
        assertEquals("同一工具不应出现在多个分区", emptyMap<String, MutableList<String>>(), duplicated)
    }

    @Test
    fun `官方脚本智能体安装命令与排位`() {
        val ocr = tool("open-code-review")
        // 分组顺序：智能体基底（dsh、pi）、编程智能体、业务智能体；Open Code Review 与 ainovel-cli 归入业务智能体
        val agents = Toolbox.aiAgents().map { it.id() }
        assertEquals(
            "智能体基底分组顺序：dsh、pi",
            listOf("dsh", "pi"),
            Toolbox.AGENT_OS_SECTION.tools().map { it.id() },
        )
        // Qoder CLI 双版本与 Trae CLI 排在 QwenCode 之前
        assertEquals("qodercn 应排在 qodercli 之前", "qodercli", agents[agents.indexOf("qodercn") + 1])
        assertEquals("qodercli 应排在 trae 之前", "trae", agents[agents.indexOf("qodercli") + 1])
        assertEquals("trae 应排在 QwenCode 之前", "qwen", agents[agents.indexOf("trae") + 1])
        assertEquals("QwenCode 应排在 MiMoCode 之前", "mimo", agents[agents.indexOf("qwen") + 1])
        assertEquals("MiMoCode 应排在 CodeWhale 之前", "codewhale", agents[agents.indexOf("mimo") + 1])
        assertEquals("Kiro CLI 应排在 Kilo Code 之后", "kiro", agents[agents.indexOf("kilo") + 1])
        assertEquals("Grok Build 应排在 Kiro CLI 之后", "grok", agents[agents.indexOf("kiro") + 1])
        assertEquals("CodeBuddy 应排在 Grok Build 之后", "codebuddy", agents[agents.indexOf("grok") + 1])
        assertEquals(
            "codewhale",
            Toolbox.AI_AGENT_SECTION
                .tools()
                .last()
                .id(),
        )
        assertEquals("open-code-review", Toolbox.OTHER_AGENT_SECTION.tools()[0].id())
        assertEquals("ainovel-cli", Toolbox.OTHER_AGENT_SECTION.tools()[1].id())
        // 官方安装脚本走 POSIX sh，并显示下载进度
        assertInstallContract(ocr, "https://open-codereview.ai/install.sh", "| sh")
        assertFalse("curl 类不依赖 node", ocr.needsNode())
        assertStatusContract(ocr, "command -v ocr")
        // 卸载：官方脚本只落 /usr/local/bin/ocr 单个二进制；运行时数据 ~/.ocr 交弹窗清理
        assertTrue(
            "Open Code Review 用户数据目录",
            ocr
                .userData()
                ?.toList()
                .orEmpty()
                .contains("\$HOME/.ocr"),
        )
        assertRemoveContract(ocr, "/usr/local/bin/ocr")
        assertFalse("卸载不应误删用户数据", ocr.removeCommand().contains("rm -rf \"\$HOME/.ocr\""))
        // 配置入口为占位：进 CONFIGURABLE 后已安装可显示配置按钮
        assertTrue("open-code-review" in cn.qqtheme.pocketenv.settings.ui.CONFIGURABLE)
        // ainovel-cli：官方安装脚本走 POSIX sh；运行时数据 ~/.ainovel 交弹窗清理
        val ainovel = tool("ainovel-cli")
        assertInstallContract(
            ainovel,
            "https://raw.githubusercontent.com/voocel/ainovel-cli/main/scripts/install.sh",
            "| sh",
        )
        assertTrue(
            "ainovel-cli 用户数据目录",
            ainovel
                .userData()
                ?.toList()
                .orEmpty()
                .contains("\$HOME/.ainovel"),
        )
        assertStatusContract(ainovel, "command -v ainovel-cli")
    }

    @Test
    fun `Pi 安装与更新命令并归入智能体基底`() {
        val pi = tool("pi")
        assertInstallContract(pi, "https://pi.dev/install.sh")
        assertTrue("更新应使用自带 update 子命令", pi.updateCommand().contains("pi update"))
        assertStatusContract(pi, "pi")
        assertTrue("状态检测覆盖管理式安装目录", pi.statusCheck().contains("\$HOME/.pi/agent/bin"))
        assertTrue(
            "Pi 用户数据目录",
            pi
                .userData()
                ?.toList()
                .orEmpty()
                .contains("\$HOME/.pi"),
        )
        assertTrue("pi 应位于智能体基底分组", pi in Toolbox.AGENT_OS_SECTION.tools())
        assertFalse("pi 不应位于编程智能体分组", pi in Toolbox.AI_AGENT_SECTION.tools())
    }

    @Test
    fun `智能体更新命令优先使用自带子命令其余回退重装`() {
        assertTrue("opencode 应走自带升级子命令", tool("opencode").updateCommand().contains("opencode") && tool("opencode").updateCommand().contains("upgrade"))
        assertTrue("pi 应走自带 update 子命令", tool("pi").updateCommand().contains("pi update"))
        assertEquals(tool("claude").installCommand(), tool("claude").updateCommand())
    }

    @Test
    fun `nginx 走apt安装且已安装后可配置`() {
        val nginx = tool("nginx")
        assertInstallContract(nginx, "apt", "nginx")
        assertRemoveContract(nginx, "nginx")
        assertEquals("nginx 应单独归入网络服务工具分区", listOf("nginx"), Toolbox.NETWORK_SECTION.tools().map { it.id() })
        assertTrue("网络服务工具分区应纳入状态检测", Toolbox.ALL_SECTIONS.any { it === Toolbox.NETWORK_SECTION })
        assertTrue("状态检测应包含 nginx", Toolbox.statusScript().contains("nginx"))
    }

    @Test
    fun `终端执行的 curl 安装命令都显示进度`() {
        // 终端里 curl 默认在非 tty 下不打印进度，安装脚本必须显式 --progress-bar；
        // 不按内部类型过滤：尝试生成安装命令，无法生成（占位/仅配置）的跳过。
        val offenders =
            Toolbox.SECTIONS
                .flatMap { it.tools().toList() }
                .mapNotNull { tool ->
                    val command = runCatching { tool.installCommand() }.getOrNull() ?: return@mapNotNull null
                    tool.id() to command
                }.filter { (_, command) -> command.lines().any(::lacksProgressBar) }
        assertTrue("以下 curl 安装命令缺少 --progress-bar：$offenders", offenders.isEmpty())
    }

    @Test
    fun `Gitea 下载官方arm64二进制且已安装后可配置`() {
        val gitea = tool("gitea")
        // 官方无安装脚本：下载 latest 版本 arm64 单二进制并自检可执行；版本升级需同步 url
        // 安装命令在终端执行，需打印下载进度与前后提示，不再静默下载
        val command = gitea.installCommand()
        assertInstallContract(gitea, "https://dl.gitea.com/gitea/28.5.0/gitea-28.5.0-linux-arm64", "/usr/local/bin/gitea")
        assertTrue("落 /usr/local/bin 并赋予执行权限", command.contains("chmod +x /usr/local/bin/gitea"))
        assertTrue("应自检版本", command.contains("gitea --version"))
        assertTrue("应打印安装产物大小", command.contains("ls -lh /usr/local/bin/gitea"))
        assertFalse("curl 类不依赖 node", gitea.needsNode())
        assertStatusContract(gitea, "gitea")
        assertRemoveContract(gitea, "/usr/local/bin/gitea")
        assertTrue("gitea 已安装后可配置", "gitea" in cn.qqtheme.pocketenv.settings.ui.CONFIGURABLE)
    }

    @Test
    fun `Forgejo 未实装且不进配置入口`() {
        val forgejo = tool("forgejo")
        assertComingSoon(forgejo)
        assertFalse("未实装条目不进配置入口", "forgejo" in cn.qqtheme.pocketenv.settings.ui.CONFIGURABLE)
    }

    @Test
    fun `配置占位入口是已安装可配置子集`() {
        // 配置占位入口只应出现在 CONFIGURABLE（已安装可配置）成员上，防两集合漂移
        assertTrue(
            cn.qqtheme.pocketenv.settings.ui.CONFIG_PLACEHOLDER.all {
                it in cn.qqtheme.pocketenv.settings.ui.CONFIGURABLE
            },
        )
        // Node.js / Python 配置入口已提升到父卡，子版本卡不再显示配置按钮
        for (id in listOf("node", "node24", "node26", "python", "python313", "python314", "python315")) {
            assertFalse("$id 不应作为子卡配置入口", id in cn.qqtheme.pocketenv.settings.ui.CONFIGURABLE)
        }
    }

    @Test
    fun `PlaywrightMCP连接器复用环境页Playwright且注册映射齐备`() {
        val mcp = Toolbox.MCP_SECTION.tools()
        assertEquals(
            "MCP 连接器依次为 Gen Image、AI 搜索、Playwright MCP、视频编辑、Sculta 3D",
            listOf("gen-image", "ai-search-mcp", "playwright-mcp", "ffmpeg-skill", "sculta-3d"),
            mcp.map { it.id() },
        )
        val connector = tool("playwright-mcp")
        // Playwright >=1.62 主包自带 `playwright mcp` 子命令：连接器复用主包，
        // 卡片提供安装/重装/卸载；无头浏览器在配置弹窗按源下载
        assertFalse(
            "不再只保留配置入口",
            cn.qqtheme.pocketenv.settings.ui
                .isConfigOnly(connector),
        )
        assertInstallContract(connector, "npm", "playwright")
        assertRemoveContract(connector, "npm-remove", "playwright")
        assertFalse("复用模式不独立下载，不应有下载源", connector.sources().isNotEmpty())
        // 状态 = Playwright 是否已装（playwright 命令存在），状态 key 即工具 id
        assertStatusContract(connector, "command -v playwright")
        // 注册映射：注册名 playwright（官方约定）、命令复用全局 bin 的 `playwright mcp`；
        // 必须 --headless——只装无头 shell，MCP 默认 headed 会找不到完整 Chromium；
        // 前置脚本自带 Playwright 主包与浏览器安装（prepare 注入，含下载源）
        val script = Toolbox.connectorConfigScript("playwright-mcp", setOf("opencode"))
        assertTrue("应生成注册脚本", script != null && script.contains("playwright mcp --headless"))
        val prepared = Toolbox.connectorConfigScript("playwright-mcp", setOf("opencode"), prepare = "echo hi")
        assertTrue("前置脚本应拼接在注册脚本之前", prepared!!.startsWith("echo hi"))
    }

    @Test
    fun `视频编辑连接器安装注册与路径规整`() {
        val connector = tool("ffmpeg-skill")
        assertTrue(Toolbox.isConnector("ffmpeg-skill"))
        assertInstallContract(connector, "apt", "ffmpeg", "npm", "ffmpeg-skill")
        assertEquals("ffmpeg-skill", connector.check())
        val remove = connector.removeCommand()
        assertRemoveContract(connector, "ffmpeg-skill")
        assertTrue("卸载应撤销智能体注册", remove.contains("mcp remove") && remove.contains("ffmpeg-skill"))
        assertTrue("状态检测应输出 ffmpeg 安装状态", Toolbox.statusScript().contains("ffmpeg=1"))
        // 路径含空格时：CLI 宿主保留 shell 引号，配置型宿主拆成 argv 后去掉引号
        val env = listOf("FFMPEG_SKILL_ROOTS='/root/My Movies'")
        val claude = Toolbox.connectorConfigScript("ffmpeg-skill", setOf("claude"), env)
        assertTrue(
            "CLI 宿主应按 env 包装并注入路径",
            claude!!.contains("-- env FFMPEG_SKILL_ROOTS='/root/My Movies' ffmpeg-skill mcp"),
        )
        val mimo = Toolbox.connectorConfigScript("ffmpeg-skill", setOf("mimo"), env)
        assertTrue(
            "配置型宿主应把带引号路径还原为单个 argv",
            mimo!!.contains("\"command\":[\"env\",\"FFMPEG_SKILL_ROOTS=/root/My Movies\",\"ffmpeg-skill\",\"mcp\"]"),
        )
        assertEquals("/root/Movies", ToolboxMcp.normalizeFfmpegRoots(null))
        assertEquals("/root/Videos", ToolboxMcp.normalizeFfmpegRoots("~/Videos/"))
        assertEquals("/root/clips", ToolboxMcp.normalizeFfmpegRoots("clips"))
    }

    @Test
    fun `客户端开发分区含 Android 与桌面跨平台工具`() {
        val client = sectionOf("androidsdk")
        assertEquals(
            "客户端开发依次为 Android SDK 36/37、NDK、MinGW、Flutter",
            listOf("androidsdk", "androidsdk37", "androidndk", "mingw", "flutter"),
            client.tools().map { it.id() },
        )
        assertComingSoon(Toolbox.find("mingw")!!)
        assertComingSoon(Toolbox.find("flutter")!!)
    }

    @Test
    fun `nginx 归入网络服务工具分区`() {
        assertEquals("nginx 归入网络服务工具分区", listOf("nginx"), Toolbox.NETWORK_SECTION.tools().map { it.id() })
    }

    @Test
    fun `数据服务分区含 Neo4j 与新增占位条目`() {
        val db = sectionOf("mysql57")
        assertEquals(
            "数据服务分区顺序",
            listOf("mysql57", "mysql", "postgres", "redis", "neo4j", "mongodb", "rustfs", "opensearch"),
            db.tools().map { it.id() },
        )
        assertComingSoon(Toolbox.find("neo4j")!!)
        // MySQL 5.7：官方仓库无 arm64 包，保持占位，状态恒未安装，避免被误判已装
        assertComingSoon(Toolbox.require("mysql57"))
    }

    @Test
    fun `数据服务分区新增MongoDB RustFS OpenSearch占位且RabbitMQ移除`() {
        val db = sectionOf("mysql57")
        val ids = db.tools().map { it.id() }
        // MongoDB 排在 neo4j 之后；RustFS/OpenSearch 自其他分区并入；RabbitMQ 整体移除
        assertTrue("MongoDB 应在 neo4j 之后", ids.indexOf("mongodb") > ids.indexOf("neo4j"))
        assertComingSoon(Toolbox.require("mongodb"))
        assertComingSoon(Toolbox.require("rustfs"))
        assertComingSoon(Toolbox.require("opensearch"))
        assertNull("RabbitMQ 应整体移除", Toolbox.find("rabbitmq"))
        assertTrue("Playwright 不再作为环境页工具", Toolbox.find("playwright") == null)
    }

    @Test
    fun `部署与运维分区dnsmasq mkcert实装其余占位`() {
        val deploy = sectionOf("dnsmasq")
        assertEquals(
            "部署与运维分区顺序",
            listOf("dnsmasq", "mkcert", "pyinfra", "ansible", "woodpecker", "rehearse", "actrun"),
            deploy.tools().map { it.id() },
        )
        // dnsmasq 走 apt，mkcert 走 GitHub 单文件下载；二者均已实装
        assertInstallContract(Toolbox.require("dnsmasq"), "apt", "dnsmasq")
        assertStatusContract(Toolbox.require("dnsmasq"), "dpkg-query")
        assertInstallContract(Toolbox.require("mkcert"), "mkcert-v1.4.4-linux-arm64")
        assertStatusContract(Toolbox.require("mkcert"), "mkcert")
        // 其余条目先占位不实现
        for (id in listOf("pyinfra", "ansible", "woodpecker", "rehearse", "actrun")) {
            assertComingSoon(Toolbox.require(id))
        }
        // dnsmasq/mkcert 已装后「配置」仅提示开发中
        val configurable = cn.qqtheme.pocketenv.settings.ui.CONFIGURABLE
        val placeholder = cn.qqtheme.pocketenv.settings.ui.CONFIG_PLACEHOLDER
        assertTrue("dnsmasq 应有配置入口", "dnsmasq" in configurable)
        assertTrue("mkcert 应有配置入口", "mkcert" in configurable)
        assertTrue("dnsmasq 配置应占位提示开发中", "dnsmasq" in placeholder)
        assertTrue("mkcert 配置应占位提示开发中", "mkcert" in placeholder)
    }

    @Test
    fun `智能体分区独立且 find 跨全部分区`() {
        assertEquals(
            "智能页分区顺序：智能体基底、编程智能体、业务智能体",
            listOf("dsh", "opencode", "open-code-review"),
            Toolbox.AGENT_SECTIONS.map { it.tools().first().id() },
        )
        assertTrue(Toolbox.AI_AGENT_SECTION.tools().isNotEmpty())
        for (section in Toolbox.SECTIONS) {
            assertFalse("AI 分区不应混入环境标签", section === Toolbox.AI_AGENT_SECTION)
        }
        // 分区归属：智能体基底为 dsh、pi；编程智能体不含业务智能体；业务智能体恰含二者
        assertEquals(listOf("dsh", "pi"), Toolbox.AGENT_OS_SECTION.tools().map { it.id() })
        val codingIds = Toolbox.AI_AGENT_SECTION.tools().map { it.id() }
        assertEquals(15, codingIds.size)
        assertFalse("dsh 不作为编程智能体", "dsh" in codingIds)
        assertFalse("pi 不作为编程智能体", "pi" in codingIds)
        assertFalse("open-code-review" in codingIds)
        assertFalse("ainovel-cli" in codingIds)
        assertEquals(
            listOf("open-code-review", "ainovel-cli"),
            Toolbox.OTHER_AGENT_SECTION.tools().map { it.id() },
        )
        // find 跨全部分区（含智能体基底与业务智能体分区）
        assertNotNull(Toolbox.find("dsh"))
        assertNotNull(Toolbox.find("claude"))
        assertNotNull(Toolbox.find("git"))
        assertNotNull(Toolbox.find("open-code-review"))
    }

    @Test
    fun `aiAgents 为三个智能体分区合集`() {
        val merged = Toolbox.AGENT_SECTIONS.flatMap { section -> section.tools().map { it.id() } }
        assertEquals(merged, Toolbox.aiAgents().map { it.id() })
    }

    @Test
    fun `连接器检测脚本按注册名生成覆盖全部智能体`() {
        val script = Toolbox.mcpDetectScript("ai-search-mcp")!!
        // CLI 型：mcp list 查注册名，输出 <id>=1/0
        assertTrue("检测脚本应使用注册名 ai-search", script.contains("ai-search"))
        assertTrue("检测脚本应通过 mcp list 查询注册状态", script.contains("mcp list"))
        // qoder 双版本：检测与注册都走各自命令名（qoderclicn / qodercli），均支持 MCP
        assertTrue("qodercn 检测应使用 qoderclicn 命令", script.contains("qoderclicn"))
        assertTrue("qodercli 检测应使用 qodercli 命令", script.contains("qodercli"))
        // antigravity 的 CLI 是 agy，但输出键必须是智能体 id
        assertTrue("antigravity 检测应使用 agy 命令", script.contains("agy"))
        // 配置文件型（opencode/kilo/mimo）：查配置文件中的注册键
        assertTrue("opencode 检测应查配置文件", script.contains("opencode.json"))
        assertTrue("kilo 检测应查配置文件", script.contains("kilo.json"))
        assertTrue("MiMoCode 检测应查配置文件", script.contains("mimocode.json"))
        // 全部 MCP 宿主智能体逐一输出注册状态（MCP_AGENT_IDS 全覆盖，含智能体基底中的 Pi）
        val expectedAgents =
            listOf(
                "opencode",
                "claude",
                "codex",
                "antigravity",
                "copilot",
                "pi",
                "kilo",
                "kiro",
                "grok",
                "codebuddy",
                "qodercn",
                "qodercli",
                "qwen",
                "mimo",
                "codewhale",
            )
        for (id in expectedAgents) {
            assertTrue("缺少 $id 的已注册输出", script.contains("echo $id=1"))
            assertTrue("缺少 $id 的未注册输出", script.contains("echo $id=0"))
        }
        assertTrue("Pi 应支持 MCP 注册", "pi" in Toolbox.MCP_AGENT_IDS)
        assertTrue("MiMoCode 应支持 MCP 注册", "mimo" in Toolbox.MCP_AGENT_IDS)
        assertTrue("MiMoCode 检测应查安装目录", script.contains("mimocode"))
        assertTrue("Kiro CLI 应支持 MCP 注册", "kiro" in Toolbox.MCP_AGENT_IDS)
        assertTrue("Kiro CLI 检测应使用 kiro-cli", script.contains("kiro_bin") && script.contains("kiro-cli"))
        assertTrue("Grok Build 应支持 MCP 注册", "grok" in Toolbox.MCP_AGENT_IDS)
        assertTrue("Grok Build 检测应使用 grok", script.contains("grok_bin"))
        assertTrue("CodeWhale 应支持 MCP 注册", "codewhale" in Toolbox.MCP_AGENT_IDS)
        assertTrue("CodeWhale 检测应使用 codewhale", script.contains("codewhale_bin"))
        assertTrue("Pi 检测应使用 pi", script.contains("pi_bin"))
        assertFalse("dsh 不支持 MCP 注册", "dsh" in Toolbox.MCP_AGENT_IDS)
        assertEquals("MCP 勾选列表与注册脚本同源", Toolbox.MCP_AGENT_IDS, Toolbox.mcpAgents().map { it.id() })
        assertNull("未知连接器无检测脚本", Toolbox.mcpDetectScript("mysql"))
    }

    @Test
    fun `projectAgents 只包含编程智能体分组`() {
        val ids = Toolbox.projectAgents().map { it.id() }
        assertEquals(15, ids.size)
        assertEquals("opencode", ids.first())
        assertEquals(Toolbox.AI_AGENT_SECTION.tools().map { it.id() }, ids)
        assertFalse("dsh 作为智能体基底不参与项目启动", "dsh" in ids)
        assertFalse("pi 作为智能体基底不参与项目启动", "pi" in ids)
        assertFalse("open-code-review" in ids)
        assertFalse("ainovel-cli 不作为项目启动器", "ainovel-cli" in ids)
        assertEquals("设置页仍展示全部智能体", 19, Toolbox.aiAgents().size)
    }

    @Test
    fun `Qoder CLI 按界面语言只展示对应版本`() {
        val zhAgents = Toolbox.aiAgents("zh").map { it.id() }
        assertTrue("中文界面展示中文版", "qodercn" in zhAgents)
        assertFalse("中文界面不展示国际版", "qodercli" in zhAgents)
        val enAgents = Toolbox.aiAgents("en").map { it.id() }
        assertTrue("英文界面展示国际版", "qodercli" in enAgents)
        assertFalse("英文界面不展示中文版", "qodercn" in enAgents)

        val zhProject = Toolbox.projectAgents("zh-CN").map { it.id() }
        assertTrue("中文项目菜单展示中文版", "qodercn" in zhProject)
        assertFalse("中文项目菜单不展示国际版", "qodercli" in zhProject)
        val enProject = Toolbox.projectAgents("en-US").map { it.id() }
        assertTrue("英文项目菜单展示国际版", "qodercli" in enProject)
        assertFalse("英文项目菜单不展示中文版", "qodercn" in enProject)

        val zhMcp = Toolbox.mcpAgents("zh").map { it.id() }
        assertTrue("中文 MCP 列表展示中文版", "qodercn" in zhMcp)
        assertFalse("中文 MCP 列表不展示国际版", "qodercli" in zhMcp)
        val enMcp = Toolbox.mcpAgents("en").map { it.id() }
        assertTrue("英文 MCP 列表展示国际版", "qodercli" in enMcp)
        assertFalse("英文 MCP 列表不展示中文版", "qodercn" in enMcp)

        // 非中英系统语言（如 de/ja）：界面字符串回落英文，应显示国际版而非双版本全隐藏
        for (locale in listOf("de", "ja", "fr", "es")) {
            val agents = Toolbox.aiAgents(locale).map { it.id() }
            assertTrue("$locale 界面兜底展示国际版", "qodercli" in agents)
            assertFalse("$locale 界面不展示中文版", "qodercn" in agents)
        }
    }

    @Test
    fun `Qoder CLI 双版本命令契约与用户数据`() {
        val cn = tool("qodercn")
        assertFalse("curl 类不依赖 node", cn.needsNode())
        assertInstallContract(cn, "https://static.qoder.com.cn/qoder-cli-cn/install.sh")
        assertTrue("中文版应使用自带更新子命令", cn.updateCommand().contains("qoderclicn update"))
        assertStatusContract(cn, "qoderclicn")
        assertTrue("状态检测应回退 ~/.local/bin", cn.statusCheck().contains("\$HOME/.local/bin/qoderclicn"))
        assertTrue("中文版启动应指向 ~/.local/bin/qoderclicn", cn.launchCommand()?.contains("\$HOME/.local/bin/qoderclicn") == true)
        assertTrue(
            "中文版用户数据含共用的 qodersec 目录",
            cn
                .userData()
                ?.toList()
                .orEmpty()
                .containsAll(listOf("\$HOME/.qoder-cn", "\$HOME/.qodersec")),
        )
        // 卸载清本体与入口软链，并清 shell 配置的调度块与 Added by 两行
        val cnRemove = cn.removeCommand()
        assertRemoveContract(cn, "\$HOME/.qoder-cn/bin/qoderclicn", "\$HOME/.qoder-cn/entry", "\$HOME/.local/bin/qoderclicn")
        assertTrue("应清调度 PATH 块", cnRemove.contains("QODER_DISPATCHER_PATH"))
        assertTrue("应清 Added by 两行", cnRemove.contains("Added by qoder"))
        assertFalse("卸载不应误删用户数据目录", cnRemove.contains("rm -rf \"\$HOME/.qoder-cn\""))

        val en = tool("qodercli")
        assertInstallContract(en, "https://qoder.com/install")
        assertTrue("国际版应使用自带更新子命令", en.updateCommand().contains("qodercli update"))
        assertTrue("国际版启动应指向 ~/.local/bin/qodercli", en.launchCommand()?.contains("\$HOME/.local/bin/qodercli") == true)
        assertTrue(
            "国际版用户数据含共用的 qodersec 目录",
            en
                .userData()
                ?.toList()
                .orEmpty()
                .containsAll(listOf("\$HOME/.qoder", "\$HOME/.qodersec")),
        )
        assertRemoveContract(en, "\$HOME/.qoder/bin/qodercli", "\$HOME/.qoder/entry", "\$HOME/.local/bin/qodercli")
    }

    @Test
    fun `Trae CLI 命令契约与用户数据`() {
        val trae = tool("trae")
        assertFalse("curl 类不依赖 node", trae.needsNode())
        assertInstallContract(trae, "https://trae.cn/trae-cli/install.sh")
        assertTrue("应使用自带更新子命令", trae.updateCommand().contains("traecli update"))
        assertStatusContract(trae, "traecli")
        assertTrue("状态检测应回退 ~/.local/bin", trae.statusCheck().contains("\$HOME/.local/bin/traecli"))
        assertTrue("启动应指向 ~/.local/bin/traecli", trae.launchCommand()?.contains("\$HOME/.local/bin/traecli") == true)
        assertTrue(
            "Trae 用户数据目录",
            trae
                .userData()
                ?.toList()
                .orEmpty()
                .contains("\$HOME/.trae"),
        )
        // 卸载清 ~/.local/bin 的 traex 与兼容名软链，并删版本化释放目录
        val remove = trae.removeCommand()
        assertRemoveContract(trae, "\$HOME/.local/bin", "traex", "traecli")
        assertTrue("应删版本化释放目录", remove.contains("\$HOME/.local/share/traecli"))
        assertFalse("卸载不应误删用户数据目录", remove.contains("rm -rf \"\$HOME/.trae\""))
    }

    @Test
    fun `MiMoCode 安装更新卸载与 MCP 契约`() {
        val mimo = tool("mimo")
        assertFalse("curl 类不依赖 node", mimo.needsNode())
        assertInstallContract(mimo, "https://mimo.xiaomi.com/install")
        assertTrue("应使用自带升级子命令", mimo.updateCommand().contains("mimo upgrade"))
        assertStatusContract(mimo, "mimo")
        assertTrue("状态检测应回退 ~/.mimocode/bin", mimo.statusCheck().contains("\$HOME/.mimocode/bin/mimo"))
        assertTrue("启动应指向 ~/.mimocode/bin/mimo", mimo.launchCommand()?.contains("\$HOME/.mimocode/bin/mimo") == true)
        val userData = mimo.userData()?.toList().orEmpty()
        assertTrue(
            "MiMoCode 用户数据含 config/data/cache/state 四个目录",
            userData.containsAll(
                listOf(
                    "\$HOME/.config/mimocode",
                    "\$HOME/.local/share/mimocode",
                    "\$HOME/.cache/mimocode",
                    "\$HOME/.local/state/mimocode",
                ),
            ),
        )
        val remove = mimo.removeCommand()
        assertRemoveContract(mimo, "\$HOME/.mimocode", "# mimocode")
        for (dir in userData) {
            assertFalse("卸载不应误删用户数据目录 $dir", remove.contains(dir))
        }
        val add = Toolbox.mcpConfigureScript("ai-search", "playwright mcp --headless", setOf("mimo"))
        assertTrue(
            "MiMoCode MCP 写入 mimocode 配置的 mcp 对象",
            add.contains("mimocode.json") &&
                add.contains("playwright") &&
                add.contains("mcp") &&
                add.contains("--headless") &&
                add.contains("add"),
        )
        val mcpRemove = Toolbox.mcpRemoveScript("ai-search")
        assertTrue("MiMoCode MCP 应可移除", mcpRemove.contains("mimocode.json") && mcpRemove.contains("remove"))
    }

    @Test
    fun `opencode kilo 与 Copilot 用户数据目录`() {
        assertTrue(
            "opencode 用户数据含缓存与状态目录",
            tool("opencode").userData()?.toList().orEmpty().containsAll(
                listOf(
                    "\$HOME/.config/opencode",
                    "\$HOME/.local/share/opencode",
                    "\$HOME/.cache/opencode",
                    "\$HOME/.local/state/opencode",
                ),
            ),
        )
        assertTrue(
            "kilo 用户数据含缓存与状态目录",
            tool("kilo").userData()?.toList().orEmpty().containsAll(
                listOf(
                    "\$HOME/.config/kilo",
                    "\$HOME/.local/share/kilo",
                    "\$HOME/.cache/kilo",
                    "\$HOME/.local/state/kilo",
                ),
            ),
        )
        assertTrue(
            "Copilot 用户数据含缓存目录",
            tool("copilot")
                .userData()
                ?.toList()
                .orEmpty()
                .containsAll(listOf("\$HOME/.copilot", "\$HOME/.cache/copilot")),
        )
    }

    @Test
    fun `CodeWhale 安装更新卸载与 MCP 契约`() {
        val codewhale = tool("codewhale")
        assertFalse("curl 类不依赖 node", codewhale.needsNode())
        assertInstallContract(codewhale, "https://codewhale.net/install.sh")
        assertTrue("应使用自带更新子命令", codewhale.updateCommand().contains("codewhale update"))
        assertStatusContract(codewhale, "codewhale")
        assertTrue("状态检测应回退 ~/.local/bin", codewhale.statusCheck().contains("\$HOME/.local/bin/codewhale"))
        assertTrue("启动应指向 ~/.local/bin/codewhale", codewhale.launchCommand()?.contains("\$HOME/.local/bin/codewhale") == true)
        assertTrue(
            "CodeWhale 用户数据目录",
            codewhale
                .userData()
                ?.toList()
                .orEmpty()
                .contains("\$HOME/.codewhale"),
        )
        val remove = codewhale.removeCommand()
        assertTrue("应优先调用自带卸载", remove.contains("uninstall"))
        assertTrue("应清理二进制与兼容入口", remove.contains("\$HOME/.local/bin/codewhale") && remove.contains("\$HOME/.local/bin/codew"))
        assertTrue("应清理 PATH 标记块", remove.contains("# >>> codewhale PATH >>>"))
        assertFalse("卸载不应误删用户数据目录", remove.contains("rm -rf \"\$HOME/.codewhale\""))
        val add = Toolbox.mcpConfigureScript("ai-search", "playwright mcp --headless", setOf("codewhale"))
        assertTrue(
            "CodeWhale MCP 应使用 --command/--arg",
            add.contains("codewhale_bin") &&
                add.contains("--command") &&
                add.contains("--arg") &&
                add.contains("playwright") &&
                add.contains("mcp") &&
                add.contains("--headless"),
        )
        val mcpRemove = Toolbox.mcpRemoveScript("ai-search")
        assertTrue("CodeWhale MCP 应可移除", mcpRemove.contains("codewhale_bin") && mcpRemove.contains("mcp remove") && mcpRemove.contains("ai-search"))
    }

    @Test
    fun `Kiro CLI 安装更新卸载与 MCP 契约`() {
        val kiro = tool("kiro")
        assertFalse("curl 类不依赖 node", kiro.needsNode())
        assertInstallContract(kiro, "https://cli.kiro.dev/install")
        assertTrue("应使用自带更新子命令", kiro.updateCommand().contains("kiro-cli update"))
        assertStatusContract(kiro, "kiro-cli")
        assertTrue("状态检测应回退 ~/.local/bin", kiro.statusCheck().contains("\$HOME/.local/bin/kiro-cli"))
        assertTrue("启动应指向 ~/.local/bin/kiro-cli", kiro.launchCommand()?.contains("\$HOME/.local/bin/kiro-cli") == true)
        assertTrue(
            "Kiro 用户数据目录",
            kiro
                .userData()
                ?.toList()
                .orEmpty()
                .contains("\$HOME/.kiro"),
        )
        val remove = kiro.removeCommand()
        assertTrue("应优先调用官方卸载", remove.contains("kiro_bin") && remove.contains("uninstall"))
        assertTrue(
            "应兜底清理三个二进制",
            remove.contains("\$HOME/.local/bin/kiro-cli") &&
                remove.contains("\$HOME/.local/bin/kiro-cli-chat") &&
                remove.contains("\$HOME/.local/bin/kiro-cli-term"),
        )
        assertFalse("卸载本体不应误删用户数据目录", remove.contains("rm -rf \"\$HOME/.kiro\""))
        val add = Toolbox.mcpConfigureScript("ai-search", "playwright mcp --headless", setOf("kiro"))
        assertTrue(
            "Kiro CLI MCP 注册走 mcp add --name/--command/--args/--scope global",
            add.contains("kiro_bin") &&
                add.contains("mcp remove") &&
                add.contains("mcp add") &&
                add.contains("ai-search") &&
                add.contains("playwright") &&
                add.contains("--headless") &&
                add.contains("--scope global"),
        )
        val mcpRemove = Toolbox.mcpRemoveScript("ai-search")
        assertTrue(
            "Kiro CLI MCP 应可移除",
            mcpRemove.contains("kiro_bin") && mcpRemove.contains("mcp remove") && mcpRemove.contains("ai-search"),
        )
    }

    @Test
    fun `Grok Build 安装更新卸载与 MCP 契约`() {
        val grok = tool("grok")
        assertFalse("curl 类不依赖 node", grok.needsNode())
        assertInstallContract(grok, "https://x.ai/cli/install.sh")
        assertTrue("应使用自带更新子命令", grok.updateCommand().contains("grok update"))
        assertStatusContract(grok, "grok")
        assertTrue("状态检测应回退 ~/.grok/bin", grok.statusCheck().contains("\$HOME/.grok/bin/grok"))
        assertTrue("启动应指向 ~/.grok/bin/grok", grok.launchCommand()?.contains("\$HOME/.grok/bin/grok") == true)
        assertTrue(
            "Grok 用户数据目录",
            grok
                .userData()
                ?.toList()
                .orEmpty()
                .contains("\$HOME/.grok"),
        )
        val remove = grok.removeCommand()
        assertTrue(
            "应清理安装产物",
            remove.contains("\$HOME/.grok/bin") && remove.contains("\$HOME/.grok/downloads") && remove.contains("\$HOME/.grok/completions"),
        )
        assertTrue("应清理 shell 标记块", remove.contains("# >>> grok installer >>>") && remove.contains("# <<< grok installer <<<"))
        assertTrue("应移除指向 ~/.grok/bin 的 PATH 软链", remove.contains("readlink") && remove.contains("\$HOME/.local/bin/agent"))
        assertFalse("卸载本体不应误删用户数据目录", remove.contains("rm -rf \"\$HOME/.grok\""))
        val add = Toolbox.mcpConfigureScript("ai-search", "playwright mcp --headless", setOf("grok"))
        assertTrue(
            "Grok Build MCP 注册走 mcp add --",
            add.contains("grok_bin") &&
                add.contains("mcp remove") &&
                add.contains("mcp add") &&
                add.contains("ai-search") &&
                add.contains("playwright") &&
                add.contains("--headless"),
        )
        val mcpRemove = Toolbox.mcpRemoveScript("ai-search")
        assertTrue(
            "Grok Build MCP 应可移除",
            mcpRemove.contains("grok_bin") && mcpRemove.contains("mcp remove") && mcpRemove.contains("ai-search"),
        )
    }

    @Test
    fun `DeepSeek Harness 使用指定 npm 安装命令并归入智能体基底`() {
        val dsh = tool("dsh")
        assertTrue("npm 类智能体依赖 node", dsh.needsNode())
        assertInstallContract(dsh, "node", "24.24.0", "@deepseek-ai/dsh", "--omit=optional")
        assertStatusContract(dsh, "command -v dsh")
        assertTrue(
            "DeepSeek Harness 用户数据目录",
            dsh
                .userData()
                ?.toList()
                .orEmpty()
                .contains("\$HOME/.dsh"),
        )
        assertRemoveContract(dsh, "@deepseek-ai/dsh", "/usr/local/bin/dsh")
        assertFalse("卸载不应误删用户数据目录", dsh.removeCommand().contains("rm -rf \"\$HOME/.dsh\""))
        assertTrue("dsh 应位于智能体基底分组", dsh in Toolbox.AGENT_OS_SECTION.tools())
        assertFalse("dsh 不应位于编程智能体分组", dsh in Toolbox.AI_AGENT_SECTION.tools())
    }

    @Test
    fun `installIfMissingCommand 任意可用运行时即跳过安装`() {
        val node = tool("node")
        val nodeScript = node.installIfMissingCommand()
        assertTrue("Node 应以任意 node -v 可用判断", nodeScript.contains("node -v"))
        assertTrue("已安装时应打印跳过提示", nodeScript.contains("已安装，跳过"))
        assertTrue("未安装时执行安装命令", nodeScript.contains(node.installCommand()))
        assertFalse("不应要求匹配默认 Node 版本", nodeScript.contains(node.statusCheck()))

        val python = tool("python")
        val pythonScript = python.installIfMissingCommand()
        assertTrue("Python 应以任意 python3 --version 可用判断", pythonScript.contains("python3 --version"))
        assertTrue("已安装时应打印跳过提示", pythonScript.contains("已安装，跳过"))
        assertTrue("未安装时执行安装命令", pythonScript.contains(python.installCommand()))
        assertFalse("不应要求匹配默认 Python 版本", pythonScript.contains(python.statusCheck()))
    }

    @Test
    fun `MCP 分区独立且连接器可识别`() {
        assertEquals(5, Toolbox.MCP_SECTION.tools().size)
        val mcpTools = Toolbox.MCP_SECTION.tools()
        assertEquals("Gen Image 应排在搜索引擎之前", "gen-image", mcpTools[0].id())
        assertEquals("搜索引擎应排在 Gen Image 之后", "ai-search-mcp", mcpTools[1].id())
        for (section in Toolbox.SECTIONS) {
            assertFalse("MCP 分区不应混入环境标签", section === Toolbox.MCP_SECTION)
        }
        assertTrue(Toolbox.isConnector("sculta-3d"))
        assertTrue(Toolbox.isConnector("playwright-mcp"))
        assertTrue(Toolbox.isConnector("ffmpeg-skill"))
        assertTrue(Toolbox.isConnector("gen-image"))
        assertFalse(Toolbox.isConnector("git"))
        assertNotNull(Toolbox.find("sculta-3d"))
        assertNotNull(Toolbox.find("ffmpeg-skill"))
        assertNotNull(Toolbox.find("gen-image"))
    }

    @Test
    fun `AI搜索引擎连接器是npm包且注册名取短`() {
        val connector = tool("ai-search-mcp")
        assertTrue(Toolbox.isConnector("ai-search-mcp"))
        assertEquals(Toolbox.find("ai-search-mcp"), connector)
        // 纯搜索无本地数据目录
        assertEquals(null, connector.userData())
        // 安装走 npm、状态检测就是全局 bin 本身
        assertInstallContract(connector, "npm", "ai-search-mcp")
        assertEquals("ai-search-mcp", connector.check())
        // 卸载要撤销各智能体里的注册（注册名 ai-search），避免智能体拉起已删除的命令
        val remove = connector.removeCommand()
        assertRemoveContract(connector, "ai-search-mcp")
        assertTrue("应撤销智能体里的注册", remove.contains("mcp remove") && remove.contains("ai-search"))
    }

    @Test
    fun `AI搜索引擎注册命令按区域注入env`() {
        // 国际：不设 SEARCH_REGION，auto 直接走海外链，命令直连
        val intl = Toolbox.connectorConfigScript("ai-search-mcp", setOf("claude"), emptyList())
        assertTrue("国际区域应直连命令", intl!!.contains("ai-search-mcp"))
        assertFalse("国际区域不应注入区域变量", intl.contains("SEARCH_REGION"))
        assertTrue("注册名应取短为 ai-search", intl.contains("mcp add") && intl.contains("ai-search"))
        // 中国大陆：SEARCH_REGION=cn-zh（env 包装，宿主按 command=env 解析，零宿主差异）
        val cn = Toolbox.connectorConfigScript("ai-search-mcp", setOf("claude"), listOf("SEARCH_REGION=cn-zh"))
        assertTrue(cn!!.contains("SEARCH_REGION=cn-zh") && cn.contains("ai-search-mcp"))
    }

    @Test
    fun `连接器配置脚本按勾选智能体注册`() {
        val script = Toolbox.connectorConfigScript("sculta-3d", setOf("claude"))
        assertNotNull(script)
        assertTrue(script!!.contains("claude") && script.contains("mcp add"))
    }

    @Test
    fun `gen-image 需先写启动器再配置`() {
        assertEquals(null, Toolbox.connectorConfigScript("gen-image", setOf("claude")))
    }

    @Test
    fun `gen-image 配置脚本含启动器写入与注册`() {
        val config =
            cn.qqtheme.pocketenv.shared.model
                .GenImageConfig("https://x", "k", "m")
        val script = Toolbox.genImageConfigureScript(config, setOf("claude"))
        val launcher = Toolbox.genImageLauncherPath()
        assertTrue(script.contains("cat > " + launcher))
        assertTrue(script.contains("chmod 700 " + launcher))
        assertTrue(script.contains("export GEN_IMAGE_BASE_URL='https://x'"))
        assertTrue(script.contains("claude mcp add"))
        assertTrue(script.contains("gen-image -- " + launcher))
    }

    @Test
    fun `gen-image 启动器脚本只写启动器不改注册`() {
        val config =
            cn.qqtheme.pocketenv.shared.model
                .GenImageConfig("https://x", "k", "m")
        val script = Toolbox.genImageLauncherScript(config)
        val launcher = Toolbox.genImageLauncherPath()
        assertTrue(script.contains("cat > " + launcher))
        assertTrue(script.contains("chmod 700 " + launcher))
        assertTrue(script.contains("export GEN_IMAGE_BASE_URL='https://x'"))
        assertFalse("重写启动器不应碰智能体注册", script.contains("mcp add") || script.contains("mcp remove"))
    }

    @Test
    fun `gen-image 状态检查要求启动器存在`() {
        val status = Toolbox.find("gen-image")!!.statusCheck()
        assertTrue(
            "缺少启动器时应判定未就绪，卡片退回安装",
            status.contains(Toolbox.genImageLauncherPath()),
        )
        assertTrue("仍应校验服务脚本与 Node", status.contains("gen-image-mcp.cjs") && status.contains("command -v node"))
    }

    @Test
    fun `sculta-3d 卸载撤销注册并清理旧版 forma-3d`() {
        val remove = Toolbox.find("sculta-3d")!!.removeCommand()
        assertTrue("应撤销智能体里的注册", remove.contains("mcp remove"))
        assertTrue("应清理旧版包", remove.contains("forma-3d"))
        assertTrue("应清理旧版遗留软链", remove.contains("/usr/local/bin/forma-3d-mcp"))
    }

    @Test
    fun `gen-image 是内置脚本连接器且无需 npm 包`() {
        val tool = Toolbox.find("gen-image")!!
        assertInstallContract(tool, "/usr/local/lib/ubox/gen-image-mcp.cjs")
        assertTrue("状态应检测 rootfs 服务脚本", tool.statusCheck().contains("gen-image-mcp.cjs"))
        assertRemoveContract(tool, "gen-image-mcp")
        assertTrue("安装命令不得再走 npm", !tool.installCommand().contains("npm"))
    }

    @Test
    fun `直装工具提供下载源 apt 不需要选源`() {
        for (id in listOf("node", "node24", "node26", "python", "python313", "python314", "python315", "golang", "gradle9", "rust", "androidsdk", "androidsdk37", "androidndk")) {
            assertTrue("$id 应有下载源", tool(id).sources().isNotEmpty())
        }
        assertTrue("uv 直连 GitHub，不弹下载源", tool("uv").sources().isEmpty())
        assertTrue("aster 直连 GitHub，不弹下载源", tool("aster").sources().isEmpty())
        assertTrue("apt 工具不应弹下载源", tool("jdk17").sources().isEmpty())
        assertTrue("npm 工具不应弹下载源", tool("opencode").sources().isEmpty())
        val nodeSources = tool("node").sources()
        assertEquals(
            listOf("npmmirror", "tuna", "ustc", "aliyun", "tencent", "official"),
            nodeSources.map { it.id },
        )
        assertEquals("清华源地址", "https://mirrors.tuna.tsinghua.edu.cn/nodejs-release", nodeSources.first { it.id == "tuna" }.url)
        assertEquals("中科大源地址", "https://mirrors.ustc.edu.cn/node", nodeSources.first { it.id == "ustc" }.url)
        assertEquals("阿里云源地址", "https://mirrors.aliyun.com/nodejs-release", nodeSources.first { it.id == "aliyun" }.url)
        for (id in listOf("node24", "node26")) {
            assertEquals("$id 应复用 Node.js 下载源菜单", nodeSources.map { it.id }, tool(id).sources().map { it.id })
        }
        val pythonSources = tool("python").sources()
        assertEquals(listOf("ustc", "nju", "official"), pythonSources.map { it.id })
        assertEquals(
            "南京大学镜像地址",
            "https://mirrors.nju.edu.cn/github-release/astral-sh/python-build-standalone/20261215",
            pythonSources.first { it.id == "nju" }.url,
        )
        for (id in listOf("python313", "python314", "python315")) {
            assertEquals("$id 应复用 Python 下载源菜单", pythonSources.map { it.id }, tool(id).sources().map { it.id })
        }
    }

    @Test
    fun `选中下载源时安装命令把地址交给 guest`() {
        val url = "https://example.com/node-v22.24.0-linux-arm64.tar.xz"
        val cases =
            listOf(
                "node" to "22.24.0",
                "node24" to "24.24.0",
                "node26" to "26.15.1",
                "python" to "3.12.16",
                "python313" to "3.13.18",
                "python314" to "3.14.11",
                "python315" to "3.15.3",
                "golang" to "go",
                "androidsdk" to "36",
                "androidsdk37" to "37",
                "rust" to "rust",
            )
        for ((id, token) in cases) {
            val command = tool(id).installCommand(url)
            assertTrue("$id 安装命令应透传下载地址", command.contains(url))
            assertTrue("$id 安装命令应包含版本或目标 $token", command.contains(token))
        }
        assertFalse("无下载源时 rust 安装命令不应包含地址", tool("rust").installCommand().contains(url))
        // 无下载源的工具忽略该参数，保持原命令
        assertEquals(tool("net").installCommand(), tool("net").installCommand(url))
    }

    @Test
    fun `uv 卸载同时清理直装目录与旧 local 目录两个落点`() {
        val remove = tool("uv").removeCommand()
        assertTrue("直装版 uvx 应一并删除", remove.contains("/usr/local/bin/uvx"))
        assertTrue("旧脚本版落点应继续清理", remove.contains("\$HOME/.local/bin/uvx"))
    }

    /** C/C++ 与 make 拆分：gcc/g++ 归语言运行时，make 归构建区。 */
    @Test
    fun `C 加加 归入语言运行时`() {
        val c = tool("build")
        assertInstallContract(c, "apt", "gcc", "g++", "libc6-dev")
        assertStatusContract(c, "dpkg-query")
        val language = sectionOf("node")
        assertTrue("C/C++ 应归入语言运行时", c in language.tools())
    }

    @Test
    fun `Make 走 apt 且归入构建与包管理`() {
        val make = tool("make")
        assertInstallContract(make, "apt", "make")
        assertRemoveContract(make, "make")
        assertStatusContract(make, "dpkg-query")
        val build = sectionOf("uv")
        assertTrue("Make 应归入构建与包管理", make in build.tools())
    }

    /** Aster：构建分组内的直装工具，装到 /usr/local/bin 并支持状态检测与卸载。 */
    @Test
    fun `Aster 在构建分组可直装卸载并检测状态`() {
        val aster = tool("aster")
        val build = sectionOf("uv")
        assertTrue("Aster 应归入构建与包管理", aster in build.tools())
        assertEquals("pnpm 应紧随 uv", listOf("uv", "pnpm", "make"), build.tools().take(3).map { it.id() })
        assertTrue("Aster 直连官方 GitHub，不提供选源", aster.sources().isEmpty())
        assertInstallContract(aster, "aster")
        assertRemoveContract(aster, "/usr/local/bin/aster")
        assertStatusContract(aster, "aster")
    }

    /** pnpm：构建分组内的官方脚本安装工具，随主包同链装 pnpr 插件，软链补非交互 shell PATH。 */
    @Test
    fun `pnpm 在构建分组紧随 uv 且可装卸并检测状态`() {
        val pnpm = tool("pnpm")
        val build = sectionOf("uv")
        assertTrue("pnpm 应归入构建与包管理", pnpm in build.tools())
        assertEquals("pnpm 应紧随 uv", listOf("uv", "pnpm", "make"), build.tools().take(3).map { it.id() })
        assertTrue("pnpm 直连官方脚本，不提供选源", pnpm.sources().isEmpty())
        assertInstallContract(
            pnpm,
            "curl -fsSL --progress-bar https://get.pnpm.io/install.sh | PNPM_CONFIG_PACKAGE_IMPORT_METHOD=copy sh -",
            "PNPM_CONFIG_PACKAGE_IMPORT_METHOD=copy \"\$pn\" add -g @pnpm/pnpr --loglevel info",
            "\"\$pn\" config set --global package-import-method copy",
            "/usr/local/bin/pnpm",
        )
        assertRemoveContract(pnpm, "\$HOME/.local/share/pnpm", "\$HOME/.pnpm", "rm -f /usr/local/bin/pnpm")
        assertStatusContract(pnpm, "pnpm")
    }

    @Test
    fun `pnpm 更新走官方 self-update`() {
        assertEquals("pnpm self-update", tool("pnpm").updateCommand())
    }

    @Test
    fun `pnpm 状态探测按二进制候选回退`() {
        val status = tool("pnpm").statusCheck()
        assertTrue("v11+ bin 目录布局应被识别", status.contains("[ -x \"\$HOME/.local/share/pnpm/bin/pnpm\" ]"))
        assertTrue("v10 旧布局应被识别", status.contains("[ -x \"\$HOME/.pnpm/pnpm\" ]"))
    }

    /** 多版本工具按组折叠：JDK、Android SDK/NDK、语言运行时与数据库 MySQL 均已登记，NDK 不并入 SDK 组。 */
    @Test
    fun `多版本工具分组覆盖 JDK Android 语言运行时与数据库`() {
        val expectedGroups =
            listOf(
                listOf("jdk17", "jdk21"),
                listOf("androidsdk", "androidsdk37"),
                listOf("androidndk"),
                listOf("node", "node24", "node26"),
                listOf("python", "python313", "python314", "python315"),
                listOf("php"),
                listOf("golang"),
                listOf("mysql57", "mysql"),
            )
        for (expected in expectedGroups) {
            val firstId = expected.first()
            val group = Toolbox.groupOf(firstId)
            assertNotNull("$firstId 应有版本分组", group)
            assertEquals("分组 $firstId 成员", expected, group!!.toolIds().toList())
            for (id in expected) {
                assertNotNull("分组 $id 应有对应工具", Toolbox.find(id))
                assertTrue("$id 应归入 $firstId 所在分组", Toolbox.groupOf(id) === group)
            }
            // 成员必须同区，环境页才会把它们收进同一张分组卡
            val hosting =
                Toolbox.SECTIONS.filter { section ->
                    expected.any { id -> section.tools().any { it.id() == id } }
                }
            assertEquals("分组 $firstId 的成员应位于同一分区", 1, hosting.size)
            val ids = hosting.first().tools().map { it.id() }
            assertTrue("分组 $firstId 的成员应全部在该分区", ids.containsAll(expected))
        }
        assertNull("未分组工具不应被误归入版本组", Toolbox.groupOf("build"))
    }

    /** Node.js 22/24/26 三个版本独立共存：各自目录、装卸命令带版本、状态检测互不干扰。 */
    @Test
    fun `Node 三个版本独立安装且状态按版本区分`() {
        for ((id, version) in listOf("node" to "22.24.0", "node24" to "24.24.0", "node26" to "26.15.1")) {
            assertInstallContract(tool(id), "node", version)
            assertRemoveContract(tool(id), "node", version)
            val status = tool(id).statusCheck()
            assertStatusContract(tool(id), "/opt/node/v$version/bin/node")
            assertTrue("$id 状态应兼容旧版 /usr/local 安装", status.contains("node -v") && status.contains("\"v$version\""))
            assertTrue("$id 应弹出下载源菜单", tool(id).sources().isNotEmpty())
        }
        val ids = Toolbox.SECTIONS.flatMap { section -> section.tools().map { it.id() } }
        assertTrue("22 应排在 24 之前", ids.indexOf("node") < ids.indexOf("node24"))
        assertTrue("24 应排在 26 之前", ids.indexOf("node24") < ids.indexOf("node26"))
        // guest 脚本与 Kotlin 侧版本号、SHA-256 保持同步
        val script =
            listOf("app/src/main/assets/guest/ubox-node", "src/main/assets/guest/ubox-node")
                .map(::File)
                .first { it.isFile }
                .readText()
        for (version in listOf("22.24.0", "24.24.0", "26.15.1")) {
            assertTrue("安装脚本应支持 $version", script.contains(version))
        }
        assertTrue("安装脚本应走官方 linux-arm64 tarball", script.contains("node-v${'$'}{NODE_VER}-linux-arm64.tar.xz"))
        assertTrue("安装脚本应校验 SHA-256", script.contains("download_verified"))
        assertTrue("安装脚本应支持默认版本切换", script.contains("default-version") && script.contains("set_default_node"))
        val npmScript =
            listOf("app/src/main/assets/guest/ubox-npm-registry", "src/main/assets/guest/ubox-npm-registry")
                .map(::File)
                .first { it.isFile }
                .readText()
        assertTrue("包源脚本应更新 npm", npmScript.contains("npm config set registry"))
        assertTrue("包源脚本应更新 pnpm", npmScript.contains("pnpm config set registry"))
        assertTrue("包源脚本应更新 yarn", npmScript.contains("yarn config set"))
        assertTrue("状态检测应输出 Node.js 默认版本", Toolbox.statusScript().contains("echo nodedefault"))
    }

    /** Python 3.12/3.13/3.14/3.15 四个版本独立共存：各自目录、装卸命令带版本、安装补 python 软链。 */
    @Test
    fun `Python 四个版本独立安装并补 python 软链`() {
        for ((id, version) in listOf(
            "python" to "3.12.16",
            "python313" to "3.13.18",
            "python314" to "3.14.11",
            "python315" to "3.15.3",
        )) {
            assertInstallContract(tool(id), "python", version)
            assertRemoveContract(tool(id), "python", version)
            assertStatusContract(tool(id), "/opt/python/v$version/bin/python3")
            assertTrue("$id 应弹出下载源菜单", tool(id).sources().isNotEmpty())
        }
        val script =
            listOf("app/src/main/assets/guest/ubox-python", "src/main/assets/guest/ubox-python")
                .map(::File)
                .first { it.isFile }
                .readText()
        for (version in listOf("3.12.16", "3.13.18", "3.14.11", "3.15.3")) {
            assertTrue("Python 安装脚本应支持 $version", script.contains(version))
        }
        assertTrue("安装脚本应校验 SHA-256", script.contains("download_verified"))
        assertTrue("安装脚本应支持默认版本切换", script.contains("default-version") && script.contains("set_default_python"))
        assertTrue(
            "安装时应为不可用的 python 命令补 python3 软链",
            script.contains("command -v python") && script.contains("ln -sf python3 /usr/local/bin/python"),
        )
        assertTrue("状态检测应输出 Python 当前版本", Toolbox.statusScript().contains("echo pythonactive"))
        assertTrue("状态检测应输出 Python 默认版本", Toolbox.statusScript().contains("echo pythondefault"))
    }

    /** Android NDK 31：官方 r31 beta1 起提供 linux-arm64 宿主包，独立装卸。 */
    @Test
    fun `Android NDK 31 独立安装并归入客户端开发`() {
        val ndk = tool("androidndk")
        assertInstallContract(ndk, "android-ndk")
        assertRemoveContract(ndk, "android-ndk")
        val client = sectionOf("androidsdk")
        assertTrue("NDK 应归入客户端开发", ndk in client.tools())
        // 版本号只认 guest 脚本里的 NDK_VER，避免状态检测与安装脚本各自硬编码后漂移
        val script =
            listOf("app/src/main/assets/guest/ubox-android-ndk", "src/main/assets/guest/ubox-android-ndk")
                .map(::File)
                .first { it.isFile }
                .readText()
        val version = Regex("NDK_VER=(\\S+)").find(script)?.groupValues?.get(1)
        assertNotNull("安装脚本应声明 NDK_VER", version)
        assertStatusContract(
            ndk,
            "/opt/android-sdk/ndk/$version/toolchains/llvm/prebuilt/linux-arm64/bin/clang",
        )
        assertTrue("脚本应使用 arm64 官方包", script.contains("android-ndk-r31-beta1-linux-arm64.zip"))
        assertTrue("脚本应声明 arm64 宿主工具链目录", script.contains("prebuilt/linux-arm64/bin"))
    }

    /** 36 / 37 两个 SDK 条目并存：id 唯一、装卸命令带各自版本、状态检测查各自目录。 */
    @Test
    fun `Android SDK 36 与 37 独立安装`() {
        for ((id, version) in listOf("androidsdk" to "36", "androidsdk37" to "37")) {
            assertInstallContract(tool(id), "android-sdk", version)
            assertRemoveContract(tool(id), "android-sdk", version)
        }
        // 37 起 API 号带小版本，platform 目录是 android-37.1 而非 android-37
        assertStatusContract(tool("androidsdk"), "/opt/android-sdk/build-tools/36.0.0/aapt2")
        assertTrue(tool("androidsdk").statusCheck().contains("/opt/android-sdk/platforms/android-36"))
        assertStatusContract(tool("androidsdk37"), "/opt/android-sdk/build-tools/37.0.0/aapt2")
        assertTrue(tool("androidsdk37").statusCheck().contains("/opt/android-sdk/platforms/android-37.1"))
        // 两个条目都出现在「环境」分区，且顺序为 36 在 37 之前
        val ids = Toolbox.SECTIONS.flatMap { section -> section.tools().map { it.id() } }
        assertEquals("条目不应重名", ids.size, ids.distinct().size)
        assertTrue("36 应排在 37 之前", ids.indexOf("androidsdk") < ids.indexOf("androidsdk37"))
    }

    /** guest 安装脚本声明的 37 平台目录必须与设置页状态检测一致，避免改名只改一侧。 */
    @Test
    fun `Android SDK 37 平台目录与安装脚本一致`() {
        val script =
            listOf("app/src/main/assets/guest/ubox-android-sdk", "src/main/assets/guest/ubox-android-sdk")
                .map(::File)
                .first { it.isFile }
                .readText()
        val dir = Regex("PLATFORM_DIR=(android-37\\.[0-9]+)").find(script)?.groupValues?.get(1)
        assertNotNull("安装脚本应声明 37 平台目录（PLATFORM_DIR=android-37.x）", dir)
        assertTrue(
            "状态检测应指向脚本实际安装的目录 $dir",
            tool("androidsdk37").statusCheck().contains("/opt/android-sdk/platforms/$dir"),
        )
    }

    // ---------------------------------------------------------------- 状态脚本回归

    /** 状态脚本必须能被 bash 无语法错误地解析，且不含 raw 字符串误用的裸 \$ 转义。 */
    @Test
    fun `状态脚本无裸反斜杠美元`() {
        // SSH_STATUS_CHECKS 是 raw 字符串，里面 \$ 不会被 Kotlin 消费，会原样产出 \$
        // 给 bash，导致 `\$(...)` 语法错误。最终脚本里不允许出现反斜杠+美元。
        val script = Toolbox.statusScript()
        assertFalse(
            "statusScript 含裸反斜杠美元，会被 bash 当作字面 $ 而报语法错误",
            script.contains("\\" + "$"),
        )
    }

    /** 所有状态检测的 test 表达式必须闭合：`[ -x "路径" ]` 中引号与 ] 之间要有空格。 */
    @Test
    fun `状态检测的 test 表达式均已闭合`() {
        val script = Toolbox.statusScript()
        assertFalse(
            "statusScript 含 `\" ]` 相邻（缺失空格），会导致 [: missing ']']",
            script.contains("\"" + "]"),
        )
        val sections =
            Toolbox.SECTIONS.toList() +
                listOf(Toolbox.NETWORK_SECTION, Toolbox.AGENT_OS_SECTION, Toolbox.AI_AGENT_SECTION, Toolbox.MCP_SECTION)
        for (section in sections) {
            for (t in section.tools()) {
                assertFalse(
                    "${t.id()} 的工具状态检测含未闭合 test：${t.statusCheck()}",
                    t.statusCheck().contains("\"" + "]"),
                )
            }
        }
    }

    /** 旧 rootfs 可能仍缺 awk；SSH 状态检测保持纯 shell/sed，不依赖 awk。 */
    @Test
    fun `SSH 密码状态检测不依赖 awk`() {
        assertFalse("SSH 状态检测不应使用 awk", Toolbox.SSH_STATUS_CHECKS.contains("awk"))
    }

    /** 用真实 bash 跑 sshpw 检测行：已设密码（yescrypt/sha512）为 1，锁定/空密码为 0。 */
    @Test
    fun `SSH 密码状态检测区分已设置与锁定`() {
        assumeTrue("需要 bash 才能执行检测行", File("/bin/bash").exists())
        val line = Toolbox.SSH_STATUS_CHECKS.lineSequence().first { it.contains("sshpw=") }

        fun detect(hash: String): String {
            val shadow = File.createTempFile("ubox-shadow", ".txt")
            try {
                shadow.writeText("root:$hash:19700:0:99999:7:::\n")
                val process =
                    ProcessBuilder("bash", "-c", line.replace("/etc/shadow", shadow.absolutePath))
                        .redirectErrorStream(true)
                        .start()
                val output = process.inputStream.bufferedReader().readText()
                process.waitFor()
                return output.trim()
            } finally {
                shadow.delete()
            }
        }
        assertEquals("sshpw=1", detect("\$y\$j9T\$salt\$hash"))
        assertEquals("sshpw=1", detect("\$6\$salt\$hash"))
        assertEquals("sshpw=0", detect("!"))
        assertEquals("sshpw=0", detect("*"))
        assertEquals("sshpw=0", detect(""))
    }

    @Test
    fun `可安装工具都能生成卸载命令与完整状态检测`() {
        val tools = Toolbox.ALL_SECTIONS.flatMap { it.tools().asIterable() }
        for (tool in tools) {
            // 占位/凭据/仅配置等不可安装条目跳过，其余工具必须具备完整命令契约
            val install = runCatching { tool.installCommand() }.getOrNull() ?: continue
            assertTrue("${tool.id()} 安装命令不能为空", install.isNotBlank())
            val remove = tool.removeCommand()
            assertTrue("${tool.id()} 卸载命令不能为空", remove.isNotBlank())
            assertStatusContract(tool)
        }
    }
}
