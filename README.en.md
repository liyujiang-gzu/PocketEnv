# PocketEnv

> **A complete agentic development environment in your pocket.** A ~3 MB APK that unpacks into a real Ubuntu 24.04 — ten agents, three databases and the common language runtimes, installed on demand. No root, no Termux, no VM, no PC.

[![Release](https://img.shields.io/github/v/release/liyujiang-gzu/PocketEnv?label=Release&color=F28C52&style=flat-square)](https://github.com/liyujiang-gzu/PocketEnv/releases/latest)
[![Android 8+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#)
[![ARM64](https://img.shields.io/badge/CPU-ARM64-5B8DEF?style=flat-square)](#)
[![APK 3 MB](https://img.shields.io/badge/APK-3%20MB-lightgrey?style=flat-square)](#)
[![License](https://img.shields.io/badge/License-MulanPSL--2.0-8B7CF6?style=flat-square)](LICENSE)

[简体中文](README.md) | English

## Why PocketEnv

There are several ways to code on a phone. Each has a price:

- **Termux + proot-distro**: you install and configure everything yourself, and the package layout is not Ubuntu's, so coding agents usually need extra coaching.
- **Single-agent launchers**: switching model vendor means switching app, and agents with free tiers in your region are out of reach.
- **Remote PC or cloud host**: that machine has to stay on, or your code is not in your hands.
- **Desktop-style distros**: once VNC/X11 is up, package size and memory jump a tier — and a coding agent does not need a desktop.

PocketEnv's trade-off: **complete environment, light install, no vendor lock-in.**

- **A roughly 3MB APK**: The Ubuntu rootfs is downloaded on first launch. Comparable projects ship tens to hundreds of megabytes.
- **Ten agents**: OpenCode, Claude Code, Codex, Gemini CLI, Antigravity CLI, Copilot CLI, Kilo Code, CodeBuddy Code and QwenCode — including those with free tiers in China — plus Open Code Review for AI code review.
- **Databases on device**: MySQL, PostgreSQL and Redis run locally, so backend work does not need a second machine.
- **Termux's official terminal-view** underneath, so full-screen programs such as vim, htop and agent TUIs render correctly.
- **It builds itself.** Since 2026.0.0, every public release has been edited, tested, built, packaged and verified on a real phone inside PocketEnv.
- **Full project workflows.** The complete Android (Kotlin) and Vue 3 (TypeScript) pipelines — new project, edit, test, build, package — are ready today; SpringBoot 4 (Java) and Wails 3 (Go) verification is on the way.

## Technical approach

- Modern stack: OpenJDK 17, Gradle 9.9.3, AGP 9.5.3, Kotlin 2.4.21, Compose BOM 2026.09.00, Navigation 3, SplashScreen API
- Engineering discipline: dependency locking, signing v2/v3, R8 minify, Robolectric, JaCoCo, Spotless/ktlint, eval gates (EVALS.md)
- Google's recommended architecture: thin Activity, Compose with MutableState, ViewModel with StateFlow, viewModelScope, Repository, DataStore

## Features

- A complete Ubuntu 24.04 environment on Android
- Android 8 (API 26) through Android 17 (API 37)
- No root, no Termux, no virtual machine, no remote server
- Ubuntu rootfs downloaded on demand from a configurable mirror
- Android apps can browse the Ubuntu filesystem, and vice versa
- Built-in SSH server for LAN access; sessions survive screen lock
- I18N with Chinese as the default; one-tap switching to China-friendly mirrors (APT, NPM, PyPI and more)
- Appearance themes (dark / light / follow system) that apply instantly; status-bar icons, terminal canvas and the editor's default color scheme follow the UI depth
- Reset to a base system, plus incremental backup and restore
- Multiple sessions and terminal extra keys (ESC/TAB/SHIFT/CTRL/ALT, ⏎/⌫/⌦, /, -, arrow keys, HOME, END and SIGINT)
- VS Code-style Git source control: a file tree marked added / modified / deleted / renamed, per-file diffs, long-press to stage, unstage, discard, rename or delete by status, and an inline commit box that commits only staged changes — plus commit history with full patches for individual commits and file/content search, making agent-written code easy to review
- Project rename, Git operations (clone/pull/commit/push/log), HTTPS credential management, commit identity and default branch settings, plus Vue 3 / Android project templates
- Built-in code editor with syntax highlighting, autocomplete, read-only protection and the usual editing tools; switchable color and language schemes, with a quick-symbol bar at the bottom
- One-tap installs for JavaScript/TypeScript, Python, Java/Kotlin, Go, PHP, Rust and C/C++ runtimes, plus Composer, Maven, Gradle, Android SDK 36/37, Android NDK, Playwright and Gitea
- One-tap installs for OpenCode, Claude Code, Codex, Gemini CLI, Antigravity CLI, Copilot CLI, Kilo Code, CodeBuddy Code and QwenCode coding agents, plus Open Code Review for AI code review
- Installable engineering skill packs: superpowers (including the Chinese edition), brooks-lint, jscpd, impeccable
- MCP connectors for image generation, 3D modeling, web search and browser automation (gen-image, sculta-3d, ai-search-mcp, playwright-mcp), registered with or removed from selected agents
- One-tap installs for MySQL, PostgreSQL and Redis, with configurable default accounts for MySQL and PostgreSQL

## Screenshots

> Screenshots may lag behind releases; the installed build is authoritative.

<table>
  <tr><td><img src="site/public/screens/1.jpg" alt="Ubuntu rootfs download" /></td></tr>
  <tr><td><img src="site/public/screens/2.jpg" alt="Projects" /></td></tr>
  <tr><td><img src="site/public/screens/3.jpg" alt="Coding agent" /></td></tr>
  <tr><td><img src="site/public/screens/4.jpg" alt="Settings" /></td></tr>
  <tr><td><img src="site/public/screens/5.jpg" alt="Toolchain setup" /></td></tr>
  <tr><td><img src="site/public/screens/6.jpg" alt="Agent management" /></td></tr>
</table>

## Build

```bash
# Debug APK (the rootfs is downloaded at runtime, so no bundled assets are needed)
./gradlew assembleDebug
```

**Requirements:**
- OpenJDK 17+
- Kotlin 2.x
- Gradle 9.9.3 (AGP 9.5.3)
- Android SDK 37 (buildTools 37.0.0)

## Getting started

### First launch

1. Install the APK (Gitee releases and GitHub Releases) and open the app.
2. Wait for the rootfs download and extraction to finish (about 1–10 minutes, depending on the device).
3. Follow the wizard to switch the APT mirror and install common commands, network tools and Git, then optionally install Node.js, Python and one coding agent.
4. Open the project screen and start a coding agent on a project.

### Browsing Ubuntu from a file manager

Enable filesystem access in Settings, then open any SAF-capable file manager (the system Files app, MT Manager, …). A storage entry named "PocketEnv" appears.

- Everything except `/root/` is read-only
- `/root/` supports create, edit, delete and rename — handy for moving files in and out
- The rootfs must stay in app-internal storage: `/sdcard` is FUSE and supports neither symlinks nor the execute bit
- Inside the guest, `/sdcard` points to app-specific storage; public `Download/backups` is exported by the app, and older backups are discovered after authorizing the backup folder in Settings

### SSH

Enable SSH in Settings:

- Password login
- Public-key authentication
- LAN address display

While SSH is on, the app holds a CPU wake lock and a Wi-Fi lock, so connections survive screen lock. Also disable battery optimization for PocketEnv, or Android's Doze may suspend networking and drop the connection.

## Licensing

> Compliance note: this project links the GPL-licensed proot dynamic library, and the host app does not isolate processes, so it risks being treated as a derivative work rather than an aggregate. GPL is viral: even if you ship only the binary and copy no source, distributing it obliges you to provide the complete corresponding source.

- **PocketEnv's own code**: [MulanPSL-2.0](LICENSE), the Chinese-language license prevailing (see `LICENSE`).
- **ubuntu-box baseline code**: MIT, as declared by the upstream repository (see `assets/licenses/DSHA-LICENSE.txt`).
- **libproot.so / libprootloader.so / libprootloader32.so**: [proot](https://github.com/proot-me/proot) from the Termux fork (`v5.1.107.105`), GPL-2.0 (see `assets/licenses/proot-COPYING.txt`). Distributing the APK requires providing the [corresponding source](https://github.com/termux/proot/archive/refs/tags/v5.1.107.105.zip).
- **libtalloc.so**: same origin as DSHA; the upstream repository marked it "LGPL family; exact binary revision unverified", verified here as LGPL-3.0.
- **libandroidshmem.so**: same origin as DSHA; marked "unknown origin/license for this original binary" upstream, verified here as BSD 3-Clause.
- **Termux terminal-view and libtermux.so**: same origin as DSHA, Apache 2.0 (see `assets/licenses/Termux-terminal-Apache-2.0.txt`). Unmodified upstream v0.118.0.
- **Other bundled components** keep their own licenses; the top-level MulanPSL-2.0 does not relicense them.

Run `./gradlew generateLicenseReport` to enumerate every dependency (including transitive ones) and native library packaged into the APK. The output is written to [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) and is also available in-app under Settings → Third-party licenses.

## Copyright

Copyright © 2026 PocketEnv (口袋环境), gzu-liyujiang (1032694760@qq.com), Licensed under [MulanPSL-2.0](LICENSE).
