# 概要设计文档（High-Level Design Document）

> PocketEnv 的概要设计：分层、模块职责、关键设计决策与不变式。
> 命令与技术栈见 `docs/RID.md`；流程协作见 `AGENTS.md`；典型坑见 `docs/pitfalls/`。

---

## 一、架构总览

PocketEnv 是单模块 Android 应用，在 arm64 设备上通过 **proot** 运行完整 Ubuntu 24.04 容器。宿主 App 只负责「组装 proot 命令行 + 管理会话生命周期 + 暴露文件给 SAF」，真正的 Linux 环境是解压到应用内部存储的 rootfs。

```
┌───────────────────────────── UI 层 ─────────────────────────────┐
│ Java Activity：MainActivity（单 Activity 导航宿主，Navigation 3）   │
│（承载生命周期能力；Project / Settings / Terminal 均为目的地）      │
│ Kotlin Compose：Screen + UiState + 回调接口（纯渲染）             │
│ ui/SshSection（SSH 操作逻辑，状态推入 Compose）                    │
└───────────────┬─────────────────────────────────┬───────────────┘
                │ 绑定/启动                          │ 读写
┌───────────────▼──────────── runtime 层 ─────────▼───────────────┐
│ TerminalService(前台服务/会话容器)                                │
│   ├─ TerminalSession 列表（termux terminal-view）                 │
│   └─ SshManager(sshd 生命周期)                                    │
│ UbuntuProcess(guest 命令统一入口) → Proot(argv/env 组装)           │
│ Rootfs(目录布局/解压/启动前修正)                                   │
└───────────────┬─────────────────────────────────┬───────────────┘
                │                                  │
┌───────────────▼───── provider 层 ────────────────▼─── model 层 ──┐
│ RootfsProvider(SAF DocumentsProvider)      Toolbox(工具安装声明)   │
│                                            MirrorOption(软件源)   │
└──────────────────────────────────────────────────────────────────┘
                        底层：解压到 filesDir/ubox 的 Ubuntu rootfs
```

---

## 二、分层与模块职责

包组织对齐 Google 推荐应用架构（package-by-feature + 层内技术分包）：**外层按功能分 feature、层内按 MVVM/单向数据流技术分包、层间通过 `api` 接口隔离**（为多模块化准备；与官方范式/行业惯例的偏差见第七节）。

```
cn.qqtheme.pocketenv
├── PocketEnvApp.kt        # Application 入口（根包保留）
├── api/                   # 跨 feature 接口契约：SshApi/GitApi/GuestScriptApi/
│                          #   TerminalSessionApi/TerminalLauncherApi/InstallFlowApi
├── shared/                # 跨 feature 复用的纯逻辑与外设（对应官方 core）
│   ├── git/               #   GitCoordinator/GitDialogs（项目台与终端共用 Git 管理流程与弹窗构造）
│   ├── model/             #   Shell/GitOps{Status,Diff,Credentials,Tree}/GitModels/Toolbox(+Command/Mcp/Status/Db)/Mirrors/MirrorOption/ToolSource/SkillPacks/Projects/Templates/GenImage*/UpdateMeta
│   ├── state/             #   DialogState/DialogEvent/InstallUiState/InstallPhase/InstallCallbacks（共享状态与事件类型）
│   ├── util/              #   Prefs/Io/AndroidCompat/ToGuestPath
│   └── ui/                #   非组件辅助：MirrorUi/ToolboxUi/AnsiText/TerminalSupport/TestTags；
│                          #   components/（Compose 组件）+ snackbar/（全局瞬时反馈）+ theme/（Material3 主题）
├── project/  ui/ model/ repository/ store/  # 项目台/模板/Git；model 放派活任务模型，store 为 Room 持久化
├── terminal/ ui/                  # 终端/SSH（ui 含 TerminalController/ViewModel/TerminalSessionRouter）
├── settings/ ui/ repository/      # 设置/软件源/许可/关于（ui 含 Controller/ViewModel/SshSection/license）
├── onboarding/ ui/ repository/    # 首次安装/同意（ViewModel 实现 api.InstallFlowApi）
├── crash/      CrashLog.kt        # 崩溃日志文件位置与读取（ui/handler 共用，无反向依赖）
│   └── ui/ handler/               #   崩溃捕获与展示（ui 含 CrashActivity 等；handler 为 CrashHandler，独立 :crash 进程）
├── runtime/                       # 容器与进程
│   ├── container/         #   Rootfs/Proot/UbuntuProcess(实现 api.GuestScriptApi)/RootfsDownloader/TemplateImport
│   ├── provider/          #   RootfsProvider（SAF 暴露）/SafAccess
│   └── service/           #   TerminalService(实现 api.SshApi+TerminalSessionApi)/SshManager
└── system/                        # 应用宿主/导航
    ├── host/              #   MainActivity/AppHost/EdgeToEdge/AppExit/AppRestart/ConsentSection
    └── nav/               #   AppNavigator(实现 api.TerminalLauncherApi)/MainNavHost/ProjectRoute
```

