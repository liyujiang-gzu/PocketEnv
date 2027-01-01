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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Projects 纯逻辑单测：类型识别、工作区解析、列表脚本与输出解析。 */
class ProjectsTest {
    // ---------------------------------------------------------- detectType

    @Test
    fun `识别 Node 项目`() {
        assertEquals("Node.js", Projects.detectType(setOf("package.json")))
    }

    @Test
    fun `识别 Python 项目`() {
        assertEquals("Python", Projects.detectType(setOf("pyproject.toml")))
        assertEquals("Python", Projects.detectType(setOf("requirements.txt")))
        assertEquals("Python", Projects.detectType(setOf("setup.py")))
    }

    @Test
    fun `识别 Go Gradle Maven Rust Kotlin`() {
        assertEquals("Go", Projects.detectType(setOf("go.mod")))
        assertEquals("Go", Projects.detectType(setOf("go.work")))
        assertEquals("Gradle", Projects.detectType(setOf("build.gradle")))
        assertEquals("Gradle", Projects.detectType(setOf("build.gradle.kts")))
        assertEquals("Maven", Projects.detectType(setOf("pom.xml")))
        assertEquals("Rust", Projects.detectType(setOf("Cargo.toml")))
        assertEquals("Kotlin", Projects.detectType(setOf(".kotlin")))
    }

    @Test
    fun `Makefile 识别为 Make 而非 C 加加`() {
        assertEquals("Make", Projects.detectType(setOf("Makefile")))
        assertEquals("C / C++ · Make", Projects.detectType(setOf("CMakeLists.txt", "Makefile")))
    }

    @Test
    fun `Taskfile 识别为 Task`() {
        assertEquals("Task", Projects.detectType(setOf("Taskfile.yml")))
        assertEquals("Task", Projects.detectType(setOf("Taskfile.yaml")))
    }

    @Test
    fun `仅 Git 仓库`() {
        assertEquals("Git 仓库", Projects.detectType(setOf(".git")))
    }

    @Test
    fun `无标记时识别为通用目录`() {
        assertEquals("通用目录", Projects.detectType(setOf()))
        assertEquals("通用目录", Projects.detectType(setOf("random.txt")))
    }

    @Test
    fun `具体语言优先于 Git`() {
        // 既是 node 项目又是 git 仓库时，两个语言级命中都返回（Node.js 规则在前）
        assertEquals("Node.js · Git 仓库", Projects.detectType(setOf("package.json", ".git")))
    }

    // ---------------------------------------------------------- 两级识别（框架 > 语言）

    @Test
    fun `框架优先于语言`() {
        assertEquals(
            "Spring Boot · Maven",
            Projects.detectType(setOf("src/main/resources/application.yml", "pom.xml")),
        )
    }

    @Test
    fun `多命中用点号连接`() {
        assertEquals("Flutter · Dart / Flutter", Projects.detectType(setOf("pubspec.yaml")))
    }

    @Test
    fun `Spring Boot 识别 yaml 与 properties`() {
        assertEquals("Spring Boot", Projects.detectType(setOf("src/main/resources/application.properties")))
        assertEquals("Spring Boot", Projects.detectType(setOf("src/main/resources/application.yaml")))
        assertEquals("Spring Boot", Projects.detectType(setOf("src/main/resources/application.yml")))
    }

    @Test
    fun `pom 内容含 Spring Boot 坐标才识别为 Spring Boot`() {
        val marker = "pom.xml" + Projects.CONTENT_MARKER_SEPARATOR + "org.springframework.boot"
        assertEquals("Spring Boot · Maven", Projects.detectType(setOf("pom.xml", marker)))
        // 只有 pom.xml、内容没有 Boot 坐标：普通 Maven 项目
        assertEquals("Maven", Projects.detectType(setOf("pom.xml")))
    }

    @Test
    fun `解析脚本输出的 Spring Boot 内容标记`() {
        val marker = "pom.xml" + Projects.CONTENT_MARKER_SEPARATOR + "org.springframework.boot"
        val projects = Projects.parse("pom.xml,$marker,|demo\n")
        assertEquals(1, projects.size)
        assertEquals("Spring Boot · Maven", projects.single().type())
    }

    @Test
    fun `子目录标记命中`() {
        assertEquals("Next.js", Projects.detectType(setOf("next.config.mjs")))
        assertEquals("Android", Projects.detectType(setOf("app/src/main/AndroidManifest.xml")))
        assertEquals("Tauri", Projects.detectType(setOf("src-tauri/tauri.conf.json")))
    }

