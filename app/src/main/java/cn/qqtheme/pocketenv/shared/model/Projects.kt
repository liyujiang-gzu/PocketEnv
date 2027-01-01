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

import kotlinx.serialization.Serializable
import java.util.Locale

/** 项目页一次性终端动作完成后，宿主需要执行的后续行为。 */
@Serializable
enum class LaunchAction {
    /** 普通终端动作，结束后无需额外处理。 */
    NONE,

    /** 构建完成后安装本次产出的 APK。 */
    INSTALL_APK,

    /** 开发服务器就绪后提示用内置浏览器打开访问地址。 */
    DEV_SERVER,

    /** 发布构建生成 dist 后提示打包并导出到 SD 卡。 */
    EXPORT_DIST,
}

/**
 * 项目启动页的纯逻辑：工作区路径解析、子目录项目枚举、项目类型识别。
 *
 * <p>纯数据 + 纯函数，无 Android 依赖，可单元测试。工作区即 guest 内的一个目录
 * （默认 `~/work/`），其下每个子目录视为一个项目；项目类型按目录内的
 * 标记文件（package.json、go.mod、.git 等）推断，用于在 UI 上标注。
 */
class Projects private constructor() {
    /**
     * 项目领域分类：展示标签与机器可判定的标签集合分离，运行/构建/签名决策只看 [tags]。
     */
    data class ProjectType(
        val label: String,
        val tags: Set<Tag> = emptySet(),
    ) {
        enum class Tag {
            ANDROID,
            VITE,
            MAVEN,
            GRADLE,
            SPRING_BOOT,
            GIT,
        }

        fun has(tag: Tag): Boolean = tag in tags

        companion object {
            /** 测试/预览兼容：从旧展示标签恢复分类；生产解析请走 [detectProjectType]。 */
            fun fromLabel(label: String): ProjectType {
                val tags =
                    buildSet {
                        if (label.contains("Android")) add(Tag.ANDROID)
                        if (label.contains("Vite")) add(Tag.VITE)
                        if (label.contains("Maven")) add(Tag.MAVEN)
                        if (label.contains("Gradle")) add(Tag.GRADLE)
                        if (label.contains("Spring Boot")) add(Tag.SPRING_BOOT)
                        if (label.contains(GIT_LABEL)) add(Tag.GIT)
                    }
                return ProjectType(label, tags)
            }
        }
    }

    /** 一个项目：目录名 + 识别出的领域分类与展示标签。 */
    data class Project(
        val name: String,
        val typeInfo: ProjectType,
    ) {
        constructor(
            name: String,
            type: String,
        ) : this(name, ProjectType.fromLabel(type))

        fun name(): String = name

        fun type(): String = typeInfo.label

        fun hasTag(tag: ProjectType.Tag): Boolean = typeInfo.has(tag)
    }

    /**
     * 识别规则：标签 + 相对根路径（可含子目录）+ 是否目录标记。
     *
     * <p>默认只看路径存在性；[contains] 非空时改为读文件内容：路径存在且内容含该关键字
     * 才记 [marker]，用于 pom.xml 这类只能靠依赖坐标判断框架的场景。
     */
    private class Rule(
        val label: String,
        val paths: Array<out String>,
        val isDir: Boolean,
        val contains: String? = null,
        val tags: Set<ProjectType.Tag> = emptySet(),
    ) {
        /** 内容规则写进标记段的标识：`路径#关键字`。 */
        val marker: String
            get() = paths[0] + CONTENT_MARKER_SEPARATOR + contains
    }

    /**
     * 项目页一次性终端动作：会话名后缀、要执行的 guest 脚本、结束后的宿主行为。
     *
     * <p>把「哪个项目跑哪个脚本、跑完做什么」收在一处，便于单测覆盖；
     * [action] 沿终端路由与会话路由原样传递，避免新增动作时扩散多个布尔标记。
     */
    class Launch(
        /** 会话名后缀（「项目名 · 运行/构建/发布」）。 */
        @JvmField
        val label: String,
        @JvmField
        val script: String,
        @JvmField
        val action: LaunchAction = LaunchAction.NONE,
    )

    /**
     * release 签名检测结果：[signed] 为 true 已具备、false 缺失、null 静态判断不了（放行）；
     * [detail] 为缺失原因，用于弹窗说明。
     */
    class SigningCheck(
        val signed: Boolean?,
        val detail: String,
    )

