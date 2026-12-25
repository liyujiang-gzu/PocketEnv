# 分区存储迁移与重置流程优化 实现计划

> **面向 AI 代理的工作者：** 必需子技能：使用 subagent-driven-development（推荐）或 executing-plans 逐任务实现此计划。步骤使用复选框（`- [ ]`）语法来跟踪进度。

**目标：** 移除全文件访问、迁移到分区存储（minSdk 29），并把设置页重置流程改为「先检查增量备份与 rootfs 归档，缺失可下载/忽略，重置后向导默认本地归档」。

**架构：** guest 的 `/sdcard` 绑定应用专属外部目录；公共 `Download/backups` 由 App 经 MediaStore 写入、经 SAF 目录只读列出旧备份；rootfs 归档与备份都先落应用目录，再导出到公共目录。

**技术栈：** Kotlin、Compose、MediaStore（API 29+）、SAF `DocumentsContract`、proot、Robolectric。

**规格：** `superpowers/specs/2026-12-24-scoped-storage-and-reset.md`（执行者两份都读）

## 全局约束

- `minSdk = 29`、`targetSdk = 37`，不写版本分支。
- 不申请 `MANAGE_EXTERNAL_STORAGE`、`READ/WRITE_EXTERNAL_STORAGE`。
- 所有写入固定 MediaStore `Download/backups`；SAF 目录只读。
- 备份格式保持 tar.gz，不改 `ubox-backup`/`ubox-restore` 的归档格式。
- `RootfsDownloader.attempts` 的源顺序与校验行为不变（EVALS R01）。
- 文案中文为主、英文同步；所有新增字符串进 `values/strings_*.xml` 与 `values-en/strings_*.xml`。
- 提交遵循 Conventional Commits，按文件显式 `git add`；不提交 `site/public/screens/2.jpg` 等用户改动。
- 实现前在 `.agents/worktrees/` 建 worktree；纯文档改动可留在主工作区。

## 审查重点（Review Focus）

1. **老用户/重装后的旧备份**：MediaStore 看不见非本应用文件；未授权 SAF 目录时重置提示不得断言“没有备份”，要提示“旧备份需先授权备份目录”。
2. **guest 路径与宿主路径混用**：`ubox-restore` 必须收到 guest 路径；把宿主绝对路径传进 proot 会找不到文件。
3. **导出失败**：磁盘满/提供方异常时，安装或备份本身不能失败；必须提示且保留应用内副本。
4. **本地 rootfs 损坏**：有 `.sha256` 时必须校验，失败要报错并提示重新下载，不能静默联网或解压坏包。
5. **SAF 权限撤销/重装**：`BackupTree.valid()` 返回 null 时清标记并降级，不崩溃、不反复弹窗。

---

### 任务 1：minSdk 29、移除全文件访问与死分支

