# 分区存储迁移与重置流程优化（设计）

> 状态：已批准（2026-12-24）
> 日期：2026-12-24
> 关联：`docs/HLD.md`、`PRODUCT.md`、`EVALS.md`
> 实现计划：`superpowers/plans/2026-12-24-scoped-storage-and-reset.md`

## 一、意图与原因

设置页「重置环境」目前只做两步确认，确认后直接删除 rootfs 并重启，**不检查备份是否存在**。用户很容易在没有增量备份、也没有 rootfs 归档的情况下重置，导致环境无法恢复；同时重置后回到首次安装向导，只能重新联网下载 rootfs。

同时，应用当前依赖 `MANAGE_EXTERNAL_STORAGE`（全文件访问）让 proot 里的 guest 直接读写 `/sdcard`。这既需要跳系统页授权，也不符合分区存储的方向。本次一并迁移：

- `minSdk` 26 → 29（Android 10+，覆盖约 92.5% 活跃设备）；
- 移除 `MANAGE_EXTERNAL_STORAGE`，不跳全文件访问设置页；
- guest 只访问应用专属目录，公共 `Download/backups` 通过 **MediaStore 导出 + SAF 目录授权** 访问。

## 二、目标

1. 重置前：
   - 检查 `/sdcard/Download/backups/ubuntu-delta-*.tar.gz`（增量备份）；不存在则提示风险，用户可选「忽略备份继续」或取消。
   - 检查 `/sdcard/Download/backups/rootfs.tar.gz`；不存在则提示并允许直接下载（复用首次安装向导的下载器）。
   - 两者齐全后走现有两步确认，再执行重置。
2. 重置后重启进入安装向导，选源页在本地 `rootfs.tar.gz` 存在时**默认选中**「本地归档」，不再联网。
3. 首次安装向导下载 rootfs 后，把归档保存到应用可写目录，并**导出**到公共 `Download/backups/rootfs.tar.gz`。
4. 备份/恢复：
   - guest 的 `ubox-backup` 仍生成 `.tar.gz`（不改格式），写入应用可写目录；
   - 备份结束后 App 自动导出到公共 `Download/backups`（MediaStore；有 SAF 目录授权时优先 DocumentFile）；
   - 恢复从 SAF 目录列表或 `ACTION_OPEN_DOCUMENT` 单文件选择，复制回应用可写目录后执行 `ubox-restore`。
5. 构建产物、项目导出：guest 仍写 `/sdcard/Download`，实际落在应用可写目录；会话结束由 App 导出到公共 `Download`。
6. 公共存储中的项目/文件通过 SAF 导入到应用可写目录（保留「打开外部项目」能力的替代路径）。

## 三、非目标

- 不改 rootfs 解压、proot 启动、终端、SSH、Git 的核心逻辑。
- **不把备份格式改成 ZIP**。用户提供的通用方案里「ZIP + 元数据 + 数据库快照 + 偏好导出」与本仓库现状不符：本项目备份是 guest 内 root 级 tar.gz（`ubox-backup`/`ubox-restore`），没有数据库，偏好走 DataStore。改格式会破坏已有备份的兼容性。
- 不做公共存储与应用目录的实时双向同步；导入/导出都是显式动作。
- 不申请 `MANAGE_EXTERNAL_STORAGE`、不申请 `READ/WRITE_EXTERNAL_STORAGE`。
- 不处理 Android 9 及以下（随 `minSdk 29` 放弃）。

## 四、约束

- `minSdk = 29`，`targetSdk = 37`；无版本分支，单一路径。
- MediaStore 写入公共 `Download/backups` 不需要存储权限（应用自有文件）；读取其他应用的文件必须经 SAF。
- SAF 目录 Uri 没有文件系统路径，**不能 bind 进 proot**；只能由 App 进程读写。
- proot 的 bind 目标必须存在且可写；应用专属外部目录在卸载时删除，公共目录文件保留。
- 现有 `EVALS.md` 门禁与 `evals/tasks.yaml` 领域用例必须保持通过；`RootfsDownloader.attempts` 的源回退顺序不变（R01）。

