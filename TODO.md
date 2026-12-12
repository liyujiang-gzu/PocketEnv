# 待办

## 架构修复（brooks-audit 发现，用户已确认范围）

### 阶段 1：破除 util↔ui.compose 循环依赖（已完成，待提交）
- [x] 新建纯状态类型包 `dev.ubox.pocketenv.state`
- [x] 迁移 `data class Snack`（自 ui/compose/components/SnackbarCollector.kt）
- [x] 迁移 `sealed interface DialogState`（自 ui/compose/components/DialogState.kt）
- [x] 更新受影响文件 import（util/activity/ui.compose）
- [x] 验证：`./gradlew :app:testDebugUnitTest assembleDebug`（通过）

### 阶段 2：model 层还原（已完成，待提交）
- [x] MirrorOption/ToolSource 用 String key 方案消除 Android/R 依赖
- [x] 新建 ui/MirrorUi.kt 承载 label/dialogLabel/describe 渲染与 key→资源映射
- [x] Mirrors/ToolSource/SettingsController 数据声明改 string key
- [x] 更新调用点（SettingsViewModel/InstallScreen/MirrorOptionTest）
- [x] 确认其余 9 个 model 类已合规（纯逻辑/纯数据）不移动
- [x] 验证：`./gradlew :app:testDebugUnitTest assembleDebug`（通过）

### 阶段 3：宿主/服务回调接口化解耦（F1b，较大重构）
- [ ] TerminalService 不直接 import TerminalActivity（接口/回调注入）
- [ ] ui.compose.*Host 不直接引用 activity（导航回调/接口）
- [ ] 验证：`./gradlew :app:testDebugUnitTest assembleDebug`

### 阶段 4：活文档同步（F3）
- [ ] 修订 docs/HLD.md 分层清单与代码一致