- **层间隔离**：settings 经 `SshApi`、terminal 经 `GitApi` 访问能力，不直接依赖对方的 repository/service 具体类；项目台经 `InstallFlowApi` 使用 first-run 安装向导能力，不直接依赖 onboarding 的 ViewModel。`UbuntuProcess` 以 `GuestScriptApi` 供各 repository 使用。跨 feature 能力经 `api` 接口解耦；项目台与终端的会话标签/路径拼接/Git 管理流程下沉到 `shared`（`TerminalSupport`/`ToGuestPath`/`GitCoordinator`）。终端服务的启动、绑定、解绑与 `LocalBinder` 解包只在宿主（`AppHost`/`MainActivity`）发生，`TerminalController` 经 `host.startTerminalService()`/`terminalServiceConnection` 只消费 `TerminalSessionApi`；退出/重启经 `AppHost.terminalSessionApi` 取得接口。
- **model 集中** `shared/model`：纯数据 + 纯函数、无 Android 依赖，被多 feature 复用；单个 feature 专属的纯模型放在 feature 的 `model` 包（如 `project/model/DispatchTask`），避免持久化或 UI 包反向承载领域模型；软件源/下载源标签用 `labelKey: String`，由 `shared/ui/MirrorUi` 映射到资源。
- **state 集中** `shared/state`：`DialogState`/`DialogEvent` 与首次安装的 `InstallUiState`/`InstallPhase`/`InstallCallbacks`，供各 feature 共享，避免底层反向依赖 UI。
- **ui 分层**：`shared/ui` 根只放非 Compose 的 UI 辅助（资源映射 `MirrorUi`、ANSI 着色 `AnsiText`、会话标签 `TerminalSupport`、测试标识 `TestTags`）；`components/` 只放 Compose 组件，`snackbar/` 只放全局瞬时反馈（`SnackbarManager` 投递端 + `SnackbarOverlay` 展示端 + 消息/配色模型），`theme/` 只放主题。
- **ViewModel 归 UI 层**（Google 范式）：各 feature 的 `*Screen`/`*UiState`/`*ViewModel`/`*Controller` 同放 `ui` 包。Terminal 已迁为导航目的地，由 `TerminalController` 持有 `TerminalView` 并在进程内复用；连接后的会话路由决策（新建/指定下标/命令复用或新建/恢复）由纯状态机 `TerminalSessionRouter` 承担，Controller 仅做视图与宿主胶水。设置页体量最大：`SettingsViewModel` 只保留状态、弹窗基础设施与连接器执行，业务按域拆到同包扩展函数文件 `SettingsViewModel{Mirror,Tool,Ssh,Genimage,Backup,Update,Status}.kt`。项目台同理：`ProjectViewModel` 只保留状态、弹窗基础设施与编排入口，业务按域拆到 `ProjectViewModel{Git,Templates,Install}.kt`，Git 管理流程与终端页共用 `shared/git/GitCoordinator`。
- **导航单向依赖宿主**：`system/nav` 不反向引用 `system/host`；业务层重启应用经 `AppHost.restartTarget` 取目标 Activity，不直接依赖 `MainActivity`。
- **瞬时反馈全局统一用 Snackbar，禁用 Toast**：`MainActivity` 在应用根节点挂一次 `SnackbarOverlay`，用模态 Dialog（`FLAG_DIM_BEHIND` 遮罩，遮罩期间下层不可交互，点遮罩或返回键收起）承载 `SnackbarHost`。投递端是进程单例 `SnackbarManager`（`shared/ui/snackbar`）：任意层直接投递，无需向宿主注入实例，故不存在「忘接线导致提示静默消失」；展示端独占消费，不随页面切换丢失。消息带语义类型（INFO/SUCCESS/WARNING/ERROR）与三档停留时长（短 4s/中 7s/长 10s，按类型给默认值），配色与图标按类型区分；高优先级消息（如终端中断键的二次确认）立即打断当前提示，同一条消息正在展示时不重复入队、收起后可再次提示。没有展示端时投递的提示在展示端销毁时丢弃，不会在之后某个时刻回放。内嵌网页浏览 `WebPageScreen`：内置资产页不显示地址栏，http(s) 页显示地址栏与右上角菜单，复制反馈走全局 Snackbar。
- **设置页导航**用 Navigation 3：`SettingsNavHost` 显式注册 `@Serializable` 路由 key，回退栈由 `rememberNavBackStack` 持久化；许可详情路由只带组件名，正文由 `LicenseSection` 从 assets 按需读取。设置路由的 tab 可空：为空表示沿用上次分区，返回设置页不重置 tab 与滚动位置，只有显式入口（Git 未安装引导、通知深链）才指定分区。

