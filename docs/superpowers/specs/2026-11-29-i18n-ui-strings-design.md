# 界面层文案国际化（i18n）设计

日期：2026-11-29
状态：已批准（方案 B + MirrorOption 方案甲 + 简洁技术风英文）

## 意图

应用当前 UI 文案大量硬编码中文，只有 13 处走 `R.string`，导致无法切换语言。
本次把**界面层**的用户可见文案抽到 string 资源，并在 `values-en` 提供英文，
使应用具备中英双语能力。

## 目标 / 非目标

**目标**
- `SettingsActivity`、`MainActivity`、`ui/SshSection` 三个界面文件的用户可见文案全部进 string 资源。
- `values/strings.xml`（中文）与 `values-en/strings.xml`（英文）key 集合完全一致，无漏译。
- 英文为地道的技术文档风格，非逐字直译。

**非目标（本次不做）**
- `model/Toolbox.java` 的 40 条 shell 安装/卸载回显文案——它们与 shell 命令拼接耦合，单独立项。
- 其它非界面文件（RootfsDownloader、Rootfs、TerminalService、CommandStore 等）的中文。
- RTL、复数（plurals）、区域变体。

## 现状事实

- 硬编码中文按文件：SettingsActivity 143、SshSection 49、MainActivity 44。
- 文案分三类：
  1. 纯静态（标题/副标题/按钮/Toast）→ `R.string.x`
  2. 带参数动态（如 `"卸载 " + title + "？"`）→ `getString(R.string.x, arg)` + `%1$s`
  3. MirrorOption 镜像标签（16 条 static final 数组）
- 现有 string 命名风格：`menu_*`、`title_*`、`backup_desc` 等小写下划线。

## 实现方案

### 命名约定

按界面分前缀，沿用现有风格：
- `settings_*` — 设置页
- `main_*` — 主界面
- `ssh_*` — SSH 区块（已有 `ssh_log_desc`，沿用前缀）

### 文案三类处理

1. 纯静态：直接 `setText(R.string.x)`。
2. 带参数：资源用 `%1$s`/`%1$d` 占位，代码 `getString(R.string.x, arg)`。
3. MirrorOption 标签：**方案甲**——`MirrorOption` 构造增加 `labelRes`（int 资源 id）字段，
   `describe()`/展示处用 `context.getString(labelRes)` 取值。数据结构不变，改动小。

### 考虑过的其它方式

- **MirrorOption 迁 `string-array`（方案乙）**：更"正统"但需重构读取逻辑，改动大，
  16 条标签收益有限 → 不选。
- **全量抽取（方案 A，含 Toolbox 40 条）**：Toolbox 文案混在 shell 命令拼接里，抽取易错
  且属另一关注点 → 拆到后续。

## 约束

- 不引入新依赖。
- 抽取为纯重构：中文 UI 行为不变（中文环境下显示与现在完全一致）。
- 每条中文必须在 `values-en` 有对应英文，key 一一对应。

## 验证

- `./gradlew :app:testDebugUnitTest` 通过。
- `./gradlew assembleDebug` 编译通过。
- 脚本核对 `values/strings.xml` 与 `values-en/strings.xml` 的 key 集合完全一致。
- 目测中文环境 UI 文案与改动前一致。