**文件：**
- 修改：`app/build.gradle.kts:100`（`minSdk = 29`）
- 修改：`app/src/main/AndroidManifest.xml:12-15`（删除 `MANAGE_EXTERNAL_STORAGE`）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/shared/util/AndroidCompat.kt`（删 `managedExternalStorageGranted`、`supportsManagedExternalStorage`、`supportsLongVersionCode`、`supportsGetProcessName`、`supportsLowLatencyWifi`、`supportsForegroundServiceType`）
- 修改：`crash/handler/CrashHandler.kt:105,166`、`runtime/service/SshManager.kt:82`、`runtime/service/TerminalService.kt:68-75`、`settings/repository/SettingsRepository.kt:254`、`shared/ui/components/WebPageScreen.kt:408`、`shared/util/Io.kt:25`（删除死分支/更新注释）
- 修改：`settings/ui/SettingsUiState.kt`（删 `storage`）、`settings/ui/SystemTab.kt:128-134`（删存储权限卡）、`settings/ui/SettingsController.kt:461,480-496`（删 storage 同步与全文件访问跳转）
- 修改：`onboarding/ui/OnboardingViewModel.kt:166`、`shared/state/InstallUiState.kt:87`、`onboarding/ui/InstallScreen.kt:442-447`、`project/ui/ProjectController.kt:589-604`（删存储权限步骤）
- 修改：`app/src/main/res/values/strings_settings.xml`、`values-en/strings_settings.xml`、`strings_project.xml`、`values-en/strings_project.xml`（删 `settings_storage_*`、`project_permissions_storage`）
- 测试：`app/src/test/java/cn/qqtheme/pocketenv/AndroidCompatibilityTest.kt`、`settings/ui/SettingsScreenTest.kt`、`onboarding/ui/InstallScreenTest.kt`、`project/ProjectControllerTest.kt`

- [ ] **步骤 1：写失败测试**

`SettingsScreenTest` 增加：`settingsRow("storage")` 不存在；`InstallScreenTest` 删除/改写 `INSTALL_PERM_STORAGE` 用例，断言权限页只有通知/电池/Ubuntu；`AndroidCompatibilityTest` 删除 managed external storage 用例。

- [ ] **步骤 2：运行测试验证失败**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.settings.ui.SettingsScreenTest" --tests "cn.qqtheme.pocketenv.onboarding.ui.InstallScreenTest"`
预期：FAIL（`storage` 行仍存在）。

- [ ] **步骤 3：实现**

改 Gradle/manifest；删除上述代码与字符串；清理死分支（`info.longVersionCode`、`Application.getProcessName()`、`WIFI_MODE_FULL_LOW_LATENCY`、`startForeground(..., TYPE)`、MediaStore 始终用 `RELATIVE_PATH`、`isForceDarkAllowed = false` 直接赋值）。

- [ ] **步骤 4：运行测试与编译**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.settings.ui.SettingsScreenTest" --tests "cn.qqtheme.pocketenv.onboarding.ui.InstallScreenTest" :app:compileDebugKotlin`
预期：PASS + BUILD SUCCESSFUL。

- [ ] **步骤 5：Commit**

```bash
git add app/build.gradle.kts app/src/main/AndroidManifest.xml app/src/main/java app/src/main/res app/src/test/java
git commit -m "refactor: 迁移分区存储并移除全文件访问"
```

### 任务 2：StorageBridge 与 MediaStore 导出

**文件：**
- 创建：`app/src/main/java/cn/qqtheme/pocketenv/runtime/storage/DownloadsStore.kt`（接口 + `MediaStoreDownloads`）
- 创建：`app/src/main/java/cn/qqtheme/pocketenv/runtime/storage/StorageBridge.kt`
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/runtime/container/Proot.kt:145-151`（绑定改用 `StorageBridge.guestRoot`）
- 测试：`app/src/test/java/cn/qqtheme/pocketenv/runtime/storage/StorageBridgeTest.kt`

- [ ] **步骤 1：写失败测试**

`StorageBridgeTest`（Robolectric）：`guestToHost("/sdcard/Download/a.tar.gz")` → `guestRoot/Download/a.tar.gz`；`hostToGuest` 往返；`/root/x` 返回 null；`export` 写入 fake `DownloadsStore` 并返回 uri；`export` 对不存在文件返回 null 且不抛。

- [ ] **步骤 2：运行测试验证失败**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.runtime.storage.StorageBridgeTest"`
预期：FAIL（类不存在）。

- [ ] **步骤 3：实现**