    @Test
    fun `识别技能包`() {
        assertEquals("技能包", Projects.detectType(setOf("SKILL.md")))
        assertEquals("技能包 · Git 仓库", Projects.detectType(setOf("SKILL.md", ".git")))
        // 只认项目根：子目录里的 SKILL.md 不把整个仓库标成技能包
        assertEquals("通用目录", Projects.detectType(setOf("skills/demo/SKILL.md")))
    }

    @Test
    fun `目录标记命中`() {
        assertEquals("Git 仓库", Projects.detectType(setOf(".git")))
        assertEquals("WordPress", Projects.detectType(setOf("wp-config.php")))
        assertEquals("WordPress", Projects.detectType(setOf("wp-content")))
        assertEquals("WordPress", Projects.detectType(setOf("wp-includes")))
    }

    @Test
    fun `多个框架按规则顺序`() {
        assertEquals(
            "Spring Boot · Spring Cloud",
            Projects.detectType(
                setOf(
                    "src/main/resources/bootstrap.yml",
                    "src/main/resources/application.yml",
                ),
            ),
        )
    }

    // ---------------------------------------------------------- resolveWorkspace

    @Test
    fun `空白时解析默认工作区`() {
        assertEquals("/root/work", Projects.resolveWorkspace(null))
        assertEquals("/root/work", Projects.resolveWorkspace(""))
        assertEquals("/root/work", Projects.resolveWorkspace("   "))
        assertEquals("/root/work", Projects.resolveWorkspace("~/work/"))
    }

    @Test
    fun `波浪号展开为用户目录`() {
        assertEquals("/root", Projects.resolveWorkspace("~"))
        assertEquals("/root/proj", Projects.resolveWorkspace("~/proj"))
        assertEquals("/root/proj", Projects.resolveWorkspace("~/proj/"))
        assertEquals("/root/proj", Projects.resolveWorkspace("~/proj//"))
    }

    @Test
    fun `相对路径挂到用户目录下`() {
        assertEquals("/root/work", Projects.resolveWorkspace("work"))
        assertEquals("/root/a/b", Projects.resolveWorkspace("a/b"))
    }

    @Test
    fun `绝对路径保持不变`() {
        assertEquals("/opt/ws", Projects.resolveWorkspace("/opt/ws"))
        assertEquals("/opt/ws", Projects.resolveWorkspace("/opt/ws/"))
    }

    // ---------------------------------------------------------- listingScript

    @Test
    fun `脚本创建目录并遍历`() {
        val script = Projects.listingScript("/root/work")
        assertTrue("应先确保目录存在", script.contains("mkdir -p '/root/work'"))
        assertTrue("应进入工作区目录", script.contains("cd '/root/work'"))
        assertTrue("应遍历一级子目录", script.contains("for d in */"))
        assertTrue("应检查 git 目录标记", script.contains("\"\${d}.git\""))
        assertTrue(script.contains("package.json"))
        assertTrue(script.contains("go.work"))
        assertTrue(script.contains("echo \"\$m|\$n\""))
    }

    @Test
    fun `脚本转义路径中的单引号`() {
        val script = Projects.listingScript("/root/it's")
        assertTrue(script.contains("'/root/it'\\''s'"))
    }

    @Test
    fun `子目录标记拼接目录变量`() {
        val script = Projects.listingScript("/root/work")
        assertTrue("子路径应拼到 \${d} 后", script.contains("\"\${d}src/main/resources/application.yml\""))
        assertTrue("根级标记同样带 \${d}", script.contains("\"\${d}package.json\""))
    }

    @Test
    fun `pom 内容标记用 grep 读内容`() {
        val script = Projects.listingScript("/root/work")
        assertTrue(
            "pom.xml 存在后应 grep 内容",
            script.contains("[ -f \"\${d}pom.xml\" ] && grep -q -F 'org.springframework.boot' \"\${d}pom.xml\""),
        )
        assertTrue(
            "命中后记 路径#关键字 标记",
            script.contains("m=\"\${m}pom.xml#org.springframework.boot,\""),
        )
    }

    @Test
    fun `目录标记使用 -d 判断`() {
        val script = Projects.listingScript("/root/work")
        assertTrue("git 目录标记用 -d", script.contains("[ -d \"\${d}.git\" ]"))
        assertTrue("wp-content 目录标记用 -d", script.contains("[ -d \"\${d}wp-content\" ]"))
        assertTrue("wp-includes 目录标记用 -d", script.contains("[ -d \"\${d}wp-includes\" ]"))
    }

