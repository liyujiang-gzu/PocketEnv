# 二、ARM64 上搭建 Android SDK（platform-36 + build-tools 36.0.0）

> 返回 [index.md](index.md)
>
> 背景：给设置页新增「Android SDK」安装项，在 aarch64 proot Ubuntu 里装 `platforms;android-36` + `build-tools;36.0.0`。只装编译必需件，不含 system image / source / platform-tools。

**现象/根因**：Google 官方 build-tools 的 linux 包**只发 x86_64 原生工具**（解包核对 36.0.0 全部 ELF 为 x86-64），arm64 上 `aapt2` 直接 `exec format error`（`cannot execute: required file not found`）。而 `platform-36` 是纯 Java/XML 数据（android.jar、stub、模板），架构无关。

**解法**：SDK 骨架仍用官方 zip，再把 AGP 编译时**真正调用**的 4 个原生工具（`aapt2`/`aidl`/`zipalign`/`split-select`）换成 AOSP 源码编的 arm64 版（[Commit451/android-arm-build-tools](https://github.com/Commit451/android-arm-build-tools)，按 build-tools 版本对应 release tag）。其余 x86_64 文件（`aapt`、`dexdump`、renderscript 的 `lld` 等）**全部保留**——AGP 对 build-tools 做存在性检查，删了反而报 `Installed Build Tools revision is corrupted`（见本节坑 3）。

以下踩坑点逐条记录（反直觉、会误导排查的才算坑；纯安装步骤见 [附录 A](appendix-a-arm64-sdk-install.md)）：

1. **tar.xz 资产内部的二进制 ≠ 单独下载的资产**（最坑）。该 release 的 `SHA256SUMS` 按「单独二进制资产」给哈希，**不匹配** tar.xz 解压出的同名文件（实测 `aapt2` sha256 不同，`sha256sum -c` 误报 `FAILED`）。解法：**直接下载 4 个单独二进制资产**，逐个用 `SHA256SUMS` 里的值校验，不要用 tar.xz 内容校验。
2. **zipalign 的返回码不可靠**。`zipalign`（无参、`-v`、`-h`、`-c 4`）均返回 2（打印 usage），不能当成功标志；`aapt2 version` 返回 0 才是可靠的运行自检。
3. **AGP 的 build-tools 存在性检查**。AGP 校验 build-tools 时逐个检查 `aapt`/`aapt2`/`aidl`/`dexdump`/`zipalign` 等**文件存在**（不执行）。删掉 x86_64 的 `aapt`、`dexdump` 会报 `is missing AAPT / missing DEXDUMP … is corrupted`。所以官方文件保留、只覆盖替换 arm64 版。
4. **build-tools 的官方 zip 不带 `package.xml`**。AGP 认不出这个包，会尝试下载「缺失版本」并报 license 错误（`Failed to install … build-tools;36.0.0`，实为没安装该版本）。解法：自写 `package.xml`（`localPackage path="build-tools;36.0.0"` + `revision`），**且 `<repository>` 下必须声明 `<license id="android-sdk-license" type="text">`**，否则解析报 `Undefined ID "android-sdk-license"`。**注意：`platforms/android-36` 官方 zip 本来就没有 `package.xml`，不要补**——补了 AGP 解析会因 `platformDetailsType`（`platform/02` 命名空间）不在其 JAXB 上下文而报 `TypeDetails` 无法实例化；platform 靠 `android.jar` + `source.properties` 识别。
5. **licenses 文件首行必须是空行**。`$SDK/licenses/android-sdk-license` 等三个文件首行空行 + 已知 hash（`sdkmanager --licenses` 的产物），否则 AGP 报「licences have not been accepted」。
6. **AGP 9 自带 aapt2 是 x86_64**。Linux aarch64 首次构建前运行 `./scripts/setup-aapt2.sh`：脚本检测 CPU 架构与 SDK（`local.properties` 的 `sdk.dir`，回退 `ANDROID_HOME` / `ANDROID_SDK_ROOT`），选取 build-tools 中**真正可执行**的最高版本 `aapt2`，幂等写入用户级 `~/.gradle/gradle.properties`；其他平台自动跳过。也可手动写该文件（路径按本机调整）：
   ```properties
   android.aapt2FromMavenOverride=/opt/android-sdk/build-tools/36.0.0/aapt2
   ```
   仅对当前用户/机器生效，项目仓库保持可移植；AGP 8 及以下不用（仍用 SDK 里的 aapt2）。
7. **arm64 二进制需要 glibc ≥ 2.34**（实测 `aapt2` 最高符号版本 `GLIBC_2.34`）。Ubuntu 22.04+（2.35）/ Debian 12+（2.36）均可；更老的报 `version GLIBC_2.xx not found`。

**验证方法**（本机 aarch64，真实源端到端）：安装后 `aapt2 version` 通过、4 工具确认 `AArch64`、官方文件保留完整、`package.xml`/`licenses/`/`/etc/profile.d/`/`~/.gradle/gradle.properties` 写入正确、`remove` 与重复安装均幂等；并用 `./gradlew :app:assembleDebug`（JDK 17 + Gradle 9.3.1 + AGP 9.1.0 + `ANDROID_HOME=/opt/android-sdk`）**完整构建出 `app-debug.apk`**（31MB，含 rootfs，签名 v2/v3 验证通过，manifest/resources.arsc/classes.dex 齐全）。
