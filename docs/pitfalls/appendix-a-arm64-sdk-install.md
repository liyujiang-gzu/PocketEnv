# 附录 A：arm64 SDK 安装操作要点

> 承接 [ARM64 上搭建 Android SDK](arm64-android-sdk.md)，纯安装步骤（非坑），按序操作即可复现。
> 返回 [index.md](index.md)

- **官方 zip 顶层目录名是 AOSP 平台号，不是版本号**。build-tools 36.0.0 的 zip 顶层是 `android-16`（API 36），platform 36 的 zip 顶层是 `android-36`。要重命名到 `build-tools/36.0.0`、`platforms/android-36`。
- **GitHub 资产国内下载慢 + 签名 URL 会过期**。`release-assets.githubusercontent.com` 直链国内实测仅 ~15KB/s（36MB 要约 40 分钟）；带 SAS 签名的直链 `se=` 过期后失效，**不能写死**。源顺序 = `api.github.com/repos/{owner}/{repo}/releases/assets/{id}`（每次换**新鲜**签名直链）→ `gh-proxy.com` → `ghfast.top` → GitHub 直连。实测 gh-proxy 拉 3.3MB 约 6 秒。
- **国内没有现成 arm64 SDK/NDK 包**。gitee / gitcode 上未找到 `android-sdk-linux-arm64` 之类仓库；Ubuntu apt 的 `aapt`/`aidl`/`zipalign` 是 Android 14 时代旧版、且**没有** `aapt2` 包 → 均不可用。
