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
package cn.qqtheme.pocketenv.editor.model

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Locale

/** 编辑器可处理的文件上限：超过后编辑体验与内存都不划算。 */
const val EDITOR_MAX_BYTES: Int = 1 shl 20

/**
 * 编辑器本地语言枚举：隔离第三方编辑器库的类型，升级/替换编辑器时
 * 仅需改 UI 层一处映射，model 与测试不受影响。
 *
 * [label] 是菜单显示名（专有名词，不做本地化），与枚举同处声明，新增语言不会漏配。
 */
enum class EditorLanguage(
    val label: String,
) {
    KOTLIN("Kotlin"),
    JAVA("Java"),
    PYTHON("Python"),
    JAVASCRIPT("JavaScript"),
    REACT_JSX("React JSX"),
    TYPESCRIPT("TypeScript"),
    REACT_TSX("React TSX"),
    HTML("HTML"),
    CSS("CSS"),
    JSON("JSON"),
    XML("XML"),
    MARKDOWN("Markdown"),
    C("C"),
    C_HEADER("C Header"),
    CPP("C++"),

    /** C# 源码（`.cs`）；使用 pack 自带的专用 C# 语法。 */
    CSHARP("C#"),
    RUST("Rust"),
    GO("Go"),
    SWIFT("Swift"),
    DART("Dart"),
    PHP("PHP"),
    RUBY("Ruby"),
    SHELL("Shell"),
    SQL("SQL"),
    YAML("YAML"),
    TOML_LIKE("TOML-like"),
    GRADLE("Gradle"),
    ABAP("ABAP"),
    APEX("Apex"),
    AZCLI("Azure CLI"),
    BAT("Batch"),
    BICEP("Bicep"),
    CAMELIGO("CameLIGO"),
    CLOJURE("Clojure"),
    COFFEESCRIPT("CoffeeScript"),
    CSP("CSP"),
    CYPHER("Cypher"),
    DOCKERFILE("Dockerfile"),
    ECL("ECL"),
    ELIXIR("Elixir"),
    FLOW9("Flow9"),
    FSHARP("F#"),
    GRAPHQL("GraphQL"),
    HANDLEBARS("Handlebars"),
    HCL("HCL"),
    JULIA("Julia"),
    LESS("Less"),
    LEXON("Lexon"),
    LIQUID("Liquid"),
    LUA("Lua"),
    M3("M3"),
    MDX("MDX"),
    MIPS("MIPS"),
    MSDAX("MSDAX"),
    MYSQL("MySQL"),
    OBJECTIVE_C("Objective-C"),
    PASCAL("Pascal"),
    PASCALIGO("PascaLIGO"),
    PERL("Perl"),
    PLA("PLA"),
    POSTIATS("Postiats"),
    POWERQUERY("Power Query"),
    POWERSHELL("PowerShell"),
    PROTOBUF("Protocol Buffers"),
    PUG("Pug"),
    QSHARP("Q#"),
    R("R"),
    RAZOR("Razor"),
    REDIS("Redis"),
    RESTRUCTUREDTEXT("reStructuredText"),
    SB("Small Basic"),
    SCALA("Scala"),
    SCHEME("Scheme"),
    SCSS("SCSS"),
    SPARQL("SPARQL"),
    ST("Structured Text"),
    SYSTEMVERILOG("SystemVerilog"),
    TCL("Tcl"),
    TWIG("Twig"),
    VB("VB"),
    WGSL("WGSL"),
    TEXT("Text"),

    /** 空文件：不参与任何高亮，仅保留编辑器基础能力。 */
    BLANK("Blank"),
}

/** 打开/保存文件失败的原因；UI 据此展示本地化提示。 */
enum class EditorFileError {
    OUTSIDE_ROOTFS,
    NOT_FOUND,
    NOT_REGULAR,
    TOO_LARGE,
    NOT_UTF8,

