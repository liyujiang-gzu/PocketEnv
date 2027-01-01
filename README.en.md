# PocketEnv

> **The full-chain `agentic development environment` (ADE) on your phone.** A ~3 MB APK that unpacks into a real Ubuntu 24.04 development machine — a dozen-plus agents and CLIs, multiple databases and the common language runtimes, installed on demand. No root, no Termux, no VM, no PC.

[![Release](https://img.shields.io/github/v/release/liyujiang-gzu/PocketEnv?label=Release&color=F28C52&style=flat-square)](https://github.com/liyujiang-gzu/PocketEnv/releases/latest)
[![Android 10+](https://img.shields.io/badge/Android-10%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#)
[![ARM64](https://img.shields.io/badge/CPU-ARM64-5B8DEF?style=flat-square)](#)
[![APK 3 MB](https://img.shields.io/badge/APK-3%20MB-lightgrey?style=flat-square)](#)
[![License](https://img.shields.io/badge/License-MulanPSL--2.0-8B7CF6?style=flat-square)](LICENSE)

[简体中文](README.md) | English

## Why PocketEnv

There are several ways to code on a phone. Each has a price:

- **Termux + proot-distro**: you install and configure everything yourself, and the package layout is not Ubuntu's, so coding agents usually need extra coaching on how "this environment is a bit different". Tinkering for people in a hurry, and a turn-off for beginners.
- **Single-agent launchers**: such as DSHA — the agent itself can usually switch models, but its interaction model, toolchain and account system belong to one vendor. Want to switch from OpenCode to CodeBuddy Code to take advantage of a limited-time free model? You have to install another app and set up the environment all over again.
- **Remote PC or cloud host**: that machine has to stay on, or your code lives on a cloud provider's machine. For indie developers and founders that is a monthly bill; for students it means real-name registration first, then paying month by month.
- **Desktop-style distros**: such as Andronix — once VNC/X11 is up, package size and memory jump a tier and phone resource usage spikes; in fact, coding agents do not really need a graphical desktop.

PocketEnv's trade-off: **complete environment, light install, no vendor lock-in.**

- **A roughly 3 MB APK**: the Ubuntu rootfs is downloaded on demand on first launch; comparable projects usually ship tens to hundreds of megabytes.
- **A dozen-plus agents and CLIs**: coding agents include OpenCode, Claude Code, Codex, Antigravity CLI, Copilot CLI, Kilo Code, Kiro CLI, Grok Build, CodeBuddy Code, Qoder CLI (CN/EN), Trae CLI, QwenCode, MiMoCode and CodeWhale, plus DeepSeek Harness and Pi as agent runtimes, and Open Code Review and AI Novel CLI for code review and long-form writing; free tiers both in China and abroad are included, with no app switch needed to change agents.
- **Databases on device**: MySQL, PostgreSQL and Redis run directly on the phone, so backend work does not need a second machine.
- **Termux's official terminal-view** underneath, emulating a PTY, so full-screen programs such as vim, htop and agent TUIs render correctly.
- **It builds itself.** Since 2026.0.0, every public release has been edited, tested, built, packaged and verified on a real phone inside PocketEnv.
- **Full project workflows.** The complete Android (Kotlin) and Vue 3 (TypeScript) pipelines — new project, edit, test, build, package — are ready today; SpringBoot 4 (Java) and Wails 3 (Go) verification is on the way.

## Technical approach

- Modern stack: OpenJDK 17, Gradle 9.9.3, AGP 9.5.3, Kotlin 2.4.21, Compose BOM 2026.09.00, Navigation 3, SplashScreen API
- Engineering discipline: dependency locking, signing v2/v3, R8 minify, unit tests, Robolectric, JaCoCo, Spotless/ktlint, Git hooks, eval gates (EVALS.md)
- Google's recommended architecture: MainActivity, Compose with MutableState, ViewModel with StateFlow, viewModelScope, Repository, DataStore

## Who is it for?

- **Freelancers and entrepreneurs** who do not carry a laptop, or do not want to carry one just for a build, and need to keep coding, run tests, do Git work and direct AI agents in the toilet, on the commute, while traveling or waiting for a client.
- **Students and Linux beginners** who want a complete Ubuntu environment to practice the command line, install packages and work on projects, with recoverable installs, backup/restore/reset and clear failure messages.
- **Developers who review AI-written code themselves**: dispatch tasks to agents in isolated worktrees, then inspect per-file diffs and commit only what you select in the Git sidebar — you stay in control of the code.

## Features

| Category | Feature | Details |
| --- | --- | --- |
| Environment | Ubuntu 24.04 container | A complete Ubuntu 24.04 running on Android; no root, no Termux, no virtual machine, no remote PC; supports Android 10 (API 29) through Android 17 (API 37), arm64-v8a only |
| Environment | Rootfs download from selected sources | A ~3 MB APK; on first launch the rootfs is downloaded from built-in mirrors or a custom URL and unpacked, with SHA-256 verification; the rootfs archive can be exported to the public backup folder |
| File sharing | Two-way file access | Inside Ubuntu, `/sdcard` maps to app-specific storage; once enabled, file managers can browse Ubuntu files via SAF (`/root` is writable, everything else read-only); public `Download/backups` is the fixed host backup folder |
| Terminal | Multi-session terminal | Based on Termux's official terminal-view with session switching, restart and exit; extra keys ESC/TAB/SHIFT/CTRL/ALT, ⏎/⌫/⌦, /, -, arrow keys, HOME, END, SIGINT; detected links open in the built-in browser |
| Network | SSH and HTTP | SSH with password/public-key login, LAN address and connection command, logs, and screen-lock keep-alive; HTTP via nginx with configurable port, document root and reverse proxy, plus logs |
| Appearance & language | Themes and I18N | Chinese / English / follow system (Chinese by default); dark / light / follow system themes apply instantly, with the CLI terminal canvas and code editor colors following along |
| Projects | Project workbench | Create projects from Vue 3 (TypeScript), Android (Kotlin) and HyperFrames (HTML) templates; Git clone, import from SD card, rename, delete and export as tar.gz/zip; run a project or generate a release package, and launch installed coding agents directly on a project |
| Projects | Dispatch and task workbench | Dispatch tasks to agents over the Agent Client Protocol (currently supports OpenCode and DeepSeek Harness): automatically creates a worktree from a base branch, runs in an isolated copy and produces a diff; tasks are grouped into needs-decision / needs-review / in-progress / done, with event stream and stop control |
| Git | Source control sidebar | VS Code-style: file tree with added / modified / deleted / renamed / conflicted states, per-file diffs, long-press to stage, unstage, discard, rename or delete by status; commit selected files, view commit history with full patches for individual commits, undo a commit, and search by file name or content |
| Git | Git configuration | clone / pull / push / log, repository init, remote URL and default branch configuration, HTTPS credential management (stored locally), and commit identity |
| Editor | Built-in code editor | Syntax highlighting, autocomplete, line numbers, word wrap, read-only protection, font size adjustment, switchable color and language schemes, and a two-row quick-symbol bar; UTF-8 text only, 1 MB file limit |
| Runtimes | Languages and build tools | One-tap install/reinstall/uninstall for Node.js 22/24/26, Python 3.12–3.15 (with uv), OpenJDK 17/21, Go 1.27, PHP 8 (with Composer), Rust, C/C++, pnpm, Maven 3, Gradle 9, GNU Make and Aster; multiple default versions and download sources selectable |
| Runtimes | Client and dev tools | Android SDK 36/37, Android NDK 31, Playwright (Chromium / Firefox / WebKit), Gitea, nginx, dnsmasq, mkcert and more, installed and uninstalled on demand |
| Databases | On-device databases | One-tap install for MySQL 8, PostgreSQL and Redis; MySQL and PostgreSQL support configuring a default account, and uninstalling lets you keep or remove user data |
| Agents | Agent install & management | 19 agents and CLIs in total: runtimes DeepSeek Harness and Pi; coding agents OpenCode, Claude Code, Codex CLI, Antigravity CLI, Copilot CLI, Kilo Code, Kiro CLI, Grok Build, CodeBuddy Code, Qoder CLI (CN/EN), Trae CLI, QwenCode, MiMoCode and CodeWhale; business agents Open Code Review and AI Novel CLI; install, update and uninstall (optionally removing configuration data) |
| Extensions | Workflows and skill packs | Workflows: Superpowers and HyperFrames video rendering; skill packs: engineering quality inspection, design aesthetics, reuse governance, questioning and compliance review; installed to `~/.agents/skills` or as global npm packages, with install, update and uninstall |
| Extensions | MCP connectors | Image generation, 3D modeling, web search, browser automation and video editing; registered with or removed from selected agents, with configurable API key, search region, browser and video storage path |
| Data | Backup, restore and reset | Incremental backup of added/modified files and the installed package list to `Download/backups/ubuntu-delta-*.tar.gz` (build outputs excluded automatically); restore overwrites files of the same name; reset back to Ubuntu Base (optionally downloading the rootfs archive first); app upgrades do not reset your environment |
| Settings | Mirrors and updates | Switch APT / NPM / PyPI / Go / Rust / Android SDK mirrors and GitHub acceleration nodes; silent update checks on the About page with Gitee / GitHub release links; built-in privacy policy, terms of service and third-party open-source licenses (`generateLicenseReport`) |

## Screenshots

> Screenshots may change as versions evolve; the actual running build is authoritative.

<table>
  <tr><td><img src="site/public/screens/1.jpg" alt="Ubuntu rootfs download" /></td></tr>
  <tr><td><img src="site/public/screens/2.jpg" alt="Projects" /></td></tr>
  <tr><td><img src="site/public/screens/3.jpg" alt="Coding agent" /></td></tr>
  <tr><td><img src="site/public/screens/4.jpg" alt="Basic settings" /></td></tr>
  <tr><td><img src="site/public/screens/5.jpg" alt="Toolkit settings" /></td></tr>
  <tr><td><img src="site/public/screens/6.jpg" alt="Agent settings" /></td></tr>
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
3. Follow the wizard to switch the APT mirror and install common tools and Git, then optionally install Node.js, Python and one coding agent.
4. Open the project screen, use a coding agent on a project, dispatch a task → review.

### Browsing Ubuntu from a file manager

Enable filesystem access in Settings, then open any SAF-capable file manager (the system Files app, MT Manager, …). A storage entry named "PocketEnv" or "口袋环境" appears.

- Everything except `/root/` is read-only
- `/root/` supports create, edit, delete and rename — handy for moving files in and out
- The rootfs must stay in app-internal storage: `/sdcard` is FUSE and supports neither symlinks nor the execute bit
- Inside the guest, `/sdcard` points to app-specific storage; public `Download/backups` is exported by the app as the fixed host backup folder (for backups and import/export)

### SSH

Enable SSH in Settings:

- Password login
- Public-key authentication
- LAN address display

While SSH is on, the app holds a CPU wake lock and a Wi-Fi lock, so connections survive screen lock. Also disable battery optimization for PocketEnv, or Android's Doze may suspend networking and drop the connection.

## Licensing

> Compliance note: this project links the GPL-licensed proot dynamic library, and the host app does not isolate processes, so it risks being treated as a derivative work rather than an aggregate. GPL is viral: even if you ship only the binary and copy no source, distributing it obliges you to provide the complete corresponding source.

- **PocketEnv's own code**: [MulanPSL-2.0](LICENSE), the Chinese-language license prevailing (see `LICENSE`).
- **libproot.so / libprootloader.so / libprootloader32.so**: extracted from the Termux package (`proot_5.1.107.107`) by `scripts/setup-proot.sh`, unmodified, GPL-2.0 license (see `assets/licenses/proot-COPYING.txt`). Distributing the APK requires providing the [corresponding source](https://github.com/termux/proot/archive/refs/tags/v5.1.107.107.zip), also shown on the in-app "Third-party licenses" detail page. Community edition dependency only; the Pro edition replaces it with a new engine.
- **libtalloc.so / libandroidshmem.so**: extracted from Termux packages (`libtalloc_2.6.0`, `libandroid-shmem_0.7`) by `scripts/setup-proot.sh`, required by the bundled proot. Community edition dependency only; the Pro edition does not need them.
- **Other bundled components** keep their own licenses; the top-level MulanPSL-2.0 does not relicense them.

Run `./gradlew generateLicenseReport` to enumerate every dependency (including transitive ones) and native library packaged into the APK. The output is written to [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) and is also available in-app under Settings → Third-party licenses.

## Copyright

Copyright © 2026 PocketEnv (口袋环境). gzu-liyujiang (1032694760@qq.com) and All Contributors. Licensed under [MulanPSL-2.0](LICENSE).