    companion object {
        /** 工作区默认路径（guest 内，~ 即 /root）。 */
        @JvmField
        val DEFAULT_WORKSPACE = "~/work/"

        /** 构建脚本输出 APK 路径的机器标记前缀；终端页据此安装本次构建产物，不再匹配中文提示。 */
        const val APK_MARKER = "UBOX_APK="

        /** 需要导出到公共 Download 的产物路径标记前缀。 */
        const val EXPORT_MARKER = "UBOX_EXPORT="

        /** Vite 发布构建成功输出 dist 路径的机器标记前缀；终端页据此弹窗确认导出。 */
        const val DIST_MARKER = "UBOX_DIST="

        /** 构建与导出产物统一落到宿主的公共备份目录；guest 内经 proot 映射为同一路径。 */
        const val EXPORT_DIR = BackupPaths.GUEST_DIR

        /** 公共下载根目录（guest 路径）：Vite dist 发布包直接导出到 SD 卡 Download。 */
        const val DOWNLOAD_DIR = BackupPaths.DOWNLOAD_GUEST_DIR

        /** 发布包/导出归档文件名的时间戳格式（`date` 命令参数），两处脚本共用，改一处即全生效。 */
        const val STAMP_FORMAT = "+%Y%m%d-%H%M%S"

        /** 构建环境预检输出的键：与 [buildEnvCheckScript] 一一对应，避免脚本与解析漂移。 */
        const val BUILD_ENV_DIR = "DIR"
        const val BUILD_ENV_JDK = "JDK"
        const val BUILD_ENV_MVNW = "MVNW"
        const val BUILD_ENV_MVN = "MVN"
        const val BUILD_ENV_GRADLEW = "GRADLEW"

        /** maven-wrapper-plugin 版本：生成 mvnw 用完整坐标，避开 prefix 解析对仓库元数据的依赖。 */
        private const val MAVEN_WRAPPER_VERSION = "3.3.2"

        /** 项目目录不可用时脚本统一输出：预检与终端脚本共用同一句提示。 */
        private const val DIR_MISSING = "项目目录不存在"

        /** 从终端输出里取需要导出到公共 Download 的路径（按出现顺序去重）。 */
        @JvmStatic
        fun exportsFromOutput(output: String?): List<String> =
            output
                ?.lineSequence()
                ?.filter { it.startsWith(EXPORT_MARKER) }
                ?.map { it.removePrefix(EXPORT_MARKER).trim() }
                ?.filter { it.isNotEmpty() }
                ?.distinct()
                ?.toList()
                .orEmpty()

        /** Vite 开发服务器输出的本机访问地址（如 `http://localhost:5173/`）。 */
        private val DEV_SERVER_URL =
            Regex(
                """https?://(?:localhost|127\.0\.0\.1|0\.0\.0\.0)(?::\d+)?(?:/[^\s"'<>]*)?""",
                RegexOption.IGNORE_CASE,
            )

        /** 终端控制序列（颜色/光标等）：终端输出转纯文本后提取地址，避免转义符混入 URL。 */
        private val ANSI_ESCAPE = Regex("""\u001B\[[0-9;?]*[ -/]*[@-~]|\u001B\][^\u0007]*(?:\u0007|\u001B\\)""")

        /** 从开发服务器输出里提取访问地址；未就绪返回 null。 */
        @JvmStatic
        fun devServerUrlFromOutput(output: String?): String? {
            val text = output ?: return null
            val plain = ANSI_ESCAPE.replace(text, "")
            return DEV_SERVER_URL
                .find(plain)
                ?.value
                ?.replaceFirst("://0.0.0.0", "://127.0.0.1")
        }

        /** 终端屏幕里的通用 http(s) 链接；排除空白、引号括号与 CJK/全角区，中文文本自然截断。 */
        private val URL_PATTERN = Regex("""https?://[^\s"'<>\u3000-\u303f\u4e00-\u9fff\uff00-\uffef]+""")

        /** 链接尾部需要截断的 ASCII 标点（中英文句尾、右括号等）。 */
        private val URL_TRAILING_CHARS = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '\'', '"')

        /** 取终端最后一屏文本里最后一个链接（命令输出末尾通常是关键地址）；无链接返回 null。 */
        @JvmStatic
        fun lastUrlFromScreen(output: String?): String? {
            val plain = output?.let { ANSI_ESCAPE.replace(it, "") } ?: return null
            return URL_PATTERN
                .findAll(plain)
                .lastOrNull()
                ?.value
                ?.trimEnd(*URL_TRAILING_CHARS)
                ?.replaceFirst("://0.0.0.0", "://127.0.0.1")
        }

        /** 认证/登录类 URL 关键字：按路径/主机分段匹配，避免误伤 author 等普通外链。 */
        private val AUTH_URL_PATTERN =
            Regex("""(?i)(?:^|[/?&=#._-])(?:auth|oauth|authorize|login|signin|sign-in)(?:$|[/?&=#._-])""")

        /** 本机与局域网地址：localhost、回环、0.0.0.0 与 RFC1918 私网段。 */
        private val LOCAL_URL_PATTERN =
            Regex(
                """^https?://(?:localhost|127(?:\.\d{1,3}){3}|0\.0\.0\.0|\[::1\]|::1|""" +
                    """10(?:\.\d{1,3}){3}|192\.168(?:\.\d{1,3}){2}|172\.(?:1[6-9]|2\d|3[01])(?:\.\d{1,3}){2})""" +
                    """(?::\d+)?(?:[/?#].*)?$""",
                RegexOption.IGNORE_CASE,
            )

        /** 终端链接弹窗过滤：仅认证/登录地址或本机/局域网地址需要提示，普通外链不打扰。 */
        @JvmStatic
        fun shouldPromptUrl(url: String): Boolean {
            val lower = url.lowercase(Locale.ROOT)
            return AUTH_URL_PATTERN.containsMatchIn(lower) || LOCAL_URL_PATTERN.matches(lower)
        }

        /** 取最后一屏文本里最后一个满足弹窗过滤条件的链接；无则返回 null。 */
        @JvmStatic
        fun lastPromptableUrlFromScreen(output: String?): String? {
            val plain = output?.let { ANSI_ESCAPE.replace(it, "") } ?: return null
            return URL_PATTERN
                .findAll(plain)
                .map { it.value.trimEnd(*URL_TRAILING_CHARS).replaceFirst("://0.0.0.0", "://127.0.0.1") }
                .lastOrNull { shouldPromptUrl(it) }
        }

        /** 从 Vite 发布构建输出里取 dist 路径；未成功构建返回 null。 */
        @JvmStatic
        fun distFromOutput(output: String?): String? =
            output
                ?.lineSequence()
                ?.lastOrNull { it.startsWith(DIST_MARKER) }
                ?.substring(DIST_MARKER.length)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

        /** 从终端输出里取构建脚本最后输出的 APK 路径；没有标记返回 null。 */
        @JvmStatic
        fun apkFromOutput(output: String?): String? =
            output
                ?.lineSequence()
                ?.lastOrNull { it.startsWith(APK_MARKER) }
                ?.substring(APK_MARKER.length)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

        /** 签名检测脚本输出的状态标记前缀，见 [signingCheckScript]。 */
        const val SIGNING_MARKER = "SIGNING="

        /** 签名检测脚本输出的原因标记前缀。 */
        const val SIGNING_DETAIL = "DETAIL="

        /** 内容标记分隔符：枚举脚本把「路径#关键字」写入标记段，供 [detectType] 匹配。 */
        const val CONTENT_MARKER_SEPARATOR = "#"

        /** 解析 [signingCheckScript] 的输出：1 已具备、0 缺失、其余（含无输出）视为判断不了。 */
        @JvmStatic
        fun signingCheck(output: String?): SigningCheck {
            val lines = output?.lines().orEmpty()
            val state = lines.lastOrNull { it.startsWith(SIGNING_MARKER) }?.substring(SIGNING_MARKER.length)?.trim()
            val detail =
                lines
                    .lastOrNull { it.startsWith(SIGNING_DETAIL) }
                    ?.substring(SIGNING_DETAIL.length)
                    ?.trim()
                    .orEmpty()
            return SigningCheck(
                when (state) {
                    "1" -> true
                    "0" -> false
                    else -> null
                },
                detail,
            )
        }

