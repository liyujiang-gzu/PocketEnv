# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

目标人群是**争分夺秒的自由职业者、独立开发者与创业者**：他们没有电脑在身，或不愿为一次构建随身携带电脑，需要在蹲坑、通勤、差旅、等客户的碎片时间里继续编码、构建、调试、做 Git 操作并运行 AI 编程智能体；对时间的敏感远高于对功能数量的期待，因此首次可用路径与日常操作都必须短。次要受众是学习 Linux 与命令行的**学生/初学者**：他们用同一套环境完成课程作业与入门实践，需要可回退的安装与清晰的失败提示。

## Product Purpose

让一台安卓手机成为可随身携带的 AI 编程工作站：在设备上运行完整 Ubuntu，提供可直接使用的语言运行时、数据库、Git 与 AI 编程智能体，使用户无需电脑即可继续开发。

成功意味着：首次启动后能以少量决策进入可用的 Ubuntu 终端；环境开箱即用（root 下的完整 Ubuntu、终端与 git），多语言运行时、数据库与编程智能体按需安装；环境在应用升级后继续可用；设备上的环境足以完成 PocketEnv 自身的「编辑 → 测试 → 构建 → 打包」流程。

## Positioning

以 AI 编程智能体为首要交付：在免 root 的 Android 手机上提供完整 Ubuntu 与开箱即用的 Ubuntu 终端、git 环境（智能体按需安装后即可运行），而不是只给一个终端、一个远程连接工具或一个聊天客户端。智能体的执行能力来自真实的 Linux 工具链，因此能直接编辑、编译、测试和运行代码。

## Operating Context

典型场景是蹲坑、通勤、旅行、居家或没有电脑可用时，用手机完成项目编辑、依赖安装、编译测试、Git 操作与智能体协作。首次安装需要联网下载 Ubuntu rootfs；环境就绪后，已安装的工具链与项目可离线使用。产品支持在自带 Ubuntu 环境中自举构建自身。

## Capabilities and Constraints

