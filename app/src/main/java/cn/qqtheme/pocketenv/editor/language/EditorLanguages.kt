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
package cn.qqtheme.pocketenv.editor.language

import android.content.Context
import android.util.Log
import cn.qqtheme.pocketenv.editor.model.EditorLanguage
import io.github.dingyi222666.monarch.language.Language
import io.github.dingyi222666.monarch.language.LanguageRegistry
import io.github.dingyi222666.monarch.languages.AbapLanguage
import io.github.dingyi222666.monarch.languages.ApexLanguage
import io.github.dingyi222666.monarch.languages.AzcliLanguage
import io.github.dingyi222666.monarch.languages.BatLanguage
import io.github.dingyi222666.monarch.languages.BicepLanguage
import io.github.dingyi222666.monarch.languages.CameligoLanguage
import io.github.dingyi222666.monarch.languages.ClojureLanguage
import io.github.dingyi222666.monarch.languages.CoffeescriptLanguage
import io.github.dingyi222666.monarch.languages.CppLanguage
import io.github.dingyi222666.monarch.languages.CsharpLanguage
import io.github.dingyi222666.monarch.languages.CspLanguage
import io.github.dingyi222666.monarch.languages.CssLanguage
import io.github.dingyi222666.monarch.languages.CypherLanguage
import io.github.dingyi222666.monarch.languages.DartLanguage
import io.github.dingyi222666.monarch.languages.DockerfileLanguage
import io.github.dingyi222666.monarch.languages.EclLanguage
import io.github.dingyi222666.monarch.languages.ElixirLanguage
import io.github.dingyi222666.monarch.languages.Flow9Language
import io.github.dingyi222666.monarch.languages.FsharpLanguage
import io.github.dingyi222666.monarch.languages.GoLanguage
import io.github.dingyi222666.monarch.languages.GraphqlLanguage
import io.github.dingyi222666.monarch.languages.HandlebarsLanguage
import io.github.dingyi222666.monarch.languages.HclLanguage
import io.github.dingyi222666.monarch.languages.HtmlLanguage
import io.github.dingyi222666.monarch.languages.JavaLanguage
import io.github.dingyi222666.monarch.languages.JavascriptLanguage
import io.github.dingyi222666.monarch.languages.JuliaLanguage
import io.github.dingyi222666.monarch.languages.KotlinLanguage
import io.github.dingyi222666.monarch.languages.LessLanguage
import io.github.dingyi222666.monarch.languages.LexonLanguage
import io.github.dingyi222666.monarch.languages.LiquidLanguage
import io.github.dingyi222666.monarch.languages.LuaLanguage
import io.github.dingyi222666.monarch.languages.M3Language
import io.github.dingyi222666.monarch.languages.MarkdownLanguage
import io.github.dingyi222666.monarch.languages.MdxLanguage
import io.github.dingyi222666.monarch.languages.MipsLanguage
import io.github.dingyi222666.monarch.languages.MsdaxLanguage
import io.github.dingyi222666.monarch.languages.MysqlLanguage
import io.github.dingyi222666.monarch.languages.`Objective-cLanguage`
import io.github.dingyi222666.monarch.languages.PascalLanguage
import io.github.dingyi222666.monarch.languages.PascaligoLanguage
import io.github.dingyi222666.monarch.languages.PerlLanguage
import io.github.dingyi222666.monarch.languages.PhpLanguage
import io.github.dingyi222666.monarch.languages.PlaLanguage
import io.github.dingyi222666.monarch.languages.PostiatsLanguage
import io.github.dingyi222666.monarch.languages.PowerqueryLanguage
import io.github.dingyi222666.monarch.languages.PowershellLanguage
import io.github.dingyi222666.monarch.languages.ProtobufLanguage
import io.github.dingyi222666.monarch.languages.PugLanguage
import io.github.dingyi222666.monarch.languages.PythonLanguage
import io.github.dingyi222666.monarch.languages.QsharpLanguage
import io.github.dingyi222666.monarch.languages.RLanguage
import io.github.dingyi222666.monarch.languages.RazorLanguage
import io.github.dingyi222666.monarch.languages.RedisLanguage
import io.github.dingyi222666.monarch.languages.RestructuredtextLanguage
import io.github.dingyi222666.monarch.languages.RubyLanguage
import io.github.dingyi222666.monarch.languages.RustLanguage
import io.github.dingyi222666.monarch.languages.SbLanguage
import io.github.dingyi222666.monarch.languages.ScalaLanguage
import io.github.dingyi222666.monarch.languages.SchemeLanguage
import io.github.dingyi222666.monarch.languages.ScssLanguage
import io.github.dingyi222666.monarch.languages.ShellLanguage
import io.github.dingyi222666.monarch.languages.SparqlLanguage
import io.github.dingyi222666.monarch.languages.SqlLanguage
import io.github.dingyi222666.monarch.languages.StLanguage
import io.github.dingyi222666.monarch.languages.SwiftLanguage
import io.github.dingyi222666.monarch.languages.SystemverilogLanguage
import io.github.dingyi222666.monarch.languages.TclLanguage
import io.github.dingyi222666.monarch.languages.TwigLanguage
import io.github.dingyi222666.monarch.languages.TypescriptLanguage
import io.github.dingyi222666.monarch.languages.VbLanguage
import io.github.dingyi222666.monarch.languages.WgslLanguage
import io.github.dingyi222666.monarch.languages.XmlLanguage
import io.github.dingyi222666.monarch.languages.YamlLanguage
import io.github.dingyi222666.monarch.loader.json.loadMonarchJson
import io.github.dingyi222666.monarch.types.IMonarchLanguage
import io.github.dingyi222666.regex.oniguruma.applyOnigRegexLibToGlobal
import io.github.rosemoe.sora.lang.EmptyLanguage
import io.github.rosemoe.sora.langs.monarch.MonarchLanguage
import io.github.rosemoe.sora.langs.monarch.registry.MonarchGrammarRegistry
import io.github.rosemoe.sora.langs.monarch.registry.model.GrammarDefinition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.rosemoe.sora.lang.Language as SoraLanguage