        /**
         * 识别标签集中定义：既被 [isGitType] 等按字面量判断，也是 UI 直接展示的 type 文案，
         * 故统一在此单点维护（须先于 FRAMEWORKS/LANGUAGES 声明，供规则列表引用）。
         */
        val GIT_LABEL = "Git 仓库"
        private const val MINI_PROGRAM_LABEL = "小程序/小游戏"

        private fun file(
            label: String,
            vararg paths: String,
            tags: Set<ProjectType.Tag> = emptySet(),
        ): Rule = Rule(label, paths, false, tags = tags)

        private fun dir(
            label: String,
            vararg paths: String,
            tags: Set<ProjectType.Tag> = emptySet(),
        ): Rule = Rule(label, paths, true, tags = tags)

        /** 内容规则：文件存在且内容含 [contains] 才命中（如 pom.xml 的 Spring Boot 坐标）。 */
        private fun content(
            label: String,
            path: String,
            contains: String,
            tags: Set<ProjectType.Tag> = emptySet(),
        ): Rule = Rule(label, arrayOf(path), false, contains, tags)

        /** Spring Boot 的依赖坐标前缀：pom.xml 内容含它即视为 Spring Boot 项目。 */
        private const val SPRING_BOOT_COORDINATE = "org.springframework.boot"

        /** 主流框架（高优先级），按序收集命中项。 */
        private val FRAMEWORKS: List<Rule> =
            listOf(
                dir("RuoYi-Vue-Plus", "ruoyi-modules"),
                file("RuoYi-Vue-Plus", "bin/ry.sh", "bin/ry.bat"),
                dir("RuoYi", "ruoyi-admin"),
                file("RuoYi", "ry.sh", "ry.bat"),
                dir("ruoyi-vue-pro", "yudao-framework"),
                file(
                    "Spring Boot",
                    "src/main/resources/application.yml",
                    "src/main/resources/application.properties",
                    "src/main/resources/application.yaml",
                    tags = setOf(ProjectType.Tag.SPRING_BOOT),
                ),
                // Maven 项目没有配置文件时也能识别：pom.xml 引了 Spring Boot 依赖即命中
                content(
                    "Spring Boot",
                    "pom.xml",
                    SPRING_BOOT_COORDINATE,
                    tags = setOf(ProjectType.Tag.SPRING_BOOT),
                ),
                file("Spring Cloud", "src/main/resources/bootstrap.yml", "src/main/resources/bootstrap.properties"),
                file("Spring MVC", "src/main/webapp/WEB-INF/web.xml"),
                file("Micronaut", "micronaut-cli.yml"),
                file("Struts2", "src/main/resources/struts.xml"),
                file("Java EE", "src/main/webapp/WEB-INF/web.xml"),
                file("Vaadin", "vaadin.gradle"),
                file("Solon", "src/main/resources/solon.app.yml"),
                file("Scrapy", "scrapy.cfg"),
                file("Streamlit", ".streamlit/config.toml"),
                file("React", "src/App.jsx", "src/App.tsx"),
                file("Vue.js", "vue.config.js", "src/App.vue"),
                file("Nuxt.js", "nuxt.config.js", "nuxt.config.ts"),
                file("Next.js", "next.config.js", "next.config.mjs"),
                file("Angular", "angular.json"),
                file("Svelte", "svelte.config.js"),
                file("NestJS", "nest-cli.json"),
                file("Vite", "vite.config.js", "vite.config.ts", tags = setOf(ProjectType.Tag.VITE)),
                file("Webpack", "webpack.config.js", "webpack.common.js"),
                file("Rollup", "rollup.config.js", "rollup.config.mjs"),
                file("Electron", "electron-builder.yml", "electron-builder.json", "electron-builder.json5"),
                dir("Electron", "electron"),
                file("Tauri", "src-tauri/tauri.conf.json", "src-tauri/Cargo.toml"),
                file("Laravel", "artisan"),
                file("ThinkPHP", "think"),
                file("Symfony", "symfony.lock"),
                file("Webman", "webman"),
                file("Yii", "yii"),
                dir("WordPress", "wp-content", "wp-includes"),
                file("WordPress", "wp-config.php"),
                file("GoFrame", "manifest/config/config.yaml"),
                file("ASP.NET Core", "Program.cs"),
                file("ASP.NET MVC", "Global.asax"),
                file("Ruby on Rails", "config/routes.rb", "bin/rails"),
                file("Flutter", "pubspec.yaml", "lib/main.dart"),
                file("Ionic", "ionic.config.json", "capacitor.config.ts"),
                dir("uniapp", "uni-modules"),
                file("uniapp", "uni.scss"),
                file("uniapp x", "main.uts", "src/App.uvue"),
                dir("Android", "app/src/androidTest", tags = setOf(ProjectType.Tag.ANDROID)),
                file(
                    "Android",
                    "app/src/main/AndroidManifest.xml",
                    "app/proguard-rules.pro",
                    tags = setOf(ProjectType.Tag.ANDROID),
                ),
                dir("KMP", "shared/src/commonMain"),
                file("LangChain", "langchain.json"),
                file("DSH Plugin", "cordis.patch.yml"),
                // 技能包：项目根存在 SKILL.md 即视为一个 Agent 技能（单个技能或技能集合仓库）
                file("技能包", "SKILL.md"),
                file(MINI_PROGRAM_LABEL, "project.config.json", "app.wxss"),
            )