## 五、实现方案（已选 B）

| 方案 | 说明 | 取舍 |
|---|---|---|
| A 可写区 + 自动导出 | 公共存储只读挂给 guest，另设可写区 | 仍要处理公共存储只读语义，路径双轨，复杂度高 |
| **B 全应用目录 + SAF 导入导出（已选）** | guest `/sdcard` 只映射应用专属目录；公共存储靠 App 导入/导出 | 最干净、无权限；代价是 guest 不能直接改公共存储文件，需导入 |
| C 保留全文件访问 | 只迁移 rootfs 归档 | 改动最小，但不满足移除权限的目标 |

选择 B：路径语义统一（guest 里仍是 `/sdcard/Download/...`），不需要改 `ubox-backup`/`ubox-restore`/构建脚本里的路径；公共目录由 App 负责导出。

## 六、详细设计

### 6.1 目录与路径映射

- 应用可写根（guest 的 `/sdcard`）：
  `StorageBridge.guestRoot(context)` =
  `context.getExternalFilesDir(null)/sdcard`，为空时回退 `context.filesDir/sdcard`。
- 启动时确保 `Download/`、`Download/backups/` 存在。
- proot（`Proot.argv`）：
  - 绑定 `guestRoot` → guest `/sdcard`；
  - 绑定 `guestRoot` → guest `/storage/emulated/0`（兼容脚本里写死的绝对路径）；
  - **移除** `/storage/emulated/0` 公共存储绑定。
- 路径换算：
  - `StorageBridge.guestToHost(guestPath)`：`/sdcard/...`、`/storage/emulated/0/...` → `guestRoot/...`；其他返回 null。
  - `StorageBridge.hostToGuest(hostFile)`：`guestRoot` 下 → `/sdcard/...`；其他返回 null。
  - `ubox-restore` 改为接收 **guest 路径**（`/sdcard/Download/backups/<name>`），不再传宿主绝对路径。

公共目录位置（对用户可见）：
- 备份：`Download/backups/`（MediaStore `RELATIVE_PATH = "Download/backups/"`）
- 构建产物：`Download/`（APK/JAR）
- rootfs 归档：`Download/backups/rootfs.tar.gz`

### 6.2 新增组件

放在 `app/src/main/java/cn/qqtheme/pocketenv/runtime/storage/`（纯 Android 进程侧，不进入 guest）：

1. **`StorageBridge`**（门面）
   - `guestRoot(context)`、`prepareGuestDirs(context)`、`guestToHost`、`hostToGuest`。
   - `exportFile(context, source: File, relativePath: String, mime: String): Uri`：MediaStore 导出。
   - `listExported(context, relativePath: String, namePrefix: String): List<ExportedFile>`：查询自有导出文件。
   - `openExported(context, uri): InputStream`。
   - `importFile(context, uri, destDir: File): File`。
   - `importTree(context, treeUri, destDir: File, progress): Int`（递归、防穿越、体积/空间检查）。
2. **`BackupTree`**（SAF 目录授权与持久化，只读用途）
   - `requestIntent()`：`ACTION_OPEN_DOCUMENT_TREE` + 读写/持久化/前缀标志；引导语明确「选 Download/backups，不要选 Download 根目录」。
   - `remember(context, uri)`：`takePersistableUriPermission`，Uri 字符串写入 `Prefs`（键 `backup_tree_uri`）。
   - `valid(context): DocumentFile?`：查 `persistedUriPermissions` 的读+写位；失效清标记返回 null。
   - `listArchives(context)`、`openInput(context, doc)`；写入不经过本类（统一走 MediaStore）。
   - `migrated(context)` / `markMigrated(context)`：一次性迁移提示的标记（`Prefs`）。