/**
 * 本地 [EditorLanguage] 枚举到 sora-editor Monarch 语法库的适配层。
 *
 * <p>隔离第三方编辑器库类型：UI 层只需本地枚举，语法注册与缺口补齐集中在此。
 * [registry] 是应用级单例，首次访问时把 monarch-language-pack 的语法注册进
 * [LanguageRegistry]，缺口的 JSON/TOML/Gradle 语法由 [loadGapGrammars] 补齐。
 */
object EditorLanguages {
    private const val TAG = "EditorLanguages"

    /** 注册表底层语言注册器；供 [registry] 注册语法，测试可直接取 tokenizer。 */
    val languageRegistry: LanguageRegistry = LanguageRegistry()

    /** Monarch 语法注册表：持有全部已注册语法的 [Language] 与 tokenizer。 */
    val registry: MonarchGrammarRegistry by lazy {
        // Monarch 语法的正则含 oniguruma/JS 构造（如 `[^[...]]`），Java Pattern 无法编译；
        // 用纯 Java joni（oniguruma）实现。必须在注册语法前设置。
        applyOnigRegexLibToGlobal()
        MonarchGrammarRegistry(languageRegistry).also { it.loadGrammars(packGrammars()) }
    }

    private var gapGrammarsLoaded = false

    /**
     * 加载缺口语法（JSON/TOML/Gradle），见 `assets/editor/monarch/` 下的 Monarch JSON。
     *
     * <p>资产读取走 IO，缺口语言加载期不阻塞 pack 语言（[grammarFor] 对未加载的缺口
     * 语言返回 null，由 UI 复用 loading 态）。幂等：重复调用不重复注册。
     */
    suspend fun loadGapGrammars(context: Context) {
        if (gapGrammarsLoaded) return
        val definitions = withContext(Dispatchers.IO) { gapDefinitions(context) }
        registry.loadGrammars(definitions)
        gapGrammarsLoaded = true
    }