        /** 语言 / 构建工具（低优先级，作框架上下文补充），按序收集命中项。 */
        private val LANGUAGES: List<Rule> =
            listOf(
                file("Maven", "pom.xml", "mvnw", tags = setOf(ProjectType.Tag.MAVEN)),
                file("Gradle", "build.gradle", "build.gradle.kts", "gradlew", tags = setOf(ProjectType.Tag.GRADLE)),
                file("Scala", "build.sbt", "project/build.properties"),
                file("Clojure", "project.clj", "deps.edn"),
                file("Groovy", "Jenkinsfile"),
                file(
                    "C / C++",
                    "CMakeLists.txt",
                    "configure.ac",
                    "CMakePresets.json",
                    "meson.build",
                    "main.c",
                    "main.cpp",
                ),
                file("Make", "Makefile"),
                file("Task", "Taskfile.yml", "Taskfile.yaml"),
                file(
                    "Node.js",
                    "package.json",
                    "package-lock.json",
                    "yarn.lock",
                    "pnpm-lock.yaml",
                    "pnpm-workspace.yaml",
                    "bun.lockb",
                ),
                file("TypeScript", "tsconfig.json", "vue.config.ts", "vite.config.ts"),
                file(
                    "Python",
                    "pyproject.toml",
                    "requirements.txt",
                    "setup.py",
                    "setup.cfg",
                    "Pipfile",
                    "poetry.lock",
                    "uv.toml",
                    "main.py",
                ),
                file("Go", "go.mod", "go.sum", "go.work", "main.go"),
                file("Rust", "Cargo.toml", "Cargo.lock"),
                file("Ruby", "Gemfile", "Rakefile"),
                file("PHP", "composer.json", "index.php", "public/index.php", "phpunit.xml"),
                file("Swift", "Package.swift"),
                file("Dart / Flutter", "pubspec.yaml"),
                file("Elixir", "mix.exs"),
                file("Erlang", "rebar.config"),
                file("Haskell", "stack.yaml", "cabal.project"),
                file("Zig", "build.zig"),
                file("Perl", "Makefile.PL", "Build.PL"),
                file("R", "DESCRIPTION"),
                file("Julia", "Project.toml", "Manifest.toml"),
                file("OCaml", "dune-project"),
                file("Lua", ".luarocks"),
                dir("Kotlin", ".kotlin"),
                file("Kotlin", "gradle/libs.versions.toml"),
                file("Docker", "Dockerfile", "docker-compose.yml", "docker-compose.yaml", "compose.yaml"),
                file("Helm", "Chart.yaml"),
                file("Web", "index.html", "index.htm", "public/index.html", "public/index.htm"),
                dir(GIT_LABEL, ".git", tags = setOf(ProjectType.Tag.GIT)),
            )

        /** 项目是否属于指定领域分类。 */
        @JvmStatic
        fun hasTag(
            project: Project,
            tag: ProjectType.Tag,
        ): Boolean = project.hasTag(tag)

        /** 项目类型是否为 Android 项目。 */
        @JvmStatic
        fun isAndroidType(project: Project): Boolean = project.hasTag(ProjectType.Tag.ANDROID)

        /** 项目类型是否为 Vite 项目。 */
        @JvmStatic
        fun isViteType(project: Project): Boolean = project.hasTag(ProjectType.Tag.VITE)

        /** 项目类型是否为 Maven 项目（pom.xml 或 mvnw 标记）。 */
        @JvmStatic
        fun isMavenType(project: Project): Boolean = project.hasTag(ProjectType.Tag.MAVEN)

        /** 项目类型是否为 Gradle 项目（build.gradle(.kts) 或 gradlew 标记，含 Android 模板）。 */
        @JvmStatic
        fun isGradleType(project: Project): Boolean = project.hasTag(ProjectType.Tag.GRADLE)

        /** 项目类型是否为 Spring Boot：Maven「运行」据此选择 spring-boot:run。 */
        @JvmStatic
        fun isSpringBootType(project: Project): Boolean = project.hasTag(ProjectType.Tag.SPRING_BOOT)

        /** 运行/发布前是否需要预检构建环境：Maven 与 Gradle（含 Android）项目依赖 JDK 与 wrapper/工具。 */
        @JvmStatic
        fun needsBuildEnvCheck(project: Project): Boolean = isMavenType(project) || isAndroidType(project) || isGradleType(project)

        /** 发布前是否需要检查 Android release 签名：只有 Android（Gradle）项目产出 APK。 */
        @JvmStatic
        fun needsSigningCheck(
            project: Project,
            release: Boolean,
        ): Boolean = release && isAndroidType(project)

        /** 项目类型是否为 Git 仓库。 */
        @JvmStatic
        fun isGitType(project: Project): Boolean = project.hasTag(ProjectType.Tag.GIT)

        /** 无任何标记命中时的类型标签。 */
        private const val GENERIC = "通用目录"

        /** 按目录内存在的标记集合推断项目分类：框架全部命中项在前，语言/工具作上下文附后。 */
        @JvmStatic
        fun detectProjectType(markers: Collection<String>): ProjectType {
            val labels = LinkedHashSet<String>()
            val tags = LinkedHashSet<ProjectType.Tag>()
            for (rule in FRAMEWORKS) {
                if (matches(rule, markers)) {
                    labels.add(rule.label)
                    tags.addAll(rule.tags)
                }
            }
            for (rule in LANGUAGES) {
                if (matches(rule, markers)) {
                    labels.add(rule.label)
                    tags.addAll(rule.tags)
                }
            }
            return if (labels.isEmpty()) ProjectType(GENERIC) else ProjectType(labels.joinToString(" · "), tags)
        }

        /** 识别标签文本（展示用）；分类判断请用 [detectProjectType]。 */
        @JvmStatic
        fun detectType(markers: Collection<String>): String = detectProjectType(markers).label

        private fun matches(
            rule: Rule,
            markers: Collection<String>,
        ): Boolean {
            if (rule.contains != null) return markers.contains(rule.marker)
            for (path in rule.paths) {
                if (markers.contains(path)) return true
            }
            return false
        }

        /**
         * 把用户输入的工作区路径规整为 guest 内绝对路径：~ → /root，去尾部斜杠，
         * 相对路径兜底到 /root 下。空输入回落默认值。
         */
        @JvmStatic
        fun resolveWorkspace(input: String?): String {
            var path = if (input.isNullOrBlank()) DEFAULT_WORKSPACE else input.trim()
            if (path.startsWith("~")) path = "/root" + path.substring(1)
            if (!path.startsWith("/")) path = "/root/" + path
            while (path.length > 1 && path.endsWith("/")) {
                path = path.substring(0, path.length - 1)
            }
            return path
        }

        /** 项目目录（guest 绝对路径）：规整后的工作区 + 项目名。 */
        @JvmStatic
        fun projectDir(
            workspace: String?,
            project: Project,
        ): String = resolveWorkspace(workspace) + "/" + project.name()

