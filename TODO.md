# 待办

- [ ] 终端侧边栏抽屉 MD3 优化 + 全局 M3 主题迁移（方案 B）。方案文档：`docs/superpowers/specs/2026-12-01-terminal-drawer-md3-design.md`。已确认：保留 Ubuntu 橙品牌主色 + 启用动态色 + 全局迁移（补全验证范围）+ 动态色脱节单独统一（记录为已知限制）。实现完成，待真机回归 + 合入。
- [ ] 程序化 UI 动态色统一：将 `ProjectActivity`/`SettingsActivity`/`LicenseDetailActivity`/`ThirdPartyActivity`/`SshSection`/`UiViews`/`TerminalActivity` 中 `Theme.*` 硬编码常量改为从 `MaterialTheme` 属性取色，使 Android 12+ 动态色全局生效。独立任务，不在本 PR 内。