```kotlin
interface DownloadsStore {
    fun export(context: Context, source: File, relativePath: String, mime: String): Uri?
    fun list(context: Context, relativePath: String, namePrefix: String, suffix: String): List<ExportedFile>
    fun open(context: Context, uri: Uri): InputStream?
    fun delete(context: Context, uri: Uri): Boolean
}
data class ExportedFile(val name: String, val uri: Uri, val size: Long, val lastModified: Long)

class StorageBridge(
    private val context: Context,
    val downloads: DownloadsStore = MediaStoreDownloads(),
    val tree: BackupTree = BackupTree(context),
) {
    val guestRoot: File
    fun prepareGuestDirs()
    fun guestToHost(path: String): File?
    fun hostToGuest(file: File): String?
    fun export(source: File, relativePath: String, mime: String): Uri?
    fun exportGuest(guestPath: String, deleteLocal: Boolean): Uri?
    fun listExported(relativePath: String, prefix: String, suffix: String): List<ExportedFile>
    suspend fun hasIncrementalBackup(): Boolean
    suspend fun importFile(uri: Uri, destDir: File): File
    suspend fun importTree(uri: Uri, destDir: File, onProgress: (Int) -> Unit): Int
}
```
`MediaStoreDownloads.export` 用 `MediaStore.Downloads.EXTERNAL_CONTENT_URI` + `RELATIVE_PATH` + `IS_PENDING`；`rootfs.tar.gz` 先删同名自有文件。`mimeOf(file)` 按扩展名（apk/jar/tar.gz/zip/sha256）。

- [ ] **步骤 4：运行测试验证通过**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.runtime.storage.StorageBridgeTest"`
预期：PASS。

- [ ] **步骤 5：Commit**

```bash
git add app/src/main/java/cn/qqtheme/pocketenv/runtime/storage app/src/main/java/cn/qqtheme/pocketenv/runtime/container/Proot.kt app/src/test/java/cn/qqtheme/pocketenv/runtime/storage
git commit -m "feat: 新增应用目录与MediaStore存储桥"
```

### 任务 3：BackupTree（SAF 只读授权）

**文件：**
- 创建：`app/src/main/java/cn/qqtheme/pocketenv/runtime/storage/BackupTree.kt`
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/shared/util/Prefs.kt`（新增 `backupTreeUri` / `putBackupTreeUri` / `backupTreeMigrated` / `markBackupTreeMigrated`）
- 测试：`app/src/test/java/cn/qqtheme/pocketenv/runtime/storage/BackupTreeTest.kt`

- [ ] **步骤 1：写失败测试**

`BackupTreeTest`：无持久化权限时 `valid()` 为 null；`remember(uri)` 后 `valid()` 非 null；`clear()` 后为 null；`migrated` 默认 false，`markMigrated()` 后 true。

- [ ] **步骤 2：运行测试验证失败**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.runtime.storage.BackupTreeTest"`
预期：FAIL。

- [ ] **步骤 3：实现**

```kotlin
class BackupTree(private val context: Context) {
    fun requestIntent(): Intent // ACTION_OPEN_DOCUMENT_TREE + 读写/持久化/前缀
    suspend fun remember(uri: Uri)
    suspend fun clear()
    suspend fun valid(): TreeAccess? // 校验 persistedUriPermissions 读+写
    suspend fun listArchives(): List<TreeArchive> // 用 DocumentsContract 查询子文档，按 .tar.gz 过滤
    suspend fun openInput(uri: Uri): InputStream?
    suspend fun findChecksum(archiveName: String): InputStream?
    suspend fun migrated(): Boolean
    suspend fun markMigrated()
}
data class TreeArchive(val name: String, val uri: Uri, val size: Long, val lastModified: Long)
```
用 `DocumentsContract.buildChildDocumentsUriUsingTree` + `buildDocumentUriUsingTree`，不引入 `androidx.documentfile` 依赖。

- [ ] **步骤 4：运行测试验证通过**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.runtime.storage.BackupTreeTest"`
预期：PASS。

- [ ] **步骤 5：Commit**

```bash
git add app/src/main/java/cn/qqtheme/pocketenv/runtime/storage/BackupTree.kt app/src/main/java/cn/qqtheme/pocketenv/shared/util/Prefs.kt app/src/test/java/cn/qqtheme/pocketenv/runtime/storage/BackupTreeTest.kt
git commit -m "feat: 备份目录SAF只读授权"
```

