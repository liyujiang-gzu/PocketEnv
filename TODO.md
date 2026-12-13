# 待办

当前无未完成项。

## 已完成：包组织重构（Feature 分包 + API 接口隔离）

设计蓝图见 `docs/ARCH_REWORK.md`。决策：model 集中 shared；ViewModel 归 ui 包（Google 范式）；
TerminalService/SshManager 放 runtime/service；strings.xml 暂不拆。

- 阶段 0：梳理跨 feature 依赖接口点，设计 api 接口契约（SshController/GitService/GuestScriptRunner/TerminalSessionControl/TerminalLauncher）
- 阶段 1：纯目录迁移（shared/system/各 feature 包 + 测试目录），全量单测 + assembleDebug 通过
- 阶段 2：引入 api 接口与注入，消费方改依赖接口，单测 + assembleDebug 通过
- 阶段 3：同步 HLD 文档、合并 main、清理 worktree