---

## 三、关键设计决策

1. **rootfs 存应用内部存储，经 SAF 暴露，而非放共享存储**。
   共享存储的 FUSE 不支持符号链接和执行权限，proot 无法在共享存储上运行。故容器文件保存在应用私有目录，另开 `RootfsProvider` 供文件管理器按需浏览。

2. **容器运行时用 proot，非 root、非内核级虚拟化**。
   以普通 App 权限获得「假 root」的 Ubuntu 体验，免刷机、免 Termux。代价是 ptrace 带来的性能开销与运行时产物（见 `docs/pitfalls/`）。

3. **SAF 暴露面最小化且只读**。
   文件管理器改写容器系统文件会破坏 apt/dpkg 状态，故只放开用户目录 `/root` 可写。

4. **所有 guest 执行收敛到统一入口**。
   终端会话、一次性命令、后台 sshd 三条路径共用同一套「组装容器命令行 + 注入环境」逻辑，避免各自手写导致环境不一致。

5. **模型层保持无 Android 依赖**。
   工具安装声明、软件源选项等是纯数据 + 纯函数，UI 只消费其产出的命令，便于单元测试与复用。软件源/下载源的标签不直接引用资源 id，而用 `labelKey: String`，由 UI 层 `shared/ui/MirrorUi` 映射到 string 资源，使 model 不依赖 Android 资源类。

6. **guest 脚本随版本刷新，rootfs 数据不重置**。
   随 APK 更新的辅助脚本在每次会话启动前刷新；用户环境与数据保持不动，兼顾「可升级」与「不丢数据」。

7. **UI 单向数据流：Controller 面向 AppHost 管行为，Compose 管渲染**。
   `MainActivity` 实现 `AppHost` 承载生命周期能力；`ProjectController`/`SettingsController`/`TerminalController` 面向 `AppHost` 写业务。Compose 只读取状态、把点击回传 Controller。系统服务、权限、终端会话等 Android 强耦合逻辑不进入 Compose，便于 Robolectric 单测与行为回归。

---

## 四、关键流程

### 4.1 首次安装
```
打开应用 → 展示下载源选择弹窗（内置镜像 / 自定义地址）→ 下载 Ubuntu rootfs 并做 SHA256 校验
       → 解压到应用私有目录 → 初始化基础配置 → 标记安装完成
```
rootfs 外置，APK 不内置任何 rootfs：由 `RootfsDownloader` 从 7 个内置源（齐鲁工业大学、南京大学、南阳理工学院、清华大学、华为云、阿里云、官方，官方源最后兜底）逐个尝试；用户也可填自定义绝对地址，SHA-256 为可选字段，填写时校验，留空才跳过完整性校验并在首次安装页提示风险。
解压先在独立的暂存目录完成，全部成功后再启用，中途失败不会留下半套环境。

### 4.2 启动终端会话
```
终端界面 → 绑定前台服务 → 准备容器环境（刷新脚本、组装启动命令）→ 创建会话 → 更新前台通知
```

### 4.3 执行一次性命令（设置页安装工具/切换软件源）
```
设置页发起 → 组装容器命令 → 非交互执行并合并输出 → 结果回传 UI
```

### 4.4 SSH
```
设置页开启 SSH → 后台启动 sshd（独立于终端会话）→ 输出写日志 → 持有唤醒/WiFi 锁保活
```

---

## 五、不变式与约束

架构层面必须维持的约束（构建配置级细节见 `docs/RID.md` 第九节）：