    /** 本地语言 → Monarch 语法；TEXT/BLANK 不参与高亮，返回 null。 */
    fun grammarFor(lang: EditorLanguage): Language? {
        val languageId = languageIdOf(lang) ?: return null
        // 触发 registry 初始化（首次会注册 pack 语法），保证返回的语法已带 tokenizer。
        return registry.findGrammar(languageId)
    }

    /** 构造 sora 编辑器语言。无语法（TEXT/BLANK）返回 [EmptyLanguage]，编辑器仍可用。 */
    fun newLanguage(
        lang: EditorLanguage,
        autoComplete: Boolean,
    ): SoraLanguage {
        val grammar = grammarFor(lang) ?: return EmptyLanguage()
        val configuration = registry.findLanguageConfiguration(grammar.languageId)
        return MonarchLanguage(grammar, configuration, registry, autoComplete)
    }

    /** 本地语言 → 注册用的 languageId；TEXT/BLANK 返回 null。 */
    private fun languageIdOf(lang: EditorLanguage): String? =
        when (lang) {
            EditorLanguage.KOTLIN -> "kotlin"
            EditorLanguage.JAVA -> "java"
            EditorLanguage.CSHARP -> "csharp"
            EditorLanguage.PYTHON -> "python"
            EditorLanguage.JAVASCRIPT, EditorLanguage.REACT_JSX -> "javascript"
            EditorLanguage.TYPESCRIPT, EditorLanguage.REACT_TSX -> "typescript"
            EditorLanguage.HTML -> "html"
            EditorLanguage.CSS -> "css"
            EditorLanguage.JSON -> "json"
            EditorLanguage.XML -> "xml"
            EditorLanguage.MARKDOWN -> "markdown"
            // C / C Header 先复用 C++ 词法；任务 3 可换专用 C。
            EditorLanguage.C, EditorLanguage.C_HEADER, EditorLanguage.CPP -> "cpp"
            EditorLanguage.RUST -> "rust"
            EditorLanguage.GO -> "go"
            EditorLanguage.SWIFT -> "swift"
            EditorLanguage.DART -> "dart"
            EditorLanguage.PHP -> "php"
            EditorLanguage.RUBY -> "ruby"
            EditorLanguage.SHELL -> "shell"
            EditorLanguage.SQL -> "sql"
            EditorLanguage.YAML -> "yaml"
            EditorLanguage.TOML_LIKE -> "toml"
            EditorLanguage.GRADLE -> "gradle"
            EditorLanguage.ABAP -> "abap"
            EditorLanguage.APEX -> "apex"
            EditorLanguage.AZCLI -> "azcli"
            EditorLanguage.BAT -> "bat"
            EditorLanguage.BICEP -> "bicep"
            EditorLanguage.CAMELIGO -> "cameligo"
            EditorLanguage.CLOJURE -> "clojure"
            EditorLanguage.COFFEESCRIPT -> "coffeescript"
            EditorLanguage.CSP -> "csp"
            EditorLanguage.CYPHER -> "cypher"
            EditorLanguage.DOCKERFILE -> "dockerfile"
            EditorLanguage.ECL -> "ecl"
            EditorLanguage.ELIXIR -> "elixir"
            EditorLanguage.FLOW9 -> "flow9"
            EditorLanguage.FSHARP -> "fsharp"
            EditorLanguage.GRAPHQL -> "graphql"
            EditorLanguage.HANDLEBARS -> "handlebars"
            EditorLanguage.HCL -> "hcl"
            EditorLanguage.JULIA -> "julia"
            EditorLanguage.LESS -> "less"
            EditorLanguage.LEXON -> "lexon"
            EditorLanguage.LIQUID -> "liquid"
            EditorLanguage.LUA -> "lua"
            EditorLanguage.M3 -> "m3"
            EditorLanguage.MDX -> "mdx"
            EditorLanguage.MIPS -> "mips"
            EditorLanguage.MSDAX -> "msdax"
            EditorLanguage.MYSQL -> "mysql"
            EditorLanguage.OBJECTIVE_C -> "objective-c"
            EditorLanguage.PASCAL -> "pascal"
            EditorLanguage.PASCALIGO -> "pascaligo"
            EditorLanguage.PERL -> "perl"
            EditorLanguage.PLA -> "pla"
            EditorLanguage.POSTIATS -> "postiats"
            EditorLanguage.POWERQUERY -> "powerquery"
            EditorLanguage.POWERSHELL -> "powershell"
            EditorLanguage.PROTOBUF -> "protobuf"
            EditorLanguage.PUG -> "pug"
            EditorLanguage.QSHARP -> "qsharp"
            EditorLanguage.R -> "r"
            EditorLanguage.RAZOR -> "razor"
            EditorLanguage.REDIS -> "redis"
            EditorLanguage.RESTRUCTUREDTEXT -> "restructuredtext"
            EditorLanguage.SB -> "sb"
            EditorLanguage.SCALA -> "scala"
            EditorLanguage.SCHEME -> "scheme"
            EditorLanguage.SCSS -> "scss"
            EditorLanguage.SPARQL -> "sparql"
            EditorLanguage.ST -> "st"
            EditorLanguage.SYSTEMVERILOG -> "systemverilog"
            EditorLanguage.TCL -> "tcl"
            EditorLanguage.TWIG -> "twig"
            EditorLanguage.VB -> "vb"
            EditorLanguage.WGSL -> "wgsl"
            EditorLanguage.TEXT, EditorLanguage.BLANK -> null
        }