    @Test
    fun `大小写变体探测小写`() {
        val script = Projects.listingScript("/root/work")
        assertTrue("Makefile 应探测 makefile", script.contains("\"\${d}makefile\""))
        assertTrue("Dockerfile 应探测 dockerfile", script.contains("\"\${d}dockerfile\""))
    }

    @Test
    fun `小写命中仍记录规范路径`() {
        val script = Projects.listingScript("/root/work")
        assertTrue(script.contains("m=\"\${m}Makefile,\""))
    }

    @Test
    fun `重命名脚本目标已存在时退出`() {
        val script = Projects.renameScript("/root/work/a", "/root/work/b")
        assertTrue("目标存在应先判断", script.contains("[ -e '/root/work/b' ]"))
        assertTrue("命中后应报错退出", script.contains("exit 1"))
        assertTrue("未命中时移动目录", script.contains("mv '/root/work/a' '/root/work/b'"))
    }

    // ---------------------------------------------------------- parse

    @Test
    fun `解析基本输出`() {
        val output = "package.json,|web\ngo.mod,|api\n|note\n"
        val projects = Projects.parse(output)
        assertEquals(3, projects.size)
        assertEquals(Projects.Project("web", "Node.js"), projects[0])
        assertEquals(Projects.Project("api", "Go"), projects[1])
        assertEquals(Projects.Project("note", "通用目录"), projects[2])
    }

    @Test
    fun `解析多个标记`() {
        val projects = Projects.parse("pyproject.toml,.git,|app\n")
        assertEquals(1, projects.size)
        assertEquals("Python · Git 仓库", projects[0].type())
    }

    @Test
    fun `解析含竖线的目录名`() {
        val projects = Projects.parse("package.json,|a|weird|name\n")
        assertEquals(1, projects.size)
        assertEquals("a|weird|name", projects[0].name())
        assertEquals("Node.js", projects[0].type())
    }

    @Test
    fun `跳过格式错误与空行`() {
        val projects = Projects.parse("\n\nno-bar-here\nCargo.toml,|\nCargo.toml,|ok\n")
        assertEquals(1, projects.size)
        assertEquals("ok", projects[0].name())
    }

    @Test
    fun `解析空输入`() {
        assertTrue(Projects.parse(null).isEmpty())
        assertTrue(Projects.parse("").isEmpty())
    }

    // ---------------------------------------------------------- release 签名 / 构建脚本

    @Test
    fun `release构建脚本带clean且拷贝到备份目录`() {
        val script = Projects.releaseBuildScript("/root/work/app")
        assertTrue(script.contains("cd '/root/work/app'"))
        assertTrue(script.contains("source /etc/profile.d/ubox-android-sdk.sh"))
        assertTrue(script.contains("./gradlew clean assembleRelease --info --configuration-cache"))
        assertTrue(script.contains("apk/release"))
        assertTrue(script.contains("${Projects.EXPORT_DIR}/"))
        assertTrue(script.contains("basename"))
        // gradle 失败必须带着真实退出码退出，不能被后面的「未找到 APK」掩盖
        assertFalse(script.contains("assembleRelease --info &&"))
        assertTrue(script.contains("rc=\$?"))
        assertTrue(script.contains("gradlew 退出码"))
        // 老环境的 profile 脚本没有信任库自检，构建脚本自己再兜一次
        assertTrue(script.contains("ubox-install java-trust"))
        // 信任库修不好就直接失败，别让 gradle 抛出 trustAnchors SSL 异常
        assertFalse(script.contains("java-trust || true"))
        assertTrue(script.contains("构建失败：JVM 信任库不可用"))
        // 未配置签名时直接退出，避免产出一个装不上的 unsigned 包
        assertTrue(script.contains("grep -q \"signingConfig\""))
        assertTrue(script.contains("未配置 release 签名"))
    }

    @Test
    fun `构建脚本输出 APK 标记供终端页安装`() {
        for (script in listOf(Projects.debugBuildScript("/root/work/app"), Projects.releaseBuildScript("/root/work/app"))) {
            // 机器标记而不是中文提示：提示文案怎么改都不影响自动安装
            assertTrue(script.contains("echo \"${Projects.APK_MARKER}${Projects.EXPORT_DIR}/\$NAME\""))
            // 拷贝失败要明确失败，不能带着旧包继续往下走
            assertTrue(script.contains("cp \"\$APK\" ${Projects.EXPORT_DIR}/ || { echo '构建失败：拷贝 APK 到备份目录失败'; exit 1; }"))
        }
        // release 不把 unsigned 包当成产物
        assertTrue(Projects.releaseBuildScript("/root/work/app").contains("! -name '*-unsigned.apk'"))
    }