- **ABI 仅 arm64-v8a**：只面向 arm64 Android 设备，不维护多架构。
- **proot 原生库必须解压到 `nativeLibraryDir` 才能执行**（W^X 约束）：这决定了打包方式与 rootfs 必须落在应用私有存储。
- **容器与宿主的边界只在 proot 一处**：所有进入 guest 的执行（终端会话、一次性命令、sshd）都必须经过 `Proot` 组装，禁止绕过它直接 spawn。
- **SAF 暴露面最小化**：对外只暴露 rootfs，且除 `/root` 外只读，防止文件管理器破坏容器内部一致性。
- **guest 环境与宿主隔离**：guest 环境变量由 `env -i` 重建，不继承宿主 App 进程环境。
- **rootfs 一旦安装即归用户管理**：宿主只在首次安装时做初始化配置，之后不再改动用户数据；仅 guest 脚本随版本刷新。

---

## 六、演进方向 / 已知取舍

- **单模块**：当前所有代码在 `:app`，规模尚小。若 runtime 层继续膨胀，可考虑拆分 `:runtime` 为独立 module，但现阶段 YAGNI。
- **proot 性能**：ptrace 带来开销，I/O 密集任务（如 `find /`、大 tar 打包）明显；已在 `ubox-backup` 等脚本中通过精确排除目录缓解。升级与运行时踩坑见 `docs/pitfalls/proot-runtime.md`。
- **Android 版本适配**：前台服务类型 `specialUse` 等受版本与厂商策略影响，需真机持续验证。存储采用分区存储：不申请 `MANAGE_EXTERNAL_STORAGE`，guest `/sdcard` 指向应用专属目录，公共 `Download/backups` 经 MediaStore 导出，作为固定的宿主备份目录（用于备份与导入/导出）；Vite 发布 dist 打包后直接导出到公共 `Download` 根目录。

## 七、与 Google 官方范式 / 行业惯例的对照（2026-12-13 审计备忘）

> 本节如实记录「符合项」与「刻意偏差 / 已知差距」，供后续对齐与维护参考；命令与技术栈详见 `docs/RID.md`。

**达标或领先**
- 单 Activity + Compose 渲染 + 业务下沉（Controller/ViewModel），UI 层只做渲染、逻辑下沉，符合 Google 分层推荐。
- 现代 Gradle：Kotlin DSL + Version Catalog + 依赖锁定（STRICT）+ 配置缓存 + 并行/构建缓存。
- 质量护栏：lint `warningsAsErrors`、`NewApi/InlinedApi` 提为 error；Spotless/ktlint 官方风格；JaCoCo 覆盖率；16KB 页对齐、签名 v2/v3。
- 测试体量：JUnit4 + Robolectric + Mockito，包名与被测对齐（Google Android 测试惯例）。
- 生命周期：预测性返回、SplashScreen、edge-to-edge、Material 3。

**偏差与差距（按严重度）**
- 🟡 **国际化仍在推进**：`Toolbox` 的工具/分区文案已抽到 `strings_tools.xml`（中英各 67 条，model 只存 key、由 `shared/ui/ToolboxUi` 解析）；仍硬编码中文的有 `SettingsScreen`、`Projects` 标签、`RootfsProvider` 等；`supportsRtl=false`，lint 关闭 `ContentDescription`/`MissingTranslation`。与 `PRODUCT.md`「英文文案需完整对应」冲突，是最大缺口。
- 🟡 **状态管理为迁移中期**：`ProjectViewModel` 仍以 `mutableStateOf` 可变字段 + `Handler(Looper)` 回调为主，StateFlow/UDF 仅在许可列表试点（见 RID「状态管理」行）。
- 🟡 **无 DI 框架**：未用 Hilt/Koin，靠 `AppHost`/`MainActivity` 手动装配；`AppHost` 暴露 `Activity/Context`，测试注入偏手工。单模块规模下可接受，规模化前建议引入。
- 🟡 **工具链略超官方矩阵**：AGP 9.5.3 超出 KGP 2.4.21 官方上限 9.3.1；`r8.optimizedResourceShrinking` 已废弃（RID 已标注为「可用但略超」）。
- 🟢 无 instrumented 测试与 Baseline Profiles（Google 启动/性能建议）；顶层导航与部分布尔状态切换（`hubVisible`）并存；`java.util.function.Consumer/Runnable` 等 Java 味 API 残留；`runBlocking` 于 `Application.onCreate`（已注释为毫秒级可接受）；OSS 缺 `CONTRIBUTING/SECURITY/CHANGELOG` 与依赖更新自动化。