- 通过运行时引擎运行 Ubuntu 24.04，免 root、免 Termux、无需虚拟机、无需连远程电脑、无需云主机；引擎默认 proot、按需下载（专业版可切换 cortex/tawcroot，均为候选），宿主应用只负责组装运行时命令、管理会话与暴露文件访问。
- 支持 Android 10（API 29）及以上，仅面向 arm64-v8a 设备。
- rootfs 不随 APK 分发，首次启动按需下载；内置源做 SHA256 校验，也允许用户填写自定义下载地址。rootfs 归档保存在应用可写目录，并导出到公共 `Download/backups/rootfs.tar.gz`。
- 不申请「所有文件访问」：guest 的 `/sdcard` 映射到应用专属目录；宿主备份目录固定为 `/sdcard/Download/backups/`，经 MediaStore 导出，用于备份与导入/导出。
- 按需安装的 JavaScript/TypeScript（Node.js 22.24.0 / 24.24.0 / 26.15.1）、Python 3.12/3.13/3.14/3.15（含 uv）、Java/Kotlin（OpenJDK 17/21、Maven、Gradle 9）、Go、PHP（含 Composer）、Rust、C/C++ 运行时，以及 Android SDK 36/37、Android NDK 31、Playwright、Gitea 等开发工具；MySQL/PostgreSQL/Redis 数据库；十九个智能体：OpenCode、Claude Code、Codex、Antigravity CLI、Copilot CLI、Pi、Kilo Code、Kiro CLI、Grok Build、CodeBuddy Code、Qoder CLI（中文版）、Qoder CLI、Trae CLI、QwenCode、MiMoCode、CodeWhale、DeepSeek Harness、Open Code Review 与 ainovel-cli。
- 终端支持多会话、额外按键（ESC/TAB/SHIFT/CTRL/ALT、⏎/⌫/⌦、/、-、方向键、HOME、END、SIGINT）。
- 设置页「基础」提供外观主题三态（深色 / 浅色 / 跟随系统），选择经 DataStore 持久化并即时换肤；状态栏与导航栏图标随深浅翻转，终端画布底色与终端配色（默认前景/背景、ANSI 16 色）以及编辑器默认配色方案随之调整。
- 内置代码编辑器支持语法高亮、自动补全、只读保护、字号与缩进调节、配色方案与语法方案切换，底部提供两行快捷符号栏。
- 提供 SSH 服务（密码与公钥登录、局域网地址查看）、SAF 文件访问、APT/NPM/PyPI/GO 软件源切换、工具与技能包安装/更新/卸载、MCP 连接器注册/移除、备份恢复与重置。
- 智能页按「工作流 / 技能包 / 连接器」三分区组织扩展能力，分类原则：有阶段衔接的进工作流，一次跑完的进技能包，碰外部系统的进连接器。工作流分区收录 superpowers 中英文版（超能力开发）、超级帧渲染（HyperFrames · 使用 Web 技术栈描述并渲染成视频文件，经 ubox-install npm hyperframes 安装）与规划中的内置工作流占位项（技术可行性分析、专栏文章策划）；技能包分区按顺序收录「工程质检」（brooks-lint）、「设计审美」（impeccable）、「复用治理」（jscpd）、「追问质询」（grilling）、专业版功能「软著材料」（ccopyright-gen，读取工程源码与配置生成可直接排版的 .docx：申请表填写参考、使用手册、程序鉴别材料、AIGC 报告，生成后读回做合规校验；申请表填写参考、使用手册与程序鉴别材料用于整理与自查，填写参考本身不可提交，AIGC 报告用于提交前自查；免费版卡片带 Pro 标识，点击弹窗引导专业版）与「合规审查」（compliance-review，项目合规审查，确保版权、许可、隐私、安全等合规；中文版从 Gitee 仓库下载 SKILL.md，英文版从 GitHub 仓库下载，更新即重新获取最新内容，卸载删除对应技能目录）；MCP 连接器含图像生成、三维建模、搜索引擎、浏览器自动化。工作流与技能包中的技能装到 `~/.agents/skills`（HyperFrames 为全局 npm 工具，装到系统 PATH），连接器按所选智能体注册或移除。
- 项目工作流包含项目重命名、模板新建（Vue 3、Android、HyperFrames（HTML）等，HyperFrames 在 `hyperframes` 命令可用时经 `hyperframes init` 创建）、Git clone/pull/commit/push/log、HTTPS 凭据管理、提交署名与默认分支配置、提交历史与单次提交完整补丁，以及从项目直接启动已安装的编程智能体；源代码管理侧边栏以文件树标记已添加 / 已修改 / 已删除 / 已重命名状态，修改过的文件可查看差异，长按按状态暂存/取消暂存/舍弃/重命名/删除，工具栏提交按钮显示「暂存数/更改数」并弹窗勾选提交（已暂存默认勾选、未暂存/未跟踪默认不勾选，勾选即本次提交范围），便于人工审查智能体写的代码。
- 项目台顶部环境状态条以独立圆角 chip 展示 Ubuntu 就绪 / 运行中智能体名称（无则灰显「无智能体运行中」）/ SSH、FTP、HTTP 运行状态，超宽自动换行；应用启动时后台静默检查新版本（每次启动一次，默认 Gitee 源），发现新版本在状态条追加「发现新版本」红色徽标，点击打开更新详情弹窗（说明 + 当前/最新版本 + 立即更新/稍后再说），「立即更新」跳转 Gitee 发布页；打开弹窗即视为已读，徽标本次启动内不再显示。项目页重新可见时静默重扫工作区项目，加载完成后替换列表。
- 已知取舍：proot 的 ptrace 机制带来性能开销，I/O 密集任务更明显；专业版提供可切换运行时引擎（默认 proot，cortex/tawcroot 为候选，**全部按需下载、不随 APK**——APK 不含 GPL/专有原生库），开源版维持 proot 固定；ABI 仅维护 arm64-v8a；部分 Android 版本与厂商策略需要真机持续验证。

## Brand Commitments

- 名称：中文「口袋环境」，英文「PocketEnv」。
- 中文为默认语言，英文文案需完整对应，不出现仅中文或仅英文的界面路径。
- 开源与上游署名是产品身份的一部分：自有代码采用 MulanPSL-2.0；保留 ubuntu-box（MIT）、proot（GPL-2.0）、Termux terminal-view（Apache-2.0）等许可与版权声明；对外分发 APK 时不得移除许可信息。
- 支持与可持续：站外建立自愿赞助通道，不设付费墙、不换取软件功能；支持资金用于 AI 编程额度、真机验证、域名与证书及开发基础设施。开源版与 Pro 能力照常免费（Pro 经激活码 / 授权码解锁，非 Star、非内购）。

## Evidence on Hand

- `README.md`：功能清单、首次启动、SSH、额外按键、构建方式与许可说明。
- `docs/HLD.md`、`docs/RID.md`：架构、关键决策、技术栈、构建与测试命令。
- `EVALS.md`、`docs/pitfalls/`：评测门禁约定与已踩坑的验证结论。
- 暂无用户证言、性能基准或商业客户案例；未来工作不得虚构此类证据。

## Product Principles

1. **开箱即用优先**：默认路径必须让非专家完成从安装到进入终端；复杂配置提供合理默认值，把选择留给真正需要的用户。
2. **不要求宿主特权**：免 root、免 Termux、免虚拟机、无需连远程电脑、无需云主机是产品边界，任何能力都不得以刷机、系统级权限或外接电脑为前提。
3. **智能体是一等公民**：终端、工具链、SSH 与文件访问的设计，都要让 AI 编程智能体在手机上可安装、可运行、可长期维护。
4. **用户环境可长期持有**：环境安装后归用户所有；升级不重置用户数据，并提供备份、恢复与重置等逃生口。
5. **以真机为准**：核心路径必须在 arm64 Android 真机上验证；桌面构建或模拟器通过不等于功能完成。