    @Test
    fun `从终端输出解析构建产物路径`() {
        assertEquals(
            "${Projects.EXPORT_DIR}/app-debug.apk",
            Projects.apkFromOutput("> Task :app:assembleDebug\n${Projects.APK_MARKER}${Projects.EXPORT_DIR}/app-debug.apk\napp-debug.apk\n"),
        )
        // 多次构建取最后一次
        assertEquals(
            "${Projects.EXPORT_DIR}/b.apk",
            Projects.apkFromOutput("${Projects.APK_MARKER}${Projects.EXPORT_DIR}/a.apk\n${Projects.APK_MARKER}${Projects.EXPORT_DIR}/b.apk"),
        )
        // 只有人看的提示、构建失败或空输出时都不安装
        assertNull(Projects.apkFromOutput("已拷贝到 ${Projects.EXPORT_DIR}/"))
        assertNull(Projects.apkFromOutput("UBOX_APK=\n"))
        assertNull(Projects.apkFromOutput(""))
        assertNull(Projects.apkFromOutput(null))
    }

    @Test
    fun `导出标记按行解析并去重`() {
        val output =
            "构建中\n${Projects.EXPORT_MARKER}/sdcard/Download/backups/a.apk\n" +
                "${Projects.EXPORT_MARKER}/sdcard/Download/backups/b.tar.gz\n" +
                "${Projects.EXPORT_MARKER}/sdcard/Download/backups/a.apk\n"
        assertEquals(
            listOf("/sdcard/Download/backups/a.apk", "/sdcard/Download/backups/b.tar.gz"),
            Projects.exportsFromOutput(output),
        )
        assertTrue(Projects.exportsFromOutput("").isEmpty())
        assertTrue(Projects.exportsFromOutput(null).isEmpty())
    }

    @Test
    fun `构建与导出脚本输出导出标记`() {
        for (script in listOf(Projects.debugBuildScript("/root/work/app"), Projects.releaseBuildScript("/root/work/app"))) {
            assertTrue("构建脚本应输出导出标记", script.contains(Projects.EXPORT_MARKER))
        }
        assertTrue(Projects.mavenReleaseScript("/root/work/svc").contains(Projects.EXPORT_MARKER))
        assertTrue(Projects.exportScript("/root/work/demo", false).contains(Projects.EXPORT_MARKER))
        assertTrue(Projects.exportScript("/root/work/demo", true).contains(Projects.EXPORT_MARKER))
        assertTrue(Projects.viteDistExportScript("/root/work/web", false).contains(Projects.EXPORT_MARKER))
        assertTrue(Projects.viteDistExportScript("/root/work/web", true).contains(Projects.EXPORT_MARKER))
    }

    @Test
    fun `dist标记按行解析`() {
        assertEquals(
            "/root/work/web/dist",
            Projects.distFromOutput("构建中\n${Projects.DIST_MARKER}/root/work/web/dist\n"),
        )
        assertNull(Projects.distFromOutput("构建失败：npm run build 退出码 1"))
        assertNull(Projects.distFromOutput("${Projects.DIST_MARKER}\n"))
        assertNull(Projects.distFromOutput(null))
    }

    @Test
    fun `链接检测取屏幕最后一个URL并归一化`() {
        assertEquals(
            "http://127.0.0.1:3080",
            Projects.lastUrlFromScreen("dsh web ready\nWeb UI: http://127.0.0.1:3080"),
        )
        // 多 URL 取最后一个
        assertEquals(
            "https://example.com/docs",
            Projects.lastUrlFromScreen("see http://a.io first, then https://example.com/docs"),
        )
        // ANSI 包裹
        assertEquals(
            "http://127.0.0.1:3080",
            Projects.lastUrlFromScreen("\u001B[36mhttp://127.0.0.1:3080\u001B[39m"),
        )
        // 0.0.0.0 归一化
        assertEquals(
            "http://127.0.0.1:5173/",
            Projects.lastUrlFromScreen("http://0.0.0.0:5173/"),
        )
        // 无 URL / null
        assertNull(Projects.lastUrlFromScreen("VITE v8.0 ready in 300 ms"))
        assertNull(Projects.lastUrlFromScreen(null))
    }