    /** 用 pack 语法构造 [GrammarDefinition]；languageId 与 scopeName 一致，注册后可 findGrammar。 */
    private fun grammar(
        languageId: String,
        monarch: IMonarchLanguage,
        name: String,
    ): GrammarDefinition<Language> =
        GrammarDefinition(
            name = name,
            grammar = Language(languageName = name, monarchLanguage = monarch, languageId = languageId),
            embeddedLanguages = emptyMap(),
            scopeName = languageId,
        )

    /** monarch-language-pack 内已有的语法定义；缺口语法见 [gapDefinitions]。 */
    private fun packGrammars(): List<GrammarDefinition<Language>> =
        listOf(
            grammar("kotlin", KotlinLanguage, "Kotlin"),
            grammar("java", JavaLanguage, "Java"),
            grammar("csharp", CsharpLanguage, "C#"),
            grammar("python", PythonLanguage, "Python"),
            grammar("javascript", JavascriptLanguage, "JavaScript"),
            grammar("typescript", TypescriptLanguage, "TypeScript"),
            grammar("html", HtmlLanguage, "HTML"),
            grammar("css", CssLanguage, "CSS"),
            grammar("xml", XmlLanguage, "XML"),
            grammar("markdown", MarkdownLanguage, "Markdown"),
            grammar("cpp", CppLanguage, "C++"),
            grammar("rust", RustLanguage, "Rust"),
            grammar("go", GoLanguage, "Go"),
            grammar("swift", SwiftLanguage, "Swift"),
            grammar("dart", DartLanguage, "Dart"),
            grammar("php", PhpLanguage, "PHP"),
            grammar("ruby", RubyLanguage, "Ruby"),
            grammar("shell", ShellLanguage, "Shell"),
            grammar("sql", SqlLanguage, "SQL"),
            grammar("yaml", YamlLanguage, "YAML"),
            grammar("abap", AbapLanguage, "ABAP"),
            grammar("apex", ApexLanguage, "Apex"),
            grammar("azcli", AzcliLanguage, "Azure CLI"),
            grammar("bat", BatLanguage, "Batch"),
            grammar("bicep", BicepLanguage, "Bicep"),
            grammar("cameligo", CameligoLanguage, "CameLIGO"),
            grammar("clojure", ClojureLanguage, "Clojure"),
            grammar("coffeescript", CoffeescriptLanguage, "CoffeeScript"),
            grammar("csp", CspLanguage, "CSP"),
            grammar("cypher", CypherLanguage, "Cypher"),
            grammar("dockerfile", DockerfileLanguage, "Dockerfile"),
            grammar("ecl", EclLanguage, "ECL"),
            grammar("elixir", ElixirLanguage, "Elixir"),
            grammar("flow9", Flow9Language, "Flow9"),
            grammar("fsharp", FsharpLanguage, "F#"),
            grammar("graphql", GraphqlLanguage, "GraphQL"),
            grammar("handlebars", HandlebarsLanguage, "Handlebars"),
            grammar("hcl", HclLanguage, "HCL"),
            grammar("julia", JuliaLanguage, "Julia"),
            grammar("less", LessLanguage, "Less"),
            grammar("lexon", LexonLanguage, "Lexon"),
            grammar("liquid", LiquidLanguage, "Liquid"),
            grammar("lua", LuaLanguage, "Lua"),
            grammar("m3", M3Language, "M3"),
            grammar("mdx", MdxLanguage, "MDX"),
            grammar("mips", MipsLanguage, "MIPS"),
            grammar("msdax", MsdaxLanguage, "MSDAX"),
            grammar("mysql", MysqlLanguage, "MySQL"),
            grammar("objective-c", `Objective-cLanguage`, "Objective-C"),
            grammar("pascal", PascalLanguage, "Pascal"),
            grammar("pascaligo", PascaligoLanguage, "PascaLIGO"),
            grammar("perl", PerlLanguage, "Perl"),
            grammar("pla", PlaLanguage, "PLA"),
            grammar("postiats", PostiatsLanguage, "Postiats"),
            grammar("powerquery", PowerqueryLanguage, "Power Query"),
            grammar("powershell", PowershellLanguage, "PowerShell"),
            grammar("protobuf", ProtobufLanguage, "Protocol Buffers"),
            grammar("pug", PugLanguage, "Pug"),
            grammar("qsharp", QsharpLanguage, "Q#"),
            grammar("r", RLanguage, "R"),
            grammar("razor", RazorLanguage, "Razor"),
            grammar("redis", RedisLanguage, "Redis"),
            grammar("restructuredtext", RestructuredtextLanguage, "reStructuredText"),
            grammar("sb", SbLanguage, "Small Basic"),
            grammar("scala", ScalaLanguage, "Scala"),
            grammar("scheme", SchemeLanguage, "Scheme"),
            grammar("scss", ScssLanguage, "SCSS"),
            grammar("sparql", SparqlLanguage, "SPARQL"),
            grammar("st", StLanguage, "Structured Text"),
            grammar("systemverilog", SystemverilogLanguage, "SystemVerilog"),
            grammar("tcl", TclLanguage, "Tcl"),
            grammar("twig", TwigLanguage, "Twig"),
            grammar("vb", VbLanguage, "VB"),
            grammar("wgsl", WgslLanguage, "WGSL"),
        )

