# Playwright Chromium 在 arm64 上的版本兼容风险

> 记录时间：2026-12-22。来源：用户在另一项目的实测经验，供 PocketEnv 升级 Playwright 或排查 E2E 失败时参考。

## 现象

- **Chromium**：Playwright 分发的最新版 Chromium 在 arm64（Android proot Ubuntu）上跑不起来；**老版本才行**。具体起作用的版本边界未在 PocketEnv 实测，待真机验证。
- **Firefox**：arm64 上正常，已作为 Playwright 首装后的推荐浏览器（配置菜单默认路径）。

## PocketEnv 的现状（2026-12-22）

- 安装只装 CLI（`ubox-install npm playwright`），不下载浏览器。
- 浏览器由「环境 → Playwright → 配置」菜单按「浏览器 × 源」下载（npmmirror 镜像 / 官方源）：`playwright install --with-deps <browser>`。
- 三个浏览器统一按无头自动化使用：Chromium 只装无头 shell（`--only-shell`，避开完整版在 arm64 上的兼容风险，headless 跑 E2E 足够）；Firefox / WebKit 无独立 shell 组件，安装标准构建、运行时默认无头。
- 首装不绑定任何浏览器，用户在配置菜单按需下载。

## 后续验证清单

- [ ] 在真机（arm64 proot Ubuntu）验证无头 shell 可用：`playwright install --only-shell chromium && playwright screenshot about:blank /tmp/a.png`。
- [ ] 若无头 shell 也不可用：评估锁定 Playwright 版本（npm 包固定旧版）或引导用户改用 Firefox/WebKit；不要在 UI 上承诺 Chromium 可用。
- [ ] 升级 Playwright（npm 包大版本）后重新走一遍本清单。
- [ ] npmmirror 镜像（`https://cdn.npmmirror.com/binaries/playwright`）对 builds 子路径的版本覆盖度待实测，缺文件时 playwright 报 404 直接失败，可改官方源。