### 任务 4：RootfsArchive 与下载器 LOCAL

**文件：**
- 创建：`app/src/main/java/cn/qqtheme/pocketenv/runtime/container/RootfsArchive.kt`
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/runtime/container/RootfsDownloader.kt:208-234`
- 测试：`app/src/test/java/cn/qqtheme/pocketenv/RootfsDownloaderTest.kt`、新增 `RootfsArchiveTest.kt`

- [ ] **步骤 1：写失败测试**

`RootfsDownloaderTest`：`LOCAL == -1`；本地归档存在时 `download(LOCAL,...)` 返回本地文件且不联网；本地缺失时 `attempts(-1,...)` 仍是全部源；`.sha256` 不匹配时抛 `IOException`。
`RootfsArchiveTest`：`localFile` 路径为 `guestRoot/Download/backups/rootfs.tar.gz`；`localInfo` 大小正确；`export` 调 fake `DownloadsStore`。

- [ ] **步骤 2：运行测试验证失败**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.RootfsDownloaderTest" --tests "cn.qqtheme.pocketenv.RootfsArchiveTest"`
预期：FAIL。

- [ ] **步骤 3：实现**

```kotlin
class RootfsArchive(private val context: Context) {
    fun localFile(): File
    fun sha256File(): File
    fun localInfo(): LocalArchiveInfo?
    suspend fun locate(): File? // 本地 → MediaStore 自有 → SAF，后两者复制回本地
    suspend fun exists(): Boolean
    fun export(): Uri?
    fun verifyIfPossible(file: File) // 旁文件存在则 verify，否则放行
}
```
`RootfsDownloader`：`companion object { const val LOCAL = -1 }`；`download` 用 `RootfsArchive(context).localFile()` 作为目标；`LOCAL` 分支先 `verifyIfPossible`；下载成功写 `.sha256` 旁文件；自定义地址无 SHA 时对下载结果计算哈希写入旁文件。

- [ ] **步骤 4：运行测试验证通过**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.RootfsDownloaderTest" --tests "cn.qqtheme.pocketenv.RootfsArchiveTest"`
预期：PASS。

- [ ] **步骤 5：Commit**

```bash
git add app/src/main/java/cn/qqtheme/pocketenv/runtime/container app/src/test/java/cn/qqtheme/pocketenv/RootfsDownloaderTest.kt app/src/test/java/cn/qqtheme/pocketenv/RootfsArchiveTest.kt
git commit -m "feat: rootfs归档落应用目录并支持本地安装"
```

### 任务 5：Proot 绑定、guest 路径与恢复命令

**文件：**
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/runtime/container/Proot.kt:145-151`
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/runtime/container/Rootfs.kt`（新增 `hostPath(guestPath): File`，`~/` → `/root/`）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/settings/repository/SettingsRepository.kt:174-205`（归档落 `guestRoot/Download/backups`，返回 File）、`:285`（`restoreCommand(guestPath: String)`）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/settings/ui/SettingsController.kt:418-433`（用 `hostToGuest` 生成 guest 路径）
- 测试：`app/src/test/java/cn/qqtheme/pocketenv/RootfsToGuestPathTest.kt`、`SettingsRestoreTest.kt`

- [ ] **步骤 1：写失败测试**

`RootfsToGuestPathTest`：`hostPath("~/work/a")` → `rootfs/root/work/a`；`hostPath("/root/x")` → `rootfs/root/x`；`hostPath("../x")` 抛 `IllegalArgumentException`。
`SettingsRestoreTest`：恢复命令包含 guest 路径 `/sdcard/Download/backups/...`，不含 `/storage/emulated/0/Android/data`。

- [ ] **步骤 2：运行测试验证失败**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.RootfsToGuestPathTest" --tests "cn.qqtheme.pocketenv.SettingsRestoreTest"`
预期：FAIL。

- [ ] **步骤 3：实现**

