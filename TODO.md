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

### 阶段 3：宿主/服务回调接口化解耦（已评估跳过）
- [x] 评估后确认：activity↔ui 多为渲染层→宿主的正常依赖，runtime→activity 为单 Activity 化临时态（外部阶段③），本轮不强行接口化

### 阶段 4：活文档同步（已完成，待提交）
- [x] 修订 docs/HLD.md 分层清单与代码一致
- [x] 新增 state 包、ui/MirrorUi、labelKey 机制说明；更新 model/ui/util 清单