3. **`RootfsArchive`**
   - `localFile(context)`：应用可写根下的 `Download/backups/rootfs.tar.gz`。
   - `locate(context): File?`：本地文件优先；其次 MediaStore 自有文件；最后 SAF 目录（旧版本创建的文件）——后两者复制回本地后再使用。
   - `exists(context): Boolean`：以上任一来源存在。
   - `export(context)`：把本地归档导出到公共 `Download/backups/rootfs.tar.gz`（MediaStore，替换旧的自有文件）。
   - `sha256File(context)`：同目录 `rootfs.tar.gz.sha256` 旁文件；下载时写入，导出时一并导出。
   - **校验**：`LOCAL` 安装时若旁文件存在，按旁文件校验；不匹配直接报错并提示重新下载，**不静默回落联网**。旁文件缺失（用户自行放入的文件、老版本归档）时接受，不校验。

### 6.2.1 旧备份迁移（升级老用户 / 卸载重装）

- 旧版本（有全文件访问）把备份写在真实公共 `Download/backups`，新版本 MediaStore 查询**看不见**（不是本应用所有）。
- 处理方式：**引导用户用 SAF 授权 `Download/backups`**，授权后：
  - 重置前的增量备份检查会扫描该目录；
  - 恢复列表直接列出该目录的 `.tar.gz`；
  - `RootfsArchive.locate` 可从该目录复制旧 `rootfs.tar.gz` 到应用可写根。
- 授权是可选的、只读用途；不复制、不搬动旧文件，避免 GB 级重复。
- 入口：
  - 设置页「数据 → 备份目录」行（未授权时可点去授权）；
  - 首次进入设置页且从未完成过迁移授权时，弹一次提示（可「稍后」，不重复打扰）；
  - 重置链发现「没有增量备份」时，提示文案追加「若旧备份在 Download/backups，请先在设置页授权备份目录」。
- 未授权时重置检查**不能断言「没有备份」**：文案改为「未检测到增量备份（旧版本创建的备份需先授权备份目录才能识别）」。
- SAF 目录只用于**读取/列目录/恢复**；所有写入仍走 MediaStore 固定路径，保证 `/sdcard/Download/backups/...` 的语义不变。

### 6.3 下载器

- `RootfsDownloader.download(...)`：
  - 目标改为 `RootfsArchive.localFile(context)`（`.part` 临时文件校验后改名）；
  - `preferredSource == RootfsDownloader.LOCAL`（新常量 `-1`）时：
    - `RootfsArchive.locate(context)` 非空 → 若有 `.sha256` 旁文件先校验，通过返回本地文件（不联网）；校验失败报错并提示重新下载；
    - 缺失 → 按现有「全部内置源」顺序兜底（`attempts(-1, ...)` 行为不变）。
  - 下载成功后由调用方（向导/设置）调用 `RootfsArchive.export(context)`；导出失败不阻断安装，只提示「已安装，但未能写入 Download/backups」。
  - `attempts()` 逻辑保持不变（R01）。
- 删除应用私有 `cacheDir/ubuntu-rootfs.tarball` 的使用。

### 6.4 首次安装向导

- `InstallScreen.SourcePicker`：
  - 进入时查询 `RootfsArchive.locate(context)`（IO 结果用 `produceState` 或 VM 预取，避免主线程 IO）。
  - 存在时在推荐源上方显示「本地归档」卡片（tag `source_local`，副文案显示文件大小与修改时间），并默认选中。
  - 不存在时不显示该卡片，默认选中推荐源。
  - 点击「下载并安装」时：
    - 本地卡片 → `callbacks.onStartInstall(RootfsDownloader.LOCAL, "", "")`；
    - 其他源不变。
- `OnboardingViewModel.onSourceSelected` / `ProjectViewModel.install` 不需要区分本地/网络，统一走 `install(sourceIndex, ...)`；`RootfsDownloader` 内部处理。
- 重置后重启：`ProjectController.onCreate` 判定未安装 → `showInstall()` → 选源页自动选中本地归档。

### 6.5 设置页重置流程

`SettingsViewModelBackup.confirmReset(onReset)` 改为异步检查链（协程 + `Dispatchers.IO`）：

