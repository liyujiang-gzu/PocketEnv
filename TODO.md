# 待办

## 全量单 Activity 化（feat/single-activity，阶段①②）

- [x] 建顶层宿主 MainActivity（ComponentActivity + Navigation 3），作为唯一 launch 入口
- [x] 阶段①：Settings 迁为导航目的地（SettingsController，去 setResult 协议）
- [x] 阶段②：Project 迁为根目的地（ProjectController，splash/同意/返回=退出保留在根）
- [x] 移除 ProjectActivity/SettingsActivity（TerminalActivity 暂留，阶段③另行评估）
- [x] 保留 CrashActivity（独立 :crash 进程）
- [x] 改 AndroidManifest.xml：MainActivity 为唯一 launch 入口 + CrashActivity + TerminalActivity
- [x] 修订 docs/HLD.md（单 Activity 架构）
- [x] 更新受影响的单测（ConsentFlow/ProjectRestart/SettingsNotification/SettingsRestore/AppRestart）
- [x] 全量验证 :app:testDebugUnitTest + assembleDebug（通过）
- [x] 合并 main 后移除 worktree 与分支

## 暂缓（阶段③，另行评估）

- [ ] Terminal 迁为导航目的地（termux-view attach/detach 生命周期，需真机验证）