    @Test
    fun `仅认证登录或本机局域网链接触发弹窗`() {
        assertTrue(Projects.shouldPromptUrl("https://claude.ai/oauth/authorize?x=1"))
        assertTrue(Projects.shouldPromptUrl("https://github.com/login/device"))
        assertTrue(Projects.shouldPromptUrl("http://localhost:5173/"))
        assertTrue(Projects.shouldPromptUrl("http://127.0.0.1:3080"))
        assertTrue(Projects.shouldPromptUrl("http://192.168.1.8:3000"))
        assertTrue(Projects.shouldPromptUrl("http://10.0.0.5:8080"))
        assertTrue(Projects.shouldPromptUrl("http://172.16.0.2:8000"))
        assertFalse(Projects.shouldPromptUrl("https://example.com/docs"))
        assertFalse(Projects.shouldPromptUrl("https://example.com/author/guide"))

        assertEquals(
            "应跳过普通外链取最后一个可提示链接",
            "https://example.com/auth/login",
            Projects.lastPromptableUrlFromScreen("see https://example.com/docs then https://example.com/auth/login"),
        )
        assertNull(Projects.lastPromptableUrlFromScreen("docs https://example.com/docs"))
    }

    @Test
    fun `中文标点与汉字不并入URL`() {
        // 中文句号与汉字截断
        assertEquals("http://x.com", Projects.lastUrlFromScreen("地址 http://x.com。请打开"))
        assertEquals("http://x.com", Projects.lastUrlFromScreen("详见http://x.com或者其它"))
        // ASCII 尾部标点（句尾句号、右括号）截断
        assertEquals("http://x.com", Projects.lastUrlFromScreen("visit http://x.com."))
        assertEquals("http://x.com/a", Projects.lastUrlFromScreen("(see http://x.com/a)"))
    }

    @Test
    fun `开发服务器访问地址从终端输出提取并归一化`() {
        assertEquals(
            "http://localhost:5173/",
            Projects.devServerUrlFromOutput("  ➜  Local:   http://localhost:5173/\n"),
        )
        assertEquals(
            "http://127.0.0.1:5173/",
            Projects.devServerUrlFromOutput("\u001B[36mhttp://0.0.0.0:5173/\u001B[39m"),
        )
        assertNull(Projects.devServerUrlFromOutput("VITE v8.0 ready in 300 ms"))
        assertNull(Projects.devServerUrlFromOutput(null))
    }

    @Test
    fun `运行与发布按项目类型选择脚本与是否安装`() {
        val android = Projects.Project("app", "Android · Gradle")
        val vite = Projects.Project("web", "Vite")
        val runAndroid = Projects.runLaunch(android, "/root/work/app")
        assertEquals("构建", runAndroid.label)
        assertTrue(runAndroid.script.contains("./gradlew assembleDebug"))
        assertEquals("debug 构建成功后要安装", LaunchAction.INSTALL_APK, runAndroid.action)
        val runVite = Projects.runLaunch(vite, "/root/work/web")
        assertEquals("运行", runVite.label)
        assertTrue(runVite.script.contains("npm run dev"))
        assertEquals("Vite 运行应识别开发服务器地址", LaunchAction.DEV_SERVER, runVite.action)
        val releaseAndroid = Projects.releaseLaunch(android, "/root/work/app")
        assertEquals("发布", releaseAndroid.label)
        assertTrue(releaseAndroid.script.contains("./gradlew clean assembleRelease"))
        assertEquals("release 构建成功后要安装", LaunchAction.INSTALL_APK, releaseAndroid.action)
        val releaseVite = Projects.releaseLaunch(vite, "/root/work/web")
        assertEquals("发布", releaseVite.label)
        assertTrue(releaseVite.script.contains("npm run build"))
        assertEquals("Vite 发布应提示打包导出 dist", LaunchAction.EXPORT_DIST, releaseVite.action)
    }

    @Test
    fun `debug构建脚本拷贝到备份目录并返回文件名`() {
        val script = Projects.debugBuildScript("/root/work/app")
        assertTrue(script.contains("cd '/root/work/app'"))
        assertTrue(script.contains("source /etc/profile.d/ubox-android-sdk.sh"))
        assertTrue(script.contains("./gradlew assembleDebug --info --configuration-cache"))
        assertTrue(script.contains("apk/debug"))
        assertTrue(script.contains("\$APK"))
        assertTrue(script.contains("${Projects.EXPORT_DIR}/"))
        assertTrue(script.contains("basename"))
        // 同上：gradle 失败时先报真实退出码，避免把 SSL/网络错误显示成「未找到 APK」
        assertFalse(script.contains("assembleDebug --info &&"))
        assertTrue(script.contains("rc=\$?"))
        assertTrue(script.contains("gradlew 退出码"))
        assertTrue(script.contains("ubox-install java-trust"))
        assertFalse(script.contains("java-trust || true"))
        assertTrue(script.contains("构建失败：JVM 信任库不可用"))
    }