    /** pack 未覆盖、用 `assets/editor/monarch/` 下的 Monarch JSON 补齐的语言。 */
    private fun gapDefinitions(context: Context): List<GrammarDefinition<Language>> =
        listOf(
            gapGrammar(context, "json", "JSON", "editor/monarch/json.json"),
            gapGrammar(context, "toml", "TOML", "editor/monarch/toml.json"),
            gapGrammar(context, "gradle", "Gradle", "editor/monarch/groovy.json"),
        ).filterNotNull()

    /** 读单个 Monarch JSON 资产为 [GrammarDefinition]；解析失败返回 null（不阻塞加载）。 */
    private fun gapGrammar(
        context: Context,
        languageId: String,
        name: String,
        path: String,
    ): GrammarDefinition<Language>? =
        runCatching {
            val text =
                context.assets
                    .open(path)
                    .bufferedReader()
                    .use { it.readText() }
            val monarch =
                loadMonarchJson(text)
                    ?: throw IllegalStateException("Monarch JSON 解析为空：$path")
            GrammarDefinition(
                name = name,
                grammar = Language(languageName = name, monarchLanguage = monarch, languageId = languageId),
                embeddedLanguages = emptyMap(),
                scopeName = languageId,
            )
        }.onFailure { error ->
            // 缺口语法加载失败会静默回退纯文本（EmptyLanguage），至少留日志便于排障。
            Log.w(TAG, "Monarch 缺口语法加载失败：$path（$name），该语言回退纯文本", error)
        }.getOrNull()
}