```
onReset()
  ├─ 检查增量备份（SettingsRepository.hasIncrementalBackup）
  │    ├─ 有 → 下一步
  │    └─ 无 → Confirm「未检测到增量备份」[忽略备份继续][取消]
  │             确认 → 下一步；取消 → 结束
  ├─ 检查 rootfs 归档（SettingsRepository.rootfsArchiveExists）
  │    ├─ 有 → 进入现有两步确认
  │    └─ 无 → Confirm「根文件系统备份不存在」[立即下载][取消]
  │             确认 → Output(busy) 下载（进度文本）→ 成功 → 进入两步确认
  │                      失败 → 错误提示，可重试
  └─ 现有两步确认 → onResetEnvironment()
```

- 增量备份判断（`SettingsRepository.hasIncrementalBackup()`）：
  1. 应用可写根 `Download/backups/ubuntu-delta-*.tar.gz`；
  2. MediaStore `Download/backups/` 下自有文件（前缀 `ubuntu-delta-`，后缀 `.tar.gz`）；
  3. SAF 目录授权有效时列目录（旧版本创建的备份）。
  任一命中即为有。**未授权 SAF 目录时，第 3 项不可判定**，提示文案必须说明「旧版本备份需先授权备份目录」。
- 下载入口：
  - `SettingsRepository.downloadRootfsArchive(progress)` 调 `RootfsDownloader.download(0, null, null, progress)`，成功后 `RootfsArchive.export(context)`；
  - 进度弹窗用 `DialogState.Output(busy = true)`，文本节流更新（≥500ms），完成后关闭并 Snackbar 成功；失败保留错误提示。
- 新增字符串（中/英）：
  - `settings_reset_no_backup_title`：未检测到增量备份
  - `settings_reset_no_backup_message`：/sdcard/Download/backups 下没有可识别的 ubuntu-delta-*.tar.gz。若旧版本备份就在这个目录，请先到设置页「备份目录」授权后再重置。重置后 /root 下的文件与已安装软件无法恢复，仍要忽略备份继续吗？
  - `settings_reset_no_backup_confirm`：忽略备份继续
  - `settings_reset_no_rootfs_title`：根文件系统备份不存在
  - `settings_reset_no_rootfs_message`：/sdcard/Download/backups/rootfs.tar.gz 不存在。重置后需要用它重新初始化环境，是否现在下载？
  - `settings_reset_no_rootfs_download`：立即下载
  - `settings_reset_downloading`：正在下载根文件系统…（带进度）
  - `settings_reset_download_done`：根文件系统已保存到 Download/backups/rootfs.tar.gz
  - `settings_reset_download_failed`：下载失败：%1$s
  - `settings_backup_tree_hint`：选择 Download/backups 目录（不要选 Download 根目录）
- 现有两步确认文案保留；重置动作不变（`ProjectController.resetEnvironment`）。

### 6.6 备份 / 恢复

- **备份**（`ubox-backup` 不改路径）：
  - 脚本写 `/sdcard/Download/backups/ubuntu-delta-*.tar.gz` 与 `.sha256` → 实际在应用可写根；
  - 脚本末尾追加标记 `UBOX_EXPORT=<guest 路径>`（每个产物一行）；
  - `TerminalController.onSessionFinished` 解析标记，在 IO 线程：
    - **统一走 MediaStore** 导出到 `Download/backups/`（不经过 SAF 目录写入）；
    - 成功后 Snackbar「已导出到 Download/backups/…」；
    - 备份/导出类文件导出成功后删除应用可写副本（避免 GB 级重复）；APK 保留本地供安装。
  - `.sha256` 旁文件一并导出（保留校验能力）。
- **恢复**：
  - `SettingsController.onRestore`：
    - SAF 目录有效 → 列出目录内 `.tar.gz`（含旧版本文件），`DialogState.Choose` 选择后复制；
    - 否则现有 `ACTION_OPEN_DOCUMENT`。
  - `SettingsRepository.copyRestoreArchive` 目标改为 `StorageBridge.guestRoot/Download/backups/restore-<name>`；校验旁文件：SAF 目录内查找同名 `.sha256`，找不到就跳过。
  - `stopSshThenRestore` 用 `StorageBridge.hostToGuest(archive)` 生成 guest 路径，执行 `ubox-restore <guest 路径>`。
