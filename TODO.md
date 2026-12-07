# 待办

## 阶段一：全部 24 个 Java 主代码迁 Kotlin（自底向上，每步绿门）
- [x] util 层（11 个）：Shell / Io / SafAccess / Snackable / SnackbarMixin /
      AndroidCompat / CrashHandler / AppExit / Async / CommandStore / CommandExecutor
- [x] runtime 层（7 个）：Proot / UbuntuProcess / Rootfs / RootfsDownloader /
      SshManager / TemplateImport / TerminalService
- [x] ui 层：LicenseSection / OnboardingFlow / SshSection
- [x] provider：RootfsProvider
- [x] 入口：PocketEnvApp / CrashActivity
- [ ] 全量测试 + lint + spotless 绿门（进行中）

## 阶段二：完整 MAD 范式重构
- [ ] 三个胖 Activity 拆 ViewModel + StateFlow（薄 Activity + UDF）
- [ ] Repository 抽象数据源（mirror/tool/git/ssh/update 等）
- [ ] Async.run 替换为 viewModelScope 协程（structured concurrency）；
      迁移完成后废弃并移除 util/Async.kt
- [ ] SharedPreferences 替换为 Jetpack DataStore（Preferences 版）
      - 现有 5 处使用点：ProjectActivity 工作区 / SettingsActivity gen-image+MCP /
        SshManager / ConsentSection / SafAccess
      - 方案：dataStore 扩展 + Flow + edit{}，依赖 datastore-preferences
- [ ] 全量测试 + lint + spotless 绿门