`Proot.argv`：删除 `storage.canRead()` 公共绑定；改为 `bind(argv, StorageBridge(context).guestRoot.absolutePath, "/sdcard")` 与 `"/storage/emulated/0"`。`SettingsRepository.copyRestoreArchive` 目标改 `StorageBridge.guestRoot/Download/backups`；`stopSshThenRestore` 用 `StorageBridge(activity).hostToGuest(archive)`。

- [ ] **步骤 4：运行测试验证通过**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.RootfsToGuestPathTest" --tests "cn.qqtheme.pocketenv.SettingsRestoreTest"`
预期：PASS。

- [ ] **步骤 5：Commit**

```bash
git add app/src/main/java/cn/qqtheme/pocketenv/runtime/container app/src/main/java/cn/qqtheme/pocketenv/settings app/src/test/java/cn/qqtheme/pocketenv/RootfsToGuestPathTest.kt app/src/test/java/cn/qqtheme/pocketenv/SettingsRestoreTest.kt
git commit -m "refactor: guest只映射应用目录并修正恢复路径"
```

### 任务 6：向导本地归档 + 重置检查/下载链

**文件：**
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/shared/state/InstallUiState.kt`（`localArchive: LocalArchiveInfo?`）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/onboarding/ui/InstallScreen.kt:189-332`（本地卡片、默认选中）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/project/ui/ProjectController.kt:122-147`（设置 `installUi.localArchive`）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/settings/repository/SettingsRepository.kt`（`hasIncrementalBackup`、`rootfsArchiveExists`、`downloadRootfsArchive`、`listBackupArchives`）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/settings/ui/SettingsViewModelBackup.kt`（重置检查链、下载进度弹窗）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/settings/ui/SettingsViewModel.kt`（`mainHandler`、`updateDialogText`）
- 修改：`app/src/main/res/values/strings_settings.xml`、`values-en/strings_settings.xml`（新增文案）
- 测试：`app/src/test/java/cn/qqtheme/pocketenv/settings/ui/SettingsControllerTest.kt`、`onboarding/ui/InstallScreenTest.kt`、`RootfsDownloaderTest.kt`

- [ ] **步骤 1：写失败测试**

`SettingsControllerTest`：`onReset` 在 fake `hasIncrementalBackup=false` 时弹「未检测到增量备份」；确认后 fake `rootfsArchiveExists=false` 弹下载；确认下载后进入两步确认；取消不重置。
`InstallScreenTest`：`localArchive` 非空时 `source_local` 显示且默认选中，点下一步回调 `sourceIndex=-1`；为空时不显示。

- [ ] **步骤 2：运行测试验证失败**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.settings.ui.SettingsControllerTest" --tests "cn.qqtheme.pocketenv.onboarding.ui.InstallScreenTest"`
预期：FAIL。

- [ ] **步骤 3：实现**

`SourcePicker` 用 `rememberSaveable(state.localArchive) { mutableIntStateOf(if (state.localArchive != null) RootfsDownloader.LOCAL else 0) }`；本地卡片 tag `TestTags.source(-1)`（新增 `source_local` 常量）。重置链按设计 6.5；下载用 `DialogState.Output(busy=true)`，主线程节流更新文本。

- [ ] **步骤 4：运行测试验证通过**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.settings.ui.SettingsControllerTest" --tests "cn.qqtheme.pocketenv.onboarding.ui.InstallScreenTest" --tests "cn.qqtheme.pocketenv.RootfsDownloaderTest"`
预期：PASS。

- [ ] **步骤 5：Commit**

```bash
git add app/src/main/java app/src/main/res app/src/test/java
git commit -m "feat: 重置前检查备份并支持本地rootfs"
```

### 任务 7：导出标记与备份/产物自动导出

