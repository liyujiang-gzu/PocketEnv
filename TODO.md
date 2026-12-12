# 待办

## 架构修复（brooks-audit 发现，用户已确认范围）

### 阶段 1：破除 util↔ui.compose 循环依赖（已完成，待提交）
- [x] 新建纯状态类型包 `dev.ubox.pocketenv.state`
- [x] 迁移 `data class Snack`（自 ui/compose/components/SnackbarCollector.kt）
- [x] 迁移 `sealed interface DialogState`（自 ui/compose/components/DialogState.kt）
- [x] 更新受影响文件 import（util/activity/ui.compose）
- [x] 验证：`./gradlew :app:testDebugUnitTest assembleDebug`（通过）

### 阶段 2：model 层还原（F2）
- [ ] MirrorOption/ToolSource 消除 Android 依赖（Context 注入）
- [ ] 含逻辑类（GitOps/Projects/Templates/Toolbox/Mirrors/SkillPacks/GenImageModels）按真实职责归类
- [ ] 验证：`./gradlew :app:testDebugUnitTest assembleDebug`

### 阶段 3：宿主/服务回调接口化解耦（F1b，较大重构）
- [ ] TerminalService 不直接 import TerminalActivity（接口/回调注入）
- [ ] ui.compose.*Host 不直接引用 activity（导航回调/接口）
- [ ] 验证：`./gradlew :app:testDebugUnitTest assembleDebug`

### 阶段 4：活文档同步（F3）
- [ ] 修订 docs/HLD.md 分层清单与代码一致
