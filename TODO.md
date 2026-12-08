# 待办

## SSH 密码设置后列表未同步（已完成，worktree：fix-ssh-pw，待并入）
- [x] savePassword 在 chpasswd 成功后直接同步 state.sshHasPassword=true，避免依赖异步状态脚本回读
- [x] spotless + lint + 相关单测绿门

## 设置页系统通知栏权限点击没反应（已完成，worktree：fix-notif-perm，待并入）
- [x] 根因：onNotification 单向——只在未授权时请求，已授权时无操作 → 点击没反应
- [x] 写回归测试：未授权点击请求 POST_NOTIFICATIONS；已授权点击跳系统通知设置页
- [x] 修复 onNotification：未授权→请求；已授权→跳系统通知设置页（与电池/存储一致）
- [x] 验证：单测 + spotless/lint 绿门

## debug 构建专属图标：通知栏 / SAF / 闪屏（已完成，worktree：debug-icons，待并入）
- [x] src/debug/res 覆盖三图，统一叠青色 D 角标，与 debug 桌面图标一致
      - ic_notification.xml（通知栏）
      - ic_launcher.xml（SAF 文档/根图标，RootfsProvider）
      - splash_logo.xml（闪屏）
- [x] 验证：debug 资源覆盖生效（同 res 名覆盖）、release 不受影响
- [x] spotless/lint 绿门

## 零星系统版本判断收入 AndroidCompat（已完成，worktree：refactor-notif-perm，待并入）
- [x] 存储权限：supportsManagedExternalStorage 接入 SettingsActivity / OnboardingFlow（@SuppressLint）
- [x] Wi-Fi 低延迟模式：SshManager 新增 supportsLowLatencyWifi
- [x] 前台服务类型：TerminalService 接入 supportsForegroundServiceType / supportsSpecialForegroundService
- [x] 动态取色：Theme 新增 supportsDynamicColor
- [x] 进程名/长版本号：CrashHandler 新增 supportsGetProcessName / supportsLongVersionCode
- [x] 单测 + spotless + lint 绿门

## 通知权限适配抽取复用（已完成，worktree：refactor-notif-perm，待并入）
- [x] AndroidCompat 新增 notificationPermissionGranted / requestNotificationPermission 复用（底层复用 AndroidX）
- [x] SettingsActivity / OnboardingFlow / TerminalActivity 三处改走复用
- [x] 单测 + spotless + lint 绿门

## 设置页权限开关状态实时同步修复（已完成，worktree：fix-settings-permissions，待并入）
- [x] 通知权限：补 onRequestPermissionsResult，弹窗返回后刷新开关真实状态
- [x] 电池优化/所有文件访问：跳系统页的 startActivity 加 try/catch + 错误提示
- [x] 验证通过（spotlessCheck + 设置单测 + lintDebug）

## 阶段二：完整 MAD 范式重构（进行中）
- [x] util/Async 移除，Proot/SshManager 改守护线程
- [ ] 三个胖 Activity 拆 ViewModel + StateFlow（薄 Activity + UDF）
- [ ] Repository 抽象数据源（mirror/tool/git/ssh/update 等）
- [x] SharedPreferences 替换为 Jetpack DataStore（Preferences 版）
      - 5 处使用点全部迁移：ProjectActivity 工作区 / SettingsActivity gen-image+MCP /
        SshManager / ConsentSection / SafAccess，统一经 Prefs 中枢 suspend 读写
- [ ] 补回 Java→Kotlin 迁移删除的测试（已恢复 23 个测试文件，含 ViewModel
      同步状态；剩余为旧 Activity/Compose 交互，多已由新 ui/compose 结构测试覆盖）
- [ ] 全量测试 + lint + spotless 绿门

## brooks-health T1：高变更负担 Activity 业务逻辑补聚焦单测（已完成，worktree：fix-test-coverage，待并入）
- [x] 分析可测性：Git commit/log 校验逻辑最聚焦、可安全测试（不触发真实进程）
- [x] 写聚焦单测 ProjectGitCommitTest：空选择→need_file、空信息→need_message、空日志→暂无提交
- [x] 变异检验：移除空选择校验→测试 FAIL，确认测试有效
- [x] 验证：全量 app 单测 + spotless 绿门（生产代码零改动）
