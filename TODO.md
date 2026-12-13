# 待办

## 包组织重构（Feature 分包 + API 接口隔离，用户已确认，为多模块化准备）

设计蓝图见 `docs/ARCH_REWORK.md`。决策：model 集中 shared；ViewModel 归 ui 包（Google 范式）；
TerminalService/SshManager 放 runtime/service；strings.xml 暂不拆。

### 阶段 0：梳理跨 feature 依赖接口点（已完成）
- [x] 梳理 settings→terminal(SSH)、onboarding→settings(软件源)、terminal→project(Git) 等跨 feature 调用
- [x] 设计 api 包接口契约（SshController/GitService/GuestScriptRunner/TerminalSessionControl/TerminalLauncher/NotificationOpenTarget）

### 阶段 1：纯目录迁移（已完成，待提交）
- [x] 建 shared/model、shared/state、shared/util、shared/ui 归位
- [x] 建 project/terminal/settings/onboarding 的 ui+repository
- [x] 建 runtime/container+provider+service、system/host+nav+ui
- [x] 迁移全部 86 个生产文件与新目录结构、更新 package 与 import、更新 AndroidManifest
- [x] 同步迁移测试目录（model/util/ui.compose.* → 新包）
- [x] 错误：全量单测 + assembleDebug 通过

### 阶段 2：引入 api 接口与注入（已完成，待提交）
- [x] 定义 api 包 5 个接口（SshController/GitService/GuestScriptRunner/TerminalSessionControl/TerminalLauncher）
- [x] 实现类实现接口：ProjectRepository→GitService、UbuntuProcess(companion)→GuestScriptRunner、TerminalService→SshController+TerminalSessionControl、AppNavigator→TerminalLauncher
- [x] 消费方改依赖接口：TerminalViewModel 用 GitService、SshSection/SettingsViewModel/SettingsScreen 用 SshController
- [x] 验证：单测 + assembleDebug 通过（修正 NotificationOpenTarget 收益低已略，强耦合保留）

### 阶段 3：收尾（待办）
- [x] 更新 HLD 文档（分层改为 feature 结构）
- [ ] 合并 main，清理 worktree

---

## 架构修复（brooks-audit 发现，已完成并合入 main）
