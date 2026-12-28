# PocketEnv 口袋环境

> **The full-chain agentic development environment on your phone.** 手机上的全链路智能体开发环境：约 3 MB 的 APK，装完是一台真正的 Ubuntu 24.04，十一个智能体、三种数据库、主流语言运行时按需装齐。免 root、免 Termux、免虚拟机、免远程电脑。

[![Release](https://img.shields.io/github/v/release/liyujiang-gzu/PocketEnv?label=Release&color=F28C52&style=flat-square)](https://github.com/liyujiang-gzu/PocketEnv/releases/latest)
[![Android 10+](https://img.shields.io/badge/Android-10%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#)
[![ARM64](https://img.shields.io/badge/CPU-ARM64-5B8DEF?style=flat-square)](#)
[![APK 3 MB](https://img.shields.io/badge/APK-3%20MB-lightgrey?style=flat-square)](#)
[![License](https://img.shields.io/badge/License-MulanPSL--2.0-8B7CF6?style=flat-square)](LICENSE)

简体中文 | [English](README.en.md)

## 为什么是它

同样想在手机上写代码，可选路线不少，各有各的代价：

- **Termux + proot-distro**：得自己装、自己配，包管理和文件布局跟 Ubuntu 不是一回事，想让智能体跑起来，你得先花时间教它「这个环境有点不一样」。对赶时间的人是折腾，对初学者是劝退。
- **绑定单一智能体的启动器**：如 DSHA，智能体本身基本上能换模型，但交互方式、工具链、账号体系往往只此一家。想把 OpenCode 换成 CodeBuddy Code，就得再装一个应用、再配一遍环境。
- **远程连电脑或云主机**：前提是那台电脑开着，或者代码放在云服务商的机器上。对独立开发者和创业者，这是一笔月费。对学生，得先实名注册，再按月付钱。
- **带桌面的发行版**：VNC/X11 一开，装包和内存都上一个量级，手机资源占用瞬间飙升。跑编程智能体并不需要可视化桌面。

PocketEnv 的取舍是：**系统要完整，安装要轻量，智能体不绑死，开发环境是一等公民**。

- **约 3 MB 安装包**，Ubuntu rootfs 首次启动按需下载，同类项目普遍在几十到上百 MB。
- **十一个智能体**：OpenCode、Claude Code、Codex、Gemini CLI、Antigravity CLI、Copilot CLI、Kilo Code、CodeBuddy Code、QwenCode（国内有免费额度的也在里面），外加 Open Code Review 代码审查。
- **数据库装在本机**：MySQL、PostgreSQL、Redis 直接跑，后端项目不用另找机器。
- **终端是 Termux 官方 terminal-view**，vim、htop、智能体 TUI 这类全屏程序能正常显示。
- **能自己编译自己**：2026.0.0 起，公开发布版本都是在 PocketEnv 里完成「编辑 → 测试 → 构建 → 打包 → 真机验证」的。
- **完整项目开发流程**：Android（Kotlin）、Vue 3（TypeScript）两类项目已跑通「新建 → 编辑 → 测试 → 构建 → 打包」的完整开发流程；SpringBoot 4（Java）、Wails 3（Go）等项目的验证陆续到来。

## 技术范式

- 技术栈高度现代化：OpenJDK 17、Gradle 9.9.3、AGP 9.5.3、Kotlin 2.4.21、Compose BOM 2026.09.00、Navigation 3、SplashScreen API
- 工程实践超高标准：依赖锁定/依赖地狱防护、签名 v2/v3、R8 minify、Robolectric、Jacoco、Spotless/ktlint、评测门禁（EVALS.md）
- 架构遵循官方规范：Activity(薄)、Composable(MutableState)、ViewModel(StateFlow)、viewModelScope、Repository、DataStore

## 功能特性

- 完整的 Ubuntu 24.04 环境运行在 Android 上
- 适配 Android 10（API 29） - Android 17 (37)
- 免 root 权限，免安装 Termux，无需 Virtual Machine、无需 Remote Server
- Ubuntu rootfs 外置按需下载，可自定义下载源
- 支持 Ubuntu 系统访问安卓文件系统
- 支持安卓文件管理器直接访问 Ubuntu 文件系统
- 内置 SSH 服务，方便局域网远程访问，锁屏/熄屏不中断
- 支持 I18N 国际化（默认中文），可切换中国大陆友好的软件源（APT、NPM、PyPI 等）
- 支持外观主题切换（暗夜 / 明亮 / 跟随系统），选择即时生效；LOGO图标、终端画布与代码编辑器默认配色随界面深浅调整
- 支持 Ubuntu 重置到基础系统、备份与恢复增量数据
- 支持多会话切换与终端额外按键（ESC/TAB/SHIFT/CTRL/ALT、⏎/⌫/⌦、/、-、方向键、HOME、END、SIGINT）
- 类 VS Code 的 Git 源码控制侧边栏：文件树标记新增 / 修改 / 删除 / 重命名状态，修改过的文件可查看差异，长按按状态暂存、取消暂存、放弃更改、重命名或删除，顶部填写提交信息只提交已暂存内容，可查看提交历史与单次提交完整补丁，支持按文件名或内容搜索，方便人工审查智能体写的代码
- 支持项目重命名、项目 Git 操作（clone/pull/commit/push/log）、HTTPS 凭据管理、提交署名与默认分支配置，以及按 Vue 3 / Android 模板新建项目
- 内置代码编辑器，支持语法高亮、自动补全、只读保护与常用编辑功能，可切换配色方案与语法方案，底部提供快捷符号栏
- 可一键安装 JS/TS、Python、Java/Kotlin、Go、PHP、Rust、C/C++ 等运行时，以及 Composer、Maven、Gradle、Android SDK 36/37、Android NDK、Playwright、Gitea 等开发工具
- 可一键安装 OpenCode、Claude Code、Codex、Gemini CLI、Antigravity CLI、Copilot CLI、Kilo Code、CodeBuddy Code、QwenCode 等编程智能体，以及 Open Code Review（AI 代码审查）
- 可安装 superpowers（含中文版）、brooks-lint、jscpd、impeccable 等工程化技能包
- 提供图像生成、三维建模、搜索引擎、浏览器自动化等 MCP 连接器（gen-image、sculta-3d、ai-search-mcp、playwright-mcp），可按所选智能体注册或移除
- 可一键安装 MySQL、PostgreSQL、Redis 等数据库，MySQL 与 PostgreSQL 支持配置默认账号

## 应用截图

> 随着版本迭代更新，截图可能变化，以最新版本的实际运行效果为准。

<table>
  <tr><td><img src="site/public/screens/1.jpg" alt="Ubuntu rootfs 下载页" /></td></tr>
  <tr><td><img src="site/public/screens/2.jpg" alt="项目管理页" /></td></tr>
  <tr><td><img src="site/public/screens/3.jpg" alt="智能体编程页" /></td></tr>
  <tr><td><img src="site/public/screens/4.jpg" alt="系统设置页" /></td></tr>
  <tr><td><img src="site/public/screens/5.jpg" alt="开发环境配置页" /></td></tr>
  <tr><td><img src="site/public/screens/6.jpg" alt="智能体管理页" /></td></tr>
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
3. 按向导切换 APT 软件源并安装常用命令、网络命令与 Git，随后可选安装 Node.js、Python 与一个编程智能体
4. 进入项目管理界面，使用编程智能体打开项目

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
- **ubuntu-box 基线代码**：原仓库声明沿用 DSHA 的 MIT 许可（见 `assets/licenses/DSHA-LICENSE.txt`）。
- **libproot.so / libprootloader.so / libprootloader32.so**：Termux 分支的 [proot](https://github.com/proot-me/proot)（`v5.1.107.105`），GPL-2.0（见 `assets/licenses/proot-COPYING.txt`），对外分发 APK 时需要按 GPL 提供[对应源码](https://github.com/termux/proot/archive/refs/tags/v5.1.107.105.zip)。
- **libtalloc.so**：来源同 DSHA，原仓库标注“LGPL family; exact binary revision unverified”，已核实为 LGPL-3.0。
- **libandroidshmem.so**：来源同 DSHA，原仓库标注“unknown origin/license for this original binary”，已核实为 BSD 3-Clause。
- **Termux terminal-view 及 libtermux.so**：来源同 DSHA，Apache 2.0（见 `assets/licenses/Termux-terminal-Apache-2.0.txt`），直接用的官方原版 v0.118.0，未做任何修改。
- **随包的其他第三方组件**：分别遵循其许可，不因 APK 顶层许可变成 MulanPSL-2.0 许可。

完整清单由 Gradle 任务 `generateLicenseReport` 自动枚举打包进 APK 的全部依赖（含传递依赖）与原生库生成，运行 `./gradlew generateLicenseReport` 后输出到仓库根目录的 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)，也可在应用内「设置 → 第三方开源许可」查看。

## 版权声明

Copyright © 2026 口袋环境（PocketEnv）, gzu-liyujiang (1032694760@qq.com), Licensed under [MulanPSL-2.0](LICENSE).
