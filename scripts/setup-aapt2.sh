#!/bin/sh
#
# 按 CPU 架构为 Gradle 配置 aapt2。
#
# Linux aarch64 上官方 build-tools 只带 x86_64 工具，AGP 默认的 Maven aapt2
# 也无法执行；必须改用 SDK 中替换过的原生 arm64 aapt2，并通过 Gradle 属性
# android.aapt2FromMavenOverride 指向它。AGP 只认 Gradle 属性（-P 或
# gradle.properties），没有公开的运行时注入接口，因此本脚本写入用户级
# ~/.gradle/gradle.properties，而不是改项目构建脚本。
#
# 其他平台不做任何修改。重复执行是幂等的。
#
# 用法：
#   ./scripts/setup-aapt2.sh

set -eu

PROP_NAME=android.aapt2FromMavenOverride
ROOT_DIR=$( cd -P "$( dirname "$0" )/.." >/dev/null 2>&1 && printf '%s\n' "$PWD" )

log() { printf '%s\n' "$*"; }
warn() { printf '%s\n' "$*" >&2; }

arch=$( uname -m )
os=$( uname -s )

case "$os/$arch" in
  Linux/aarch64 | Linux/arm64) ;;
  *)
    log "当前平台 $os/$arch 无需适配 aapt2，跳过。"
    exit 0
    ;;
esac

# 1) 定位 Android SDK：local.properties 的 sdk.dir > ANDROID_HOME > ANDROID_SDK_ROOT
sdk_dir=
if [ -f "$ROOT_DIR/local.properties" ]; then
  sdk_dir=$(
    sed -n 's/^[[:space:]]*sdk\.dir[[:space:]]*=[[:space:]]*//p' "$ROOT_DIR/local.properties" \
      | tr -d '\r' | tail -n 1
  )
fi
[ -n "$sdk_dir" ] || sdk_dir=${ANDROID_HOME:-}
[ -n "$sdk_dir" ] || sdk_dir=${ANDROID_SDK_ROOT:-}

if [ -z "$sdk_dir" ] || [ ! -d "$sdk_dir/build-tools" ]; then
  warn "未找到 Android SDK，请设置 local.properties 的 sdk.dir 或 ANDROID_HOME / ANDROID_SDK_ROOT。"
  exit 1
fi

# 2) 选最高版本且真正能在本机执行的 aapt2（自动跳过 x86_64 残留）
aapt2=
for bt in $( ls -1 "$sdk_dir/build-tools" 2>/dev/null | sort -r ); do
  candidate="$sdk_dir/build-tools/$bt/aapt2"
  [ -x "$candidate" ] || continue
  if "$candidate" version >/dev/null 2>&1; then
    aapt2=$candidate
    break
  fi
done

if [ -z "$aapt2" ]; then
  warn "未找到可在本机执行的 aapt2；请先在 $sdk_dir/build-tools/<ver>/ 放入 arm64 版 aapt2。"
  exit 1
fi

# 3) 幂等写入用户级 gradle.properties
gradle_home=${GRADLE_USER_HOME:-$HOME/.gradle}
props="$gradle_home/gradle.properties"
mkdir -p "$gradle_home"

tmp=$( mktemp )
if [ -f "$props" ]; then
  # 删除旧的实际值与注释示例，保留其余配置
  grep -v -E "^[[:space:]]*#?[[:space:]]*android\.aapt2FromMavenOverride[[:space:]]*=" "$props" > "$tmp" || true
fi
printf '%s=%s\n' "$PROP_NAME" "$aapt2" >> "$tmp"
mv "$tmp" "$props"

log "已配置 aapt2：$aapt2"
log "写入：$props"
log "现在可直接运行 ./gradlew assembleRelease"
