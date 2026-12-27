# 口袋环境开发踩坑记录

> 在 aarch64（ARM64）离线工具链上构建、运行本项目，以及制作官网/宣传素材时踩到的坑，逐条记录现象、根因与解法，供后续排查参考。
> 环境：aarch64 proot Ubuntu + PocketEnv 离线工具链（OpenCode 2 + OpenJDK 17 + Gradle 9.9.3 + Android SDK 37 + AGP 9.5.3）。
> 只收「现象与根因严重错位、不点破难以定位」的坑，安装操作要点见附录。
>
> 按主题拆分为多篇，按需查阅：

| 主题 | 文件 | 一句话 |
|---|---|---|
| Release APK 静默丢资源 ★ 最坑 | [release-apk-missing-resources.md](release-apk-missing-resources.md) | ARM64 aapt2 资源优化 bug，`BUILD SUCCESSFUL` 却打出空壳 APK（2026-12 当前工具链未复现，资源优化已重新开启，见文内状态更新） |
| ARM64 上搭建 Android SDK | [arm64-android-sdk.md](arm64-android-sdk.md) | 官方 build-tools 只发 x86_64；37 的 platform 目录/package.xml 有坑，目录名两处硬编码需同步 |
| Playwright Chromium arm64 兼容 | [playwright-arm64-chromium.md](playwright-arm64-chromium.md) | 另一项目实测最新版跑不起来、老版本才行；Firefox 正常，升级后需重验 |
| 编辑器反引号崩溃 ★ 已修复 | [nemo-editor-tokenizer-crash.md](nemo-editor-tokenizer-crash.md) | 旧 nemo `KotlinTokenizer` 落单反引号取空串下标；已随 sora-editor 迁移由 Monarch 回归测试守护（历史坑） |
| sora-editor 集成与 LGPL 合规 | [sora-editor-integration.md](sora-editor-integration.md) | 能力边界（语言映射、配色、软换行）；LGPL-2.1 许可声明/源码可获取/可重链接；升级检查表；扩展语言/语法/主题的踩坑（缺口语法加载时序、`MonarchLanguage` 继承 `EmptyLanguage`、`EditorColorScheme` vs `MonarchColorScheme`） |
| 增量备份 tar 符号链接循环 ★ 运行时最坑 | [backup-tar-l2s-loop.md](backup-tar-l2s-loop.md) | proot `/.l2s` 私有目录是符号链接环重灾区 |
| proot 升级与运行时 ★ 升级最坑 | [proot-runtime.md](proot-runtime.md) | `proot` 与 `loader` 必须成对换；16KB 对齐看 ELF 自身 `p_align`；seccomp 静默降级拖慢一个量级；退出码变 `128+N` |
| Robolectric 测 DocumentsProvider ★ 测试最坑 | [robolectric-documents-provider.md](robolectric-documents-provider.md) | SAF 组件的 framework 隐式契约 |
| 生图中文文字幻觉 ★ 素材最坑 | [image-gen-cjk-text.md](image-gen-cjk-text.md) | 模型画字必出错字：文案用真实字体叠加、屏幕换真实截图、白底换强调色 |

附录（操作要点，非坑）：

- [appendix-a-arm64-sdk-install.md](appendix-a-arm64-sdk-install.md)：arm64 SDK 安装操作要点
- [appendix-b-verify-apk.md](appendix-b-verify-apk.md)：验证产物的常用命令
