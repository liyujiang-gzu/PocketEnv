# 三、nemo-editor 反引号导致编辑器崩溃

> ⚠️ **已废弃**：nemo-editor 已随编辑器迁移移除，改用 sora-editor（Monarch 词法）。
> 反引号崩溃回归现由 `SyntaxHighlightTest`（Monarch Kotlin 逐行分词）守护。本文保留作历史记录。

> 返回 [index.md](index.md)
>
> 背景：用户报告打开/编辑文件时编辑器进程崩溃，栈顶为 `KotlinTokenizer.kt:98` 的 `StringIndexOutOfBoundsException: length=0; index=0`。

**现象**：`java.lang.StringIndexOutOfBoundsException: length=0; index=0`，栈帧落在 nemo-editor 的 `io.ma7moud3ly.nemo.syntax.tokenizer.KotlinTokenizer`。触发时机与文件内容有关，与文件扩展名、语言、设备型号都无关。

**根因**：nemo-editor 1.0.2 的 `KotlinTokenizer` 在识别反引号标识符（Kotlin 允许 `` `weird name` ``）时这样写：

```kotlin
val word = text.substring(i, end).trim('`')   // 落单反引号 trim 后是空串
if (word[0].isUpperCase()) { ... }             // ← 空串取 [0]，直接崩
```

只要输入里出现**落单或空的**反引号（文件末尾一个 `` ` ``、连续两个 `` `` ``、空的三反引号 `` ``` ``、只有注释里一个反引号），`trim('`')` 的结果就是空串。更致命的是 `TokenizerFactory` 除 `PYTHON` 外**所有语言都回退到 `KotlinTokenizer`**，所以 Python / JSON / Markdown 等文件同样会崩。

**解法**：升级 nemo-editor 到 **2.0.1**，上游已改为 `word.firstOrNull()?.isUpperCase() == true`。

- 1.0.3 / 1.0.4 / 1.1.0 仍含该 bug，且已转为 Compose Multiplatform，不可用；
- 2.0.1 要求 `compileSdk ≥ 37`，因此升级编辑器必须连带升级 compileSdk（见 [arm64-android-sdk.md](arm64-android-sdk.md)）；
- 2.0.1 的 `NemoCodeEditor(state, modifier, settings)` 参数顺序变了，本项目用命名参数调用，无需改代码；`EditorSettings` 主构造参数改为 `private val`，仍可从外部用命名参数构造。

**回归测试**：`app/src/test/java/cn/qqtheme/pocketenv/editor/SyntaxHighlightTest.kt` 用真实高亮路径（`SyntaxHighlighter(KotlinTokenizer(), null, EditorThemes.VS_CODE_DARK)`）跑一组落单反引号输入（`` ` ``、`` `` ``、`` ``` ``、`val a = `` ` ``、末尾落单、`` `` `` `` 等），断言不抛异常且高亮后的可见文本与输入一致。

**顺带修掉的许可清单问题**：nemo 2.x 把编辑器拆成 `nemo-editor` / `nemo-core` 两个模块，各有 KMP 与 `-android` 两种 artifact。`gradle/licenses.gradle.kts` 的 group 前缀兜底会把四个都叫成「Nemo Code Editor」，许可页出现重复条目；已补四条 `group:name` 显式映射。同时 2.0.1 传递引入 `org.jetbrains.compose.*`（Compose Multiplatform），它们与 `androidx.compose.*` 有大量**同名 artifact**（如 `animation-android`），原先会被 `org.jetbrains` 前缀兜底误标成 java-annotations 主页，已补 `org.jetbrains.compose` 前缀条目并排在 `org.jetbrains` 之前。
