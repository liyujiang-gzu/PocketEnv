# https://just.systems/man/zh/
# PocketEnv 统一入口：环境自检、本地复现 CI、按模块执行。
# 用法：just（列出）｜just doctor｜just ci｜just app::test｜just site::build
# 需要 just >= 1.31（模块特性已稳定）；环境页安装项走官方 arm64 预编译包。

set shell := ["bash", "-cu"]

# 应用模块：Android 构建、测试、静态检查与打包（模块文件归口 just/）
mod app 'just/app.just'

# 官网模块：站点构建、测试与 E2E（模块文件归口 just/）
mod site 'just/site.just'

# 列出全部配方（默认）
default:
    @just --list

# 环境自检：构建与测试所需的工具链
doctor:
    #!/usr/bin/env bash
    set -uo pipefail
    missing=0
    ok() { printf '  ✓ %s\n' "$1"; }
    bad() { printf '  ✗ %s\n' "$1"; missing=1; }
    warn() { printf '  ⚠ %s\n' "$1"; }

    printf '==> PocketEnv 环境自检\n'

    # just 模块 1.31 起稳定；Ubuntu 24.04 apt 的 1.21 无法解析 mod，需用环境页装的官方版
    if command -v just >/dev/null 2>&1; then
      version="$(just --version | sed 's/^just //')"
      major="${version%%.*}"
      minor="${version#*.}"
      minor="${minor%%.*}"
      if [ "$major" -gt 1 ] || { [ "$major" -eq 1 ] && [ "$minor" -ge 31 ]; }; then
        ok "just $version"
      else
        bad "just $version（需要 >= 1.31，请从环境页重装 Just）"
      fi
    else
      bad "just（未安装，请在环境页安装 Just）"
    fi

    for cmd in git python3 npm java; do
      if command -v "$cmd" >/dev/null 2>&1; then ok "$cmd"; else bad "$cmd（未安装）"; fi
    done

    if command -v java >/dev/null 2>&1; then
      line="$(java -version 2>&1 | head -n1)"
      case "$line" in
        *'"17.'* | *'"21.'*) ok "java 主版本 17/21" ;;
        *) warn "java 版本可能不受支持：$line（建议 17 或 21）" ;;
      esac
    fi

    if [ -x ./gradlew ]; then ok "./gradlew"; else bad "./gradlew（缺失或不可执行）"; fi

    if python3 -c 'import yaml' >/dev/null 2>&1; then
      ok "PyYAML（EVALS 门禁）"
    else
      bad "PyYAML（pip install -r evals/requirements.txt）"
    fi

    if [ -n "${ANDROID_HOME:-}" ] || grep -qs '^sdk.dir=' local.properties; then
      ok "Android SDK"
    else
      warn "Android SDK 未配置（local.properties 的 sdk.dir 或 ANDROID_HOME）"
    fi

    # site 构建生成宣传海报依赖中文字体，CI 会先装 fonts-noto-cjk
    if command -v fc-list >/dev/null 2>&1 && [ -n "$(fc-list :lang=zh 2>/dev/null)" ]; then
      ok "中文字体（site 海报）"
    else
      warn "中文字体缺失（site 构建需要，如 apt install fonts-noto-cjk）"
    fi

    if [ "$missing" -ne 0 ]; then
      printf '\n缺少必需项，请补齐后再运行 just ci。\n'
      exit 1
    fi
    printf '\n环境就绪，可以运行 just ci。\n'

# 本地一键复现 CI：aapt2 适配 → Lint → 官网构建 → 单测 → Debug APK（含 EVALS 门禁）
ci:
    #!/usr/bin/env bash
    set -euo pipefail
    just app::setup
    just app::lint
    just site::build
    just app::test
    just app::apk