    @Test
    fun `vite开发脚本每次安装依赖并以info级日志启动`() {
        val script = Projects.viteDevScript("/root/work/web")
        assertTrue(script.contains("cd '/root/work/web'"))
        assertTrue(script.contains("npm install --loglevel info"))
        assertTrue(!script.contains("npm ci"))
        assertTrue(script.contains("npm run dev -- --logLevel info"))
    }

    @Test
    fun `vite构建脚本只生成dist并输出标记，不直接打包导出`() {
        val script = Projects.viteBuildScript("/root/work/web")
        assertTrue(script.contains("cd '/root/work/web'"))
        assertTrue(script.contains("npm run build -- --logLevel info"))
        // 构建失败必须带真实退出码退出，不能被「未找到 dist 产物」掩盖
        assertFalse(script.contains("npm run build -- --logLevel info &&"))
        assertTrue(script.contains("rc=\$?"))
        assertTrue(script.contains("npm run build 退出码"))
        // 构建成功后才检查 dist 产物，并输出机器标记供终端页弹窗确认
        assertTrue(script.contains("[ -d dist ]"))
        assertTrue(script.contains("未找到 dist 产物"))
        assertTrue(script.contains(Projects.DIST_MARKER))
        assertFalse("打包导出应在用户确认后执行", script.contains("tar -czf"))
        assertFalse(script.contains(Projects.EXPORT_MARKER))
    }

    @Test
    fun `vite dist导出脚本复用导出能力，将dist内容按项目名压缩到SD卡Download`() {
        val tar = Projects.viteDistExportScript("/root/work/web", false)
        assertTrue(tar.startsWith("cd '/root/work/web' || {"))
        assertTrue(tar.contains("[ -d 'dist' ]"))
        assertTrue("复用导出脚本的输出目录约定", tar.contains("OUT=" + Projects.DOWNLOAD_DIR))
        assertTrue("不再带时间戳", !tar.contains("date +%Y%m%d-%H%M%S"))
        assertTrue(tar.contains("ARCHIVE=\"\$OUT/\$BASE.tar.gz\""))
        assertTrue(tar.contains("tar -czf \"\$ARCHIVE\" -C 'dist' ."))
        assertTrue(tar.contains(Projects.EXPORT_MARKER))
        val zip = Projects.viteDistExportScript("/root/work/web", true)
        assertTrue(zip.contains("未安装 zip"))
        assertTrue(zip.contains("ARCHIVE=\"\$OUT/\$BASE.zip\""))
        assertTrue(zip.contains("( cd 'dist' && zip -qr \"\$ARCHIVE\" . )"))
    }

    // ---------------------------------------------------------- release 签名检测

    @Test
    fun `签名检测脚本先查signingConfig再校验storeFile文件`() {
        val script = Projects.signingCheckScript("/root/work/app")
        assertTrue(script.contains("cd '/root/work/app'"))
        // 先确认 release 签名配置存在
        assertTrue(script.contains("grep -q 'signingConfig'"))
        assertTrue(script.contains("未找到 signingConfigs.release 签名配置"))
        // 再校验 storeFile 指向的文件，缺失时带上具体路径
        assertTrue(script.contains("grep -m1 'storeFile'"))
        assertTrue(script.contains("storeFile 指向的文件不存在"))
        // 相对路径按 gradle 文件所在目录解析，rootProject/rootDir 按项目根
        assertTrue(script.contains("dirname \"\$GRADLE\""))
        assertTrue(script.contains("*rootProject*|*rootDir*"))
        // 注释掉的配置不算数
        assertTrue(script.contains("grep -v '^[[:space:]]*//'"))
    }

    @Test
    fun `签名检测结果按三态解析`() {
        assertTrue(Projects.signingCheck("SIGNING=1").signed == true)
        val missing = Projects.signingCheck("SIGNING=0\nDETAIL=storeFile 指向的文件不存在：app/release.jks")
        assertTrue(missing.signed == false)
        assertEquals("storeFile 指向的文件不存在：app/release.jks", missing.detail)
        // 变量/环境变量等无法静态判断：放行
        assertNull(Projects.signingCheck("SIGNING=?").signed)
        assertNull(Projects.signingCheck("").signed)
        assertNull(Projects.signingCheck(null).signed)
    }