**文件：**
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/shared/model/Projects.kt`（`EXPORT_MARKER`、`exportsFromOutput`，脚本追加标记）
- 修改：`app/src/main/assets/guest/ubox-backup`（末尾 `echo "UBOX_EXPORT=$out"` 与 `.sha256`）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/terminal/ui/TerminalController.kt:462-473,679-690`（解析标记并导出）
- 测试：`app/src/test/java/cn/qqtheme/pocketenv/shared/model/ProjectsTest.kt`、`terminal/ui/TerminalControllerTest.kt`

- [ ] **步骤 1：写失败测试**

`ProjectsTest`：`exportsFromOutput("UBOX_EXPORT=/sdcard/Download/backups/a.tar.gz\n...")` 返回两条；构建/导出脚本都包含 `UBOX_EXPORT=`。
`TerminalControllerTest`：会话结束输出含 `UBOX_EXPORT=` 时 fake `DownloadsStore` 收到导出调用（注入 `StorageBridge` fake）。

- [ ] **步骤 2：运行测试验证失败**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.shared.model.ProjectsTest" --tests "cn.qqtheme.pocketenv.terminal.ui.TerminalControllerTest"`
预期：FAIL。

- [ ] **步骤 3：实现**

`TerminalController` 增加 `internal var storage: StorageBridge = StorageBridge(activity.applicationContext)`；`onSessionFinished` 先 `installBuiltApk`，再 `exportArtifacts`（IO + Snackbar）。`.tar.gz`/`.zip` 导出成功后删本地；APK/JAR 保留。

- [ ] **步骤 4：运行测试验证通过**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.shared.model.ProjectsTest" --tests "cn.qqtheme.pocketenv.terminal.ui.TerminalControllerTest"`
预期：PASS。

- [ ] **步骤 5：Commit**

```bash
git add app/src/main/java/cn/qqtheme/pocketenv/shared/model/Projects.kt app/src/main/assets/guest/ubox-backup app/src/main/java/cn/qqtheme/pocketenv/terminal app/src/test/java/cn/qqtheme/pocketenv/shared/model/ProjectsTest.kt app/src/test/java/cn/qqtheme/pocketenv/terminal/ui/TerminalControllerTest.kt
git commit -m "feat: 备份与构建产物自动导出到下载目录"
```

### 任务 8：恢复列表、备份目录 UI 与旧备份迁移提示

**文件：**
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/settings/ui/SettingsController.kt`（`onRestore` 走 SAF 列表、`onPickBackupTree`）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/settings/ui/SystemTab.kt`（「备份目录」行）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/settings/ui/SettingsUiState.kt`（`backupTreeAuthorized`、`backupTreeName`）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/settings/ui/SettingsViewModel.kt`（迁移提示）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/system/host/MainActivity.kt`、`host/AppHost.kt`（新增 tree launcher）
- 修改：字符串 zh/en
- 测试：`SettingsControllerTest.kt`、`SettingsScreenTest.kt`

- [ ] **步骤 1：写失败测试**

`SettingsControllerTest`：`onRestore` 在 `BackupTree.valid()` 非空时弹 `DialogState.Choose` 且列出 fake 归档；无效时走 `backupLauncher`。
`SettingsScreenTest`：`settingsRow("backup_tree")` 存在且点击触发回调。

- [ ] **步骤 2：运行测试验证失败**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.settings.ui.SettingsControllerTest" --tests "cn.qqtheme.pocketenv.settings.ui.SettingsScreenTest"`
预期：FAIL。

- [ ] **步骤 3：实现**

`AppHost` 新增 `treeLauncher: ActivityResultLauncher<Intent>`；`MainActivity` 注册并回调 `settingsController.handleTreePicked(uri)`。设置行点击弹 `Choose`（重新选择/取消授权）；首次进入设置页且 `migrated=false` 弹一次迁移提示。

- [ ] **步骤 4：运行测试验证通过**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.settings.ui.SettingsControllerTest" --tests "cn.qqtheme.pocketenv.settings.ui.SettingsScreenTest"`
预期：PASS。

