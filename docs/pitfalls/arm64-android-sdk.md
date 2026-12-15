# 二、ARM64 上搭建 Android SDK（platform-36 / 37.1 + build-tools 36.0.0 / 37.0.0）

> 返回 [index.md](index.md)
>
> 背景：给设置页新增「Android SDK」安装项，在 aarch64 proot Ubuntu 里装 `platforms;android-36` + `build-tools;36.0.0`，以及升级到 compileSdk 37 后的 `platforms;android-37.1` + `build-tools;37.0.0`。只装编译必需件，不含 system image / source / platform-tools。两套可并存，环境变量（PATH / aapt2 override）总指向较高版本。

**现象/根因**：Google 官方 build-tools 的 linux 包**只发 x86_64 原生工具**（解包核对 36.0.0 / 37.0.0 全部 ELF 均为 x86-64），arm64 上 `aapt2` 直接 `exec format error`（`cannot execute: required file not found`）。而 `platform-36` / `platform-37.1` 是纯 Java/XML 数据（android.jar、stub、模板），架构无关。

**解法**：SDK 骨架仍用官方 zip，再把 AGP 编译时**真正调用**的 4 个原生工具（`aapt2`/`aidl`/`zipalign`/`split-select`）换成 AOSP 源码编的 arm64 版（[Commit451/android-arm-build-tools](https://github.com/Commit451/android-arm-build-tools)，按 build-tools 版本对应 release tag）。其余 x86_64 文件（`aapt`、`dexdump`、renderscript 的 `lld` 等）**全部保留**——AGP 对 build-tools 做存在性检查，删了反而报 `Installed Build Tools revision is corrupted`（见本节坑 3）。

以下踩坑点逐条记录（反直觉、会误导排查的才算坑；纯安装步骤见 [附录 A](appendix-a-arm64-sdk-install.md)）：

1. **tar.xz 资产内部的二进制 ≠ 单独下载的资产**（最坑）。该 release 的 `SHA256SUMS` 按「单独二进制资产」给哈希，**不匹配** tar.xz 解压出的同名文件（实测 `aapt2` sha256 不同，`sha256sum -c` 误报 `FAILED`）。解法：**直接下载 4 个单独二进制资产**，逐个用 `SHA256SUMS` 里的值校验，不要用 tar.xz 内容校验。
2. **zipalign 的返回码不可靠**。`zipalign`（无参、`-v`、`-h`、`-c 4`）均返回 2（打印 usage），不能当成功标志；`aapt2 version` 返回 0 才是可靠的运行自检。
3. **AGP 的 build-tools 存在性检查**。AGP 校验 build-tools 时逐个检查 `aapt`/`aapt2`/`aidl`/`dexdump`/`zipalign` 等**文件存在**（不执行）。删掉 x86_64 的 `aapt`、`dexdump` 会报 `is missing AAPT / missing DEXDUMP … is corrupted`。所以官方文件保留、只覆盖替换 arm64 版。
4. **build-tools 的官方 zip 不带 `package.xml`**。AGP 认不出这个包，会尝试下载「缺失版本」并报 license 错误（`Failed to install … build-tools;36.0.0`，实为没安装该版本）。解法：自写 `package.xml`（`localPackage path="build-tools;36.0.0"` + `revision`），**且 `<repository>` 下必须声明 `<license id="android-sdk-license" type="text">`**，否则解析报 `Undefined ID "android-sdk-license"`。**注意：`platforms/android-36` 官方 zip 本来就没有 `package.xml`，不要补**——补了 AGP 解析会因 `platformDetailsType` 命名空间不在其 JAXB 上下文而报 `TypeDetails` 无法实例化；36 靠 `android.jar` + `source.properties` 识别。**37 相反，必须补**，见下方坑 7。
5. **licenses 文件首行必须是空行**。`$SDK/licenses/android-sdk-license` 等三个文件首行空行 + 已知 hash（`sdkmanager --licenses` 的产物），否则 AGP 报「licences have not been accepted」。
6. **AGP 9 自带 aapt2 是 x86_64**。Linux aarch64 首次构建前运行 `./scripts/setup-aapt2.sh`：脚本检测 CPU 架构与 SDK（`local.properties` 的 `sdk.dir`，回退 `ANDROID_HOME` / `ANDROID_SDK_ROOT`），选取 build-tools 中**真正可执行**的最高版本 `aapt2`，幂等写入用户级 `~/.gradle/gradle.properties`；其他平台自动跳过。也可手动写该文件（路径按本机调整）：
   ```properties
   android.aapt2FromMavenOverride=/opt/android-sdk/build-tools/37.0.0/aapt2
   ```
   仅对当前用户/机器生效，项目仓库保持可移植；AGP 8 及以下不用（仍用 SDK 里的 aapt2）。
7. **37 起 API 号带小版本：目录名必须是 `android-37.1`，且必须自带 `package.xml`**（37 升级时最大的坑，两个条件缺一不可）。AGP 期望的本地路径是 `platforms/android-37.1`（sdklib 的 `AndroidVersion.getPlatformHashString` 对 major≥37 走 `android-<major>.<minor>`），但**只有目录名对还不够**：`android-36` 靠 `source.properties` 就能被识别，`android-37.1` 不行，AGP 会把它当成未安装并重新下载到 `platforms/android-37.1-2`（日志 `Installing in .../android-37.1-2 instead` + `Observed package id 'platforms;android-37.1' in inconsistent location`）。若目录名改成 `android-37`，AGP 同样视为未安装，直接重新下载到 `android-37.1`。无论哪种走偏，最终现象都是**编译期 `Unresolved reference: app / Application / Context / android.content.*`**——所有 Android API 符号消失，错误信息与真实原因完全错位，极易误判为 Kotlin 或 Compose 版本问题。解法：目录名保持官方 `android-37.1`，并按官方 sdkmanager 产物的格式补一份 `package.xml`，关键是 `xsi:type="ns6:platformDetailsType"` 必须用 `repository2/04` 命名空间 + `<api-level>37.1</api-level>` + `<extension-level>23</extension-level>`（用 `platform/02`、`generic/02` 都会解析失败）。反证：同一份 XML 放进 `android-36` 反而报 `TypeDetails` 无法实例化，所以 **36 不要补 `package.xml`**。另：安装/卸载 37 时脚本会顺带清理旧落点 `android-37.0`、`android-37.0-2` 与 AGP 重复下载的 `android-37.1-2`，避免升级后残留。
8. **compileSdk 37.1 的官方写法**：`compileSdk { version = release(37) { minorApiLevel = 1 } }`。写 `compileSdkVersion("android-37.1")` 虽能工作但已 deprecated；`compileSdkExtension = 1` 是 extension level（对应 `<extension-level>`），不是小版本号，别混用。Compose 1.13.x（ui-test 1.13.x 起）要求 compileSdk ≥ 37.1（`minCompileMinorSdk=1`），只装 `android-37.0` 会在依赖解析时报「requires compileSdk 37.1 or later」。
9. **排查这类问题的办法**：`./gradlew :app:compileDebugKotlin` 时看日志里有没有 `Installing ... Android SDK Platform`。本地 SDK 已就绪时 AGP 不该有任何 `Installing Android SDK Platform` 行；一旦出现，说明它没认出你装的那份，去查目录名与 `package.xml`，而不是去改依赖版本。
10. **37 的 build-tools zip 顶层目录名也变了**：36 是 AOSP 平台号 `android-16`，37 是 `android-37.0`。脚本用 `find -mindepth 1 -maxdepth 1 -type d | head -1` 取出唯一顶层目录后重命名，避免每升一版改一次硬编码。
11. **36 与 37 并存时的环境变量归属**：`/etc/profile.d/ubox-android-sdk.sh` 的 `PATH` 与 `~/.gradle/gradle.properties` 的 `android.aapt2FromMavenOverride` 都是全局单值，安装/卸载任一版本后都要**重算为当前已装最高的 build-tools**；全部卸完则删掉这两处，避免残留指向已删目录。
12. **arm64 二进制需要 glibc ≥ 2.34**（实测 `aapt2` 最高符号版本 `GLIBC_2.34`）。Ubuntu 22.04+（2.35）/ Debian 12+（2.36）均可；更老的报 `version GLIBC_2.xx not found`。
13. **37 平台目录名在「安装脚本」与「设置页状态检测」两处硬编码，改名只改一侧会「装了却显示未装」**。guest 脚本用 `PLATFORM_DIR=android-37.1` 决定装到哪，App 侧 `ToolboxCommand.androidSdkPlatformDir()` 用另一份字符串决定状态检测查哪；37.0 → 37.1 升级时若只改一侧，脚本装到新目录、界面却查旧目录，表现为反复提示未安装 / 重装无效，而 guest 里实际已经装好（命令行编译可能照常通过）。解法：升级时两处同步改，并保留 `ToolboxTest` 的交叉校验用例——它直接读脚本里的 `PLATFORM_DIR`，断言状态检测路径包含同一目录，防止再次漂移。

**验证方法**（本机 aarch64，真实源端到端）：安装后 `aapt2 version` 通过（37.0.0 输出 `Android Asset Packaging Tool (aapt) 2.20-SOONG BUILD NUMBER PLACEHOLDER`）、4 工具确认 `AArch64`、官方文件保留完整、`package.xml`/`licenses/`/`/etc/profile.d/`/`~/.gradle/gradle.properties` 写入正确、`remove` 与重复安装均幂等；并用 `./gradlew :app:assembleDebug`（JDK 17 + Gradle 9.9.3 + AGP 9.5.3 + `ANDROID_HOME=/opt/android-sdk`）**完整构建出 `app-debug.apk`**（签名 v2/v3 验证通过，manifest/resources.arsc/classes.dex 齐全）。
