# Sora Editor 集成经验与 LGPL 合规说明

> 记录本项目内置代码编辑器从 nemo-editor 迁移到
> [sora-editor](https://github.com/Rosemoe/sora-editor)（`editor` + `language-monarch`）
> 的取舍、能力边界、踩坑结论与 LGPL-2.1 合规落实方式。

> 返回 [index.md](index.md)

## 一、迁移概况

- **依赖**：`io.github.rosemoe:editor` + `io.github.rosemoe:language-monarch`（`0.24.7`），
  Monarch 语法包 `monarch-language-pack:1.0.2`，缺口 JSON 语法加载器 `monarch-json-loader:1.0.2`。
  替换原 `io.github.ma7moud3ly:nemo-editor:2.0.1`（已移除）。
- **驱动方式**：`CodeEditor` 是 `android.view.View`，Compose 侧用 `AndroidView` 包装
  （`editor/ui/EditorScreen.kt` → `editor/editor/SoraCodeEditor.kt` 适配层）。
- **正则引擎**：Monarch 语法正则含 oniguruma/JS 构造（如 `[^[...]]`），Java `Pattern` 编译不过；
  用纯 Java [joni](https://github.com/jruby/joni)（`applyOnigRegexLibToGlobal()`）实现，**无原生 `.so`**，arm64 无 ABI 风险。
- **语言**：语法方案菜单开放 monarch-language-pack 的全部语言（pack 自带 + 缺口补齐），
  本地枚举 `EditorLanguage` 逐门映射到注册 id 并注册到 `packGrammars`；缺口语法 JSON/TOML/Gradle
  用 `assets/editor/monarch/*.json` 补齐；C/C 头复用 C++ 词法、C#→Java、MicroPython→Python、
  JSX/TSX→JavaScript/TypeScript 为别名。
- **配色**：13 套 Monarch 主题——8 套内置 VS Code 主题（Dracula/Monokai/VS Code Dark/Solarized Dark/
  Night Owl/VS Code Light/GitHub Light/Solarized Light）+ 5 套复刻自 sora 官方 `EditorColorScheme`
  （Darcula/Eclipse/GitHub/Notepad++/VS 2019）；默认深色 VS Code Dark、浅色 VS Code Light。
  旧 Nemo 主题名未收录，`fromThemeName` 按界面深浅回退默认。
- **注册模型**：`MonarchGrammarRegistry` 为应用级单例；pack 语法同步注册，
  JSON 缺口语法异步加载由适配层统一，复用既有 loading 态。

## 二、能力边界

- **对齐 nemo 的功能**：语法高亮、自动补全、只读、字号（含双指缩放 8–50）、
  Tab 宽度（2–8）、行号、配色（8 套）、符号栏、回顶/回底、脏标记、保存、
  CRLF/BOM/≤1 MiB/严格 UTF-8/rootfs 越界校验。
- **sora 不支持（已从菜单移除，避免无效开关）**：sora-editor 0.24.7 无「空格缩进 vs 制表符」
  与「缩进参考线」公开 API（`CodeEditor` 仅有 `setTabWidth`），故 `useTabs`/`showIndentGuides`
  不再提供；缩进统一按空格并由 Tab 宽度控制。
- **新增**：软换行（单词级换行，菜单开关，默认开，持久化 `EditorPreferences.wordWrap`）；
  语法切换放开旧 `BLOCKED` 护栏（带脏切换保留内容）。
- **限制**：`≤1 MiB` 文件仍是硬上限（超限走确认，编辑器不做大文件流式加载）；
  大文件性能随行数线性增长，超限场景不在编辑器内兜底。
- **会话级只读**：编辑器每次打开默认只读；未保存修改返回需确认。

## 三、LGPL-2.1 合规

> `editor` 与 `language-monarch` 均为 **LGPL-2.1**（POM license 已核实）。本项目遵循以下措施：
> **产品/法务合规确认由项目负责人推进中**（不阻塞功能开发）。

1. **许可声明保留**：
   - `app/src/main/assets/licenses/LGPL-2.1.txt`：完整 LGPL v2.1 文本随包分发。
   - `app/src/main/assets/licenses/licenses.json`：应用内「第三方开源许可」页列出
     `sora-editor`（editor、language-monarch），指向 `licenses/LGPL-2.1.txt`。
   - `THIRD_PARTY_NOTICES.md`：人工核对清单含 `sora-editor 0.24.7 LGPL-2.1`、
     `sora-editor language-monarch 0.24.7 LGPL-2.1`。
   - 许可映射集中在 `gradle/licenses.gradle.kts`，`verifyLicenseReport` 守护清单与实际依赖一致。

2. **源码可获取（LGPL §4 关联要求）**：sora-editor 源码**未修改**，公开可获取——
   `https://github.com/Rosemoe/sora-editor`（tag `0.24.7`）。本项目仅在 `app/` 内以依赖方式
   引用，未改动其源码。

3. **可重链接（LGPL §6）**：sora-editor 以 AAR 静态编入 DEX（无 `.so`），属静态链接组合。
   满足方式为「不修改上游 + 文档化重新构建路径」：任何拿到本仓库与 APK 的接收方，
   可用 sora-editor 对应 tag 源码自行重编译替换；如需更严格的可重链接保证
   （如动态加载/拆分为可替换组件），应由法务评估后另行实施——**本文件不做法律承诺**。

4. **升级检查表**（每次升 sora-editor 版本）：见下方「五、升级检查表」。

## 四、真机验证（外部人工步骤）

> 本开发容器为无图形沙箱，无 adb/模拟器/物理设备（见 `docs/RID.md`「构建要求」）。
> 以下 arm64 真机功能清单须在**外部物理设备**上人工执行，结果由执行人记录在本节；
> 开发容器内不产出真机验证证据，结论必须标注「人工真机验证」。

- [ ] arm64 真机：Kotlin/JSON/YAML/Shell 文件高亮正确
- [ ] arm64 真机：编辑/保存持久化（含 CRLF/BOM/严格 UTF-8）
- [ ] arm64 真机：软换行开关生效（默认开）
- [ ] arm64 真机：回顶/回底导航
- [ ] arm64 真机：符号栏光标处插入
- [ ] arm64 真机：撤销/重做（含回保存点脏标记）
- [ ] arm64 真机：只读切换
- [ ] arm64 真机：语法/配色切换（带脏切换保留内容）
- [ ] arm64 真机：自动补全
- [ ] arm64 真机：≤1 MiB 大文件性能可接受

## 五、升级检查表（每次升 sora-editor 版本）

- 同步 `gradle/libs.versions.toml` 中 `soraEditor`（editor 与 language-monarch 同版本）。
- `./gradlew :app:dependencies --write-locks` 更新锁文件。
- `./gradlew :app:generateLicenseReport` 重生成许可清单（若上游许可声明有变）。
- 跑编辑器测试集 `:app:testDebugUnitTest --tests 'cn.qqtheme.pocketenv.editor.*'`。
- 全量 `./gradlew check`（含 `verifyLicenseReport` 许可一致性护栏）。

## 六、扩展语言/语法与主题/配色的踩坑

> 本章记录「新增一门 Monarch 语言」「补齐缺口语法」「新增/复刻配色」时实际踩过的坑，
> 以及判断「编辑器到底有没有拿到真实语法」的正确姿势。核心实现集中在
> `editor/language/EditorLanguages.kt`（语法注册）与 `editor/theme/SoraThemes.kt`（配色）。

- **新增一门 pack 语言＝四处一起改**：① `EditorLanguage` 枚举加项（带展示名）；
  ② 导入语法对象 `io.github.dingyi222666.monarch.languages.<Name>Language`；
  ③ `languageIdOf` 映射到注册用 id；④ `packGrammars()` 用 `grammar(id, <Name>Language, 展示名)` 注册。
  四处任一漏改都会导致 `grammarFor` 返回 null、该语言静默回退纯文本。
- **语法对象命名约定**：monarch-language-pack 的**文件名**是 `Language<Name>.kt`，但里面的
  **对象名**是 `<Name>Language`（如文件 `LanguageCpp.kt` → 对象 `CppLanguage`）。个别命名不规则
  （如 `LanguageObjective-c.kt`、`LanguageR.kt`、`LanguageSt.kt`），**不要靠猜**——
  升级 pack 或新增语言前，直接对依赖产物核名：解压 gradle 缓存里的
  `monarch-language-pack-*.jar` 后 `javap -cp . io.github.dingyi222666.monarch.languages.<Name>Language`。
- **缺口语法（pack 未含）走资产 JSON**：JSON/TOML/Gradle 不在 pack 里，由
  `assets/editor/monarch/*.json`（VS Code Monarch JSON）经 `monarch-json-loader` 的
  `loadMonarchJson` 解析、`MonarchGrammarRegistry.loadGrammars` 注册。
- **缺口语法必须在编辑器构建语言之前加载（真·时序坑）**：`loadGapGrammars` 是 `suspend`
  （读资产走 IO），必须在 `EditorScreen` 的 `LaunchedEffect` 里、**置 `loading=false` 之前** `await`
  完成。否则编辑器先 `newLanguage(...)` 时 `grammarFor(缺口语言)` 仍是 null，`newLanguage` 回退
  `EmptyLanguage` 并被 `remember` 缓存，之后即使语法加载完也不会重算——表现为「JSON 永远不高亮」。
- **判断「是否真实高亮」别用 `!is EmptyLanguage`（测试大坑）**：
  `io.github.rosemoe.sora.langs.monarch.MonarchLanguage` **继承自** `io.github.rosemoe.sora.lang.EmptyLanguage`。
  因此 `editor.editorLanguage !is EmptyLanguage` 对任何真实 Monarch 语言恒为 `false`，
  会误报「回退空语言」。正确判据是 `editorLanguage is MonarchLanguage`（或 `javaClass != EmptyLanguage::class.java`）。
  该继承关系可用 `javap` 核实。
- **配色两套机制不可混用**：
  - `io.github.rosemoe.sora.widget.schemes.SchemeXxx`（`SchemeDarcula`/`SchemeEclipse`/`SchemeGitHub`/
    `SchemeNotepadXX`/`SchemeVS2019`）都是 `EditorColorScheme`，按 sora **内置高亮器的 token 类型 int** 上色，
    与 Monarch 语言的**作用域 scope** 体系不匹配——直接拿来配 Monarch 语言，多数 token 会回退默认色。
  - Monarch 语言用 `MonarchColorScheme`，其来源是 **VS Code 主题 JSON**（按 scope 上色）。
- **「复刻官方配色」= 按其调色板写 VS Code 主题 JSON**：从官方 `EditorColorScheme` 子类提取色值，
  映射为 `colors`（编辑器底色 `editor.background`、行号 `editorLineNumber.*`、当前行 `editor.lineHighlightBackground`、
  选区 `editor.selectionBackground`、光标 `editorCursor.foreground` 等）与 `tokenColors`
  （comment→COMMENT、keyword→KEYWORD、string→STRING/LITERAL、function→FUNCTION_NAME、
  variable→IDENTIFIER_VAR、type/class→IDENTIFIER_NAME 等），再经
  `MonarchColorScheme.create(ThemeSource(path=..., name=..., rawSource=text))` 载入。
- **主题资产与注册**：主题 JSON 放 `assets/editor/themes/<name>.json`；`SoraThemes` 按 `EditorColorSchema`
  缓存实例、首次读取资产（需先 `SoraThemes.init(context)`）；主题只读，跨编辑器共享同一实例安全。
- **正则引擎**：Monarch 语法正则含 oniguruma/JS 构造（如 `[^[...]]`），Java `Pattern` 编译不过；
  注册任何语法前必须 `applyOnigRegexLibToGlobal()`（纯 Java joni，无 `.so`，arm64 无 ABI 风险）。
- **languageId/scopeName 必须自洽**：`GrammarDefinition` 的 `languageId` 与 `scopeName` 要等于
  `languageIdOf` 返回的字符串，否则 `registry.findGrammar(id)` 取不到该语法。
- **别名复用词法**：C/C 头 → `cpp`、C# → `java`、MicroPython → `python`、JSX/TSX → `javascript`/`typescript`
  都是让 `languageIdOf` 返回同一个 id、`grammarFor` 取同一个 grammar，共用一套词法；别名语言无需单独注册语法。
- **版本耦合**：`sora-editor`（editor + language-monarch 同版本）、`monarch-language-pack`、
  `monarch-json-loader`、底层 `monarch` 之间版本要匹配；升级按「五、升级检查表」走。
