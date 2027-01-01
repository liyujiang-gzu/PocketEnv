# PocketEnv 口袋环境

> **The full-chain `agentic development environment` on your phone.** 手机上的全链路智能体开发环境（ADE）：约 3 MB 的 APK，装完是一台真正的 Ubuntu 24.04 开发机，十多个智能体与 CLI、多种数据库、主流语言运行时按需装齐。免 root、免 Termux、免虚拟机、免远程电脑。

[![Release](https://img.shields.io/github/v/release/liyujiang-gzu/PocketEnv?label=Release&color=F28C52&style=flat-square)](https://github.com/liyujiang-gzu/PocketEnv/releases/latest)
[![Android 10+](https://img.shields.io/badge/Android-10%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#)
[![ARM64](https://img.shields.io/badge/CPU-ARM64-5B8DEF?style=flat-square)](#)
[![APK 3 MB](https://img.shields.io/badge/APK-3%20MB-lightgrey?style=flat-square)](#)
[![License](https://img.shields.io/badge/License-MulanPSL--2.0-8B7CF6?style=flat-square)](LICENSE)

简体中文 | [English](README.en.md)

## 为什么是它

同样想在手机上写代码，可选路线不少，各有各的代价：

- **Termux + proot-distro**：得自己装、自己配，包管理和文件布局跟 Ubuntu 不是一回事，想让智能体跑起来，你得先花时间教它「这个环境有点不一样」。对赶时间的人是折腾，对初学者是劝退。
- **绑定单一智能体的启动器**：如 DSHA，智能体本身基本上能换模型，但交互方式、工具链、账号体系往往只此一家。想把 OpenCode 换成 CodeBuddy Code 薅限时免费模型的羊毛，就得再装一个应用、再配一遍环境。
- **远程连电脑或云主机**：前提是那台电脑开着，或者代码放在云服务商的机器上。对独立开发者和创业者，这是一笔月费。对学生，得先实名注册，再按月付钱。
- **带桌面的发行版**：如 Andronix，VNC/X11 一开，装包和内存都上一个量级，手机资源占用瞬间飙升。其实，跑编程智能体并不是特别需要可视化桌面。

PocketEnv 的取舍是：**系统要完整，安装要轻量，智能体不绑死，开发环境是一等公民**。

- **约 3 MB 安装包**，Ubuntu rootfs 首次启动按需下载，同类项目普遍在几十到上百 MB。
- **十多个智能体与 CLI**：代码智能体覆盖 OpenCode、Claude Code、Codex、Antigravity CLI、Copilot CLI、Kilo Code、Kiro CLI、Grok Build、CodeBuddy Code、Qoder CLI（中/英）、Trae CLI、QwenCode、MiMoCode、CodeWhale，另有 DeepSeek Harness、Pi 智能体基底与 Open Code Review、AI Novel CLI 业务智能体；国内外有免费额度的都在里面，换智能体不用换应用。
- **数据库装在本机**：MySQL、PostgreSQL、Redis 直接跑，后端项目不用另找机器。
- **终端是 Termux 官方 terminal-view**，仿真 PTY，vim、htop、智能体 TUI 这类全屏程序能正常显示。
- **能自己编译自己**：2026.0.0 起，公开发布版本都是在 PocketEnv 里完成「编辑 → 测试 → 构建 → 打包 → 真机验证」的。
- **完整项目开发流程**：Android（Kotlin）、Vue 3（TypeScript）两类项目已跑通「新建 → 编辑 → 测试 → 构建 → 打包」的完整开发流程；SpringBoot 4（Java）、Wails 3（Go）等项目的验证陆续到来。

## 技术范式

- 技术栈高度现代化：OpenJDK 17、Gradle 9.9.3、AGP 9.5.3、Kotlin 2.4.21、Compose BOM 2026.09.00、Navigation 3、SplashScreen API
- 工程实践超高标准：依赖锁定/依赖地狱防护、签名 v2/v3、R8 minify、Unit Test，Robolectric、Jacoco、Spotless/ktlint、GitHooks、评测门禁（EVALS.md）
- 架构遵循官方规范：MainActivity、Composable(MutableState)、ViewModel(StateFlow)、viewModelScope、Repository、DataStore

## 适用于谁？

- **自由职业者与创业者**：没有电脑在身，或不愿为一次构建背着电脑，需要在蹲坑、通勤、差旅、等客户的碎片时间里继续编码、跑测试、做 Git 操作并指挥 AI 智能体。
- **学生与 Linux 初学者**：想用一套完整的 Ubuntu 随时练习命令行、装包与项目实践，同时需要可回退的安装、备份/恢复/重置与清晰失败提示。
- **需要亲自审查 AI 产出的开发者**：把任务派给智能体在隔离工作树里执行，再用 Git 侧边栏逐文件看差异、勾选提交，代码掌控权始终在自己手里。

## 功能特性

| 分类 | 功能 | 说明 |
| --- | --- | --- |
| 系统环境 | Ubuntu 24.04 容器 | 完整 Ubuntu 24.04 运行在 Android 上；免 root、免 Termux、免虚拟机、免远程电脑；适配 Android 10（API 29）至 Android 17（API 37），仅 arm64-v8a |
| 系统环境 | rootfs 选源下载 | 约 3 MB APK；首次启动从内置镜像源或自定义地址下载并解压，支持 SHA-256 校验，rootfs 归档可导出到公共备份目录 |
| 文件互通 | 双向文件访问 | Ubuntu 内 `/sdcard` 映射应用专属目录；开启授权后，文件管理器可通过 SAF 浏览 Ubuntu 文件（`/root` 可写，其余只读）；公共 `Download/backups` 作为固定宿主备份目录 |
| 终端 | 多会话终端 | 基于 Termux 官方 terminal-view，支持多会话切换、重启与退出；额外按键 ESC/TAB/SHIFT/CTRL/ALT、⏎/⌫/⌦、/、-、方向键、HOME、END、SIGINT；链接检测后可用内置浏览器打开 |
| 网络服务 | SSH 与 HTTP | SSH 支持密码/公钥登录、局域网地址与连接命令、日志查看，锁屏熄屏保持连接；HTTP 基于 nginx，可配置监听端口、网站根目录、反向代理并查看日志 |
| 外观与语言 | 主题与国际化 | 中文 / English / 跟随系统（默认中文）；深色 / 浅色 / 跟随系统主题即时生效，命令行终端画布与代码编辑器配色联动 |
| 项目 | 项目工作台 | 从 Vue 3（TypeScript）、Android（Kotlin）、HyperFrames（HTML） 模板新建项目，支持 Git clone、从 SD 卡导入、重命名、删除与导出 tar.gz/zip；可直接运行项目或生成发布包，并从项目启动已安装的编程智能体 |
| 项目 | 派活与任务台 | 通过智能体客户端协议将任务派给智能体（当前已支持 OpenCode、DeepSeek Harness）：按分支基线自动创建 worktree、隔离副本执行并产出 diff；任务按待拍板 / 待审查 / 进行中 / 已完成分组管理，可查看事件流与停止任务 |
| Git | 源码控制侧边栏 | 类 VS Code：文件树标记新增 / 修改 / 删除 / 重命名 / 冲突等状态，单文件查看差异，长按按状态暂存、取消暂存、舍弃、重命名或删除；勾选文件提交，查看提交历史与单次提交完整补丁、撤销提交，支持按文件名或内容搜索 |
| Git | Git 配置 | 支持 clone / pull / push / log、初始化仓库、配置远程地址与默认分支、HTTPS 凭据管理（保存在本机）与提交署名 |
| 编辑器 | 内置代码编辑器 | 语法高亮、自动补全、行号显示、软换行、只读保护、字号调节、配色方案与语言方案切换，底部两行快捷符号栏；仅支持 UTF-8 文本，文件上限 1 MB |
| 运行时 | 语言与构建工具 | 一键安装/重装/卸载 Node.js 22/24/26、Python 3.12–3.15（含 uv）、OpenJDK 17/21、Go 1.27、PHP 8（含 Composer）、Rust、C/C++、pnpm、Maven 3、Gradle 9、GNU Make、Aster；支持多版本默认切换与下载源选择 |
| 运行时 | 客户端与开发工具 | Android SDK 36/37、Android NDK 31、Playwright（Chromium / Firefox / WebKit）、Gitea、nginx、dnsmasq、mkcert 等按需安装与卸载 |
| 数据库 | 本机数据库 | 一键安装 MySQL 8、PostgreSQL、Redis；MySQL 与 PostgreSQL 支持配置默认账号，卸载时可选保留或清理用户数据 |
| 智能体 | 智能体安装与管理 | 共 19 个智能体与 CLI：基底 DeepSeek Harness、Pi；编程 OpenCode、Claude Code、Codex CLI、Antigravity CLI、Copilot CLI、Kilo Code、Kiro CLI、Grok Build、CodeBuddy Code、Qoder CLI（中/英）、Trae CLI、QwenCode、MiMoCode、CodeWhale；业务 Open Code Review、AI Novel CLI；支持安装、更新、卸载（可选清理配置数据） |
| 扩展 | 工作流与技能包 | 工作流：超能力开发、超帧视频渲染；技能包：工程质检、设计审美、复用治理、追问质询、合规审查；统一装到 `~/.agents/skills` 或全局 npm，支持安装、更新、卸载 |
| 扩展 | MCP 连接器 | 图像生成、三维建模、搜索引擎、浏览器自动化、视频编辑；按所选智能体注册或移除，可配置 API Key、搜索区域、浏览器与视频存储路径 |
| 数据管理 | 备份、恢复与重置 | 增量备份新增/修改文件与已安装包清单到 `Download/backups/ubuntu-delta-*.tar.gz`（自动排除构建产物）；从备份恢复并覆盖同名文件；重置回 Ubuntu Base（支持先下载 rootfs 归档），升级应用不重置用户环境 |
| 设置 | 软件源与更新 | 支持 APT / NPM / PyPI / Go / Rust / Android SDK 软件源与 GitHub 加速节点切换；关于页静默检查更新并支持 Gitee / GitHub 发布页跳转；内置隐私政策、用户服务协议与第三方开源许可（`generateLicenseReport`） |

## 应用截图

> 随着版本迭代更新，截图可能变化，以最新版本的实际运行效果为准。

<table>
  <tr><td><img src="site/public/screens/1.jpg" alt="Ubuntu rootfs 下载页" /></td></tr>
  <tr><td><img src="site/public/screens/2.jpg" alt="项目管理页" /></td></tr>
  <tr><td><img src="site/public/screens/3.jpg" alt="智能体编程页" /></td></tr>
  <tr><td><img src="site/public/screens/4.jpg" alt="基础设置页" /></td></tr>
  <tr><td><img src="site/public/screens/5.jpg" alt="套件设置页" /></td></tr>
  <tr><td><img src="site/public/screens/6.jpg" alt="智能体设置页" /></td></tr>
</table>

## 构建

```bash
# 构建 Debug 版 APK（rootfs 运行时按需下载，无需本地预置资产）
./gradlew assembleDebug
```

**构建要求：**
- OpenJDK 17+
- Kotlin 2.x
- Gradle 9.9.3（AGP 9.5.3）
- Android SDK 37 (buildTools 37.0.0)

## 使用方法

### 首次启动

1. 安装 APK（见 Gitee 发行版及 GitHub Release）并打开应用
2. 等待 rootfs 下载并自动解压完成（约 1-10 分钟，视设备性能而定）
3. 按向导切换 APT 软件源并安装常用工具与 Git，随后可选安装 Node.js、Python 与一个编程智能体
4. 进入项目管理界面，使用编程智能体打开项目，派活 → 审查。

### 在文件管理器里访问 Ubuntu

在设置页面开启授权访问 Ubuntu 文件，可以在任意支持 SAF 的文件管理器（系统「文件」、MT 管理器等）的存储列表里找到「PocketEnv」或「口袋环境」，浏览和复制文件。

- 除 `/root/` 外都是只读的
- `/root/` 可直接新建、修改、删除和改名，适合把文件拷进拷出
- rootfs 必须留在应用内部存储，/sdcard 的 FOSE 不支持符号链接和执行权限
- guest 里的 `/sdcard` 指向应用专属目录；公共 `Download/backups` 由应用导出，作为固定的宿主备份目录（用于备份与导入/导出）

### SSH 远程访问

在设置页面可以开启 SSH 服务，支持：
- 密码登录
- 公钥认证
- 查看局域网 IP 地址

开启 SSH 后会自动持有 CPU 唤醒锁和 Wi-Fi 锁，锁屏后也能继续连接。首次开启时建议在设置里开启忽略电池优化，否则 Android 的 Doze 仍可能挂起网络，导致锁屏/熄屏后 SSH 断开连接。

## 许可协议

> 合规注意事项：本项目用了 GPL 协议的 proot 动态链接库，主程序没有使用进程隔离手段，可能有被认定为“衍生作品”而非“聚合体”的风险。由于 GPL 协议的传染性，即使你只用其二进制库、一行代码都没抄，只要对外分发，就得提供完整的源代码才没有法律风险。

- **本项目自有代码**：采用国内通行的 [MulanPSL-2.0](LICENSE) 许可（见 `LICENSE`），木兰宽松许可证的法律条款以中文为准。
- **libproot.so / libprootloader.so / libprootloader32.so**：通过 `scripts/setup-proot.sh` 提取自 Termux 包（`proot_5.1.107.107`），未做任何修改，GPL-2.0 许可（见 `assets/licenses/proot-COPYING.txt`），对外分发 APK 时按 GPL 提供[对应源码](https://github.com/termux/proot/archive/refs/tags/v5.1.107.107.zip)，链接同见应用内「第三方开源许可」详情页。只是社区版依赖，专业版使用全新引擎替代。
- **libtalloc.so / libandroidshmem.so**：通过 `scripts/setup-proot.sh` 提取自 Termux 包（`libtalloc_2.6.0`、`libandroid-shmem_0.7`），为随包 proot 所依赖。只是社区版依赖，专业版不需要。
- **随包的其他第三方组件**：分别遵循其许可，不因 APK 顶层许可变成 MulanPSL-2.0 许可。

完整清单由 Gradle 任务 `generateLicenseReport` 自动枚举打包进 APK 的全部依赖（含传递依赖）与原生库生成，运行 `./gradlew generateLicenseReport` 后输出到仓库根目录的 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)，也可在应用内「设置 → 第三方开源许可」查看。

## 版权声明

Copyright © 2026 口袋环境（PocketEnv）. gzu-liyujiang (1032694760@qq.com) and All Contributors. Licensed under [MulanPSL-2.0](LICENSE).