        /**
         * 生成重命名项目目录的 guest 脚本：目标已存在时报错退出，避免 `mv` 把目录搬进目标里。
         */
        @JvmStatic
        fun renameScript(
            from: String,
            to: String,
        ): String {
            val target = Shell.quote(to)
            return "[ -e " +
                target +
                " ] && { echo " +
                Shell.quote("目标目录已存在：" + to) +
                "; exit 1; };\n" +
                "mv " +
                Shell.quote(from) +
                " " +
                target
        }

        /**
         * 生成枚举工作区子目录项目的 guest 脚本：确保目录存在，遍历一级非隐藏子目录，
         * 每个输出一行 `标记1,标记2,…|名称`（无标记则标记段为空）。
         *
         * <p>每个标记 = 从项目根出发的相对路径（可含子目录）。文件标记用 `-e`、
         * 目录标记（.git / wp-content / wp-includes）用 `-d` 判断存在性；命中即把
         * 规范路径追加进标记段。文件标记含大写字符时，再探测一次小写变体（大小写统一），
         * 命中仍记规范路径，供 [detectType] 匹配。
         *
         * <p>内容标记（如 pom.xml 引了 Spring Boot）不能只看存在性：文件存在后还要
         * `grep -q -F` 读内容，命中记 `路径#关键字`，同样由 [detectType] 匹配。
         */
        @JvmStatic
        fun listingScript(resolvedDir: String): String {
            val body = StringBuilder()
            for (rule in FRAMEWORKS) body.append(ruleLines(rule))
            for (rule in LANGUAGES) body.append(ruleLines(rule))
            val quoted = Shell.quote(resolvedDir)
            return "mkdir -p " +
                quoted +
                " 2>/dev/null\n" +
                "cd " +
                quoted +
                " 2>/dev/null || exit 0\n" +
                "for d in */ ; do\n" +
                "  [ -d \"\$d\" ] || continue\n" +
                "  n=\"\${d%/}\"\n" +
                "  case \"\$n\" in .*) continue ;; esac\n" +
                "  m=\"\"\n" +
                body +
                "  echo \"\$m|\$n\"\n" +
                "done\n"
        }

        /** 一条规则的全部判断语句：命中把标记 append 进标记段 m。 */
        private fun ruleLines(rule: Rule): String {
            if (rule.contains != null) return contentLines(rule)
            val sb = StringBuilder()
            for (path in rule.paths) {
                val test = if (rule.isDir) "-d" else "-e"
                // 用 ${d} / ${m} 花括号包裹：变量名会贪婪吞掉后续字母，直接 "$d$path" 会把
                // "package.json" 的 p 并进变量名（$dpackage 未定义→空），导致字母开头标记失效。
                sb
                    .append("  [ ")
                    .append(test)
                    .append(" \"\${d}")
                    .append(path)
                    .append("\" ]")
                    .append(" && m=\"\${m}")
                    .append(path)
                    .append(",\"\n")
                if (!rule.isDir && path != path.lowercase(Locale.ROOT)) {
                    // 大小写统一：探测小写变体，命中仍记规范路径
                    sb
                        .append("  [ ")
                        .append(test)
                        .append(" \"\${d}")
                        .append(path.lowercase(Locale.ROOT))
                        .append("\" ]")
                        .append(" && m=\"\${m}")
                        .append(path)
                        .append(",\"\n")
                }
            }
            return sb.toString()
        }

        /** 内容规则的判断语句：文件存在且含关键字时记 `路径#关键字` 标记（grep -F 按字面量匹配）。 */
        private fun contentLines(rule: Rule): String {
            val file = "\"\${d}" + rule.paths[0] + "\""
            return "  [ -f " +
                file +
                " ] && grep -q -F '" +
                rule.contains +
                "' " +
                file +
                " 2>/dev/null && m=\"\${m}" +
                rule.marker +
                ",\"\n"
        }

        /** 解析枚举脚本输出（仅 标记|名称 行）为项目列表。按第一个 | 切分，名字段取其后全部。 */
        @JvmStatic
        fun parse(output: String?): List<Project> {
            val projects = ArrayList<Project>()
            if (output == null) return projects
            for (line in output.split("\n")) {
                val bar = line.indexOf('|')
                if (bar < 0) continue
                val markers = HashSet<String>()
                for (marker in line.substring(0, bar).split(",")) {
                    val trimmed = marker.trim()
                    if (trimmed.isNotEmpty()) markers.add(trimmed)
                }
                val name = line.substring(bar + 1).trim()
                if (name.isEmpty()) continue
                projects.add(Project(name, detectProjectType(markers)))
            }
            return projects
        }

        /**
         * 构建环境预检脚本：输出项目目录、JDK、wrapper 与构建工具是否可用，供点击「运行」「生成发布包」
         * 前决定是否引导安装。JDK 用 `javac` 判断（apt、headless 与 Android SDK 流程装的 JDK 都能命中）；
         * wrapper 存在即视为就绪，wrapper 会自行下载对应发行包；Gradle 检测复用工具状态脚本。
         */
        @JvmStatic
        fun buildEnvCheckScript(dir: String): String =
            "cd " + Shell.quote(dir) + " 2>/dev/null || { echo $BUILD_ENV_DIR=0; exit 0; }\n" +
                "echo \"$BUILD_ENV_DIR=1\"\n" +
                "echo \"$BUILD_ENV_JDK=\$(command -v javac >/dev/null 2>&1 && echo 1 || echo 0)\"\n" +
                "echo \"$BUILD_ENV_MVNW=\$([ -f mvnw ] && echo 1 || echo 0)\"\n" +
                "echo \"$BUILD_ENV_MVN=\$(command -v mvn >/dev/null 2>&1 && echo 1 || echo 0)\"\n" +
                "echo \"$BUILD_ENV_GRADLEW=\$([ -f gradlew ] && echo 1 || echo 0)\"\n" +
                Toolbox.require(Toolbox.GRADLE_ID).statusCheck()

        /**
         * 构建环境预检结果：[dirExists] 项目目录是否还在、[jdk] JDK 可用、
         * [wrapper] 项目自带 wrapper、[tool] mvn/gradle 可用。
         */
        class BuildEnv(
            @JvmField
            val dirExists: Boolean,
            @JvmField
            val jdk: Boolean,
            @JvmField
            val wrapper: Boolean,
            @JvmField
            val tool: Boolean,
        )

