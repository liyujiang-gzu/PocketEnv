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

import cn.qqtheme.pocketenv.settings.ui.isConfigOnly
import cn.qqtheme.pocketenv.shared.model.TOOL_COMMAND_SPECS
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.ToolboxMcp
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

    @Test
    fun `apt 安装命令包含全部包名`() {
        assertEquals(
            "ubox-install apt curl wget ca-certificates dnsutils net-tools",
            tool("net").installCommand(),
        )
    }

    @Test
    fun `初始化命令合并三组并去重`() {
        // 常用命令 + 网络命令 + Git 合成一次安装清单；ca-certificates 重复出现只保留一次
        val command = Toolbox.onboardingInstallCommand()
        assertTrue(
            "应按包逐个探测，已安装的跳过",
            command.contains(
                "for p in curl wget ca-certificates dnsutils net-tools" +
                    " less tree zip unzip xz-utils jq yq fzf ripgrep fd-find file git;",
            ),
        )
        assertTrue("ca-certificates 应去重", Regex("ca-certificates").findAll(command).count() == 1)
        assertTrue("只安装缺失的包", command.contains("ubox-install apt \$missing"))
        assertTrue("逐包提示已安装", command.contains("echo \"\$p 已安装，跳过\""))
        assertTrue("全部已安装时跳过", command.contains("[ -z \"\$missing\" ] && { echo '所需命令已全部安装'; exit 0; }"))
    }

    @Test
    fun `git 状态检测输出键值对`() {
        assertTrue(tool("git").statusCheck().endsWith("echo git=1 || echo git=0"))
    }

    @Test
    fun `环境页分区顺序与工具归属`() {
        assertEquals(
            "环境页分区顺序",
            listOf(
                Toolbox.SECTION_COMMON_KEY,
                Toolbox.SECTION_VCS_KEY,
                Toolbox.SECTION_LANGUAGE_KEY,
                Toolbox.SECTION_BUILD_KEY,
                Toolbox.SECTION_CLIENT_KEY,
                Toolbox.SECTION_DB_KEY,
                Toolbox.SECTION_DEPLOY_KEY,
            ),
            Toolbox.SECTIONS.map { it.titleKey() },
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
        val language =
            Toolbox.SECTIONS
                .first { it.titleKey() == Toolbox.SECTION_LANGUAGE_KEY }
                .tools()
                .map { it.id() }
        val build =
            Toolbox.SECTIONS
                .first { it.titleKey() == Toolbox.SECTION_BUILD_KEY }
                .tools()
                .map { it.id() }
        assertTrue("uv 应归入构建与包管理", "uv" in build)
        assertFalse("uv 不应留在语言运行时", "uv" in language)
        assertTrue(
            "Android SDK 应归入客户端开发",
            Toolbox.SECTIONS
                .first { it.titleKey() == Toolbox.SECTION_CLIENT_KEY }
                .tools()
                .map { it.id() }
                .containsAll(listOf("androidsdk", "androidsdk37")),
        )
    }

    @Test
    fun `官方脚本智能体安装命令与排位`() {
        val ocr = tool("open-code-review")
        assertEquals(Toolbox.Kind.CURL, ocr.kind())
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
        assertFalse("Gemini CLI 应已移除", "gemini" in agents)
        assertEquals(
            "codewhale",
            Toolbox.AI_AGENT_SECTION
                .tools()
                .last()
                .id(),
        )
        assertEquals("open-code-review", Toolbox.OTHER_AGENT_SECTION.tools()[0].id())
        assertEquals("ainovel-cli", Toolbox.OTHER_AGENT_SECTION.tools()[1].id())
        // 官方安装命令逐字一致（sh 而非 bash），并显示下载进度
        assertEquals(
            "curl -fL --progress-bar https://open-codereview.ai/install.sh | sh",
            ocr.installCommand(),
        )
        assertFalse("curl 类不依赖 node", ocr.needsNode())
        assertTrue("状态检测走 ocr 命令", ocr.statusCheck().contains("command -v ocr"))
        // 卸载：官方脚本只落 /usr/local/bin/ocr 单个二进制；运行时数据 ~/.ocr 交弹窗清理
        assertEquals(listOf("\$HOME/.ocr"), ocr.userData()?.toList())
        assertEquals("rm -f /usr/local/bin/ocr && echo 已卸载 Open Code Review", ocr.removeCommand())
        // 配置入口为占位：进 CONFIGURABLE 后已安装可显示配置按钮
        assertTrue("open-code-review" in cn.qqtheme.pocketenv.settings.ui.CONFIGURABLE)
        // ainovel-cli：官方安装命令逐字一致（sh 而非 bash）；运行时数据 ~/.ainovel 交弹窗清理
        val ainovel = tool("ainovel-cli")
        assertEquals(
            "curl -fL --progress-bar https://raw.githubusercontent.com/voocel/ainovel-cli/main/scripts/install.sh | sh",
            ainovel.installCommand(),
        )
        assertEquals(listOf("\$HOME/.ainovel"), ainovel.userData()?.toList())
        assertTrue("状态检测走 ainovel-cli 命令", ainovel.statusCheck().contains("command -v ainovel-cli"))
    }

    @Test
    fun `Pi 安装与更新命令并归入智能体基底`() {
        val pi = tool("pi")
        assertEquals("tool_pi_title", pi.titleKey())
        assertEquals("tool_pi_summary", pi.summaryKey())
        assertEquals(Toolbox.Kind.CURL, pi.kind())
        assertEquals("curl -fsSL https://pi.dev/install.sh | sh", pi.installCommand())
        assertEquals("pi update", pi.updateCommand())
        assertTrue("状态检测走 pi 命令", pi.statusCheck().contains("command -v pi"))
        assertTrue("状态检测覆盖管理式安装目录", pi.statusCheck().contains("\$HOME/.pi/agent/bin"))
        assertEquals("Pi 用户数据目录", listOf("\$HOME/.pi"), pi.userData()?.toList())
        assertTrue("pi 应位于智能体基底分组", pi in Toolbox.AGENT_OS_SECTION.tools())
        assertFalse("pi 不应位于编程智能体分组", pi in Toolbox.AI_AGENT_SECTION.tools())
    }

    @Test
    fun `智能体更新命令优先使用自带子命令其余回退重装`() {
        assertEquals("opencode upgrade", tool("opencode").updateCommand())
        assertEquals("pi update", tool("pi").updateCommand())
        assertEquals(tool("claude").installCommand(), tool("claude").updateCommand())
    }

    @Test
    fun `nginx 走apt安装且已安装后可配置`() {
        val nginx = tool("nginx")
        assertEquals(Toolbox.Kind.APT, nginx.kind())
        assertEquals("ubox-install apt nginx", nginx.installCommand())
        assertEquals("ubox-install apt-remove nginx", nginx.removeCommand())
        assertEquals("nginx 应单独归入网络服务工具分区", listOf("nginx"), Toolbox.NETWORK_SECTION.tools().map { it.id() })
        assertTrue("网络服务工具分区应纳入状态检测", Toolbox.ALL_SECTIONS.any { it === Toolbox.NETWORK_SECTION })
        assertTrue("状态检测应包含 nginx", Toolbox.statusScript().contains("nginx"))
    }

    @Test
    fun `终端执行的 curl 安装命令都显示进度`() {
        // 终端里 curl 默认在非 tty 下不打印进度，安装脚本必须显式 --progress-bar；
        // 不按 kind 过滤：Task 等非 CURL 类型的安装命令同样会调 curl。
        // 未开放安装（COMING_SOON）与仅配置的连接器没有安装命令，不参与断言。
        val offenders =
            Toolbox.SECTIONS
                .flatMap { it.tools().toList() }
                .filter { it.kind() != Toolbox.Kind.COMING_SOON && !isConfigOnly(it) }
                .map { it.id() to it.installCommand() }
                .filter { (_, command) -> command.lines().any(::lacksProgressBar) }
        assertTrue("以下 curl 安装命令缺少 --progress-bar：$offenders", offenders.isEmpty())
    }

    @Test
    fun `Gitea 下载官方arm64二进制且已安装后可配置`() {
        val gitea = tool("gitea")
        assertEquals(Toolbox.Kind.CURL, gitea.kind())
        // 官方无安装脚本：下载 latest 版本 arm64 单二进制并自检可执行；版本升级需同步 url
        // 安装命令在终端执行，需打印下载进度与前后提示，不再静默下载
        val command = gitea.installCommand()
        assertTrue("应先提示开始下载", command.startsWith("echo '开始下载 Gitea（官方 arm64 二进制）…'"))
        assertTrue(
            "应显示下载进度且保留错误信息",
            command.contains("curl -fL --progress-bar https://dl.gitea.com/gitea/28.5.0/gitea-28.5.0-linux-arm64"),
        )
        assertTrue("落 /usr/local/bin 并赋予执行权限", command.contains("chmod +x /usr/local/bin/gitea"))
        assertTrue("应自检版本", command.contains("gitea --version"))
        assertTrue("应打印安装产物大小", command.contains("ls -lh /usr/local/bin/gitea"))
        assertTrue("应提示安装完成", command.endsWith("echo 已安装 Gitea"))
        assertFalse("curl 类不依赖 node", gitea.needsNode())
        assertTrue("状态检测走 gitea 命令", gitea.statusCheck().contains("command -v gitea"))
        assertEquals("卸载只删本体二进制，运行数据目录待真机验证后补 userData", "rm -f /usr/local/bin/gitea && echo 已卸载 Gitea", gitea.removeCommand())
        assertTrue("gitea 已安装后可配置", "gitea" in cn.qqtheme.pocketenv.settings.ui.CONFIGURABLE)
    }

    @Test
    fun `Forgejo 未实装且不进配置入口`() {
        val forgejo = tool("forgejo")
        assertEquals(Toolbox.Kind.COMING_SOON, forgejo.kind())
        assertTrue(forgejo.statusCheck().contains("forgejo=0"))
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
        assertEquals(Toolbox.Kind.SCRIPT, connector.kind())
        assertFalse(
            "不再只保留配置入口",
            cn.qqtheme.pocketenv.settings.ui
                .isConfigOnly(connector),
        )
        assertTrue("安装命令应装 npm 主包", connector.installCommand().contains("ubox-install npm-install playwright"))
        assertTrue("卸载命令应清理 npm 主包", connector.removeCommand().contains("npm-remove playwright"))
        assertFalse("复用模式不独立下载，不应有下载源", connector.sources().isNotEmpty())
        // 状态 = Playwright 是否已装（playwright 命令存在）
        assertTrue(connector.statusCheck().contains("command -v playwright"))
        // 状态 key 即工具 id（连字符），与 installed map 的 key 一致
        assertTrue(connector.statusCheck().contains("playwright-mcp="))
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
        assertEquals(Toolbox.Kind.NPM, connector.kind())
        assertTrue(Toolbox.isConnector("ffmpeg-skill"))
        assertTrue("安装应确保 ffmpeg 可用", connector.installCommand().contains("ubox-install apt ffmpeg"))
        assertTrue("安装应装 npm 包", connector.installCommand().contains("ubox-install npm ffmpeg-skill"))
        assertEquals("ffmpeg-skill", connector.check())
        val remove = connector.removeCommand()
        assertTrue("卸载应清理 npm 包", remove.contains("ubox-install npm-remove ffmpeg-skill"))
        assertTrue("卸载应撤销智能体注册", remove.contains("mcp remove ffmpeg-skill"))
        assertTrue("状态检测应输出 ffmpeg 安装状态", Toolbox.statusScript().contains("echo ffmpeg=1"))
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
        val client = Toolbox.SECTIONS.first { it.titleKey() == Toolbox.SECTION_CLIENT_KEY }
        assertEquals(
            "客户端开发依次为 Android SDK 36/37、NDK、MinGW、Flutter",
            listOf("androidsdk", "androidsdk37", "androidndk", "mingw", "flutter"),
            client.tools().map { it.id() },
        )
        assertNull("工具清单不含 Kuikly", Toolbox.find("kuikly"))
        val mingw = Toolbox.find("mingw")!!
        val flutter = Toolbox.find("flutter")!!
        assertEquals(Toolbox.Kind.COMING_SOON, mingw.kind())
        assertEquals(Toolbox.Kind.COMING_SOON, flutter.kind())
        assertTrue("未实装条目状态应为未安装", mingw.statusCheck().contains("mingw=0"))
        assertTrue("未实装条目状态应为未安装", flutter.statusCheck().contains("flutter=0"))
    }

    @Test
    fun `取消Web服务器分区并移除Apache与Caddy`() {
        assertTrue(
            "环境页不再包含 Web 服务器分区",
            Toolbox.SECTIONS.none { it.titleKey() == "section_web_server" },
        )
        assertNull("不再提供 Apache", Toolbox.find("apache"))
        assertNull("不再提供 Caddy", Toolbox.find("caddy"))
        assertEquals("nginx 归入网络服务工具分区", Toolbox.SECTION_NETWORK_KEY, Toolbox.NETWORK_SECTION.titleKey())
        assertEquals(Toolbox.Kind.APT, tool("nginx").kind())
    }

    @Test
    fun `数据服务分区含 Neo4j 与新增占位条目`() {
        val db = Toolbox.SECTIONS.first { it.titleKey() == Toolbox.SECTION_DB_KEY }
        assertEquals(
            "数据服务分区顺序",
            listOf("mysql57", "mysql", "postgres", "redis", "neo4j", "mongodb", "rustfs", "opensearch"),
            db.tools().map { it.id() },
        )
        val neo4j = Toolbox.find("neo4j")!!
        assertEquals(Toolbox.Kind.COMING_SOON, neo4j.kind())
        assertTrue("Neo4j 状态应为未安装", neo4j.statusCheck().contains("neo4j=0"))
        // MySQL 5.7：官方仓库无 arm64 包，保持占位，状态恒未安装，避免被误判已装
        val mysql57 = Toolbox.require("mysql57")
        assertEquals(Toolbox.Kind.COMING_SOON, mysql57.kind())
        assertTrue("MySQL 5.7 状态应为未安装", mysql57.statusCheck().contains("mysql57=0"))
    }

    @Test
    fun `数据服务分区新增MongoDB RustFS OpenSearch占位且RabbitMQ移除`() {
        val db = Toolbox.SECTIONS.first { it.titleKey() == Toolbox.SECTION_DB_KEY }
        val ids = db.tools().map { it.id() }
        // MongoDB 排在 neo4j 之后；RustFS/OpenSearch 自其他分区并入；RabbitMQ 整体移除
        assertTrue("MongoDB 应在 neo4j 之后", ids.indexOf("mongodb") > ids.indexOf("neo4j"))
        assertEquals("mongodb 应为未实装条目", Toolbox.Kind.COMING_SOON, Toolbox.require("mongodb").kind())
        assertEquals("rustfs 应为未实装条目", Toolbox.Kind.COMING_SOON, Toolbox.require("rustfs").kind())
        assertEquals("opensearch 应为未实装条目", Toolbox.Kind.COMING_SOON, Toolbox.require("opensearch").kind())
        assertNull("RabbitMQ 应整体移除", Toolbox.find("rabbitmq"))
        assertTrue("Playwright 不再作为环境页工具", Toolbox.find("playwright") == null)
    }

    @Test
    fun `部署与运维分区dnsmasq mkcert实装其余占位`() {
        val deploy = Toolbox.SECTIONS.first { it.titleKey() == Toolbox.SECTION_DEPLOY_KEY }
        assertEquals(
            "部署与运维分区顺序",
            listOf("dnsmasq", "mkcert", "pyinfra", "ansible", "woodpecker", "rehearse", "actrun"),
            deploy.tools().map { it.id() },
        )
        // dnsmasq 走 apt，mkcert 走 GitHub 单文件下载；二者均已实装
        assertEquals(Toolbox.Kind.APT, Toolbox.require("dnsmasq").kind())
        assertEquals(Toolbox.Kind.CURL, Toolbox.require("mkcert").kind())
        assertTrue("mkcert 应指向 linux-arm64 二进制", Toolbox.require("mkcert").installCommand().contains("mkcert-v1.4.4-linux-arm64"))
        // 其余条目先占位不实现
        for (id in listOf("pyinfra", "ansible", "woodpecker", "rehearse", "actrun")) {
            assertEquals("$id 应为未实装条目", Toolbox.Kind.COMING_SOON, Toolbox.require(id).kind())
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
        assertEquals("settings_section_agent_os", Toolbox.AGENT_OS_SECTION.titleKey())
        assertEquals("settings_section_ai_agents", Toolbox.AI_AGENT_SECTION.titleKey())
        assertEquals("settings_section_other_agents", Toolbox.OTHER_AGENT_SECTION.titleKey())
        assertEquals(
            "智能页分区顺序：智能体基底、编程智能体、业务智能体",
            listOf("settings_section_agent_os", "settings_section_ai_agents", "settings_section_other_agents"),
            Toolbox.AGENT_SECTIONS.map { it.titleKey() },
        )
        assertTrue(Toolbox.AI_AGENT_SECTION.tools().isNotEmpty())
        for (section in Toolbox.SECTIONS) {
            assertFalse("AI 分区不应混入环境标签", section.titleKey() == "settings_section_ai_agents")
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
        assertTrue("claude 分支查 mcp list", script.contains("claude mcp list 2>/dev/null | grep -qw ai-search"))
        assertTrue("输出注册状态键值", script.contains("echo claude=1") && script.contains("echo claude=0"))
        // qoder 双版本：检测与注册都走各自命令名（qoderclicn / qodercli），均支持 MCP
        assertTrue("qodercli 分支查 mcp list", script.contains("qodercli mcp list 2>/dev/null | grep -qw ai-search"))
        assertTrue("qodercn 分支走 qoderclicn 命令", script.contains("qoderclicn mcp list 2>/dev/null | grep -qw ai-search"))
        assertTrue("输出 qoder 注册状态键值", script.contains("echo qodercli=1") && script.contains("echo qodercn=0"))
        // antigravity 的 CLI 是 agy，但输出键必须是智能体 id
        assertTrue(script.contains("agy mcp list 2>/dev/null | grep -qw ai-search"))
        assertTrue(script.contains("echo antigravity=1"))
        // 配置文件型（opencode/kilo/mimo）：查带引号的 JSON 键
        assertTrue("opencode 分支查配置文件", script.contains("grep -qs") && script.contains("opencode.json"))
        // 全部 MCP 宿主智能体逐一输出注册状态（MCP_AGENT_IDS 全覆盖，含智能体基底中的 Pi）
        for (id in listOf("opencode", "claude", "codex", "antigravity", "copilot", "pi", "kilo", "kiro", "grok", "codebuddy", "qodercn", "qodercli", "qwen", "mimo", "codewhale")) {
            assertTrue("缺少 $id 的检测输出", script.contains("echo $id=1"))
        }
        assertTrue("Pi 应支持 MCP 注册", "pi" in Toolbox.MCP_AGENT_IDS)
        assertTrue("MiMoCode 应支持 MCP 注册", "mimo" in Toolbox.MCP_AGENT_IDS)
        assertTrue("MiMoCode 检测查配置目录", script.contains("mimocode.json") && script.contains("\$HOME/.mimocode/bin/mimo"))
        assertTrue("Kiro CLI 应支持 MCP 注册", "kiro" in Toolbox.MCP_AGENT_IDS)
        assertTrue("Kiro CLI 检测走 kiro-cli mcp list", script.contains("kiro_bin") && script.contains("mcp list global"))
        assertTrue("Grok Build 应支持 MCP 注册", "grok" in Toolbox.MCP_AGENT_IDS)
        assertTrue("Grok Build 检测走 grok mcp list", script.contains("grok_bin") && script.contains("mcp list"))
        assertFalse("已移除的 Gemini CLI 不应出现在 MCP 列表", "gemini" in Toolbox.MCP_AGENT_IDS)
        assertTrue("CodeWhale 应支持 MCP 注册", "codewhale" in Toolbox.MCP_AGENT_IDS)
        assertTrue("CodeWhale 检测走 codewhale mcp list", script.contains("codewhale_bin") && script.contains("mcp list"))
        assertTrue("Pi 检测走 pi mcp list", script.contains("pi_bin") && script.contains("mcp list"))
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
        assertNull("Gemini CLI 应已移除", Toolbox.find("gemini"))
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
        assertEquals(Toolbox.Kind.CURL, cn.kind())
        assertFalse("curl 类不依赖 node", cn.needsNode())
        assertEquals(
            "curl -fL --progress-bar https://static.qoder.com.cn/qoder-cli-cn/install.sh | bash",
            cn.installCommand(),
        )
        assertEquals("qoderclicn update", cn.updateCommand())
        assertEquals(
            "状态检测回退 ~/.local/bin",
            "if command -v qoderclicn >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/qoderclicn\" ]; " +
                "then echo qodercn=1; else echo qodercn=0; fi",
            cn.statusCheck(),
        )
        assertEquals("\"\$HOME/.local/bin/qoderclicn\"", cn.launchCommand())
        assertEquals("中文版用户数据含共用的 qodersec 目录", listOf("\$HOME/.qoder-cn", "\$HOME/.qodersec"), cn.userData()?.toList())
        // 卸载清本体与入口软链，并精确清 shell 配置的调度块与 Added by 两行
        assertTrue("应删版本化二进制目录", cn.removeCommand().contains("rm -rf \"\$HOME/.qoder-cn/bin/qoderclicn\""))
        assertTrue("应删 entry 调度脚本目录", cn.removeCommand().contains("\"\$HOME/.qoder-cn/entry\""))
        assertTrue("应删入口软链", cn.removeCommand().contains("rm -f \"\$HOME/.local/bin/qoderclicn\""))
        assertTrue("应清调度 PATH 块", cn.removeCommand().contains("'/# QODER_DISPATCHER_PATH v1/,/# END QODER_DISPATCHER_PATH v1/d'"))
        assertTrue("应清 Added by 两行", cn.removeCommand().contains("'/^# Added by qoder.* install$/{N;"))

        val en = tool("qodercli")
        assertEquals(
            "curl -fL --progress-bar https://qoder.com/install | bash",
            en.installCommand(),
        )
        assertEquals("qodercli update", en.updateCommand())
        assertEquals("\"\$HOME/.local/bin/qodercli\"", en.launchCommand())
        assertEquals(listOf("\$HOME/.qoder", "\$HOME/.qodersec"), en.userData()?.toList())
        assertTrue(en.removeCommand().contains("rm -rf \"\$HOME/.qoder/bin/qodercli\" \"\$HOME/.qoder/entry\""))
    }

    @Test
    fun `Trae CLI 命令契约与用户数据`() {
        val trae = tool("trae")
        assertEquals(Toolbox.Kind.CURL, trae.kind())
        assertFalse("curl 类不依赖 node", trae.needsNode())
        assertEquals(
            "curl -fL --progress-bar https://trae.cn/trae-cli/install.sh | bash",
            trae.installCommand(),
        )
        assertEquals("traecli update", trae.updateCommand())
        assertEquals(
            "状态检测回退 ~/.local/bin",
            "if command -v traecli >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/traecli\" ]; " +
                "then echo trae=1; else echo trae=0; fi",
            trae.statusCheck(),
        )
        assertEquals("\"\$HOME/.local/bin/traecli\"", trae.launchCommand())
        assertEquals(listOf("\$HOME/.trae"), trae.userData()?.toList())
        // 卸载清 ~/.local/bin 的 traex 与兼容名软链，并删版本化释放目录
        assertTrue(
            "应删全部可见命令软链",
            trae.removeCommand().contains("for n in traex coco traecli trae-cli trae-agent ta; do rm -f \"\$HOME/.local/bin/\$n\"; done"),
        )
        assertTrue("应删版本化释放目录", trae.removeCommand().contains("rm -rf \"\$HOME/.local/share/traecli\""))
    }

    @Test
    fun `MiMoCode 安装更新卸载与 MCP 契约`() {
        val mimo = tool("mimo")
        assertEquals(Toolbox.Kind.CURL, mimo.kind())
        assertFalse("curl 类不依赖 node", mimo.needsNode())
        assertEquals("curl -fsSL https://mimo.xiaomi.com/install | bash", mimo.installCommand())
        assertEquals("mimo upgrade", mimo.updateCommand())
        assertEquals(
            "状态检测回退 ~/.mimocode/bin",
            "if command -v mimo >/dev/null 2>&1 || [ -x \"\$HOME/.mimocode/bin/mimo\" ]; " +
                "then echo mimo=1; else echo mimo=0; fi",
            mimo.statusCheck(),
        )
        assertEquals("\"\$HOME/.mimocode/bin/mimo\"", mimo.launchCommand())
        assertEquals(
            "MiMoCode 用户数据含 config/data/cache/state 四个目录",
            listOf(
                "\$HOME/.config/mimocode",
                "\$HOME/.local/share/mimocode",
                "\$HOME/.cache/mimocode",
                "\$HOME/.local/state/mimocode",
            ),
            mimo.userData()?.toList(),
        )
        assertTrue("应清安装目录", mimo.removeCommand().contains("rm -rf \"\$HOME/.mimocode\""))
        assertTrue("应清 PATH 标记块", mimo.removeCommand().contains("# mimocode"))
        val add = Toolbox.mcpConfigureScript("ai-search", "playwright mcp --headless", setOf("mimo"))
        assertTrue(
            "MiMoCode MCP 写入 mimocode 配置的 mcp 对象",
            add.contains("ubox-jsonc.cjs add") &&
                add.contains("mimocode.json") &&
                add.contains("\"command\":[\"playwright\",\"mcp\",\"--headless\"]"),
        )
        val remove = Toolbox.mcpRemoveScript("ai-search")
        assertTrue("MiMoCode MCP 应可移除", remove.contains("mimocode.json") && remove.contains("ubox-jsonc.cjs remove"))
    }

    @Test
    fun `opencode kilo 与 Copilot 用户数据目录`() {
        assertEquals(
            "opencode 用户数据含缓存与状态目录",
            listOf(
                "\$HOME/.config/opencode",
                "\$HOME/.local/share/opencode",
                "\$HOME/.cache/opencode",
                "\$HOME/.local/state/opencode",
            ),
            tool("opencode").userData()?.toList(),
        )
        assertEquals(
            "kilo 用户数据含缓存与状态目录",
            listOf(
                "\$HOME/.config/kilo",
                "\$HOME/.local/share/kilo",
                "\$HOME/.cache/kilo",
                "\$HOME/.local/state/kilo",
            ),
            tool("kilo").userData()?.toList(),
        )
        assertEquals(
            "Copilot 用户数据含缓存目录",
            listOf("\$HOME/.copilot", "\$HOME/.cache/copilot"),
            tool("copilot").userData()?.toList(),
        )
    }

    @Test
    fun `CodeWhale 安装更新卸载与 MCP 契约`() {
        val codewhale = tool("codewhale")
        assertEquals(Toolbox.Kind.CURL, codewhale.kind())
        assertFalse("curl 类不依赖 node", codewhale.needsNode())
        assertEquals("curl -fsSL https://codewhale.net/install.sh | bash", codewhale.installCommand())
        assertEquals("codewhale update", codewhale.updateCommand())
        assertEquals(
            "状态检测回退 ~/.local/bin",
            "if command -v codewhale >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/codewhale\" ]; " +
                "then echo codewhale=1; else echo codewhale=0; fi",
            codewhale.statusCheck(),
        )
        assertEquals("\"\$HOME/.local/bin/codewhale\"", codewhale.launchCommand())
        assertEquals(listOf("\$HOME/.codewhale"), codewhale.userData()?.toList())
        assertTrue("应优先调用自带卸载", codewhale.removeCommand().contains("uninstall --yes"))
        assertTrue("应清理二进制与兼容入口", codewhale.removeCommand().contains("rm -f \"\$HOME/.local/bin/codewhale\" \"\$HOME/.local/bin/codew\""))
        assertTrue("应清理 PATH 标记块", codewhale.removeCommand().contains("# >>> codewhale PATH >>>"))
        val add = Toolbox.mcpConfigureScript("ai-search", "playwright mcp --headless", setOf("codewhale"))
        assertTrue("CodeWhale MCP 应使用 --command/--arg", add.contains("codewhale_bin") && add.contains("--command='playwright'") && add.contains("--arg='mcp'") && add.contains("--arg='--headless'"))
        val remove = Toolbox.mcpRemoveScript("ai-search")
        assertTrue("CodeWhale MCP 应可移除", remove.contains("codewhale_bin") && remove.contains("mcp remove ai-search"))
    }

    @Test
    fun `Kiro CLI 安装更新卸载与 MCP 契约`() {
        val kiro = tool("kiro")
        assertEquals(Toolbox.Kind.CURL, kiro.kind())
        assertFalse("curl 类不依赖 node", kiro.needsNode())
        assertEquals("curl -fsSL https://cli.kiro.dev/install | bash", kiro.installCommand())
        assertEquals("kiro-cli update", kiro.updateCommand())
        assertEquals(
            "状态检测回退 ~/.local/bin",
            "if command -v kiro-cli >/dev/null 2>&1 || [ -x \"\$HOME/.local/bin/kiro-cli\" ]; " +
                "then echo kiro=1; else echo kiro=0; fi",
            kiro.statusCheck(),
        )
        assertEquals("\"\$HOME/.local/bin/kiro-cli\"", kiro.launchCommand())
        assertEquals(listOf("\$HOME/.kiro"), kiro.userData()?.toList())
        val remove = kiro.removeCommand()
        assertTrue("应优先调用官方卸载", remove.contains("\"\$kiro_bin\" uninstall"))
        assertTrue(
            "应兜底清理三个二进制",
            remove.contains("rm -f \"\$HOME/.local/bin/kiro-cli\" \"\$HOME/.local/bin/kiro-cli-chat\" \"\$HOME/.local/bin/kiro-cli-term\""),
        )
        assertFalse("卸载本体不应误删用户数据目录", remove.contains("rm -rf \"\$HOME/.kiro\""))
        val add = Toolbox.mcpConfigureScript("ai-search", "playwright mcp --headless", setOf("kiro"))
        assertTrue(
            "Kiro CLI MCP 注册走 mcp add --name/--command/--args/--scope global",
            add.contains("kiro_bin") &&
                add.contains("\"\$kiro_bin\" mcp remove --name ai-search --scope global") &&
                add.contains("\"\$kiro_bin\" mcp add --name ai-search --command 'playwright'") &&
                add.contains("--args='mcp'") &&
                add.contains("--args='--headless'") &&
                add.contains("--scope global"),
        )
        val mcpRemove = Toolbox.mcpRemoveScript("ai-search")
        assertTrue(
            "Kiro CLI MCP 应可移除",
            mcpRemove.contains("\"\$kiro_bin\" mcp remove --name ai-search --scope global"),
        )
    }

    @Test
    fun `Grok Build 安装更新卸载与 MCP 契约`() {
        val grok = tool("grok")
        assertEquals(Toolbox.Kind.CURL, grok.kind())
        assertFalse("curl 类不依赖 node", grok.needsNode())
        assertEquals("curl -fsSL https://x.ai/cli/install.sh | bash", grok.installCommand())
        assertEquals("grok update", grok.updateCommand())
        assertEquals(
            "状态检测回退 ~/.grok/bin",
            "if command -v grok >/dev/null 2>&1 || [ -x \"\$HOME/.grok/bin/grok\" ]; " +
                "then echo grok=1; else echo grok=0; fi",
            grok.statusCheck(),
        )
        assertEquals("\"\$HOME/.grok/bin/grok\"", grok.launchCommand())
        assertEquals(listOf("\$HOME/.grok"), grok.userData()?.toList())
        val remove = grok.removeCommand()
        assertTrue(
            "应清理安装产物",
            remove.contains("rm -rf \"\$HOME/.grok/bin\" \"\$HOME/.grok/downloads\" \"\$HOME/.grok/completions\""),
        )
        assertTrue("应清理 shell 标记块", remove.contains("# >>> grok installer >>>") && remove.contains("# <<< grok installer <<<"))
        assertTrue("应移除指向 ~/.grok/bin 的 PATH 软链", remove.contains("readlink") && remove.contains("\"\$HOME/.local/bin/agent\""))
        assertFalse("卸载本体不应误删用户数据目录", remove.contains("rm -rf \"\$HOME/.grok\""))
        val add = Toolbox.mcpConfigureScript("ai-search", "playwright mcp --headless", setOf("grok"))
        assertTrue(
            "Grok Build MCP 注册走 mcp add --",
            add.contains("grok_bin") &&
                add.contains("\"\$grok_bin\" mcp remove ai-search") &&
                add.contains("\"\$grok_bin\" mcp add ai-search -- playwright mcp --headless"),
        )
        val mcpRemove = Toolbox.mcpRemoveScript("ai-search")
        assertTrue("Grok Build MCP 应可移除", mcpRemove.contains("\"\$grok_bin\" mcp remove ai-search"))
    }

    @Test
    fun `DeepSeek Harness 使用指定 npm 安装命令并归入智能体基底`() {
        val dsh = tool("dsh")
        assertEquals("tool_dsh_title", dsh.titleKey())
        assertEquals("tool_dsh_summary", dsh.summaryKey())
        assertEquals(Toolbox.Kind.NPM, dsh.kind())
        assertTrue("npm 类智能体依赖 node", dsh.needsNode())
        assertTrue(
            "安装应确保满足 engines 的 Node 版本（dsh 需 Node 24+）",
            dsh.installCommand().contains("ubox-install node 24.24.0"),
        )
        assertTrue(
            "安装应走官方 npm 命令并跳过可选依赖",
            dsh.installCommand().contains("npm --yes --loglevel info install --global --omit=optional @deepseek-ai/dsh@latest"),
        )
        assertTrue("状态检测走 dsh 命令", dsh.statusCheck().contains("command -v dsh"))
        assertEquals("DeepSeek Harness 用户数据目录", listOf("\$HOME/.dsh"), dsh.userData()?.toList())
        assertEquals("ubox-install npm-remove @deepseek-ai/dsh ; rm -f /usr/local/bin/dsh", dsh.removeCommand())
        assertTrue("dsh 应位于智能体基底分组", dsh in Toolbox.AGENT_OS_SECTION.tools())
        assertFalse("dsh 不应位于编程智能体分组", dsh in Toolbox.AI_AGENT_SECTION.tools())
    }

    @Test
    fun `installIfMissingCommand 先探测再安装`() {
        val node = tool("node")
        val script = node.installIfMissingCommand()
        assertTrue("应先执行状态检测", script.startsWith("if { " + node.statusCheck() + "; }"))
        assertTrue("应按 node=1 判断已安装", script.contains("grep -q '^node=1$'"))
        assertTrue("未安装时执行安装命令", script.contains("else " + node.installCommand()))
        val python = tool("python")
        assertTrue("Python 同样先探测", python.installIfMissingCommand().contains(python.statusCheck()))
    }

    @Test
    fun `MCP 分区独立且连接器可识别`() {
        assertEquals("settings_section_mcp", Toolbox.MCP_SECTION.titleKey())
        assertEquals(5, Toolbox.MCP_SECTION.tools().size)
        val mcpTools = Toolbox.MCP_SECTION.tools()
        assertEquals("Gen Image 应排在搜索引擎之前", "gen-image", mcpTools[0].id())
        assertEquals("搜索引擎应排在 Gen Image 之后", "ai-search-mcp", mcpTools[1].id())
        for (section in Toolbox.SECTIONS) {
            assertFalse("MCP 分区不应混入环境标签", section.titleKey() == "settings_section_mcp")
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
        assertEquals(Toolbox.Kind.NPM, connector.kind())
        assertTrue(Toolbox.isConnector("ai-search-mcp"))
        assertEquals(Toolbox.find("ai-search-mcp"), connector)
        // 纯搜索无本地数据目录
        assertEquals(null, connector.userData())
        // 安装走 npm、状态检测就是全局 bin 本身
        assertTrue(connector.installCommand().contains("ubox-install npm ai-search-mcp"))
        assertEquals("ai-search-mcp", connector.check())
        // 卸载要撤销各智能体里的注册（注册名 ai-search），避免智能体拉起已删除的命令
        val remove = connector.removeCommand()
        assertTrue("应清理 npm 包", remove.contains("ubox-install npm-remove ai-search-mcp"))
        assertTrue("应撤销智能体里的注册", remove.contains("mcp remove ai-search"))
    }

    @Test
    fun `AI搜索引擎注册命令按区域注入env`() {
        // 国际：不设 SEARCH_REGION，auto 直接走海外链，命令直连
        val intl = Toolbox.connectorConfigScript("ai-search-mcp", setOf("claude"), emptyList())
        assertTrue("国际区域应直连命令", intl!!.contains("-- ai-search-mcp"))
        assertFalse("国际区域不应注入区域变量", intl.contains("SEARCH_REGION"))
        assertTrue("注册名应取短为 ai-search", intl.contains("claude mcp add --scope user ai-search"))
        // 中国大陆：SEARCH_REGION=cn-zh（env 包装，宿主按 command=env 解析，零宿主差异）
        val cn = Toolbox.connectorConfigScript("ai-search-mcp", setOf("claude"), listOf("SEARCH_REGION=cn-zh"))
        assertTrue(cn!!.contains("-- env SEARCH_REGION=cn-zh ai-search-mcp"))
    }

    @Test
    fun `连接器配置脚本按勾选智能体注册`() {
        val script = Toolbox.connectorConfigScript("sculta-3d", setOf("claude"))
        assertNotNull(script)
        assertTrue(script!!.contains("claude mcp add"))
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
        assertTrue("应清理旧版包", remove.contains("ubox-install npm-remove forma-3d"))
        assertTrue("应清理旧版遗留软链", remove.contains("/usr/local/bin/forma-3d-mcp"))
    }

    @Test
    fun `gen-image 是内置脚本连接器且无需 npm 包`() {
        val tool = Toolbox.find("gen-image")!!
        assertEquals(Toolbox.Kind.SCRIPT, tool.kind())
        assertTrue("安装应校验 rootfs 服务脚本", tool.installCommand().contains("/usr/local/lib/ubox/gen-image-mcp.cjs"))
        assertTrue("状态应检测 rootfs 服务脚本", tool.statusCheck().contains("gen-image-mcp.cjs"))
        assertTrue("卸载应清理旧 npm 包残留", tool.removeCommand().contains("ubox-install npm-remove gen-image-mcp"))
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
        assertEquals("ubox-install node 22.24.0 '$url'", tool("node").installCommand(url))
        assertEquals("ubox-install node 24.24.0 '$url'", tool("node24").installCommand(url))
        assertEquals("ubox-install node 26.15.1 '$url'", tool("node26").installCommand(url))
        assertEquals("ubox-install python 3.12.16 '$url'", tool("python").installCommand(url))
        assertEquals("ubox-install python 3.13.18 '$url'", tool("python313").installCommand(url))
        assertEquals("ubox-install python 3.14.11 '$url'", tool("python314").installCommand(url))
        assertEquals("ubox-install python 3.15.3 '$url'", tool("python315").installCommand(url))
        assertEquals("ubox-install go '$url'", tool("golang").installCommand(url))
        assertEquals("ubox-install android-sdk 36 '$url'", tool("androidsdk").installCommand(url))
        assertEquals("ubox-install android-sdk 37 '$url'", tool("androidsdk37").installCommand(url))
        assertEquals("ubox-rust '$url'", tool("rust").installCommand(url))
        assertEquals("ubox-rust", tool("rust").installCommand())
        // 无下载源的工具忽略该参数，保持原命令
        assertEquals(
            "ubox-install apt curl wget ca-certificates dnsutils net-tools",
            tool("net").installCommand(url),
        )
    }

    @Test
    fun `uv 卸载同时清理直装目录与旧 local 目录两个落点`() {
        val remove = tool("uv").removeCommand()
        assertTrue("直装版 uvx 应一并删除", remove.contains("/usr/local/bin/uvx"))
        assertTrue("旧脚本版落点应继续清理", remove.contains("\$HOME/.local/bin/uvx"))
    }

    /** C/C++ 与 make 拆分：gcc/g++ 归语言运行时，make 与 Task 合并到构建区。 */
    @Test
    fun `C 加加 归入语言运行时且不含 make`() {
        val c = tool("build")
        assertEquals(Toolbox.Kind.APT, c.kind())
        assertEquals(listOf("gcc", "g++", "libc6-dev"), c.packages().toList())
        assertEquals("ubox-install apt gcc g++ libc6-dev", c.installCommand())
        val language = Toolbox.SECTIONS.first { it.titleKey() == Toolbox.SECTION_LANGUAGE_KEY }
        val build = Toolbox.SECTIONS.first { it.titleKey() == Toolbox.SECTION_BUILD_KEY }
        assertTrue("C/C++ 应归入语言运行时", c in language.tools())
        assertFalse("C/C++ 不应留在构建与包管理", c in build.tools())
    }

    @Test
    fun `Make 走 apt 且归入构建与包管理`() {
        val make = tool("make")
        assertEquals(Toolbox.Kind.APT, make.kind())
        assertEquals(listOf("make"), make.packages().toList())
        assertEquals("ubox-install apt make", make.installCommand())
        assertEquals("ubox-install apt-remove make", make.removeCommand())
        assertTrue("状态应检查 apt 包", make.statusCheck().contains("dpkg-query"))
        val build = Toolbox.SECTIONS.first { it.titleKey() == Toolbox.SECTION_BUILD_KEY }
        assertTrue("Make 应归入构建与包管理", make in build.tools())
    }

    /** Aster：构建分组内的直装工具，装到 /usr/local/bin 并支持状态检测与卸载。 */
    @Test
    fun `Aster 在构建分组可直装卸载并检测状态`() {
        val aster = tool("aster")
        val build = Toolbox.SECTIONS.first { it.titleKey() == Toolbox.SECTION_BUILD_KEY }
        assertTrue("Aster 应归入构建与包管理", aster in build.tools())
        assertEquals("Aster 应紧随 GNU Make", listOf("uv", "make", "aster"), build.tools().take(3).map { it.id() })
        assertFalse("构建与包管理不再包含 just", "just" in build.tools().map { it.id() })
        assertTrue("Aster 直连官方 GitHub，不提供选源", aster.sources().isEmpty())
        assertTrue("安装命令应包含 aster", aster.installCommand().contains("aster"))
        assertTrue("卸载应清理 /usr/local/bin/aster", aster.removeCommand().contains("/usr/local/bin/aster"))
        assertTrue(
            "状态检测应输出 aster 已安装/未安装",
            aster.statusCheck().contains("aster=1") && aster.statusCheck().contains("aster=0"),
        )
    }

    @Test
    fun `环境页工具清单不含 Task`() {
        // Cloudsmith apt 源国内常被重置（curl 35），Task 依赖该源，环境页不提供安装。
        val ids = Toolbox.SECTIONS.flatMap { section -> section.tools().map { it.id() } }
        assertFalse("环境页工具清单不含 Task", "task" in ids)
    }

    /** 多版本工具按组折叠：JDK、Android SDK/NDK、语言运行时与数据库 MySQL 均已登记，NDK 不并入 SDK 组。 */
    @Test
    fun `多版本工具分组覆盖 JDK Android 语言运行时与数据库`() {
        val groups = Toolbox.VERSION_GROUPS.associateBy { it.titleKey() }
        assertEquals(listOf("jdk17", "jdk21"), groups["group_openjdk"]!!.toolIds().toList())
        assertEquals(listOf("androidsdk", "androidsdk37"), groups["group_android_sdk"]!!.toolIds().toList())
        assertEquals(listOf("androidndk"), groups["group_android_ndk"]!!.toolIds().toList())
        assertEquals(listOf("node", "node24", "node26"), groups["group_node"]!!.toolIds().toList())
        assertEquals(listOf("python", "python313", "python314", "python315"), groups["group_python"]!!.toolIds().toList())
        assertEquals(listOf("php"), groups["group_php"]!!.toolIds().toList())
        assertEquals(listOf("golang"), groups["group_go"]!!.toolIds().toList())
        assertEquals(listOf("mysql57", "mysql"), groups["group_mysql"]!!.toolIds().toList())
        for (group in Toolbox.VERSION_GROUPS) {
            for (id in group.toolIds()) {
                assertNotNull("分组 $id 应有对应工具", Toolbox.find(id))
            }
            // 成员必须同区，环境页才会把它们收进同一张分组卡
            val hosting =
                Toolbox.SECTIONS.filter { section ->
                    group.toolIds().any { id -> section.tools().any { it.id() == id } }
                }
            assertEquals("分组 ${group.titleKey()} 的成员应位于同一分区", 1, hosting.size)
            val ids = hosting.first().tools().map { it.id() }
            assertTrue("分组 ${group.titleKey()} 的成员应全部在该分区", ids.containsAll(group.toolIds().toList()))
        }
        assertEquals("group_openjdk", Toolbox.groupOf("jdk17")?.titleKey())
        assertEquals("group_android_sdk", Toolbox.groupOf("androidsdk37")?.titleKey())
        assertEquals("group_android_ndk", Toolbox.groupOf("androidndk")?.titleKey())
        assertEquals("group_node", Toolbox.groupOf("node")?.titleKey())
        assertEquals("group_node", Toolbox.groupOf("node24")?.titleKey())
        assertEquals("group_node", Toolbox.groupOf("node26")?.titleKey())
        assertEquals("group_python", Toolbox.groupOf("python")?.titleKey())
        assertEquals("group_python", Toolbox.groupOf("python313")?.titleKey())
        assertEquals("group_python", Toolbox.groupOf("python314")?.titleKey())
        assertEquals("group_python", Toolbox.groupOf("python315")?.titleKey())
        assertEquals("group_php", Toolbox.groupOf("php")?.titleKey())
        assertEquals("group_go", Toolbox.groupOf("golang")?.titleKey())
        assertEquals("group_mysql", Toolbox.groupOf("mysql")?.titleKey())
        assertNull("未分组工具不应被误归入版本组", Toolbox.groupOf("build"))
    }

    /** Node.js 22/24/26 三个版本独立共存：各自目录、装卸命令带版本、状态检测互不干扰。 */
    @Test
    fun `Node 三个版本独立安装且状态按版本区分`() {
        assertEquals("tool_node_title", tool("node").titleKey())
        assertEquals("tool_node24_title", tool("node24").titleKey())
        assertEquals("tool_node26_title", tool("node26").titleKey())
        assertEquals("ubox-install node 22.24.0", tool("node").installCommand())
        assertEquals("ubox-install node 24.24.0", tool("node24").installCommand())
        assertEquals("ubox-install node 26.15.1", tool("node26").installCommand())
        assertEquals("ubox-install node 22.24.0 remove", tool("node").removeCommand())
        assertEquals("ubox-install node 24.24.0 remove", tool("node24").removeCommand())
        assertEquals("ubox-install node 26.15.1 remove", tool("node26").removeCommand())
        for ((id, version) in listOf("node" to "22.24.0", "node24" to "24.24.0", "node26" to "26.15.1")) {
            val status = tool(id).statusCheck()
            assertTrue("$id 状态应检查独立目录", status.contains("/opt/node/v$version/bin/node"))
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
        assertEquals("tool_python_title", tool("python").titleKey())
        assertEquals("tool_python313_title", tool("python313").titleKey())
        assertEquals("tool_python314_title", tool("python314").titleKey())
        assertEquals("tool_python315_title", tool("python315").titleKey())
        assertEquals("ubox-install python 3.12.16", tool("python").installCommand())
        assertEquals("ubox-install python 3.13.18", tool("python313").installCommand())
        assertEquals("ubox-install python 3.14.11", tool("python314").installCommand())
        assertEquals("ubox-install python 3.15.3", tool("python315").installCommand())
        assertEquals("ubox-install python 3.12.16 remove", tool("python").removeCommand())
        for ((id, version) in listOf(
            "python" to "3.12.16",
            "python313" to "3.13.18",
            "python314" to "3.14.11",
            "python315" to "3.15.3",
        )) {
            val status = tool(id).statusCheck()
            assertTrue("$id 状态应检查独立目录", status.contains("/opt/python/v$version/bin/python3"))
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
        assertEquals(Toolbox.Kind.ANDROID_NDK, ndk.kind())
        assertEquals("ubox-install android-ndk", ndk.installCommand())
        assertEquals("ubox-install android-ndk remove", ndk.removeCommand())
        val client = Toolbox.SECTIONS.first { it.titleKey() == Toolbox.SECTION_CLIENT_KEY }
        assertTrue("NDK 应归入客户端开发", ndk in client.tools())
        // 版本号只认 guest 脚本里的 NDK_VER，避免状态检测与安装脚本各自硬编码后漂移
        val script =
            listOf("app/src/main/assets/guest/ubox-android-ndk", "src/main/assets/guest/ubox-android-ndk")
                .map(::File)
                .first { it.isFile }
                .readText()
        val version = Regex("NDK_VER=(\\S+)").find(script)?.groupValues?.get(1)
        assertNotNull("安装脚本应声明 NDK_VER", version)
        assertTrue(
            "状态检测应指向脚本实际安装的版本目录 $version",
            ndk
                .statusCheck()
                .contains("/opt/android-sdk/ndk/$version/toolchains/llvm/prebuilt/linux-arm64/bin/clang"),
        )
        assertTrue("脚本应使用 arm64 官方包", script.contains("android-ndk-r31-beta1-linux-arm64.zip"))
        assertTrue("脚本应声明 arm64 宿主工具链目录", script.contains("prebuilt/linux-arm64/bin"))
    }

    /** 36 / 37 两个 SDK 条目并存：id 唯一、装卸命令带各自版本、状态检测查各自目录。 */
    @Test
    fun `Android SDK 36 与 37 独立安装`() {
        assertEquals("tool_androidsdk_title", tool("androidsdk").titleKey())
        assertEquals("tool_androidsdk37_title", tool("androidsdk37").titleKey())
        assertEquals("ubox-install android-sdk 36", tool("androidsdk").installCommand())
        assertEquals("ubox-install android-sdk 37", tool("androidsdk37").installCommand())
        assertEquals("ubox-install android-sdk 36 remove", tool("androidsdk").removeCommand())
        assertEquals("ubox-install android-sdk 37 remove", tool("androidsdk37").removeCommand())
        // 37 起 API 号带小版本，platform 目录是 android-37.1 而非 android-37
        assertTrue(tool("androidsdk").statusCheck().contains("/opt/android-sdk/build-tools/36.0.0/aapt2"))
        assertTrue(tool("androidsdk").statusCheck().contains("/opt/android-sdk/platforms/android-36"))
        assertTrue(tool("androidsdk37").statusCheck().contains("/opt/android-sdk/build-tools/37.0.0/aapt2"))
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
                    "${section.titleKey()} 的工具状态检测含未闭合 test：${t.statusCheck()}",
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
    fun `每个 curl 与 script 工具都有专属命令契约`() {
        val tools =
            Toolbox.ALL_SECTIONS
                .flatMap { it.tools().asIterable() }
                .filter { it.kind() == Toolbox.Kind.CURL || it.kind() == Toolbox.Kind.SCRIPT }
        for (tool in tools) {
            assertTrue("${tool.id()} 缺少专属命令契约", tool.id() in TOOL_COMMAND_SPECS)
        }
        for (id in TOOL_COMMAND_SPECS.keys) {
            assertNotNull("契约引用了不存在的工具 $id", Toolbox.find(id))
        }
    }
}