- [ ] **步骤 5：Commit**

```bash
git add app/src/main/java/cn/qqtheme/pocketenv/settings app/src/main/java/cn/qqtheme/pocketenv/system app/src/main/java/cn/qqtheme/pocketenv/host app/src/main/res app/src/test/java
git commit -m "feat: 备份目录授权与恢复列表"
```

### 任务 9：从手机存储导入项目

**文件：**
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/project/ui/ProjectViewModelTemplates.kt`（菜单加「从手机存储导入」）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/project/ui/ProjectController.kt`（启动 tree launcher、导入）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/host/AppHost.kt`、`system/host/MainActivity.kt`（新增 import launcher）
- 修改：`app/src/main/java/cn/qqtheme/pocketenv/runtime/container/Rootfs.kt`（`hostPath` 复用）
- 修改：字符串 zh/en
- 测试：`ProjectControllerTest.kt`、`StorageBridgeTest.kt`（导入防穿越/上限）

- [ ] **步骤 1：写失败测试**

`StorageBridgeTest`：导入树时跳过 `../`/符号链接，超过 2 GB 抛错；`ProjectControllerTest`：选择导入后 `importTree` 被调用且刷新项目列表。

- [ ] **步骤 2：运行测试验证失败**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.runtime.storage.StorageBridgeTest" --tests "cn.qqtheme.pocketenv.project.ProjectControllerTest"`
预期：FAIL。

- [ ] **步骤 3：实现**

`ProjectController.onImportProject()` 弹 tree picker；回调 `StorageBridge.importTree(uri, rootfs.hostPath(workspace))`，进度弹窗，完成后 `refreshProjects()`。

- [ ] **步骤 4：运行测试验证通过**

运行：`./gradlew :app:testDebugUnitTest --tests "cn.qqtheme.pocketenv.runtime.storage.StorageBridgeTest" --tests "cn.qqtheme.pocketenv.project.ProjectControllerTest"`
预期：PASS。

- [ ] **步骤 5：Commit**

```bash
git add app/src/main/java/cn/qqtheme/pocketenv/project app/src/main/java/cn/qqtheme/pocketenv/host app/src/main/java/cn/qqtheme/pocketenv/system app/src/main/java/cn/qqtheme/pocketenv/runtime app/src/main/res app/src/test/java
git commit -m "feat: 从手机存储导入项目"
```

### 任务 10：文档、站点与全量门禁

**文件：**
- 修改：`docs/RID.md`（minSdk 29、存储模型）、`docs/HLD.md`、`PRODUCT.md`、`README.md`、`README.en.md`
- 修改：`site/src/pages/PrivacyDoc.vue`、`site/src/pages/HomePage.vue`（如含存储权限文案）
- 修改：`TODO.md`（完成项删除）

- [ ] **步骤 1：更新文档与站点文案**

minSdk 29、移除全文件访问、guest `/sdcard` 为应用目录、公共 Download 由 MediaStore 导出、SAF 只读。

- [ ] **步骤 2：运行全量门禁**

运行：`python3 -m evals gate`
预期：exit=0。

- [ ] **步骤 3：站点测试（若改了 site）**

运行：`cd site && npm run build && npm run test:coverage && npm run test:integration`
预期：通过。

- [ ] **步骤 4：Commit**

```bash
git add docs README.md README.en.md PRODUCT.md site/src TODO.md
git commit -m "docs: 更新分区存储与最低版本说明"
```

## 自检记录

- 规格覆盖：重置检查（任务 6）、下载（4/6）、向导默认本地（6）、备份/恢复（5/7/8）、迁移（8）、导入（9）、权限/SDK（1）、文档（10）。
- 类型一致性：`StorageBridge.guestRoot`、`BackupTree.valid()`、`RootfsArchive.locate()` 在任务 2–9 中命名一致。
- 审查重点 1–5 均有对应测试（任务 8/5/2/4/3）。
