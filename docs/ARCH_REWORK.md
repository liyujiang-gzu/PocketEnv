# 包组织重构设计（Feature 分包 + API 接口隔离）

> 目标：把现有「按技术层分包」（activity/data/model/provider/runtime/state/ui/util）重构为
> **外层按功能分 feature、层内按 MVVM 技术分包、跨 feature 用 api 接口隔离**，
> 为多模块化（Gradle module）演进做准备。符合 Google 官方 app 架构最佳实践。

## 一、目标包结构

```
dev.ubox.pocketenv
├── PocketEnvApp.kt              # 根包：Application 入口
├── system/                      # 应用宿主/导航/主题/崩溃（跨 feature 基础设施）
│   ├── ui/                      #   MainActivity, CrashActivity, AppNavigator, MainNavHost, AppHost,
│   │                            #   EdgeToEdge, theme/(Color|Theme|Type), ProjectRoute, SettingsRoute
│   ├── app/                     #   PocketEnvApp, CrashHandler
│   └── util/                    #   AppExit, AppRestart, ConsentSection(?) 等宿主级能力
├── shared/                      # 跨 feature 复用的纯逻辑/状态/工具/通用 UI（对应官方 core）
│   ├── model/                   #   GitOps, Toolbox, SkillPacks, Mirrors, MirrorOption, ToolSource,
│   │                            #   Projects, Templates, GenImageConfig, GenImageModels, UpdateMeta
│   ├── state/                   #   Snack, DialogState
│   ├── util/                    #   Shell, Prefs, Io, AndroidCompat, SnackbarMixin, SnackStream, Snackable
│   └── ui/                      #   MirrorUi(label), components/(PageScaffold, PocketDialog, CliLogView, ...), theme
├── api/                         # 跨 feature 接口契约（供各 feature 依赖，实现方注入）
│   ├── SshController            #   SSH 启停/状态/端口
│   ├── GitService               #   Git 操作（status/pull/push/commit/log/insideRepo）
│   ├── GuestScriptRunner        #   guest 脚本执行（runScript/runScriptStreaming）
│   ├── TerminalSessionControl   #   会话/SSH 控制（isSshRunning/exit/setOnExit）
│   ├── TerminalLauncher         #   打开终端页（含 EXTRA 常量）
│   └── NotificationOpenTarget   #   通知点击打开目标 Intent
├── project/                     # 项目台/模板/Git
│   ├── ui/（含 ViewModel/Controller + Compose 屏幕）repository/（数据源）
├── terminal/                    # 终端/SSH
│   ├── ui/（含 ViewModel/Controller + Compose 屏幕）repository/（数据源）
├── settings/                    # 设置/软件源/许可/关于
│   ├── ui/（含 ViewModel/Controller + Compose 屏幕）repository/（数据源）
├── onboarding/                  # 首次安装/同意
│   ├── ui/（含 ViewModel/Controller + Compose 屏幕）repository/（数据源）
└── runtime/                     # proot/容器/rootfs
    ├── container/               #   Rootfs, Proot, UbuntuProcess, RootfsDownloader, TemplateImport
    └── provider/                #   RootfsProvider, SafAccess
```

## 二、跨 feature 接口契约（api 包）

层间不直接依赖，通过以下接口隔离（实现方由 composition root 注入）。签名依据当前实现类（ProjectRepository/UbuntuProcess/TerminalService/AppNavigator）实际方法整理：

```kotlin
// api/SshController.kt —— 由 TerminalService 实现；settings、project 依赖
interface SshController {
    /** SSH 端口（当前 8022）。 */
    val sshPort: Int
    fun isSshRunning(): Boolean
    /** 在后台运行 sshd。 */
    @Throws(IOException::class)
    fun startSsh()
    /** 停止 sshd；返回端口是否已释放。 */
    fun stopSsh(): Boolean
    /** sshd.log 文件。 */
    fun sshLogFile(): File
}

// api/GitService.kt —— 由 ProjectRepository 实现；terminal、project 共用
interface GitService {
    /** 检测 git 是否安装。 */
    fun isInstalled(): Boolean
    /** git 变更文件清单（porcelain -z 原样输出）。 */
    fun status(dir: String): String
    /** 最近提交流水。 */
    fun log(dir: String): String
    fun pull(dir: String, onLine: Consumer<String>?): String
    fun push(dir: String, onLine: Consumer<String>?): String
    /** 只暂存勾选文件并提交。 */
    fun commit(dir: String, files: List<String>, message: String, onLine: Consumer<String>?): String
    /** 克隆仓库到工作区。 */
    fun clone(dir: String, url: String, onLine: Consumer<String>?): String
    /** git 全局配置读取脚本（供 settings 用）。 */
    fun readConfigScript(): String
    /** git 全局配置写入脚本（供 settings 用）。 */
    fun writeConfigScript(name: String, email: String, branch: String): String
}

// api/GuestScriptRunner.kt —— 由 UbuntuProcess 实现；各 Repository 依赖
interface GuestScriptRunner {
    @Throws(IOException::class, InterruptedException::class)
    fun runScript(context: Context, script: String, timeoutMs: Long): String
    /** 流式执行：每行输出回调 onLine。 */
    @Throws(IOException::class, InterruptedException::class)
    fun runScriptStreaming(context: Context, script: String, timeoutMs: Long, onLine: Consumer<String>): String
}

// api/TerminalSessionControl.kt —— 由 TerminalService 实现；project(重置环境)依赖
interface TerminalSessionControl {
    fun isSshRunning(): Boolean
    /** 结束全部会话/SSH，停止前台服务。 */
    fun exit()
    fun setOnExit(onExit: Runnable?)
}

// api/TerminalLauncher.kt —— 由 AppNavigator/MainActivity 实现；project、onboarding 依赖
interface TerminalLauncher {
    /** 打开终端页（可选执行命令/命名会话）。 */
    fun open(name: String?, command: String?)
}

// api/NotificationOpenTarget.kt —— 由 terminal feature 提供；TerminalService 依赖，消除 Service→Activity 反向
interface NotificationOpenTarget {
    fun openIntent(): Intent
}
```

