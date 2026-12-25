# 附录 A：arm64 SDK 安装操作要点

> 承接 [ARM64 上搭建 Android SDK](arm64-android-sdk.md)，纯安装步骤（非坑），按序操作即可复现。
> 返回 [index.md](index.md)

- **官方 zip 顶层目录名不是版本号**。build-tools 36.0.0 的 zip 顶层是 AOSP 平台号 `android-16`（API 36），build-tools 37.0.0 的顶层是 `android-37.0`；platform 36 的顶层是 `android-36`，platform 37.1 的是 `android-37.1`。要重命名到 `build-tools/36.0.0`、`build-tools/37.0.0`、`platforms/android-36`、`platforms/android-37.1`。安装脚本用 `find -mindepth 1 -maxdepth 1 -type d | head -1` 取唯一顶层目录，免去每版改硬编码。
- **platform 37.1 必须补 `package.xml`，36 不要补**。见 [坑 7](arm64-android-sdk.md)。补的那份要用 `repository2/04` 命名空间 + `<api-level>37.1</api-level>` + `<extension-level>23</extension-level>`，照官方 sdkmanager 产物抄。
- **GitHub 资产国内下载慢 + 签名 URL 会过期**。`release-assets.githubusercontent.com` 直链国内实测仅 ~15KB/s（36MB 要约 40 分钟）；带 SAS 签名的直链 `se=` 过期后失效，**不能写死**。源顺序 = `api.github.com/repos/{owner}/{repo}/releases/assets/{id}`（每次换**新鲜**签名直链）→ GitHub 直连。开源版统一走直连；需要加速时由专业版的 GitHub 代理接管（见 [GitHub 代理实施方案](../reports/github-proxy-plan.md)）。
- **国内没有现成 arm64 SDK/NDK 包**。gitee / gitcode 上未找到 `android-sdk-linux-arm64` 之类仓库；Ubuntu apt 的 `aapt`/`aidl`/`zipalign` 是 Android 14 时代旧版、且**没有** `aapt2` 包 → 均不可用。
- **36 与 37 可并存**，`ubox-android-sdk 36|37 [下载源|remove]` 按版本独立装卸；`/etc/profile.d/ubox-android-sdk.sh` 的 `PATH` 与 `~/.gradle/gradle.properties` 的 `android.aapt2FromMavenOverride` 每次装卸后重算为已装最高的 build-tools，全卸完则两处一并清除。
- **下载源清单**（37）：`platform-37.1_r01.zip` sha256 `cadf0a541847820ea3d8ffc5c192562a18376cf9ba510bf9659c772f9a442184`、`build-tools_r37_linux.zip` sha256 `01af179347cbcd9c208b7f8171f7b21f6dd1d2f85bcd15e88caa51d5d7b86060`；arm64 四件套取自 [Commit451/android-arm-build-tools](https://github.com/Commit451/android-arm-build-tools) 的 `platform-tools-37.0.0` release（资产 id `aapt2=450837190`、`zipalign=450837191`、`aidl=450837192`、`split-select=450837193`），sha256 以该 release 的 `SHA256SUMS` 为准。
