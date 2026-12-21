# 待办

## 修复 brooks-review 发现（2026-12-21）

- [ ] WebView 生命周期与主题参数解耦，主题切换只切 `data-theme`（修白屏）
- [ ] 缓存策略统一在 `onPageStarted` 按 URL 设置（修返回/前进后缓存不恢复）
- [ ] 官网域名/地址集中到 `OfficialSite` 常量
- [ ] 抽 `cacheModeFor` / `themeScript` 纯函数并补单测
- [ ] 编辑器偏好回落默认配色随界面深浅
- [ ] 同步 DESIGN.md 与测试