- 恢复列表为空/文件损坏/磁盘满：提示且不覆盖原环境（沿用 `ubox-restore` 的校验与中止）。

### 6.7 构建产物与项目导出

- `Projects.DOWNLOAD_DIR` / `EXPORT_DIR` 保持 guest 路径不变。
- 构建脚本与导出脚本追加 `UBOX_EXPORT=<guest 路径>` 标记：
  - `debugBuildScript` / `releaseBuildScript` / `mavenReleaseScript`：APK/JAR 路径；
  - `exportScript`：归档路径；
- `TerminalController.onSessionFinished`：
  - 先处理 `UBOX_APK=`（安装，使用应用可写目录的宿主 File，FileProvider 已配置 `external-files-path`）；
  - 再导出 `UBOX_EXPORT` 产物到公共 `Download` / `Download/backups`。
- 会话在后台结束也执行导出（`host.lifecycleScope` + IO）。

### 6.8 外部项目导入

- 项目台菜单新增「从手机存储导入」：
  - `ACTION_OPEN_DOCUMENT_TREE` 选择项目目录（或 `ACTION_OPEN_DOCUMENT` 单文件）；
  - 递归复制到工作区，保留相对路径；跳过符号链接，拒绝 `..`/绝对路径，限制单文件与总量（默认 2 GB，可配置常量）；
  - 进度弹窗；完成后刷新项目列表。
- 说明：guest 不再直接挂载公共存储，导入是「打开外部项目」的替代路径；已有 `git clone` 不受影响。

### 6.9 权限、SDK 与 UI

- `app/build.gradle.kts`：`minSdk = 29`。
- `AndroidManifest.xml`：删除 `MANAGE_EXTERNAL_STORAGE`；不新增存储权限。
- 删除：
  - `AndroidCompat.managedExternalStorageGranted` / `supportsManagedExternalStorage` 及测试；
  - `SettingsUiState.storage`、`SettingsCallbacks.onStorage`、`SettingsController.onStorage/requestAllFilesAccess`、`onResume` 的 storage 同步；
  - `InstallUiState.storageGranted`、`InstallCallbacks.onRequestStorage`、`PermissionsSetup` 的存储行、`ProjectController.onRequestStorage`；
  - 相关字符串（`settings_storage_*`、`project_permissions_storage`）或改写为「备份目录授权」说明。
- 设置页「数据」区：
  - 新增「备份目录」行：未授权显示「未授权（备份仍会导出到 Download/backups，旧备份需授权后才能识别）」；已授权显示目录名；点击弹 `Choose`：重新选择 / 取消授权。
  - 首次进入设置页且 `BackupTree.migrated` 为 false 时，弹一次提示「升级后需重新授权备份目录才能看到旧备份」，可「稍后」；不重复打扰。
  - 授权失败、权限被撤销：Snackbar 提示并降级为 MediaStore 导出 / 单文件恢复。
- 首次安装权限步骤只保留通知、电池优化、Ubuntu 访问三项。
- `minSdk 29` 清理：`SettingsRepository.mediaDirs` 的 `SDK_INT >= Q` 分支、`WebPageScreen` 等处的死分支必须删除；lint `ObsoleteSdkInt` 为 error。

### 6.10 文档与站点

- `README.md` / `README.en.md`：说明 guest 的 `/sdcard` 是应用专属目录，公共 Download 由应用导出。
- `PRODUCT.md`：备份/恢复与存储权限描述更新。
- `docs/HLD.md`：移除 MANAGE_EXTERNAL_STORAGE 的版本适配说明，改为分区存储模型。
- `docs/RID.md`：minSdk 29。
- `site/src/pages/PrivacyDoc.vue`：删除「所有文件访问」表述，改为「备份目录授权（可选）」。
- `site/src/pages/HomePage.vue` 等如出现存储权限文案同步更新。

## 七、错误与降级

