# 待办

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

## 阶段三：首启隐私/用户协议弹窗交互优化（已完成，worktree：consent-md，待并入）
- [x] 引入 richtext（commonmark + ui-material3），Markdown 渲染全文
- [x] 新增 MarkdownDocScreen（全屏，M3 RichText 渲染）
- [x] 改造 ConsentDialog：文档不内嵌、列表外链、勾选在前、点击看详情
- [x] 设置页 DocRoute 同步用 MarkdownDocScreen
- [x] 更新测试 + spotless + lint 绿门
- [x] 生成许可清单（新增依赖 Apache-2.0/BSD-2/MIT）并验证一致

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
