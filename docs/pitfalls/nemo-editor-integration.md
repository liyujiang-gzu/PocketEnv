# Nemo Editor 集成经验

> ⚠️ **已废弃**：nemo-editor 已随编辑器迁移移除，改用 sora-editor（`editor` + `language-monarch`）。
> 本文保留作历史记录，勿再按它接入 nemo。

> 记录本项目接入 [nemo-editor](https://github.com/Ma7moud3ly/nemo-editor) 的取舍、能力边界与踩坑结论。
> 与 `editor/` 包、`gradle/libs.versions.toml` 同步；库升级后先复核本文，再改代码。

## 依赖与版本

| 项 | 值 | 说明 |
| --- | --- | --- |
| artifact | `io.github.ma7moud3ly:nemo-editor:2.0.1` | `gradle/libs.versions.toml` 的 `nemoEditor` |
| 传递模块 | `nemo-core` | 2.x 把编辑器拆成 editor / core，各有 KMP 与 `-android` 两种 artifact |
| compileSdk | 37.1 | 2.0.1 要求 compileSdk ≥ 37 |
| 许可映射 | `gradle/licenses.gradle.kts` 四条 `group:name` | 不显式映射会在许可页出现重复条目 |

版本选择的来龙去脉见 [`docs/pitfalls/nemo-editor-tokenizer-crash.md`](../pitfalls/nemo-editor-tokenizer-crash.md)：
1.0.2 的 `KotlinTokenizer` 对落单反引号取空串下标会崩，2.0.1 才修复。

## 代码分层与文件地图

| 文件 | 职责 |
| --- | --- |
| `editor/model/EditorFile.kt` | 本地 `EditorLanguage`（含菜单显示名 `label`）、`EditorDocument`、`EditorFiles`（读写/路径校验/扩展名识别） |
| `editor/model/EditorColorSchema.kt` | 本地配色方案枚举，`themeName` 与 Nemo `EditorTheme.name` 一一对应 |
| `editor/model/EditorPreferences.kt` | 编辑器偏好与 `toSettings()`（Nemo `EditorSettings`） |
| `editor/ui/EditorScreen.kt` | `EditorLanguage.toNemoLanguage()`：本地枚举到 Nemo 枚举的**唯一映射出口** |
| `editor/ui/EditorToolbar.kt` | 只读/保存/撤销重做/菜单 |
| `editor/ui/EditorSymbolBar.kt` | 底部快捷符号栏 |
| `editor/ui/EditorScrollActions.kt` | 回顶/回底悬浮捷径：语义树 ScrollBy 驱动滚动与位置轮询（见「滚动集成」） |
| `shared/ui/DiffText.kt` | `diffLogString` + `DiffColors`：diff 着色纯函数 |
| `shared/ui/components/DiffLogView.kt` | 可复用 diff 视图（等宽、可滚动、从顶部阅读） |

本地枚举镜像 Nemo 的 `Language`，是为了让 model 与单测不直接依赖第三方类型；升级或替换编辑器时只改 `toNemoLanguage()` 一处。

## 语言枚举

Nemo 2.0.1 的 `Language` 共 29 项：`KOTLIN`、`JAVA`、`PYTHON`、`MICRO_PYTHON`、`JAVASCRIPT`、`TYPESCRIPT`、`REACT_JSX`、`REACT_TSX`、`HTML`、`CSS`、`JSON`、`XML`、`MARKDOWN`、`C`、`CPP`、`C_HEADER`、`RUST`、`GO`、`SWIFT`、`DART`、`PHP`、`RUBY`、`SHELL`、`SQL`、`YAML`、`TOML`、`GRADLE`、`TEXT`、`BLANK`。

- `MICRO_PYTHON`：MicroPython 源码，当前由 `.mpy` 触发，与 CPython 分开是为后续差异化留口。
- `BLANK`：空文件，不参与任何高亮；只在 `EditorFiles.read` 读到 0 字节内容时使用，`languageOf` 本身不返回它。
- 本地枚举新增项会让 `toNemoLanguage()` 的穷尽 `when` 编译失败，强制补映射——这是有意保留的护栏。

## 按扩展名选语言

`EditorFiles.languageOf(fileName)` 是纯函数，文件名小写后匹配，未知扩展名回退 `TEXT`：

| 语言 | 扩展名 |
| --- | --- |
| KOTLIN | kt, kts（`build.gradle.kts` 由此命中） |
| JAVA | java |
| PYTHON | py, pyw, pyi |
| MICRO_PYTHON | mpy |
| JAVASCRIPT | js, mjs, cjs |
| REACT_JSX | jsx |
| TYPESCRIPT | ts, mts, cts |
| REACT_TSX | tsx |
| HTML | html, htm, xhtml, vue, svelte, astro, erb |
| CSS | css, scss, sass, less, styl |
| JSON | json, json5, jsonc, jsonl, ndjson, webmanifest, geojson |
| XML | xml, svg, plist, xsd, xsl, xslt, rss, atom, kml |
| MARKDOWN | md, markdown, mdx, mkd |
| C / C_HEADER | c / h |
| CPP | cpp, cc, cxx, hpp, hh, hxx, ino, ixx, cppm |
| RUST / GO / SWIFT / DART | rs / go / swift / dart |
| PHP | php, phtml |
| RUBY | rb |
| SHELL | sh, bash, zsh, fish, ksh, ash, dash, ps1, bat, cmd |
| SQL / YAML / TOML / GRADLE | sql / yml, yaml / toml / gradle |

另有两条文件名规则：

- **点文件**：`.bashrc`、`.bash_profile`、`.bash_login`、`.bash_logout`、`.bash_aliases`、`.zshrc`、`.zprofile`、`.zshenv`、`.zlogin`、`.zlogout`、`.kshrc`、`.profile` 按 `SHELL` 识别（没有扩展名，只能按完整文件名匹配）。
- **空文件**：读取后正文为空 → `BLANK`。

没有对应枚举的文件（`Makefile`、`Dockerfile`、`CMakeLists.txt`、`.env`、`lua`、`cs` 等）回退 `TEXT`（未知扩展名的唯一兜底，测试钉住 `data.xyz → TEXT`）。

## 配色方案与语法方案菜单

工具栏菜单末尾有两个带当前值的入口，点击后在同一锚定弹层内切换到二级列表（不嵌套 Popup）：

- **配色方案**：`EditorColorSchema` 枚举（19 项，深色在前、浅色在后），默认 `DRACULA`。`themeName` 同时是持久化键（`editor_color_schema`）与 Nemo 主题名；读回时未知值回退 `DRACULA`，库改名时 `nemoThemeOf` 也回退 Dracula。选择后写入 `EditorSettings.themeState`，随偏好落盘。
- **语法方案**：列出 `EditorLanguage.entries`，显示名来自枚举自带的 `label`（专有名词不本地化）；默认取扩展名推断结果（未匹配即 `TEXT`，空文件 `BLANK`）。选择只作用于当前文件，不持久化。

两个实现约束：

1. Nemo 的 `AnchoredDropdownMenu` 是 `focusable` 的 `Popup`，在菜单项里再开一个弹层会被外层当成「点击外部」而立即关闭，所以二级列表复用同一个弹层、只替换内容。
2. `CodeState.language` 是构造参数（`val`），换语法只能重建 `CodeState`；重建会把「已保存正文」重置为当前正文，因此**有未保存修改时拒绝切换**并提示先保存，避免脏标记丢失。重建后撤销/重做历史与光标位置会重置，这是可接受的代价。

应用级主题（dark / light / system）与编辑器配色是两件事：目前应用只有深色色板，见 `TODO.md`。

## 库的真实高亮能力（重要）

`TokenizerFactory.getTokenizer` 是硬编码的 `when`，实际只有三档：

| 语言 | tokenizer |
| --- | --- |
| KOTLIN | `KotlinTokenizer` |
| PYTHON、MICRO_PYTHON | `PythonTokenizer` |
| JAVA、JAVASCRIPT、REACT_JSX、TYPESCRIPT、REACT_TSX、C、CPP、C_HEADER、GO、RUST、SWIFT、DART、PHP | `CStyleTokenizer.forLanguage(...)` |
| 其余全部（HTML、CSS、JSON、XML、MARKDOWN、RUBY、SHELL、SQL、YAML、TOML、GRADLE、TEXT、BLANK） | **回退 `KotlinTokenizer`** |

由此得到几条必须知道的事实：

1. `.sh`/`.bashrc` 的 `#` 注释并不会被当成注释——Kotlin 只认 `//` 与 `/* */`。这不是映射写错，是库的能力边界。
2. JSON/YAML/TOML/SQL 等同样走 Kotlin 词法，关键字高亮基本靠巧合。
3. `ps1`/`bat`/`cmd` 归 `SHELL` 只是名义归类：PowerShell、批处理的注释/变量语法与 POSIX shell 都不同，实际效果**未在真机验证**。
4. 其他工厂同样只覆盖少数语言：`FormatterFactory`、`ErrorDetectorFactory`、`CompletionProviderFactory` 仅 KOTLIN / PYTHON / MICRO_PYTHON；`AutoIndentHandler` 仅这四种加 JAVA / JAVASCRIPT；`EditOperations` 仅这四种加 JAVA / JAVASCRIPT / CPP / CSS / HTML / XML。

以上结论来自反编译 2.0.1 的 `TokenizerFactory`、`CStyleTokenizer$Companion`、各 `*Factory` 与 `AutoIndentHandler`，并与上游 `TokenizerFactory.kt` 源码一致。

## 没有消费者侧扩展点

想「加一门语言」时，先明确这一点：

- `TokenizerFactory` 是 Kotlin `object` + 硬编码 `when`，**没有 register/plugin 入口**；
- `NemoCodeEditor(state, modifier, settings)` 与 `NemoCodeField(...)` 内部直接调用 `TokenizerFactory.getTokenizer(state.language)`，**不接受外部 highlighter 参数**；
- 文档里的「Adding a Language」是**贡献指南**（改库源码），不是消费者 API；
- `SyntaxHighlighter`、`HighlightTransformation`、`TokenizerFactory.getTokenizer`、`CodeState.toggleHighlight/clearHighlights` 虽然公开，但编辑器组件不会接收它们。

因此，要在编辑器里做 token 级新语言（例如 `DIFF`），只能 fork 库或等上游；本项目当前**不 fork**，把 diff 高亮放在编辑器之外。

## diff 高亮为什么放在编辑器外

`DiffLogView` 的取舍：

- `diffLogString(text, colors)` 是纯函数：文件头/提交元信息加粗、`@@` 用 `secondary`、`+` 用 `tertiary`、`-` 用 `error`，其余 `onSurfaceVariant`；原文逐字不变（含结尾换行）。
- `DiffLogView` 复用 `CliLogView` 抽出的 `LogSurface`（等宽、可滚动、可复制），但**不**自动滚到底——diff 从顶部读。
- `DialogState.Output` 增加 `diff` 标记，`GitDialogs.fileDiff/commitDiff` 置为 true；其余 CLI 日志仍走 ANSI 解析。
- 编辑器内打开 `.diff/.patch` 目前仍是 `TEXT`，这是已知限制，不是遗漏。

若将来决定 fork，改动面大致为：`Language` 加 `DIFF`、实现 `LanguageTokenizer`（行级状态机）、注册进 `TokenizerFactory`、按需补 `AutoIndentHandler`/`Formatter`/`ErrorDetector`/`Completion`，并同步本文与 `toNemoLanguage()`。

## 滚动集成：语义树是唯一入口

编辑器右下角的回顶/回底是本项目对 nemo 内部滚动的全部控制面。nemo 2.0.1 **不暴露任何滚动状态**——`CodeState` 只有 code/cursor/selection（对 2.0.1 API jar `javap` 核实），滚动容器是库内部的 Compose `verticalScroll`。做法与踩坑结论：

- **驱动滚动**：在语义树里找同时具备 `SemanticsActions.ScrollBy` 与 `SemanticsProperties.VerticalScrollAxisRange` 的节点（深度优先第一个命中即 nemo 的垂直滚动容器），向 `ScrollBy` 下发增量即可滚动——与无障碍滚动同一入口。增量：回顶 `-current`、回底 `max - current`，为 0 时直接跳过。
- **取语义树入口**：`AndroidComposeView` 在 Kotlin 层是 internal，但 `getSemanticsOwner()` 来自公开的 `RootForTest` 接口；按方法名沿 View 树向上反射取用，取不到就降级。
- **降级哲学**：找不到语义树入口/滚动节点时**不崩溃**——点击路径记一条 `Log.w` 后无操作；轮询路径完全静默（否则每 250ms 刷一条警告）。
- **读取滚动位置**：同一节点的 `VerticalScrollAxisRange.value()` / `maxValue()` 给出当前值与最大值。
- **到位即隐藏**（回顶/回底在已到位方向自动隐藏）：`LaunchedEffect` 每 250ms 轮询。之所以轮询而不是 `snapshotFlow`：`value()` 底层状态是库私有的，无法保证是 snapshot state，`snapshotFlow` 可能只发一次初值就永远沉默；轮询对任何实现都成立。顶部（≤0.5px）隐藏回顶、底部（≥max−0.5px）隐藏回底、max≤0（内容不满一屏）两个都隐藏且不渲染悬浮背景盒；位置未知时保持可见。
- **单测伪造滚动容器**：Robolectric Compose 测试里用 `Modifier.semantics { verticalScrollAxisRange = ScrollAxisRange(value = { … }, maxValue = { … }); scrollBy { _, _ -> true } }` 伪造与 nemo 同构的滚动节点，配合 `mainClock.advanceTimeBy` 驱动轮询。两条 Compose 测试经验：`delay()` 走测试时钟，`waitForIdle` → `advanceTimeBy(N)` → `waitForIdle` 是既定模式，`while(isActive) { delay }` 轮询循环不会挂死 `waitForIdle`；`assertExists`/`assertDoesNotExist` 是 `SemanticsNodeInteraction` 的成员方法，不需要（也不能）import。

## singleLine 与软换行：能力边界

### singleLine 是什么

上游 main 新公开的底层组件 `NemoCodeField(state, modifier, settings, singleLine, keyboardOptions, keyboardActions)` 的参数（默认 `false`）：置 `true` 时文本保持单行——Enter 不插入换行符而是触发键盘动作（`keyboardActions`，如 `ImeAction.Send`），自动缩进同时被禁用。定位是搜索框/命令输入等**单行输入场景**，不是编辑区行为开关。

**2.0.1 制品里没有它**：制品只有 `NemoCodeEditorKt`（内部为私有 `EditorContent`），没有 `NemoCodeField`；上游在打完 2.0.1 标签后继续提交了这次重构而版本号未动。`NemoCodeEditor` 也不透传 `singleLine`/`keyboardActions`。

### 软换行为什么做不到

- 正文容器**无条件**挂 `horizontalScroll`（上游 `NemoCodeEditor.kt` 的 `EditorContent` 与 `NemoCodeField.kt:125` 均如此；2.0.1 制品字节码同构核实）：BasicTextField 处在无上界宽度的横向滚动容器里，文本永不折行，长行靠横向滚动。
- `EditorSettings` 的 9 个字段没有任何换行相关项；`singleLine = false` 只是「Enter 换行的多行编辑」，**不等于软换行**。
- `horizontalScroll` 在库内部，`NemoCodeEditor` 不暴露让正文受宽度约束的入口，消费者侧改不了。

### 若将来要软换行

1. fork 改库（把 `horizontalScroll` 条件化）：真正的代价在行号与当前行高亮——行号槽、`LineHighlight`、`currentLine/totalLines` 全按逻辑行计算，折行后视觉行 ≠ 逻辑行，需同步改行号绘制与滚动换算，工程量大于「fork 加 DIFF 语言」。
2. `VisualTransformation` 插软换行符：破坏光标/选区/撤销的位置映射，不可行。
3. 给上游提 feature request。

**当前决策**：维持横向滚动 + 回顶/回底，不做软换行。以上结论来自对 2.0.1 制品 `javap` 反汇编与上游 main 源码（`NemoCodeField.kt`/`NemoCodeEditor.kt`）的比对。

## 使用的 API 清单

- `CodeState(initialCode, language)` / `rememberCodeState(code, language)`：**不暴露滚动状态**，滚动控制与位置读取只能走语义树（见「滚动集成」）
- `NemoCodeEditor(state, modifier, settings)`：2.0.1 参数顺序有变，项目统一用命名参数
- `EditorSettings(fontSize, tabSize, useTabs, showLineNumbers, showIndentGuides, enableAutocomplete, readOnly)`
- `EditorThemes.*`：深色主题候选
- 保存/撤销重做/脏标记：`codeState.code`、`codeState.contentChanged`、`codeState.commitChanges()`、`codeState.undo()/redo()`

编辑器每次打开默认只读，只读是会话级临时态，不持久化。

## 升级检查表

1. 读 `docs/pitfalls/nemo-editor-tokenizer-crash.md`，确认新版本已修复反引号崩溃。
2. compileSdk 是否满足新版本要求（2.0.1 需 ≥ 37）。
3. `gradle/licenses.gradle.kts` 的 artifact 映射是否仍完整。
4. 复核 `TokenizerFactory` / `CStyleTokenizer.forLanguage` 的语言覆盖，更新本文「真实高亮能力」表。
5. `NemoCodeEditor` / `EditorSettings` 是否改了参数顺序或可见性；坚持命名参数。
6. 若主题增删或改名，同步 `EditorColorSchema`：`themeName` 必须与 Nemo `EditorTheme.name` 完全一致，否则持久化读回会回退 Dracula。
7. 跑 `SyntaxHighlightTest`、`EditorFilesTest`、`EditorToolbarTest`、`EditorSymbolBarTest`、`EditorMenuTest` 与 `spotlessCheck`。
8. 上游 main 与已发布制品可能漂移（2.0.1 制品即无 main 上的 `NemoCodeField`/`singleLine`）：能力边界一律以制品反编译为准复核，勿照抄上游源码。

## 测试策略

- `EditorFilesTest`：语言识别、BOM/CRLF、路径穿越、大小与编码校验，全纯 JVM。
- `SyntaxHighlightTest`：走真实 `SyntaxHighlighter(KotlinTokenizer(), null, VS_CODE_DARK)`，锁住落单反引号不崩。
- `EditorToolbarTest` / `EditorSymbolBarTest`：Robolectric + Compose，验证只读、保存、符号插入与语义滚动。
- `DiffTextTest`：纯函数断言每类行的颜色与加粗，以及原文保真。
- 新增扩展名或语言时，至少补一条 `languageOf` 断言与（若涉及映射）一条 `toNemoLanguage` 的编译期穷尽保障。