        /** 解析 [buildEnvCheckScript] 的输出；[maven] 为 true 时读 mvn 相关键，否则读 gradle 相关键。 */
        @JvmStatic
        fun parseBuildEnv(
            output: String?,
            maven: Boolean,
        ): BuildEnv {
            val installed = Toolbox.parseInstalled(output.orEmpty())
            val wrapperKey = if (maven) BUILD_ENV_MVNW else BUILD_ENV_GRADLEW
            val toolKey = if (maven) BUILD_ENV_MVN else Toolbox.GRADLE_ID
            return BuildEnv(
                installed[BUILD_ENV_DIR] == true,
                installed[BUILD_ENV_JDK] == true,
                installed[wrapperKey] == true,
                installed[toolKey] == true,
            )
        }

        /**
         * mvnw 兜底：项目没有 wrapper 时用已装的 mvn 生成；未装 mvn 时给出可执行的安装指引后退出。
         */
        private fun ensureMavenWrapper(): String =
            "if [ ! -f ./mvnw ]; then\n" +
                "  command -v mvn >/dev/null 2>&1 || " +
                "{ echo '未找到 mvnw，且未安装 Maven 3：请先在「设置 → 环境 → 常用工具」安装 Maven 3'; exit 1; }\n" +
                "  echo '未找到 mvnw，正在生成 Maven Wrapper…'\n" +
                "  mvn -N org.apache.maven.plugins:maven-wrapper-plugin:$MAVEN_WRAPPER_VERSION:wrapper || " +
                "{ echo '生成 mvnw 失败，详见上方日志'; exit 1; }\n" +
                "fi\n" +
                "chmod +x ./mvnw\n"

        /** gradlew 兜底：项目没有 wrapper 时用已装的 gradle 生成；未装 gradle 时给出指引后退出。 */
        private fun ensureGradleWrapper(): String =
            "if [ ! -f ./gradlew ]; then\n" +
                "  command -v gradle >/dev/null 2>&1 || " +
                "{ echo '未找到 gradlew，且未安装 Gradle：请先在「设置 → 环境 → 常用工具」安装 Gradle 9'; exit 1; }\n" +
                "  echo '未找到 gradlew，正在生成 Gradle Wrapper…'\n" +
                "  gradle wrapper || { echo '生成 gradlew 失败，详见上方日志'; exit 1; }\n" +
                "fi\n" +
                "chmod +x ./gradlew\n"

        /**
         * 运行 Maven 项目：Spring Boot 起开发服务器（前台常驻），其余项目执行 package
         * （普通 Maven 没有统一的运行目标，打包即最小可验证动作）。
         */
        @JvmStatic
        fun mavenRunScript(
            dir: String,
            springBoot: Boolean,
        ): String =
            "cd " + Shell.quote(dir) + " || { echo '" + DIR_MISSING + "'; exit 1; }\n" +
                ensureMavenWrapper() +
                if (springBoot) {
                    "./mvnw spring-boot:run"
                } else {
                    "echo '非 Spring Boot 项目，执行 package'\n./mvnw package"
                }

        /**
         * 生成 Maven 发布包：clean package（跳过测试），把 jar 拷到公共备份目录并打印路径。
         *
         * <p>先看根 `target/`（单模块），找不到再全仓找（多模块产物在子模块 target 下）；
         * 排除 sources/javadoc 与 Spring Boot 的 original 备份，取第一个可交付 jar。
         */
        @JvmStatic
        fun mavenReleaseScript(dir: String): String =
            "cd " + Shell.quote(dir) + " || { echo '" + DIR_MISSING + "'; exit 1; }\n" +
                ensureMavenWrapper() +
                "./mvnw clean package -DskipTests\n" +
                "rc=\$?\n" +
                "[ \$rc -eq 0 ] || { echo \"构建失败：mvnw 退出码 \$rc，详见上方日志\"; exit \$rc; }\n" +
                "JAR=\"\$(find target -maxdepth 1 -name '*.jar' ! -name '*-sources.jar' " +
                "! -name '*-javadoc.jar' ! -name '*.original' 2>/dev/null | head -1)\"\n" +
                "[ -n \"\$JAR\" ] || JAR=\"\$(find . -path '*/target/*.jar' ! -name '*-sources.jar' " +
                "! -name '*-javadoc.jar' ! -name '*.original' 2>/dev/null | head -1)\"\n" +
                "[ -n \"\$JAR\" ] || { echo '构建失败：mvnw 成功但未找到 jar 产物'; exit 1; }\n" +
                "NAME=\"\$(basename \"\$JAR\")\"\n" +
                "cp \"\$JAR\" $EXPORT_DIR/ || { echo '构建失败：拷贝产物到备份目录失败'; exit 1; }\n" +
                "echo \"已拷贝到 $EXPORT_DIR/\$NAME\"\n" +
                "echo \"$EXPORT_MARKER$EXPORT_DIR/\$NAME\"\n" +
                "echo \"\$NAME\""