## 三、依赖注入机制（composition root）

项目无 DI 框架，采用**手动装配**，以现有 `AppHost` 作为注入点（它已暴露 ViewModel 与服务绑定能力）：

- `AppHost`（由 `MainActivity` 实现）新增以下只读属性，暴露 api 接口实例：
  ```kotlin
  interface AppHost : LifecycleOwner, ViewModelStoreOwner {
      // ... 既有 activity/context/snacker/ViewModels/服务绑定
      val sshController: SshController            // 由 TerminalService（绑定后）提供
      val gitService: GitService                  // 由 ProjectRepository 提供
      val scriptRunner: GuestScriptRunner         // 由 UbuntuProcess 提供（对象即为单例）
      val terminalLauncher: TerminalLauncher      // 由 AppNavigator 实现
      val terminalSessionControl: TerminalSessionControl  // 由 TerminalService 提供
  }
  ```
- `MainActivity` 在 `onCreate` 装配各实现并注入；Controller/ViewModel 通过 `AppHost` 获取接口，不 import 具体实现类。
- ViewModel 无法直接拿 Activity 依赖时，改由 Controller 经 `AppHost` 取接口后传入，或 ViewModel 构造注入接口实例。
- `TerminalService` 依赖 `NotificationOpenTarget`：由 terminal feature 在绑定服务时注入（`service.notificationTarget = { Intent(this, TerminalActivity::class.java) }`），消除 Service→Activity 反向 import。
- **迁移期妥协**：强 Android 且接口化收益低的耦合（如 Activity 直接启服务）保留，以 `// TODO(arch)` 标注，后续多模块化时再拆。

## 四、跨 feature 依赖 → 接口映射

| 调用方 feature | 能力提供方 | 原直连 | 改为依赖 |
|---|---|---|---|
| settings | SSH | `TerminalService.isSshRunning/startSsh/...` | `SshController` |
| settings | Git 全局配置 | `GitOps.configRead/Write` + `UbuntuProcess` | `GitOps`(shared) + `GuestScriptRunner` |
| settings | 软件源 | `Mirrors/MirrorOption/MirrorUi` | `shared` 直接复用 |
| settings | 工具/技能 | `Toolbox/SkillPacks` | `shared` 直接复用 |
| terminal | Git 操作 | `ProjectRepository.gitPull/Push/...` | `GitService` |
| terminal | Git 判定 | `GitOps.isInsideGitRepo` + `Rootfs` | `GitOps`(shared) + `GitService` |
| project | SSH 状态/重置 | `TerminalService.instance()` | `TerminalSessionControl` |
| project | 打开终端 | `AppNavigator.navigateToTerminal` | `TerminalLauncher` |
| onboarding | 软件源 | `Mirrors/MirrorOption/MirrorUi` | `shared` 直接复用 |
| runtime(Service) | 通知点开 | `Intent(TerminalActivity)` | `NotificationOpenTarget` |

## 五、shared 层内容（跨 ≥2 feature 复用）

- **model**：GitOps(3 feat), Toolbox(settings/onboarding/project), Mirrors/MirrorOption(settings+onboarding), ToolSource, SkillPacks, Projects(project), Templates(project), GenImageConfig/GenImageModels/UpdateMeta(settings+Toolbox)
- **state**：Snack, DialogState（全 feature）
- **util**：Shell, Prefs(4 层), Io, AndroidCompat, SnackbarMixin, SnackStream, Snackable
- **ui**：MirrorUi(label), components/(PageScaffold, PocketDialog, CliLogView, SectionHeader, EmptyState, ItemCard, ContentCard, WebPageScreen, SnackbarCollector, SnackbarDurations, TestTags, AnsiText)