    // ---------------------------------------------------------- Maven / Gradle 构建

    @Test
    fun `Maven 项目运行与发布走 mvnw 且不装 APK`() {
        assertTrue(Projects.isMavenType(Projects.Project("svc", "Spring Boot · Maven")))
        assertFalse(Projects.isMavenType(Projects.Project("app", "Android · Gradle")))
        val boot = Projects.Project("svc", "Spring Boot · Maven · Git 仓库")
        val runBoot = Projects.runLaunch(boot, "/root/work/svc")
        assertEquals("运行", runBoot.label)
        assertTrue("Spring Boot 起开发服务器", runBoot.script.contains("./mvnw spring-boot:run"))
        assertEquals("Maven 产物不是 APK", LaunchAction.NONE, runBoot.action)
        assertFalse("Maven 项目不得走 gradlew", runBoot.script.contains("gradlew"))
        val plain = Projects.Project("lib", "Maven")
        val runPlain = Projects.runLaunch(plain, "/root/work/lib")
        assertTrue("普通 Maven 项目执行 package", runPlain.script.contains("./mvnw package"))
        val release = Projects.releaseLaunch(boot, "/root/work/svc")
        assertEquals("发布", release.label)
        assertTrue(release.script.contains("./mvnw clean package -DskipTests"))
        assertTrue("发布产物拷到公共备份目录", release.script.contains("/sdcard/Download/backups/"))
        assertTrue("排除 sources/javadoc 与 original 备份", release.script.contains("! -name '*.original'"))
        assertEquals(LaunchAction.NONE, release.action)
    }

    @Test
    fun `缺 wrapper 时用 mvn 或 gradle 生成并提示安装`() {
        val maven = Projects.mavenRunScript("/root/work/svc", true)
        assertTrue("用完整坐标生成 mvnw", maven.contains("maven-wrapper-plugin:3.3.2:wrapper"))
        assertTrue(maven.contains("未安装 Maven 3"))
        assertTrue(maven.contains("chmod +x ./mvnw"))
        val gradle = Projects.debugBuildScript("/root/work/app")
        assertTrue("缺 gradlew 时自动生成", gradle.contains("gradle wrapper"))
        assertTrue(gradle.contains("未安装 Gradle"))
        assertTrue(gradle.contains("chmod +x ./gradlew"))
    }

    @Test
    fun `构建环境预检脚本输出并解析`() {
        val script = Projects.buildEnvCheckScript("/root/work/svc")
        assertTrue(script.contains("cd '/root/work/svc'"))
        for (key in listOf("DIR=", "JDK=", "MVNW=", "MVN=", "GRADLEW=", "gradle9=")) {
            assertTrue("预检脚本应输出 $key", script.contains(key))
        }
        val maven = Projects.parseBuildEnv("DIR=1\nJDK=1\nMVNW=1\nMVN=0\nGRADLEW=0\ngradle9=0", true)
        assertTrue(maven.dirExists)
        assertTrue(maven.jdk)
        assertTrue("有 mvnw 即视为就绪", maven.wrapper)
        assertFalse("有 mvnw 时不再要求 mvn", maven.tool)
        val gradle = Projects.parseBuildEnv("DIR=1\nJDK=0\nMVNW=0\nMVN=0\nGRADLEW=0\ngradle9=1", false)
        assertFalse(gradle.jdk)
        assertFalse(gradle.wrapper)
        assertTrue("复用工具状态脚本的 gradle9 键", gradle.tool)
        // 目录不存在：只输出 DIR=0，其余视为不可用
        val gone = Projects.parseBuildEnv("DIR=0", true)
        assertFalse("目录不存在应可识别", gone.dirExists)
        // 检测失败（空输出）按全缺解析，由调用方决定放行
        val empty = Projects.parseBuildEnv(null, true)
        assertFalse(empty.jdk)
    }