        /**
         * 项目导出脚本：默认把整个项目打包到 [EXPORT_DIR]，文件名带时间戳，排除依赖与构建产物。
         *
         * <p>[sourceDir] 非空时只打包该项目下的子目录内容（归档根即该目录内容），并可用
         * [outputDir] / [timestamped] 指定输出目录与是否保留时间戳；Vite dist 导出复用它。
         * [zip] 为 true 用 zip（需 CLI 常用工具），否则用基础包自带的 tar.gz。
         */
        @JvmStatic
        @JvmOverloads
        fun exportScript(
            dir: String,
            zip: Boolean,
            sourceDir: String? = null,
            outputDir: String = EXPORT_DIR,
            timestamped: Boolean = true,
        ): String {
            val quoted = Shell.quote(dir)
            val header =
                "cd " + quoted + " || { echo '" + DIR_MISSING + "'; exit 1; }\n" +
                    (
                        if (sourceDir != null) {
                            "[ -d " + Shell.quote(sourceDir) + " ] || { echo '导出失败：未找到 " + sourceDir + " 产物'; exit 1; }\n"
                        } else {
                            ""
                        }
                    ) +
                    "OUT=" + outputDir + "\n" +
                    "mkdir -p \"\$OUT\" || { echo '创建备份目录失败'; exit 1; }\n" +
                    "BASE=\"\$(basename " + quoted + ")\"\n" +
                    (
                        if (timestamped) {
                            "STAMP=\"\$(date $STAMP_FORMAT)\"\n"
                        } else {
                            ""
                        }
                    )
            val stamp = if (timestamped) "-\$STAMP" else ""
            val pack =
                if (sourceDir != null) {
                    if (zip) {
                        "command -v zip >/dev/null 2>&1 || " +
                            "{ echo '未安装 zip：请先在「设置 → 环境 → 常用工具」安装 CLI 常用工具'; exit 1; }\n" +
                            "ARCHIVE=\"\$OUT/\$BASE$stamp.zip\"\n" +
                            "( cd " + Shell.quote(sourceDir) + " && zip -qr \"\$ARCHIVE\" . ) || { echo '导出失败'; exit 1; }\n"
                    } else {
                        "ARCHIVE=\"\$OUT/\$BASE$stamp.tar.gz\"\n" +
                            "tar -czf \"\$ARCHIVE\" -C " + Shell.quote(sourceDir) + " . || { echo '导出失败'; exit 1; }\n"
                    }
                } else if (zip) {
                    "command -v zip >/dev/null 2>&1 || " +
                        "{ echo '未安装 zip：请先在「设置 → 环境 → 常用工具」安装 CLI 常用工具'; exit 1; }\n" +
                        "PARENT=\"\$(dirname " + quoted + ")\"\n" +
                        "ARCHIVE=\"\$OUT/\$BASE$stamp.zip\"\n" +
                        "( cd \"\$PARENT\" && zip -qr \"\$ARCHIVE\" \"\$BASE\" " +
                        "-x '*/node_modules/*' '*/build/*' '*/target/*' '*/dist/*' " +
                        "'*/.gradle/*' '*/.idea/*' '*/.git/*' ) || { echo '导出失败'; exit 1; }\n"
                } else {
                    "PARENT=\"\$(dirname " + quoted + ")\"\n" +
                        "ARCHIVE=\"\$OUT/\$BASE$stamp.tar.gz\"\n" +
                        "tar -czf \"\$ARCHIVE\" -C \"\$PARENT\" " +
                        "--exclude=.git --exclude=node_modules --exclude=build --exclude=target " +
                        "--exclude=.gradle --exclude=.idea --exclude=dist \"\$BASE\" || " +
                        "{ echo '导出失败'; exit 1; }\n"
                }
            return header + pack + "echo \"已导出到 \$ARCHIVE\"\necho \"$EXPORT_MARKER\$ARCHIVE\"\necho \"\$ARCHIVE\""
        }

        /**
         * Vite 发布产物导出脚本：复用 [exportScript] 把 dist 下所有文件压缩为
         * `/sdcard/Download/<项目名>.tar.gz` 或 `.zip`（不保留 dist 外层目录）。
         */
        @JvmStatic
        fun viteDistExportScript(
            dir: String,
            zip: Boolean,
        ): String =
            exportScript(
                dir = dir,
                zip = zip,
                sourceDir = "dist",
                outputDir = DOWNLOAD_DIR,
                timestamped = false,
            )

        /** 生成构建 debug APK 并拷贝到 [EXPORT_DIR] 的 guest 脚本（返回 APK 文件名）。 */
        @JvmStatic
        fun debugBuildScript(dir: String): String =
            gradleApkBuildScript(
                dir = dir,
                task = "./gradlew assembleDebug --info --configuration-cache",
                apkFind = "find . -path '*/build/outputs/apk/debug/*.apk' | head -1",
                apkMissing = "构建失败：gradle 成功但未找到 debug APK",
            )

        /**
         * debug/release 共用的 Gradle APK 构建脚本骨架：目录守卫、SDK/信任库预检、
         * 包装器兜底、执行任务、APK 查找、拷贝到备份目录与机器标记输出。
         */
        private fun gradleApkBuildScript(
            dir: String,
            task: String,
            apkFind: String,
            apkMissing: String,
            preflight: String = "",
        ): String =
            "cd " + Shell.quote(dir) + " || { echo '" + DIR_MISSING + "'; exit 1; }\n" +
                preflight +
                "source /etc/profile.d/ubox-android-sdk.sh 2>/dev/null\n" +
                // 老环境里的 profile 脚本可能没带自检，构建前补一次；修不好就直接失败，
                // 否则 gradle 只会抛出看不懂的 trustAnchors SSL 异常
                "ubox-install java-trust || { echo '构建失败：JVM 信任库不可用，gradle 无法通过 HTTPS 下载依赖'; exit 1; }\n" +
                ensureGradleWrapper() +
                task + "\n" +
                "rc=\$?\n" +
                "[ \$rc -eq 0 ] || { echo \"构建失败：gradlew 退出码 \$rc，详见上方日志\"; exit \$rc; }\n" +
                "APK=\"\$($apkFind)\"\n" +
                "[ -n \"\$APK\" ] || { echo '" + apkMissing + "'; exit 1; }\n" +
                "NAME=\"\$(basename \"\$APK\")\"\n" +
                "cp \"\$APK\" $EXPORT_DIR/ || { echo '构建失败：拷贝 APK 到备份目录失败'; exit 1; }\n" +
                "echo \"已拷贝到 $EXPORT_DIR/\$NAME\"\n" +
                // 机器标记：终端页只认这一行，提示文案怎么改都不影响自动安装
                "echo \"$APK_MARKER$EXPORT_DIR/\$NAME\"\n" +
                "echo \"$EXPORT_MARKER$EXPORT_DIR/\$NAME\"\n" +
                "echo \"\$NAME\""

