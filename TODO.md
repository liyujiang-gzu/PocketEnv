# 待办

## 状态管理对齐官方范式（事件分离 UDF，全部 4 feature）
- [ ] 建 worktree 分支 feat/state-udf
- [ ] keystone：DialogState 改纯数据 + 新增 DialogEvent + 渲染器 PocketDialog 收 onEvent
- [ ] Project：UiState→data class，VM 用 StateFlow+viewModelScope，弹窗事件路由，FeatureEvent
- [ ] Settings：同上
- [ ] Onboarding：同上
- [ ] Terminal：同上
- [ ] Compose 读取改 collectAsStateWithLifecycle + PocketDialog onEvent
- [ ] 更新 4 个 VM 测试 + 受影响 Compose 测试
- [ ] 全量 :app:testDebugUnitTest + spotlessCheck + lintDebug 全绿
- [ ] 合并回 main 并移除 worktree/分支
