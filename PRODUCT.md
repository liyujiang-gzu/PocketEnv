# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

主要用户是软件开发者与技术爱好者：在没有电脑、或不愿随身携带电脑时，仍希望用手机继续编码、构建、调试、做 Git 操作，并运行 AI 编程智能体。次要受众是学习 Linux 与命令行的学生/初学者。

## Product Purpose

让一台安卓手机成为可随身携带的 AI 编程工作站：在设备上运行完整 Ubuntu，提供可直接使用的语言运行时、数据库、Git 与 AI 编程智能体，使用户无需电脑即可继续开发。

成功意味着：首次启动后能以少量决策进入可用终端；多语言运行时、数据库与编程智能体可按需安装；环境在应用升级后继续可用；设备上的环境足以完成 PocketEnv 自身的「编辑 → 测试 → 构建 → 打包」流程。

## Positioning

以 AI 编程智能体为首要交付：在免 root 的 Android 手机上提供完整 Ubuntu 与开箱即用的智能体运行环境，而不是只给一个终端、一个远程连接工具或一个聊天客户端。智能体的执行能力来自真实的 Linux 工具链，因此能直接编辑、编译、测试和运行代码。

## Operating Context

典型场景是蹲坑、通勤、旅行、居家或没有电脑可用时，用手机完成项目编辑、依赖安装、编译测试、Git 操作与智能体协作。首次安装需要联网下载 Ubuntu rootfs；环境就绪后，已安装的工具链与项目可离线使用。产品支持在自带 Ubuntu 环境中自举构建自身。

## Capabilities and Constraints

- 通过 proot 运行 Ubuntu 24.04，免 root、免 Termux、无需虚拟机、无需连远程电脑、无需云主机；宿主应用只负责组装 proot 命令、管理会话与暴露文件访问。
- 支持 Android 8.0（API 26）及以上，仅面向 arm64-v8a 设备。
- rootfs 不随 APK 分发，首次启动按需下载；内置源做 SHA256 校验，也允许用户填写自定义下载地址。
- 内置 JavaScript/TypeScript、Python、Java/Kotlin、Go、PHP、Rust、C/C++ 运行时，MySQL/PostgreSQL/Redis 数据库，以及 OpenCode、Claude Code、Codex、Gemini CLI、Antigravity CLI、Copilot CLI、Kilo Code、CodeBuddy Code、QwenCode 等编程智能体。
- 终端支持多会话、额外按键（ESC/TAB/SHIFT/CTRL/ALT/ENTER/BKSP/DEL、方向键、功能键、常用符号）。
- 设置页「基础」提供外观主题三态（暗夜 / 明亮 / 跟随系统），选择经 DataStore 持久化并即时换肤；状态栏与导航栏图标随深浅翻转，终端画布底色与编辑器默认配色方案随之调整。
- 内置代码编辑器支持语法高亮、自动补全、只读保护、字号与缩进调节、配色方案与语法方案切换，底部提供两行快捷符号栏。
- 提供 SSH 服务（密码与公钥登录、局域网地址查看）、SAF 文件访问、APT/NPM/PyPI/GO 软件源切换、工具安装/卸载、备份恢复与重置。
- 项目工作流包含模板新建、Git clone/pull/commit/push/log，以及从项目直接启动已安装的智能体；源码控制侧边栏以文件树标记新增 / 修改 / 删除 / 重命名状态，支持逐文件 diff、长按按状态暂存/取消暂存/放弃更改/重命名/删除，顶部内联提交框只提交已暂存内容，便于人工审查智能体写的代码。
- 已知取舍：proot 的 ptrace 机制带来性能开销，I/O 密集任务更明显；ABI 仅维护 arm64-v8a；部分 Android 版本与厂商策略需要真机持续验证。

## Brand Commitments

- 名称：中文「口袋环境」，英文「PocketEnv」。
- 中文为默认语言，英文文案需完整对应，不出现仅中文或仅英文的界面路径。
- 开源与上游署名是产品身份的一部分：自有代码采用 MulanPSL-2.0；保留 ubuntu-box（MIT）、proot（GPL-2.0）、Termux terminal-view（Apache-2.0）等许可与版权声明；对外分发 APK 时不得移除许可信息。

## Evidence on Hand

- `README.md`：功能清单、首次启动、SSH、额外按键、构建方式与许可说明。
- `docs/HLD.md`、`docs/RID.md`：架构、关键决策、技术栈、构建与测试命令。
- 暂无用户证言、性能基准或商业客户案例；未来工作不得虚构此类证据。

## Product Principles

1. **开箱即用优先**：默认路径必须让非专家完成从安装到进入终端；复杂配置提供合理默认值，把选择留给真正需要的用户。
2. **不要求宿主特权**：免 root、免 Termux、免虚拟机、无需连远程电脑、无需云主机是产品边界，任何能力都不得以刷机、系统级权限或外接电脑为前提。
3. **智能体是一等公民**：终端、工具链、SSH 与文件访问的设计，都要让 AI 编程智能体在手机上可安装、可运行、可长期维护。
4. **用户环境可长期持有**：环境安装后归用户所有；升级不重置用户数据，并提供备份、恢复与重置等逃生口。
5. **以真机为准**：核心路径必须在 arm64 Android 真机上验证；桌面构建或模拟器通过不等于功能完成。