        /**
         * 检测项目是否已配置 release 签名（`signingConfigs.release` + `storeFile` 指向的文件存在）。
         *
         * <p>输出 `SIGNING=1` 已具备、`SIGNING=0` 缺失（附 `DETAIL=` 原因）、`SIGNING=?` 无法静态判断
         * （路径来自环境变量/属性等），后者放行，由 [releaseBuildScript] 在终端里兜底报错。
         */
        @JvmStatic
        fun signingCheckScript(dir: String): String {
            val script = StringBuilder()
            script.append("cd " + Shell.quote(dir) + " || { echo 'SIGNING=?'; exit 0; }\n")
            // 与构建脚本一致：优先 app/ 下的 gradle 文件，其次项目根
            script.append("GRADLE=''\n")
            script.append("for f in app/build.gradle app/build.gradle.kts build.gradle build.gradle.kts; do\n")
            script.append("  [ -f \"\$f\" ] && { GRADLE=\"\$f\"; break; }\n")
            script.append("done\n")
            script.append("[ -n \"\$GRADLE\" ] || { echo 'SIGNING=?'; exit 0; }\n")
            // 先看 release 签名配置是否存在，再解析 storeFile 指向的文件（注释行不算配置）
            script.append("SRC=\"\$(grep -v '^[[:space:]]*//' \"\$GRADLE\")\"\n")
            script.append("printf '%s\\n' \"\$SRC\" | grep -q 'signingConfig' || ")
            script.append("{ echo 'SIGNING=0'; echo 'DETAIL=未找到 signingConfigs.release 签名配置'; exit 0; }\n")
            script.append("LINE=\"\$(printf '%s\\n' \"\$SRC\" | grep -m1 'storeFile')\"\n")
            script.append("[ -n \"\$LINE\" ] || { echo 'SIGNING=0'; echo 'DETAIL=signingConfig 中未声明 storeFile'; exit 0; }\n")
            // storeFile 之后的字面量路径：双引号优先，其次单引号（避开同一行的 create("release") 等）
            script.append("TAIL=\"\${LINE#*storeFile}\"\n")
            script.append("STORE=\"\$(printf '%s' \"\$TAIL\" | grep -oE '\"[^\"]+\"' | head -1 | tr -d '\"')\"\n")
            script.append("[ -n \"\$STORE\" ] || STORE=\"\$(printf '%s' \"\$TAIL\" | grep -oE \"'[^']+'\" | head -1 | tr -d \"'\")\"\n")
            // 变量或非文件路径（如 System.getenv("KEYSTORE")）：静态判断不了，放行
            script.append(
                "case \"\$STORE\" in ''|*\\\$*) echo 'SIGNING=?'; exit 0 ;; " +
                    "*/*|*.jks|*.keystore|*.p12|*.pfx|*.bks) ;; " +
                    "*) echo 'SIGNING=?'; exit 0 ;; esac\n",
            )
            // rootProject/rootDir 相对项目根，其余相对 gradle 文件所在目录
            script.append(
                "case \"\$LINE\" in *rootProject*|*rootDir*) ;; *) " +
                    "case \"\$STORE\" in /*) ;; *) STORE=\"\$(dirname \"\$GRADLE\")/\$STORE\" ;; esac ;; esac\n",
            )
            script.append("if [ -f \"\$STORE\" ]; then\n")
            script.append("  echo 'SIGNING=1'\n")
            script.append("else\n")
            script.append("  echo 'SIGNING=0'\n")
            script.append("  echo \"DETAIL=storeFile 指向的文件不存在：\$STORE\"\n")
            script.append("fi\n")
            return script.toString()
        }

        /**
         * 生成构建 release APK 并拷贝到 [EXPORT_DIR] 的 guest 脚本（不安装）。
         *
         * <p>未配置签名时直接退出：gradle 只会产出装不上的 unsigned 包，不如在终端里说明原因。
         */
        @JvmStatic
        fun releaseBuildScript(dir: String): String =
            gradleApkBuildScript(
                dir = dir,
                task = "./gradlew clean assembleRelease --info --configuration-cache",
                apkFind = "find . -path '*/build/outputs/apk/release/*.apk' ! -name '*-unsigned.apk' | head -1",
                apkMissing = "构建失败：gradle 成功但未找到 release APK",
                preflight =
                    "grep -q \"signingConfig\" app/build.gradle app/build.gradle.kts build.gradle build.gradle.kts 2>/dev/null || " +
                        "{ echo '构建失败：未配置 release 签名，请在 app/build.gradle(.kts) 中添加 signingConfig 后重试'; exit 1; }\n",
            )

        /**
         * 生成启动 Vite 开发服务器的 guest 脚本：每次先 `npm install` 确保依赖已安装，
         * 再前台运行 dev server。npm 与 Vite 都显式指定 info 级日志，便于在终端里看到启动过程与访问地址。
         */
        @JvmStatic
        fun viteDevScript(dir: String): String =
            "cd " + Shell.quote(dir) + " || { echo '" + DIR_MISSING + "'; exit 1; }\n" +
                "echo '安装依赖…'\n" +
                "npm install --loglevel info || { echo 'npm install 失败'; exit 1; }\n" +
                "npm run dev -- --logLevel info"

        /**
         * 生成 Vue3/Vite 发布产物的 guest 脚本：执行 npm run build 并确认 dist 存在，
         * 成功时输出 [DIST_MARKER] 供终端页弹窗确认是否打包导出 SD 卡。
         *
         * <p>构建失败先报真实退出码，再检查 dist 产物。
         */
        @JvmStatic
        fun viteBuildScript(dir: String): String =
            "cd " + Shell.quote(dir) + " || { echo '" + DIR_MISSING + "'; exit 1; }\n" +
                "npm run build -- --logLevel info\n" +
                "rc=\$?\n" +
                "[ \$rc -eq 0 ] || { echo \"构建失败：npm run build 退出码 \$rc，详见上方日志\"; exit \$rc; }\n" +
                "[ -d dist ] || { echo '构建失败：npm run build 成功但未找到 dist 产物'; exit 1; }\n" +
                "echo \"$DIST_MARKER\$(pwd)/dist\""

        /** 项目页「运行」：Vite 起开发服务器；Maven 跑 Boot/package；其余构建 debug APK，结束后安装。 */
        @JvmStatic
        fun runLaunch(
            project: Project,
            dir: String,
        ): Launch =
            when {
                isViteType(project) -> Launch("运行", viteDevScript(dir), LaunchAction.DEV_SERVER)
                isMavenType(project) -> Launch("运行", mavenRunScript(dir, isSpringBootType(project)))
                else -> Launch("构建", debugBuildScript(dir), LaunchAction.INSTALL_APK)
            }

        /** 项目页「生成发布包」：Vite 构建 dist；Maven 打包 jar；Android 构建 release APK，结束后安装。 */
        @JvmStatic
        fun releaseLaunch(
            project: Project,
            dir: String,
        ): Launch =
            when {
                isViteType(project) -> Launch("发布", viteBuildScript(dir), LaunchAction.EXPORT_DIST)
                isMavenType(project) -> Launch("发布", mavenReleaseScript(dir))
                else -> Launch("发布", releaseBuildScript(dir), LaunchAction.INSTALL_APK)
            }
    }
}
