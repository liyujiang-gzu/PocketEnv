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
import io.github.dingyi222666.monarch.languages.CppLanguage
import io.github.dingyi222666.monarch.languages.CssLanguage
import io.github.dingyi222666.monarch.languages.DartLanguage
import io.github.dingyi222666.monarch.languages.GoLanguage
import io.github.dingyi222666.monarch.languages.HtmlLanguage
import io.github.dingyi222666.monarch.languages.JavaLanguage
import io.github.dingyi222666.monarch.languages.JavascriptLanguage
import io.github.dingyi222666.monarch.languages.KotlinLanguage
import io.github.dingyi222666.monarch.languages.MarkdownLanguage
import io.github.dingyi222666.monarch.languages.PhpLanguage
import io.github.dingyi222666.monarch.languages.PythonLanguage
import io.github.dingyi222666.monarch.languages.RubyLanguage
import io.github.dingyi222666.monarch.languages.RustLanguage
import io.github.dingyi222666.monarch.languages.ShellLanguage
import io.github.dingyi222666.monarch.languages.SqlLanguage
import io.github.dingyi222666.monarch.languages.SwiftLanguage
import io.github.dingyi222666.monarch.languages.TypescriptLanguage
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
            // C# 回退复用 Java 词法（与 C 复用 C++ 同模式）
            EditorLanguage.CSHARP -> "java"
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
            EditorLanguage.TOML -> "toml"
            EditorLanguage.GRADLE -> "gradle"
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