    /** 文件存在但发生读写 IO 错误（权限、磁盘等）；勿与 [NOT_FOUND] 混淆。 */
    IO_ERROR,
}

/** 已知文件错误；其余 IO 异常由调用方按通用失败处理。 */
class EditorFileException(
    val error: EditorFileError,
) : IOException(error.name)

/** 编辑器打开的文件：正文统一为 `\n` 换行，保存时按原样恢复 BOM / CRLF。 */
data class EditorDocument(
    val text: String,
    val language: EditorLanguage,
    val crlf: Boolean = false,
    val bom: Boolean = false,
)

/**
 * 编辑器文件纯逻辑：把 guest 绝对路径安全映射到 rootfs 文件，并做大小/编码校验。
 *
 * <p>不依赖 Android，可直接单测。路径必须落在 rootfs 内；含 `.`/`..` 的路径一律拒绝，
 * 避免经由文件树打开到容器外。读取时统一换行为 `\n` 并剥离 UTF-8 BOM，写入时恢复。
 */
object EditorFiles {
    private val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    /** 无扩展名的 Shell 启动配置：按点文件名而非扩展名识别。 */
    private val SHELL_DOTFILES =
        setOf(
            ".bashrc",
            ".bash_profile",
            ".bash_login",
            ".bash_logout",
            ".bash_aliases",
            ".zshrc",
            ".zprofile",
            ".zshenv",
            ".zlogin",
            ".zlogout",
            ".kshrc",
            ".profile",
        )

    /** 打开文件；失败抛 [EditorFileException]。 */
    fun read(
        rootfs: File,
        guestPath: String,
    ): EditorDocument {
        val file = resolve(rootfs, guestPath)
        if (!file.exists()) throw EditorFileException(EditorFileError.NOT_FOUND)
        if (!file.isFile) throw EditorFileException(EditorFileError.NOT_REGULAR)
        if (file.length() > EDITOR_MAX_BYTES) throw EditorFileException(EditorFileError.TOO_LARGE)
        val bytes =
            try {
                file.readBytes()
            } catch (error: IOException) {
                throw EditorFileException(EditorFileError.IO_ERROR)
            }
        val bom = bytes.size >= UTF8_BOM.size && UTF8_BOM.indices.all { bytes[it] == UTF8_BOM[it] }
        val body = if (bom) bytes.copyOfRange(UTF8_BOM.size, bytes.size) else bytes
        // 全量 NUL 扫描判定二进制（文件已限 ≤1 MiB，成本可忽略）；
        // 后段数据仍由严格 UTF-8 解码兜底。
        if (body.any { it == 0.toByte() }) {
            throw EditorFileException(EditorFileError.NOT_UTF8)
        }
        val decoded = decodeUtf8(body) ?: throw EditorFileException(EditorFileError.NOT_UTF8)
        val crlf = decoded.contains("\r\n")
        val text = decoded.replace("\r\n", "\n").replace('\r', '\n')
        // 空文件交给 BLANK：没有任何内容时不必推断语言，也避免误用某门语法高亮
        val language = if (text.isEmpty()) EditorLanguage.BLANK else languageOf(file.name)
        return EditorDocument(text, language, crlf, bom)
    }

    /** 写回文件；保留读取时记录的 BOM 与 CRLF。 */
    fun write(
        rootfs: File,
        guestPath: String,
        text: String,
        crlf: Boolean,
        bom: Boolean,
    ) {
        val file = resolve(rootfs, guestPath)
        if (!file.exists() && file.parentFile?.isDirectory != true) {
            throw EditorFileException(EditorFileError.NOT_FOUND)
        }
        if (!file.exists() || !file.isFile) throw EditorFileException(EditorFileError.NOT_REGULAR)
        val normalized = text.replace("\r\n", "\n")
        val output = if (crlf) normalized.replace("\n", "\r\n") else normalized
        val body = output.toByteArray(StandardCharsets.UTF_8)
        val total = body.size + (if (bom) UTF8_BOM.size else 0)
        if (total > EDITOR_MAX_BYTES) {
            throw EditorFileException(EditorFileError.TOO_LARGE)
        }
        try {
            FileOutputStream(file).use { stream ->
                if (bom) stream.write(UTF8_BOM)
                stream.write(body)
                stream.fd.sync()
            }
        } catch (error: IOException) {
            throw EditorFileException(EditorFileError.IO_ERROR)
        }
    }

