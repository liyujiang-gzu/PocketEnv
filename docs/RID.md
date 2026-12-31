# 代码仓库指令文档（Repository Instructions Document）

> 本文件是 PocketEnv 的代码仓库指令，集中记录技术栈、构建、测试、打包等命令与约定。
> 未覆盖事项以概要设计 `docs/HLD.md` 为准；流程与协作约定见 `AGENTS.md`。

---

## 一、项目概览

在 Android（arm64）上运行完整 Ubuntu 24.04 的「口袋开发环境」：免 root、免 Termux，通过 proot 启动 Ubuntu 容器，内置多语言编译环境与编程智能体。基于 [biyan113/ubuntu-box](https://github.com/biyan113/ubuntu-box)（MIT）重构。

- **代码**：双平台同步，gitee 为主库，github 为从库。
- **形态**：单个 Android 应用（`com.android.application`），无多模块。
- **自举**：从 2026.0.0 起可在自带的 Ubuntu 环境里完成自身「代码编辑 → 单元测试 → 编译构建 → 打包安装 → 真机运行」全流水线。

---

## 二、技术栈

| 层面 | 选型 | 版本 |
|---|---|---|
| 语言 | Kotlin | 2.4.21（AGP 9 内置 Kotlin，语言级别 2.2；JVM 字节码目标 Java 17，源码为纯 Kotlin、无 Java 源文件） |
| 构建 | Gradle | 9.9.3（wrapper） |
| Android 构建 | AGP | 9.5.3 |
| 编译/目标 SDK | compileSdk / targetSdk | compileSdk 37.1 / targetSdk 37（Android 17）；build-tools 37.0.0 |
| 最低支持 | minSdk | 29（Android 10） |
| ABI | abiFilters | 仅 `arm64-v8a` |
| 运行时容器 | proot（Termux 分支） | GPL-2.0，随 `jniLibs` 分发 |
| 终端视图 | termux-app `terminal-view` | 0.118.0 |
| 应用 UI | Jetpack Compose（Material 3） | Compose BOM 2026.09.00（Compose 1.12.1 / Material3 1.4.0）/ activity-compose 1.12.4 |
| 页面导航 | Navigation 3 | navigation3 1.2.2（设置页内二级页面） |
| 状态管理 | ViewModel + StateFlow | lifecycle 2.11.0（试点：第三方许可列表） |
| 数据持久化 | Jetpack DataStore（Preferences） | datastore-preferences 1.1.7，`preferencesDataStore` 委托，底层 protobuf 文件（非 SharedPreferences XML） |
| 路由序列化 | kotlinx.serialization | 插件随 Kotlin 2.4.21 |
| 解/压缩 | commons-compress | 1.28.0 |
| 单元测试 | JUnit + Robolectric + Mockito | 4.13.2 / 4.18.1 / 5.25.0 |
| 测试覆盖率 | JaCoCo（`jacoco` 插件） | Gradle 内置 `jacoco` 插件（非 AGP 自带） |
| 代码编辑器 | sora-editor（`io.github.rosemoe:editor` + `language-monarch`，Monarch 语法） | 0.24.7（软换行、双指缩放 8–50、27 门语言映射、8 套配色；集成与 LGPL-2.1 合规见 `docs/pitfalls/sora-editor-integration.md`） |
| 目标 rootfs | Ubuntu Base | 24.04.5 arm64 |
| 官网前端（`site/`） | Vite + Vue 3 + TypeScript + SSG 预渲染 | Vite 8.4 / Vue 3.5 / TS 6.0 |

> 仓库镜像：`settings.gradle.kts` 用 Aliyun 镜像 + `repositoriesMode=PREFER_SETTINGS`（统一走 settings 的仓库列表；旧版设置页曾往 `~/.gradle/init.gradle` 注入项目级仓库，可能残留，`FAIL_ON_PROJECT_REPOS` 会因此报错，而 `PREFER_SETTINGS` 忽略这类注入、构建最稳，勿改）。Gradle wrapper 走腾讯镜像。

---

## 三、构建要求

- **JDK 17** 或 **JDK 21**
- **Gradle 9**（用 wrapper `./gradlew`，勿用系统 gradle）
- **Android SDK 37**（platforms;android-37.1 + build-tools 37.0.0），`local.properties` 的 `sdk.dir` 指向之（已 gitignore）；guest 侧安装项仍保留 36 与 37 两份
- **NDK**：不需要。仓库不保留 native 源码，`libtermux.so` 为已提交的预编译产物
- **rootfs 资产**：无需本地预置。rootfs 在运行时按需下载（见下方「常用命令」说明）
- **真机/模拟器**：本开发容器为无图形沙箱，**无 adb、无模拟器、无物理设备**。仪器化测试（`androidTest`）与 arm64 真机功能验证须在外部物理设备上人工执行，证据记录到 `docs/pitfalls/` 对应验证清单（如 `sora-editor-integration.md`）；容器内不产出真机验证证据，涉及真机验证的结论必须标注「人工真机验证」。
- **git worktree 内构建**：按仓库约定在 `.agents/worktrees/` 下开 worktree 实施时，worktree 里跑 Gradle **必须禁用配置缓存**（`./gradlew --no-configuration-cache ...`）：配置缓存会复用主仓库的 entry（内含主仓库绝对路径），实际编译/测试的是主仓库源码——worktree 的改动不生效且出现假绿。验证一律在 worktree 目录内执行，例如：
  ```sh
  cd .agents/worktrees/<name> && ./gradlew --no-configuration-cache :app:testDebugUnitTest --tests 'cn.qqtheme.pocketenv.terminal.ui.*'
  ```
- **`--tests` 过滤按完整包路径匹配**：`cn.qqtheme.pocketenv.Terminal*` 只命中根包下的类，匹配不到子包 `cn.qqtheme.pocketenv.terminal.ui.*` 下的类；要覆盖子包必须写全子包模式。

---

## 四、常用命令

```sh
# 0) Linux aarch64 首次配置 aapt2（其他平台自动跳过，可重复执行）
./scripts/setup-aapt2.sh

# 1) 构建 Debug APK（rootfs 运行时下载，无需本地预置资产）
#    直接运行 ./gradlew assembleDebug 即可：assembleDebug 已接线
#    dependsOn("lintDebug", "evalGate")（见 app/build.gradle.kts），evalGate 即
#    `python3 -m evals gate`（门禁自测 + spotless + 许可清单 + 全量单测 + 领域回归用例），
#    任一失败即中断构建，不产出未过门禁的 debug 包；无需先手动预跑 evals gate。
#    前置条件：本机有 python3 + PyYAML（pip install -r evals/requirements.txt），
#    且已构建 site/dist（见下方第 4 步；ConsentSectionTest 断言部署静态页正文）。
./gradlew assembleDebug

# 2) 构建 Release APK（需 keystore.properties 提供签名，已 gitignore）
./gradlew assembleRelease

# 3) 清理
./gradlew clean

# 4) 官网前端（site/）构建：Vite 多页应用（三入口）+ SSG 预渲染正文，产物在 site/dist/。
#    ConsentSectionTest 断言 site/dist/*.html（部署静态页）正文，须先执行本步再跑单测。
#    npm run build 会顺带生成宣传海报（gen-posters），需要中文字体 Noto CJK；缺失会构建失败：
#    Debian/Ubuntu 执行 `sudo apt-get install -y fonts-noto-cjk`（CI 已在构建前安装）。
cd site && npm install && npm run build

# 5) 官网前端测试（金字塔）：
#    - 单测 + 覆盖率：主题逻辑行/分支/函数 100% 门禁；
#    - 集成：构建后断言 SSG 产物的导航/正文结构。
cd site && npm run test:coverage && npm run test:integration

# 5b) 官网前端 lint：ESLint（js/mjs/ts/mts）+ 版权头校验（仅 linter 覆盖的语言）
cd site && npm run lint
#    自动补齐：cd site && npm run lint:fix

# 6) 官网前端少量 E2E（Playwright 关键用户场景；自动 build 并启动 preview，首次需安装 Chromium）
cd site && npx playwright install chromium && npm run test:e2e
```

### 命令入口

仓库不再提供 `just` 门面；构建、测试、自检与打包命令见上方「四、常用命令」代码块（应用侧以 `./gradlew` 直接调用，官网侧以 `cd site && npm run <script>` 直接调用）。本地一键复现 CI 按上方 0–6 步顺序执行即可；工具链自检可自行核验 git / java / npm / Android SDK / PyYAML / 中文字体。

环境页「构建与包管理」仍提供 Just 安装项（官方 arm64 预编译包，直连 GitHub Releases），供用户在运行环境内执行自己的 `justfile`。

### 构建前置自检

无需本地 rootfs 资产。rootfs 由 `RootfsDownloader` 在应用首次启动时从内置源（齐鲁工业大学、南京大学、南阳理工学院、清华大学、华为云、阿里云、官方，官方源最后兜底）或用户自定义地址下载。内置源按固定 SHA-256 校验后再解压；自定义地址的 SHA-256 为可选字段，填写时校验，留空才跳过完整性校验并在首次安装页提示风险。APK 本身不含 rootfs。

### guest 全局 curl 包装器

`assets/guest/ubox-curl` 随每次会话启动安装到 `/usr/local/bin/ubox-curl`，并软链 `/usr/local/bin/curl -> ubox-curl`（只接管本包装器自己的软链，不覆盖用户自建文件）。终端、`ubox-fetch` / `ubox-install` 等安装脚本，以及 `curl ... | bash` 远程安装脚本里的 curl 调用都会自动命中：

- 过滤 `--max-time` / `-m`，避免慢网下载大文件被固定超时打断；
- 输出到文件（`-o` / `-O`）时追加 `-C -` 断点续传，瞬时网络错误（6/7/18/28/35/52/56/92）循环重试最多 8 次、间隔 2s；`33/416` 退化为整包重下；HTTP 错误（22）快速失败；
- 流式输出（无 `-o` 或 `-o -`，如 `curl | bash`）不内部重试，避免半截脚本被拼接执行；
- 真 curl 路径可用 `UBOX_CURL` 覆盖，重试间隔可用 `UBOX_CURL_RETRY_DELAY` 覆盖（测试钩子）。

### 版本目录与 Kotlin DSL

根构建、`app` 模块与 `settings` 均为 Kotlin DSL（`.gradle.kts`），依赖版本与坐标集中在 `gradle/libs.versions.toml`（通过 `libs.*` 访问器引用）。新增/升级依赖改该目录文件，不要在 `app/build.gradle.kts` 里写死版本号或裸坐标。

### 版本号三段式

`versionCode` / `versionName` 由 `gradle/version.gradle.kts`（经 `app/build.gradle.kts` `apply from` 引入）动态计算，取值来源为入库的 `app/version.properties`：

| 项 | 规则 | 例（2026 年 / 大版本 1 / 计数 571） |
|---|---|---|
| `versionCode` | `YY`(年2位) + `MM`(大版本号2位) + `RRRR`(计数器4位补零) = 8 位 | `26010571` |
| `versionName` | `YYYY.M.RRRR`（大版本不补零） | `2026.1.571` |

- `majorVersion`（大版本号）：大版本发布时人工在 `app/version.properties` 递增（v1→1、v2→2）。
- `buildCounter`（计数器）：**仅 release 构建**（`assembleRelease` / `bundleRelease`）成功后自动 +1 写回；debug 构建只读不增。文件/键缺失时兜底用 git 提交数（`git rev-list --count HEAD`），再兜底 1。
- 年份取自构建机当前年（`LocalDate.now().year`），无需人工维护。
- `version.gradle.kts` 算好的 `versionCodeValue` / `versionNameValue` 通过 `extra` 属性回传主脚本注入 `defaultConfig`，`BuildConfig.VERSION_CODE` / `VERSION_NAME` 随之生成（设置页「关于」展示）。

### 依赖锁定（dependency locking）

`app/gradle.lockfile` 已入库，锁定全部可解析配置的传递依赖精确版本（`LockMode.STRICT`），避免上游发新版导致构建漂移。约定：

- **新增/升级/移除依赖后**重新生成锁文件并一并提交：
  ```sh
  ./gradlew :app:dependencies --write-locks
  ```
- **CI / 他人拉取**直接构建即可：`STRICT` 模式下若实际解析版本与锁文件不符会构建失败，从而拦截未同步的依赖变更。
- AGP 自建的特殊配置（`androidApis`、`lintChecks`、`androidTestUtil`、`coreLibraryDesugaring`、`lintPublish`）已 `deactivateDependencyLocking()`，它们不产生稳定锁状态，也不在依赖地狱风险面内。

---

## 五、测试

```sh
# 单元测试（app 模块，JUnit 4 + Robolectric 4.18）
./gradlew :app:testDebugUnitTest

# 只跑单个测试类（--tests 过滤，改动定位时常用）
./gradlew :app:testDebugUnitTest --tests 'cn.qqtheme.pocketenv.ToolboxTest'

# 单测报告
app/build/reports/tests/testDebugUnitTest/index.html

# 覆盖率报告（JaCoCo）
./gradlew :app:jacocoTestReport
# 报告：app/build/reports/jacoco/jacocoTestReport/html/index.html
```

### 测试设计规范（全仓库）

- **从长期行为契约出发**：测试名称与断言描述系统稳定能力（用户可观察行为、公共接口语义、构建产物契约），禁止按本次改动视角命名或断言（如「替换下载」「保留下载入口」「核心链路」等变更日志式表述）。断言应保护长期成立的行为，而非只验证本次 diff。
- **删除功能时删用例，禁止墓碑断言**：功能下线（移除菜单项、废弃入口、删除命令、工具卡出清单）只删除对应用例与断言。禁止补「墓碑断言」——锁死「某项已移除/不再包含/应已不存在」的负向断言（如「工具清单不含 X」「已移除的 Y 不应出现在 Z 列表」「某分区不再包含 A」），它把变更记录写进测试，后续任何实现调整都会误报。反向断言仅当契约本身要求「不允许出现」时才成立（越权防护、禁止写入敏感字段、跨分区不重复等结构约束）；此时应改名为描述结构约束的正向契约（如「工具 id 在各分区不重复」），而不是记录某次删除。
- **测试金字塔**：大量单元测试 + 适量集成测试 + 少量 E2E。能由单测验证的逻辑不上集成，能由集成验证的不堆 E2E；E2E 仅保留关键用户链路与高风险跨页约定。
- **官网前端分层**（`site/tests/`）：
  - `unit/`：主题偏好等纯逻辑与异常分支，覆盖率门禁见上方命令；
  - `integration/`：构建产物 `site/dist/*.html` 的 SSG 导航/正文/初始状态结构；
  - `e2e/`：Playwright 仅覆盖少量关键交互与 URL 约定（如 `?theme=`、WebView 语义）。

### 单测技术栈与规范

- **框架**：纯逻辑测试用 JUnit 4；依赖 Android framework（如 `SharedPreferences`）的用 Robolectric（`@RunWith(RobolectricTestRunner.class)`）；需要 mock 协作对象（如 `TerminalSession` 是 final 类）的用 Mockito。
- **命名**：测试方法名用中文描述「场景 + 期望」，如 `编码空列表为空数组`、`坏持久化数据回退为空`；断言失败时无需额外消息字符串即可定位。
- **包名对齐**：测试文件必须放在与被测源码**相同包名**的目录下，包名与类名保持一致。例如：
  - 被测类 `cn.qqtheme.pocketenv.ui.compose.components.ItemCard` → 测试文件 `app/src/test/java/cn/qqtheme/pocketenv/ui/compose/components/ItemCardTest.kt`，package 声明为 `cn.qqtheme.pocketenv.ui.compose.components`。
  - 多顶层定义文件（如 `LicenseModels.kt`、`InstallUiState.kt`）的测试文件包名与文件主定义的类名一致。
  - 此规范确保测试文件与被测文件物理位置对齐，便于维护与导航。
- **Robolectric 版本限制**：构建环境 JVM 为 Java 17（arm64），而 Robolectric 测 SDK 36/37 需 Java 21，故 Robolectric 测试统一 `@Config(sdk = 35)`。仅当被测行为确实依赖特定 SDK 时才需提高版本（并同步升级构建 JVM）。

### Compose UI 测试坑（Robolectric）

- **同一测试类共享 Activity，一个用例只能 render/setContent 一次**：需要在两种状态下断言就拆成两个用例，二次 setContent 直接崩。
- **DataStore / `viewModelScope.launch` 异步落盘在断言前不可见**：固定 `Thread.sleep` 会 flaky，用主 Looper idle 轮询等待（见 `SettingsViewModelTest` 的 `idleUntil`）。
- **测试屏宽由 `@Config(qualifiers = ...)` 控制**（如 `w320dp-h891dp`）：可稳定触发窄屏布局分支（如快捷键行滚动）。
- **horizontalScroll 视口外的子节点，语义 bounds 被裁剪为可见区**（完全屏外则 width=0），不报告布局位置：断言滚动用「拖动前 width==0 → 拖动后 `assertIsDisplayed`」或比较拖动前后 bounds 偏移。
- **祖先层在 Initial pass 消费手势会黑洞子级 scrollable/clickable**：如整屏 `drawerSwipe` 消费横向拖动后，子 `horizontalScroll` 收到的永远是已消费事件、永远不滚。新增全屏手势组件前必须确认不覆盖子组件需要的方向（现有豁免：终端页 `swipeEnabled = false`、侧滑只挂画布）。
- **已知限制**：JaCoCo 不统计 Robolectric 加载的类——Robolectric 用独立 classloader 加载被测类，agent 不插桩；此类代码的功能正确性以测试通过为准，覆盖率报告会略低。
- **覆盖率范围**：`jacocoTestReport` 统计 debug 单测，生产代码排除 `R`/`BuildConfig`/`Manifest`/测试类等生成代码；报告输出见上。

### 静态检查（Lint）

```sh
# Android Lint（Debug 变体）
./gradlew :app:lintDebug

# 报告（HTML 可读性最好，另有 txt/xml）
app/build/reports/lint-results-debug.html
app/build/reports/lint-results-debug.txt
```

- 判定口径：**0 issue 视为通过**。`app/build.gradle.kts` 已开启 `warningsAsErrors true`，且 `assembleDebug` / `assembleRelease` / `bundleRelease` 会先跑对应变体的 lint，任何 lint 问题都会中断构建。
- 定向忽略放在 `app/lint.xml`，每条需注明原因（当前为上游 AAR 无法修复的 `Aligned16KB`、有意裁剪的 `ChromeOsAbiSupport`、暂缓升级的 `androidx.activity`）。其余问题不设基线、不静默忽略。
- 多语言：`values/strings.xml` 为默认中文，`values-en/strings.xml` 为英文；新增文案两处键必须一一对应，`values-en` 文件内注释用英文。
- **英文文案的数字占位符不要紧跟名词**（`%1$d sessions` 触发 lint `PluralsCandidate` error 并中断 `assembleDebug`）：把数字放在句尾，如 `Sessions: %1$d`、`Selected to commit: %1$d`；确需区分单复数时改用 `<plurals>` + `pluralStringResource`。
- **新增工具/连接器文案资源必须同步 `ToolboxUi.kt` 的 titleKey→`R.string` 显式映射表**：模型层只存 key，映射表是 lint 判定 used 的依据，漏加则 `UnusedResources`（error）拦截 `assembleDebug`。
- **Compose 点击回调内不得 `context.getString`**（lint `LocalContextGetResourceValueCall` error）：须组合期 `stringResource` 预取局部 val 再在回调里使用。
- **Git 术语基准 = VS Code 官方简中语言包**（`vscode.git.i18n.json`）：Source Control=源代码管理、Commit message=提交消息、Remote=远程、Changes=更改、Stage=暂存、Unstage=取消暂存、Initialize Repository=初始化仓库、Added=已添加、Modified=已修改、Deleted=已删除、Renamed=已重命名、Untracked=未跟踪、Ignored=已忽略、Unmerged=存在冲突、diff=差异。唯一例外：**Discard 中文定「舍弃」**（产品定名，覆盖 VS Code 的「放弃」），英文仍用 `Discard`；撤销已提交更改（`git revert`）另译「还原/撤销」，勿与「舍弃」混用。

### 代码格式（Spotless + ktlint）

```sh
# 校验（提交/CI 前；已挂到 check 任务）
./gradlew spotlessCheck

# 自动修复：补版权头 + ktlint 格式化
./gradlew spotlessApply
```

- 覆盖 `app/src/**/*.kt`（排除 assets 与 jniLibs）：ktlint 1.5.0 官方风格 + MulanPSL-2.0 版权头（模板根目录 `COPYRIGHT`，与 site ESLint 共用）。
- 风格配置在 `.editorconfig`（4 空格、行宽 120）；`filename`、`max-line-length` 规则按需关闭，测试目录豁免 `function-naming`。
- 源码全部为 Kotlin，无 Java 源文件；Spotless 目标 `src/**/*.kt` 已覆盖全部。
- **CI 现状**：`.github/workflows/build.yml`（与 `.gitea/workflows/build.yml` 同内容）执行 `:app:lintDebug`、`:app:testDebugUnitTest`、`:app:assembleDebug`（并因依赖锁定自动拦截漂移）。构建 debug 时 `assembleDebug` 已强制触发 EVALS 门禁（`evalGate` 任务），门禁内含 `spotlessCheck` 与 `verifyLicenseReport`，故 CI 不再单独执行这两项；门禁失败即中断构建。本地仍需 `./gradlew check` 覆盖完整风格/许可护栏。

---

## 六、打包与产物验证

```sh
# Release 打包
./gradlew assembleRelease
# 产物：app/build/outputs/apk/release/PocketEnv-<versionName>.apk
# versionName 由 gradle/version.gradle.kts 动态计算（三段式：YYYY.M.RRRR，见下方「版本号三段式」）
```

**务必验证产物**（`BUILD SUCCESSFUL ≠ 产物正确`，见 `docs/pitfalls/release-apk-missing-resources.md`）：

```bash
# versionName 是动态的，按 app/version.properties 拼出实际产物路径
#   versionName = <年>.<majorVersion>.<buildCounter>（例 2026.1.571）
YEAR=$(date +%Y)
MAJOR=$(sed -n 's/^majorVersion=//p' app/version.properties)
COUNT=$(sed -n 's/^buildCounter=//p' app/version.properties)
VER="${YEAR}.${MAJOR}.${COUNT}"
APK="app/build/outputs/apk/release/PocketEnv-${VER}.apk"

# 检查 APK 是否含 manifest / 资源
python3 -c "import zipfile; z=zipfile.ZipFile('$APK'); \
  n=z.namelist(); print(len(n), 'AndroidManifest.xml' in n, 'resources.arsc' in n)"

# 检查签名 scheme（本项目启用 v2/v3，v1/v4 关闭）
apksigner verify --verbose "$APK"
```

---

## 七、签名

- 签名信息放本地 `keystore.properties`（已 gitignore），`app/build.gradle.kts` 读取后配置 release signingConfig。无该文件时 release 不产出有效签名包。
- 签名 scheme：v2 + v3 启用；v1（minSdk 29 用不到）、v4（不 ADB 调试或 Google Play 分发）关闭。

---

## 八、Native（按需）

仓库不保留 native 源码，仅提交预编译产物。`app/src/main/jniLibs/arm64-v8a/` 内容来源：

| 文件 | 来源 | 说明 |
|---|---|---|
| `libtermux.so` | 上游 `termux.c`（v0.118.0，未修改） | 经 NDK 重编为 16KB 页对齐版本 |
| `libproot.so` | Termux `.deb` `proot_5.1.107.107_aarch64` 的 `bin/proot` | 已 16KB 对齐（`p_align=0x4000`）；stripped |
| `libprootloader.so` | 同一 `.deb` 的 `libexec/proot/loader` | 与 `proot` 必须成对替换（`LOADER_ADDRESS` 变化） |
| `libprootloader32.so` | 保留 `.91` 版本 | 32 位 loader 地址 `.91→.105` 未变；PocketEnv 不发 32 位，仅作兜底 |
| `libtalloc.so` | Termux `.deb` `libtalloc_2.6.0_aarch64` 的 `libtalloc.so.*` | 与 proot 版本相关；`.107` 起 proot 新增 `_talloc_zero_array_size_t`，须同步 2.6.0 |
| `libandroidshmem.so` | Termux `.deb` `libandroid-shmem_0.7_aarch64` 的 `libandroid-shmem.so` | 0.7 与 proot `.107` 兼容，当前已最新 |

> **升级 proot 时**：从 [Termux 包索引](https://packages.termux.dev/apt/termux-main/dists/stable/main/binary-aarch64/Packages) 取对应版本 `.deb`，解包后替换 `libproot.so` + `libprootloader.so`，**两者必须成对**（`.105→.107` 的 64 位 `LOADER_ADDRESS` 从 `0x5400000000` 变化时旧 loader 会导致 `the loader was not found or doesn't work`）。运行 `scripts/setup-proot.sh` 自动完成：下载解包、对齐校验、并**同步 libtalloc / libandroid-shmem**（proot 引用符号在旧库缺失时自动升级）。

若确需重新编译 `termux.c`，须先获取上游源码（https://github.com/termux/termux-app）并用 NDK 编译为 16KB 页对齐产物后覆盖。

> 合规：上游 `termux.c` 未修改，Apache 2.0；若改动需按上游协议声明。proot 相关 `.so` 为 GPL-2.0（Termux 分支 `v5.1.107.107`），对外分发 APK 需提供对应源码（见 `README.md` 许可章节）。

---

## 九、关键约定

- **arm64-only**：abiFilters 仅 `arm64-v8a`，packaging 已 exclude x86/x86_64/armeabi-v7a。
- **targetSdk 跟随 compileSdk（37）**：targetSdk 提升会启用 Android 17 的运行时行为变更（16KB 页对齐、edge-to-edge 等），故与 compileSdk 一起升级，避免两者长期分叉；JNI 产物已按 16KB 页对齐构建。
- **rootfs 不打进 APK**：rootfs 外置，由 `RootfsDownloader` 运行时下载并解压到 `files/ubox/rootfs`；仅 Ubuntu 24.04.5 arm64（gzip）。
- **aarch64 aapt2 适配**：Linux aarch64 首次构建前运行 `./scripts/setup-aapt2.sh`，脚本按 CPU 架构选取本机 `build-tools/<ver>/aapt2`，写入用户级 `~/.gradle/gradle.properties`；其他平台自动跳过（详见 `docs/pitfalls/arm64-android-sdk.md`）。
- **release 资源优化**：`gradle.properties` 设 `android.r8.optimizedResourceShrinking=true`（资源路径短化开启）。历史上 ARM64 aapt2 在该路径有 bug，当前工具链已复测未复现（详见 `docs/pitfalls/release-apk-missing-resources.md`）。
- **proot 的 `.so` 必须解压**：`jniLibs.useLegacyPackaging=true`，保证运行时从 `nativeLibraryDir` exec（W^X）。
- **许可清单外置**：三张许可映射表 + `generateLicenseReport` 任务在 `gradle/licenses.gradle.kts`，由 `app/build.gradle.kts` 用 `apply from` 引入。依赖增删后重跑 `./gradlew generateLicenseReport`，同步 `app/src/main/assets/licenses/licenses.json`（应用内许可页）与根目录 `THIRD_PARTY_NOTICES.md`。**清单漂移护栏 `./gradlew verifyLicenseReport`**（已挂到 `check`）：重算许可并断言与入库产物一致，依赖增删后若忘了重跑 `generateLicenseReport`，`check`/CI 会失败并提示。
- **git 钩子**：`.githooks/`（入库）由 `git config core.hooksPath .githooks` 启用。`pre-commit` 只跑 `spotlessCheck`（版权头 + ktlint 风格），保持提交轻快；`pre-push` 跑 `spotlessCheck` + `verifyLicenseReport` + `lintDebug`（合计约 4–5 分钟），未过门禁不推送。完整 EVALS 门禁（`python3 -m evals gate`：单测 + 领域回归，约 10 分钟）不进钩子，需要时手动跑。确需临时跳过时用 `--no-verify`。新环境执行 `git config core.hooksPath .githooks` 启用。
- **踩坑记录**：构建与运行时的典型坑见 `docs/pitfalls/`，排查前先查阅。

---

## 十、设计实现约定

> 本节的实现层符号对应 `DESIGN.md` 的语义规则：设计文档只写设计意图，具体类名 / API 与机制在此登记，避免设计规范与实现强耦合。

### 主题

- 深浅两色板定义在 `shared/ui/theme/Color.kt`（`PocketDarkColors` / `PocketLightColors`），角色与 `DESIGN.md` 对照表一一对应；新增颜色必须同时进入两板，只配一套不得合入。
- 警告语义色（M3 无此槽位）经 `LocalPocketWarning` 下发（深 `#FFB74D`、浅 `#7E5700`），组件不得直接引用常量。
- 解析深浅经 `LocalPocketDarkTheme` 提供，供「与观感一致」的行为（编辑器默认配色、品牌标、系统栏图标）。
- 动态取色（Android 12+）：默认关闭保证品牌一致；用户开启后按解析深浅取 `dynamicDarkColorScheme` / `dynamicLightColorScheme`。
- edge-to-edge 统一入口 `enablePocketEdgeToEdge`；系统返回经 `OnBackPressedDispatcher` 配合预测性返回手势，不得劫持或禁用。
- 确认 / 警示弹窗状态枚举 `DialogState`（含 `Confirm`）。

### 终端渲染

- 默认前景 / 背景与 ANSI 16 色集中在 `TerminalPalette`（浅色为 GitHub Light 方案），随解析深浅切换。
- `terminal-view` 渲染器跳过默认背景格：终端画布底色必须等于模拟器默认背景色（深 `#000000`、浅 `#FFFFFF`），否则露底。
- CLI 日志（`CliLogView`）的 ANSI 16 色独立于终端，在 `shared/ui/AnsiText.kt`（`ANSI_COLORS`/`ANSI_BRIGHT_COLORS` 与 `*_LIGHT` 两套），按 `LocalPocketDarkTheme` 选择；两套都必须满足正文对比度底线（见 `DESIGN.md` 3.5），日志底色用 `surfaceContainerLow`。

### 官网 / WebView

- 品牌标：`site/` 统一使用 `public/logo.svg`（黑底浅图形），导航 / 页脚与 favicon 不区分深浅色。
- 应用内 WebView 主题：页面经 `data-theme` 属性表达，应用内深浅经 `?theme=light|dark` 查询参数传递，站内导航保留参数、外部网站不追加。
- 官网防缓存：官网域名页面（首页、隐私政策、用户协议）禁用缓存；无 `?theme=` 的普通浏览器默认浅色配色，禁 JS 回退浅色。

---

## 附录：Gradle / AGP / 内置 KGP（Kotlin）官方支持矩阵

> 数据来源：Kotlin 官方「Configure a Gradle project」兼容性矩阵、Gradle 官方「Compatibility Notes」（`https://docs.gradle.org/current/userguide/compatibility.html`）、Google「Android Gradle plugin」发行说明。数据快照 **2026-12-06**，2026-12-13 复核：KGP 已对齐内置 Kotlin 2.4.21，Gradle 9.9.3 / AGP 9.5.3。

### 本项目当前工具链

| 组件 | 版本 | 官方备注 |
|---|---|---|
| **Gradle** | **9.9.3** | 当前大版本 9 的最新稳定版 |
| **AGP** | **9.5.3** | 当前最新稳定线；AGP 9.0 起内置 Kotlin |
| **Kotlin / KGP** | **2.4.21** | 对齐 Gradle 9.9.x 内置 Kotlin 版本 |

### KGP ↔ Gradle ↔ AGP 官方支持矩阵

| KGP (Kotlin) | Gradle 支持范围 | AGP 支持范围 |
|---|---|---|
| **2.5.0** | 8.14 – 9.8.1 | 8.8.2 – 9.4.1 |
| **2.4.20 – 2.4.21** | 7.6.3 – 9.7.0 | 8.5.2 – 9.3.1 |
| **2.4.0 – 2.4.10** | 7.6.3 – 9.5.0 | 8.5.2 – 9.1.0 |
| **2.3.20 – 2.3.21** | 7.6.3 – 9.3.0 | 8.2.2 – 9.0.0 |
| **2.3.10** | 7.6.3 – 9.0.0 | 8.2.2 – 9.0.0 |
| **2.3.0** | 7.6.3 – 9.0.0 | 8.2.2 – 8.13.0 |
| **2.2.20 – 2.2.21** | 7.6.3 – 8.14 | 7.3.1 – 8.11.1 |
| **2.2.0 – 2.2.10** | 7.6.3 – 8.14 | 7.3.1 – 8.10.0 |
| **2.1.20 – 2.1.21** | 7.6.3 – 8.12.1 | 7.3.1 – 8.7.2 |
| **2.1.0 – 2.1.10** | 7.6.3 – 8.10 | 7.3.1 – 8.7.2 |
| **2.0.20 – 2.0.21** | 6.8.3 – 8.8 | 7.1.3 – 8.5 |
| **2.0.0** | 6.8.3 – 8.5 | 7.1.3 – 8.3.1 |
| **1.9.20 – 1.9.25** | 6.8.3 – 8.1.1 | 4.2.2 – 8.1.0 |

### Gradle 内置 Kotlin（嵌入式 Kotlin 版本 ↔ 最低 Gradle）

| 内置 Kotlin | 最低 Gradle | Kotlin 语言版本 |
|---|---|---|
| **2.4.21** | **9.9.0** | 2.2 |
| 2.4.10 | 9.8.0 | 2.2 |
| 2.4.0 | 9.7.0 | 2.2 |
| 2.3.21 | 9.6.0 | 2.2 |
| 2.3.20 | 9.5.0 | 2.2 |
| 2.3.0 | 9.4.0 | 2.2 |
| 2.2.21 | 9.3.0 | 2.2 |
| 2.2.20 | 9.2.0 | 2.2 |
| 2.2.0 | 9.0.0 | 2.2 |
| 2.0.21 | 8.12 | 1.8 |
| 2.0.20 | 8.11 | 1.8 |
| 1.9.24 | 8.10 | 1.8 |

### Gradle ↔ AGP 官方测试范围

- **Gradle 9.9.3** 官方测试过的 AGP 范围：**9.0 – 9.5.0-alpha10**。
- **AGP 最低 Gradle**：AGP 9.0 需 Gradle ≥ 9.1.0；AGP 9.5 需 Gradle ≥ 9.6.0、API 37。
- **AGP 9.0 起内置 Kotlin**：启用 `built-in Kotlin`，不再需要单独应用 `org.jetbrains.kotlin.android`（`kotlin-android`）插件；项目当前正是此模式。

### 重要说明

1. **Gradle 9.9.3 官方内置 Kotlin 是 2.4.21**——本项目 KGP 已对齐到 2.4.21。
2. **KGP 2.4.21 官方标注的 AGP 上限是 9.3.1**；项目用 AGP 9.5.3 略超。但 AGP 9.0+ 内置 Kotlin，会协调 KGP 版本，且 Gradle 官方只测试到 AGP 9.5.0-alpha10。若遇弃用告警，属官方「可用但略超标注」的预期行为。
3. **工具链自带的 Kotlin 与项目 KGP 是独立版本**：AGP 9.5.3 的 lint 工具链（`com.android.tools.lint:32.5.3`）与测试平台仍自用 `kotlin-stdlib:2.2.10` 等旧版本，无法通过升级 AGP 或项目 KGP 消除（见 `app/gradle.lockfile` 的 `androidLintTool` / `unified-test-platform-*` 配置）。清理旧版本工具链缓存时，**必须保留**这些 lockfile 仍引用的版本，否则 lint / 测试平台解析失败。