    @Test
    fun `项目脚本进入目录失败即退出`() {
        val scripts =
            mapOf(
                "/root/work/svc" to
                    listOf(
                        Projects.mavenRunScript("/root/work/svc", true),
                        Projects.mavenReleaseScript("/root/work/svc"),
                    ),
                "/root/work/app" to
                    listOf(
                        Projects.debugBuildScript("/root/work/app"),
                        Projects.releaseBuildScript("/root/work/app"),
                    ),
                "/root/work/web" to
                    listOf(
                        Projects.viteDevScript("/root/work/web"),
                        Projects.viteBuildScript("/root/work/web"),
                        Projects.viteDistExportScript("/root/work/web", false),
                        Projects.viteDistExportScript("/root/work/web", true),
                    ),
            )
        for ((dir, list) in scripts) {
            for (script in list) {
                val first = script.lineSequence().first()
                assertEquals("$dir 的脚本应带 cd 守卫：$first", "cd '$dir' || { echo '项目目录不存在'; exit 1; }", first)
            }
        }
    }

    @Test
    fun `构建与导出产物统一写到公共备份目录`() {
        assertEquals("/sdcard/Download/backups", Projects.EXPORT_DIR)
        val scripts =
            listOf(
                Projects.mavenReleaseScript("/root/work/svc"),
                Projects.debugBuildScript("/root/work/app"),
                Projects.releaseBuildScript("/root/work/app"),
                Projects.exportScript("/root/work/demo", false),
                Projects.exportScript("/root/work/demo", true),
            )
        for (script in scripts) {
            assertTrue("产物应统一写到公共备份目录", script.contains(Projects.EXPORT_DIR))
            assertFalse(
                "不应写到 Download 根目录",
                script.replace(Projects.EXPORT_DIR, "").contains("/sdcard/Download"),
            )
        }
    }

    @Test
    fun `导出脚本按格式打包到备份目录并排除依赖与构建产物`() {
        val tar = Projects.exportScript("/root/work/demo", false)
        assertTrue(tar.startsWith("cd '/root/work/demo' || {"))
        assertTrue("备份目录与构建产物共用同一目录", tar.contains("OUT=" + Projects.EXPORT_DIR))
        assertTrue(tar.contains("mkdir -p \"\$OUT\""))
        assertTrue("文件名带时间戳", tar.contains("date +%Y%m%d-%H%M%S"))
        assertTrue(tar.contains("tar -czf"))
        for (skip in listOf(".git", "node_modules", "build", "target", ".gradle", ".idea", "dist")) {
            assertTrue("tar 应排除 $skip", tar.contains("--exclude=$skip"))
        }
        assertTrue(tar.contains("已导出到"))
        val zip = Projects.exportScript("/root/work/demo", true)
        assertTrue("缺 zip 时给出安装指引", zip.contains("未安装 zip"))
        assertTrue(zip.contains("zip -qr"))
        assertTrue(zip.contains("'*/.git/*'"))
        assertTrue(zip.contains("-\$STAMP.zip"))
    }

    @Test
    fun `只有 Maven 与 Gradle 项目需要预检构建环境`() {
        assertTrue(Projects.needsBuildEnvCheck(Projects.Project("svc", "Spring Boot · Maven")))
        assertTrue(Projects.needsBuildEnvCheck(Projects.Project("app", "Android · Gradle")))
        assertTrue(Projects.needsBuildEnvCheck(Projects.Project("lib", "Gradle")))
        assertFalse(Projects.needsBuildEnvCheck(Projects.Project("web", "Vite · Node.js")))
        assertFalse(Projects.needsBuildEnvCheck(Projects.Project("docs", "通用目录")))
        // 签名检查只对 Android 发布生效
        assertTrue(Projects.needsSigningCheck(Projects.Project("app", "Android · Gradle"), true))
        assertFalse(Projects.needsSigningCheck(Projects.Project("app", "Android · Gradle"), false))
        assertFalse(Projects.needsSigningCheck(Projects.Project("svc", "Spring Boot · Maven"), true))
        assertFalse(Projects.needsSigningCheck(Projects.Project("web", "Vite"), true))
    }

    @Test
    fun `项目分类由标签决定而非展示文案子串`() {
        val vite = Projects.detectProjectType(setOf("vite.config.ts"))
        assertTrue("识别结果应带 VITE 标签", vite.has(Projects.ProjectType.Tag.VITE))
        assertTrue("识别结果应保留展示文案", vite.label.contains("Vite"))
        // 仅展示文案含关键字、但领域标签为空时不得误判为 Vite 项目
        val custom = Projects.Project("site", Projects.ProjectType("VitePress"))
        assertFalse("展示文案不得参与领域判断", Projects.isViteType(custom))
        assertEquals("构建", Projects.runLaunch(custom, "/root/work/site").label)
    }
}