    /** 把 guest 绝对路径映射为 rootfs 内的规范文件；越界或非法路径抛异常。 */
    fun resolve(
        rootfs: File,
        guestPath: String,
    ): File {
        val relative = guestPath.trim().removePrefix("/")
        if (relative.isEmpty()) throw EditorFileException(EditorFileError.NOT_REGULAR)
        val parts = relative.split('/')
        if (parts.any { it.isEmpty() || it == "." || it == ".." }) {
            throw EditorFileException(EditorFileError.OUTSIDE_ROOTFS)
        }
        val root =
            try {
                rootfs.canonicalFile
            } catch (error: IOException) {
                throw EditorFileException(EditorFileError.OUTSIDE_ROOTFS)
            }
        val file =
            try {
                File(root, relative).canonicalFile
            } catch (error: IOException) {
                throw EditorFileException(EditorFileError.OUTSIDE_ROOTFS)
            }
        if (file != root && !file.path.startsWith(root.path + File.separator)) {
            throw EditorFileException(EditorFileError.OUTSIDE_ROOTFS)
        }
        return file
    }

    /** 按扩展名推断本地 [EditorLanguage]；未知扩展名按纯文本处理。 */
    fun languageOf(fileName: String): EditorLanguage {
        val name = fileName.lowercase(Locale.ROOT)
        // 无扩展名的 Shell 启动配置按点文件名识别
        if (name in SHELL_DOTFILES) return EditorLanguage.SHELL
        // Dockerfile 无扩展名，按文件名识别（含 dockerfile.dev 等变体）
        if (name == "dockerfile" || name.startsWith("dockerfile.")) return EditorLanguage.DOCKERFILE
        // Makefile / justfile 无扩展名，按文件名识别为 TOML-like 语法
        if (name == "makefile" || name == "gnumakefile" || name == "justfile" || name == ".justfile" || name == ".just") {
            return EditorLanguage.TOML_LIKE
        }
        val extension = name.substringAfterLast('.', "")
        return when (extension) {
            "kt", "kts" -> EditorLanguage.KOTLIN
            "java" -> EditorLanguage.JAVA
            "cs" -> EditorLanguage.CSHARP
            "py", "pyw", "pyi", "pyx" -> EditorLanguage.PYTHON
            "mpy" -> EditorLanguage.PYTHON
            "js", "mjs", "cjs" -> EditorLanguage.JAVASCRIPT
            "jsx" -> EditorLanguage.REACT_JSX
            "ts", "mts", "cts" -> EditorLanguage.TYPESCRIPT
            "tsx" -> EditorLanguage.REACT_TSX
            // 前端单文件组件只有标记可高亮，脚本段退化为普通文本
            "html", "htm", "xhtml", "vue", "svelte", "astro", "erb" -> EditorLanguage.HTML
            "css", "sass", "styl" -> EditorLanguage.CSS
            "json", "json5", "jsonc", "jsonl", "ndjson", "webmanifest", "geojson" -> EditorLanguage.JSON
            // TS 增量编译信息（.tsbuildinfo）实为 JSON
            "tsbuildinfo" -> EditorLanguage.JSON
            "xml", "svg", "plist", "xsd", "xsl", "xslt", "rss", "atom", "kml", "dtd", "wsdl" -> EditorLanguage.XML
            "md", "markdown", "mkd", "mkdn" -> EditorLanguage.MARKDOWN
            "c" -> EditorLanguage.C
            "h" -> EditorLanguage.C_HEADER
            "cpp", "cc", "cxx", "hpp", "hh", "hxx", "ino", "ixx", "cppm", "ipp", "tpp" -> EditorLanguage.CPP
            "rs" -> EditorLanguage.RUST
            "go" -> EditorLanguage.GO
            "swift" -> EditorLanguage.SWIFT
            "dart" -> EditorLanguage.DART
            "php", "phtml", "phps" -> EditorLanguage.PHP
            "rb", "rake", "gemspec", "ru" -> EditorLanguage.RUBY
            "sh", "bash", "zsh", "fish", "ksh", "ash", "dash" -> EditorLanguage.SHELL
            "sql" -> EditorLanguage.SQL
            "yml", "yaml" -> EditorLanguage.YAML
            // INI 风格配置文件（.env/.ini/.properties/.editorconfig 等）统一按 TOML-like 识别
            "toml", "env", "ini", "properties", "conf", "config", "cnf", "cfg", "editorconfig" -> EditorLanguage.TOML_LIKE
            "gradle" -> EditorLanguage.GRADLE
            // pack 新接入语言：常见扩展名自动识别（歧义过大的 .m/.ml/.s/.st 等仍仅菜单可选）
            "scss" -> EditorLanguage.SCSS
            "less" -> EditorLanguage.LESS
            "mdx" -> EditorLanguage.MDX
            "ps1", "psm1", "psd1" -> EditorLanguage.POWERSHELL
            "bat", "cmd" -> EditorLanguage.BAT
            "abap" -> EditorLanguage.ABAP
            "cls", "trigger" -> EditorLanguage.APEX
            "azcli" -> EditorLanguage.AZCLI
            "bicep" -> EditorLanguage.BICEP
            "clj", "cljs", "cljc", "edn" -> EditorLanguage.CLOJURE
            "coffee", "litcoffee" -> EditorLanguage.COFFEESCRIPT
            "csp" -> EditorLanguage.CSP
            "cypher", "cql" -> EditorLanguage.CYPHER
            "ecl" -> EditorLanguage.ECL
            "ex", "exs" -> EditorLanguage.ELIXIR
            "fs", "fsi", "fsx" -> EditorLanguage.FSHARP
            "graphql", "gql" -> EditorLanguage.GRAPHQL
            "hbs", "handlebars" -> EditorLanguage.HANDLEBARS
            "hcl", "tf", "tfvars" -> EditorLanguage.HCL
            "jl" -> EditorLanguage.JULIA
            "liquid" -> EditorLanguage.LIQUID
            "lua" -> EditorLanguage.LUA
            "pas", "pp", "dpr" -> EditorLanguage.PASCAL
            "ligo" -> EditorLanguage.PASCALIGO
            "pl", "pm" -> EditorLanguage.PERL
            "dats", "sats", "hats" -> EditorLanguage.POSTIATS
            "pq", "pqm" -> EditorLanguage.POWERQUERY
            "proto" -> EditorLanguage.PROTOBUF
            "pug", "jade" -> EditorLanguage.PUG
            "qs" -> EditorLanguage.QSHARP
            "r" -> EditorLanguage.R
            "cshtml", "razor" -> EditorLanguage.RAZOR
            "rst" -> EditorLanguage.RESTRUCTUREDTEXT
            "sb" -> EditorLanguage.SB
            "scala", "sc" -> EditorLanguage.SCALA
            "scm", "ss" -> EditorLanguage.SCHEME
            "rq", "sparql" -> EditorLanguage.SPARQL
            "sv", "svh" -> EditorLanguage.SYSTEMVERILOG
            "tcl" -> EditorLanguage.TCL
            "twig" -> EditorLanguage.TWIG
            "vb" -> EditorLanguage.VB
            "wgsl" -> EditorLanguage.WGSL
            else -> EditorLanguage.TEXT
        }
    }

    private fun decodeUtf8(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return ""
        return try {
            StandardCharsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (error: CharacterCodingException) {
            null
        }
    }
}
