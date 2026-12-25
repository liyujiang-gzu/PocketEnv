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
- **语言**：27 个本地语言映射到 22 个 Monarch grammar——pack 自带 19 门
  （Kotlin/Java/Python/JavaScript/TypeScript/HTML/CSS/XML/Markdown/C++/Rust/Go/Swift/Dart/PHP/Ruby/Shell/SQL/YAML），
  JSON/TOML/Gradle 3 门用 `assets/editor/monarch/*.json` 补齐；C/C 头复用 C++ 词法、
  MicroPython→Python、JSX/TSX→JavaScript/TypeScript 为别名。
- **配色**：收敛为 8 套 Monarch 主题（深 5：Dracula/Monokai/VS Code Dark/Solarized Dark/Night Owl；
  浅 3：VS Code Light/GitHub Light/Solarized Light）。旧 Nemo 主题名未收敛进 8 套，
  `fromThemeName` 按界面深浅回退默认。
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