## 六、system 层内容（应用级横切）

- MainActivity, CrashActivity, PocketEnvApp, CrashHandler, AppHost, AppNavigator, MainNavHost, ProjectRoute, SettingsRoute, EdgeToEdge, AppExit, AppRestart, ConsentSection, theme/(Color|Theme|Type)

## 七、各 feature 内 MVVM 分包（精确文件映射）

每个 feature 内分 `ui`（Compose 屏幕 + **ViewModel/Controller**）与 `repository`（数据源）。**按 Google 官方范式，ViewModel 属于 UI 层**，故与屏幕同放 `ui` 包，不单设 `viewmodel` 包。**用户已确认 model 集中**：所有纯逻辑 `model`（GitOps/Toolbox/Projects/Templates/软件源等）统一留 `shared/model`，不在 feature 内下沉。

### project/
- ui/         ProjectHubScreen, ProjectUiState, ProjectController, ProjectViewModel
- repository/ ProjectRepository（同时实现 api.GitService）

### terminal/
- ui/         TerminalScreen, TerminalUiState, TerminalComposeHost, TerminalActivity(宿主), TerminalViewModel
- repository/ CommandStore, CommandExecutor

### settings/
- ui/         SettingsScreen, SettingsNavHost, SettingsUiState, SettingsController, SettingsViewModel, LicenseSection, SshSection, SshHost, license/*(LicenseSource/LicenseModels/ThirdPartyViewModel/ThirdPartyScreen/LicenseDetailScreen)
- repository/ SettingsRepository

### onboarding/
- ui/         InstallScreen, InstallUiState, OnboardingViewModel
- repository/ OnboardingRepository

### runtime/（容器 feature）
- container/ Rootfs, Proot, UbuntuProcess(实现 api.GuestScriptRunner), RootfsDownloader, TemplateImport
- provider/  RootfsProvider, SafAccess
- service/   TerminalService(实现 api.SshController + TerminalSessionControl), SshManager
  > 说明：TerminalService/SshManager 偏「终端运行时」，但被 settings(SSH)/project(重置) 经 api 接口引用。按职责可放 runtime/service；若更贴近 terminal，也可放 terminal/service。**建议放 runtime/service**：它们是进程/前台服务，与容器同属 runtime 基础设施，terminal UI 经接口使用。

### system/（应用宿主层）
- app/    PocketEnvApp(根包保留，或移 system.app)
- host/   MainActivity, CrashActivity, AppHost, CrashHandler, EdgeToEdge, AppExit, AppRestart, ConsentSection
- nav/    AppNavigator, MainNavHost, ProjectRoute, SettingsRoute
- ui/     theme/(Color|Theme|Type)

### shared/（跨 feature 复用）
- model/     GitOps, Toolbox, SkillPacks, Mirrors, MirrorOption, ToolSource, Projects, Templates, GenImageConfig, GenImageModels, UpdateMeta
- state/     Snack, DialogState
- util/      Shell, Prefs, Io, AndroidCompat, SnackbarMixin, SnackStream, Snackable
- ui/        MirrorUi(label), components/(PageScaffold, PocketDialog, CliLogView, SectionHeader, EmptyState, ItemCard, WebPageScreen, SnackbarCollector, SnackbarDurations, TestTags, AnsiText)

## 八、实施顺序（worktree 分阶段）

1. **阶段 0**：建 api 接口契约（SshController/GitService/GuestScriptRunner/TerminalSessionControl/TerminalLauncher/NotificationOpenTarget）
2. **阶段 1**：shared 层（model/state/util/ui 迁移 + 全量 import 更新）→ 编译验证
3. **阶段 2**：project/terminal/settings/onboarding 各 feature（ui/viewmodel/repository/model 迁移 + 依赖改走 api）→ 编译验证
4. **阶段 3**：runtime（container/provider）与 system 层归位 → 编译验证
5. **阶段 4**：全量单测 + assembleDebug；更新 HLD.md

## 九、风险与决策点

**已确认决策：**
- TerminalService/SshManager 放 `runtime/service`。
- 迁移策略：**先做纯目录迁移**（feature/ui/viewmodel/repository + shared + system，保证编译通过），**后逐步引入 api 接口与注入**。
- strings.xml 暂不拆，多模块化时再拆。

**其余风险：**
- **注入机制**：api 接口实现方需 composition root 注入。以 `AppHost` 为注入点，`MainActivity` 装配。迁移期强 Android 耦合保留并以 `// TODO(arch)` 标注。
- **scope 资源归属**：软件源/tools 的 labelKey 资源仍在 R，shared 层 UI 渲染经 Context 取资源，可行。
- **强 Android 接口**：Service/Activity 的耦合（TerminalService 依赖 TerminalActivity 通知）用 NotificationOpenTarget 收敛为单点。