| 场景 | 行为 |
|---|---|
| SAF 授权被撤销/重装/清数据 | `BackupTree.valid` 返回 null，清标记；备份/导出回落 MediaStore，恢复回落单文件选择 |
| 旧版本备份（非本应用所有） | 需 SAF 授权 `Download/backups` 才能识别；未授权时重置提示「未检测到（旧备份需授权）」而非断言不存在 |
| MediaStore 写入失败（磁盘满/提供方异常） | 安装/备份本身不失败；提示「未能写入 Download/backups」，保留应用内副本 |
| 应用外部目录不可用 | 回退 `filesDir/sdcard`（内部存储），提示空间可能不足 |
| rootfs 下载失败 | 沿用现有错误提示与重试；不删除已有本地归档 |
| 本地 rootfs 归档校验失败 | 报错并提示重新下载；不静默联网、不删除原文件 |
| 增量备份缺失 | 用户可选忽略；不强制 |
| 恢复文件损坏 | `ubox-restore` 校验失败并中止，不覆盖原环境 |

## 八、测试与门禁

新增/更新测试：

- `SettingsControllerTest`：
  - 无增量备份 → 弹「忽略备份继续」；确认后继续；取消不重置；
  - 无 rootfs 归档 → 弹下载；确认后（fake repository 模拟下载成功）进入两步确认；
  - 两者齐全 → 直接两步确认；
  - 现有「重置经两次确认」用例改为预置两个 fake 存在。
- `RootfsDownloaderTest`：`LOCAL` 常量与本地归档优先、缺失回退、`.sha256` 校验失败报错；`attempts` 不变（R01）。
- 新增 `StorageBridgeTest`（Robolectric）：路径映射、MediaStore 导出/查询（用 ShadowContentResolver）、SAF 权限校验与旧目录列出、导入防穿越。
- 新增 `BackupTreeTest`：授权持久化、撤销后失效、一次性迁移标记。
- `OnboardingViewModelTest`：本地归档选择透传 `LOCAL`。
- `InstallScreen` Compose 测试：本地卡片显示/默认选中/不显示。
- `ProjectControllerTest`：移除 storage 权限相关断言；导入项目路径。
- `Projects` 脚本测试：`UBOX_EXPORT` 标记。
- `AndroidCompatibilityTest`：删除 managed external storage 用例。
- `TerminalControllerTest`：会话结束导出标记。

门禁：`python3 -m evals gate` 必须退出 0；`evals/tasks.yaml` 不改（若需改，先人工批准并 `spec update`）。

## 九、实施顺序（建议）

1. `minSdk 29` + 移除权限/权限 UI + 清理死分支 + 文档（可独立编译）。
2. `StorageBridge` / `BackupTree` / `RootfsArchive` + 单测。
3. `Proot` 绑定与路径换算；`ubox-restore` 改 guest 路径。
4. 下载器 + 向导本地归档 + 重置检查/下载链。
5. 备份/导出/恢复 + 终端标记。
6. 旧备份迁移授权入口 + 一次性提示。
7. 项目导入。
8. 全量门禁与真机验证（Android 10–14 各一台）。

## 十、留给建造者的决定

- `StorageBridge` 放在 `runtime/storage` 还是 `shared/storage`（按现有包结构就近）。
- 导出进度/失败提示的具体文案与节流阈值。
- 一次性迁移提示的触发时机与文案细节（默认：首次进入设置页，可「稍后」）。
- 导入体积上限的默认值（建议 2 GB）与是否允许用户调整。
- MediaStore 同名文件策略：时间戳文件名不冲突；`rootfs.tar.gz` 覆盖旧的自有文件。

## 十一、已定的取舍（来自评审）

- SAF 目录只读：所有写入固定 MediaStore `Download/backups`，SAF 只用于列目录、恢复旧备份、读取旧 rootfs 归档。
- 旧备份迁移：引导授权 `Download/backups`，不复制文件；未授权时重置文案不得断言「没有备份」。
- 本地 rootfs：有 `.sha256` 就校验，失败报错并提示重新下载，不静默联网；无旁文件时接受。
- 备份格式保持 tar.gz，不改成 ZIP/元数据库。
