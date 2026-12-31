#!/bin/sh
#
# 升级/安装随包 proot 动态库（Termux 分支）。幂等：同版本直接跳过。
#
# 从 Termux 包索引解析最新（或指定）proot 版本，下载对应 .deb，解包提取
# bin/proot + libexec/proot/loader 成对替换 app/src/main/jniLibs/arm64-v8a/。
#
# 升级经验（见 docs/pitfalls/proot-runtime.md，.91 → .105 → .107）：
#   - proot 二进制与 loader 必须同一版本成对替换；LOADER_ADDRESS 版本间会变，
#     只换一个会启动报 "the loader was not found or doesn't work"。
#   - .deb 的 bin/proot 与 loader 已是 16KB 对齐（p_align=0x4000）；loader32 是
#     4KB，PocketEnv 只发 arm64 且 loader32 地址跨版本未变，保留不换。
#   - .so 文件保持 644 入库；运行时由 Android 解压到 nativeLibraryDir 自动设可执行位，
#     容器里验证 --version 前需临时 chmod 755。
#   - .deb 内 Termux 硬编码路径无害（Proot.environment() 注入 LD_LIBRARY_PATH 优先）。
#
# 用法：
#   ./scripts/setup-proot.sh [版本]   # 升级到指定版本（默认 Termux 包索引最新）
#   ./scripts/setup-proot.sh --check  # 只校验已装版本与 16KB 对齐，不下载
#
set -eu

ROOT_DIR=$( cd -P "$( dirname "$0" )/.." >/dev/null 2>&1 && printf '%s\n' "$PWD" )
JNI="$ROOT_DIR/app/src/main/jniLibs/arm64-v8a"
TERMUX_PACKAGES="https://packages.termux.dev/apt/termux-main/dists/stable/main/binary-aarch64/Packages"

log() { printf '%s\n' "$*"; }
warn() { printf '%s\n' "$*" >&2; }
die() { warn "$*"; exit 1; }

# 从 Termux 包索引解析指定包的最新 Version 与 Filename
# 用法: termux_latest <pkg> -> "version|filename"; 无则空
termux_latest() {
  curl -fsSL --connect-timeout 20 --max-time 60 "$TERMUX_PACKAGES" 2>/dev/null \
    | awk -v pkg="$1" '
        /^Package: / { in_pkg = ($2 == pkg); next }
        in_pkg && /^Version: / { v = $2 }
        in_pkg && /^Filename: / { f = $2; print v "|" f; exit }
      '
}

# 校验 ELF 首个 PT_LOAD 的 p_align（16KB 对齐检查）
check_align() {
  python3 - "$1" <<'PY'
import struct, sys
p = sys.argv[1]
d = open(p, "rb").read()
phoff = struct.unpack_from("<Q", d, 32)[0]
es = struct.unpack_from("<H", d, 54)[0]
n = struct.unpack_from("<H", d, 56)[0]
for i in range(n):
    o = phoff + i * es
    if struct.unpack_from("<I", d, o)[0] == 1:  # PT_LOAD
        align = struct.unpack_from("<Q", d, o + 48)[0]
        print(align)
        sys.exit(0)
print(0)
PY
}

# proot 引用的 libtalloc 未定义符号集合
talloc_needed() {
  readelf -Ws "$1" 2>/dev/null | grep -E "_talloc_" | awk '{print $8}' | sort -u
}

# 现有 libtalloc.so 是否缺少 proot 需要的 talloc 符号；缺则返回缺失符号数
talloc_missing() {
  [ -f "$JNI/libtalloc.so" ] || { printf '0'; return; }
  local have
  have=$( readelf -Ws "$JNI/libtalloc.so" 2>/dev/null | grep -E "_talloc_" | awk '{print $8}' | sort -u )
  local miss=0
  for s in $( talloc_needed "$1" ); do
    if ! printf '%s\n' "$have" | grep -q "^${s}$"; then
      miss=$(( miss + 1 ))
    fi
  done
  printf '%s' "$miss"
}

# 读已装版本（容器里 proot 缺 .so.2/so 软链命名，临时补；真机由运行时处理）
current() {
  chmod 755 "$JNI/libproot.so" 2>/dev/null || return 1
  local ver
  ln -sf libtalloc.so "$JNI/libtalloc.so.2" 2>/dev/null || true
  ln -sf libandroidshmem.so "$JNI/libandroid-shmem.so" 2>/dev/null || true
  ver=$( LD_LIBRARY_PATH="$JNI" "$JNI/libproot.so" --version 2>/dev/null \
         | grep -oE '5\.1\.107\.[0-9]+' | head -n1 )
  chmod 644 "$JNI/libproot.so"
  rm -f "$JNI/libtalloc.so.2" "$JNI/libandroid-shmem.so"
  printf '%s' "$ver"
}

if [ "${1:-}" = "--check" ]; then
  [ -f "$JNI/libproot.so" ] || die "缺少 $JNI/libproot.so"
  local_ver=$( current )
  [ -n "$local_ver" ] || warn "容器内无法运行 proot --version（缺运行库），跳过版本读取；以文件对齐为准"
  [ -n "$local_ver" ] && log "已装版本: $local_ver"
  log "loader 对齐: libproot.so=$(check_align "$JNI/libproot.so"), libprootloader.so=$(check_align "$JNI/libprootloader.so")"
  exit 0
fi

target=${1:-}
if [ -z "$target" ]; then
  meta=$( termux_latest proot ) || die "无法解析 Termux 包索引，请检查网络或指定版本"
  [ -n "$meta" ] || die "Termux 包索引中未找到 proot"
  target=${meta%%|*}
  debs_url="https://packages.termux.dev/apt/termux-main/$(echo "${meta#*|}" | sed 's/^\///')"
else
  # 指定版本：也从索引取文件名（避免猜 URL）
  meta=$( termux_latest proot ) || die "无法解析 Termux 包索引"
  fname=$( echo "${meta#*|}" | sed 's/.*\///' | sed "s/[0-9.]*/\*&/; s/\.aarch64\.deb/.aarch64.deb/; s/5\.1\.107\.[0-9]*/$target/" )
  debs_url="https://packages.termux.dev/apt/termux-main/pool/main/proot/$fname"
fi

log "目标版本: $target"

# 幂等：同版本直接跳过
if [ -f "$JNI/libproot.so" ] && [ "$(current)" = "$target" ]; then
  log "已是 $target，无需升级。"
  exit 0
fi

tmp=$( mktemp -d )
trap 'rm -rf "$tmp"' EXIT

log "下载 $debs_url"
curl -fsSL --connect-timeout 20 --retry 3 --max-time 300 -o "$tmp/proot.deb" "$debs_url" \
  || die "下载失败"

log "解包并提取 bin/proot + loader"
dpkg-deb -x "$tmp/proot.deb" "$tmp/x"
# .deb 内 Termux 路径形如 ./data/data/com.termux/files/usr/bin/proot
bin="$tmp/x/data/data/com.termux/files/usr/bin/proot"
loader="$tmp/x/data/data/com.termux/files/usr/libexec/proot/loader"
[ -f "$bin" ] || die "解包后未找到 bin/proot"
[ -f "$loader" ] || die "解包后未找到 loader"

# 16KB 对齐校验（.deb 的 bin/proot 与 loader 应为 0x4000）
al=$( check_align "$bin" )
al_l=$( check_align "$loader" )
[ "$al" -ge 16384 ] || warn "警告: proot 的 PT_LOAD p_align=$al 不足 16KB（应 0x4000）"
[ "$al_l" -ge 16384 ] || warn "警告: loader 的 PT_LOAD p_align=$al_l 不足 16KB"

# 同步 libtalloc：proot 引用的 talloc 符号若现有 libtalloc.so 缺失（如 .105→.107
# 新增 _talloc_zero_array_size_t），则从 Termux 下载最新 libtalloc 一并替换。
if [ "$( talloc_missing "$bin" )" -gt 0 ]; then
  log "检测到现有 libtalloc.so 缺少本版 proot 需要的 talloc 符号，同步升级 libtalloc。"
  tmeta=$( termux_latest libtalloc ) || die "无法解析 libtalloc 版本"
  [ -n "$tmeta" ] || die "Termux 包索引未找到 libtalloc"
  tver=${tmeta%%|*}
  turl="https://packages.termux.dev/apt/termux-main/$(echo "${tmeta#*|}" | sed 's/^\///')"
  log "下载 libtalloc $tver ($turl)"
  curl -fsSL --connect-timeout 20 --retry 3 --max-time 300 -o "$tmp/talloc.deb" "$turl" \
    || die "libtalloc 下载失败"
  dpkg-deb -x "$tmp/talloc.deb" "$tmp/tx"
  tso=$( find "$tmp/tx" -name "libtalloc.so.*" -type f | sort -V | tail -n1 )
  [ -n "$tso" ] || die "解包后未找到 libtalloc.so"
  [ "$( check_align "$tso" )" -ge 16384 ] || warn "警告: libtalloc 的 PT_LOAD p_align 不足 16KB"
  cp "$tso" "$JNI/libtalloc.so"
  chmod 644 "$JNI/libtalloc.so"
  log "  libtalloc 已更新到 $tver"
fi

# 同步 libandroid-shmem：proot 依赖 libandroid-shmem.so；若 Termux 最新与现有不同则替换。
smeta=$( termux_latest libandroid-shmem ) || die "无法解析 libandroid-shmem 版本"
if [ -n "$smeta" ]; then
  sver=${smeta%%|*}
  surl="https://packages.termux.dev/apt/termux-main/$(echo "${smeta#*|}" | sed 's/^\///')"
  curl -fsSL --connect-timeout 20 --retry 3 --max-time 300 -o "$tmp/shmem.deb" "$surl" \
    || die "libandroid-shmem 下载失败"
  dpkg-deb -x "$tmp/shmem.deb" "$tmp/sx"
  sso=$( find "$tmp/sx" -name "libandroid*.so" -type f | head -n1 )
  [ -n "$sso" ] || die "解包后未找到 libandroid-shmem.so"
  if [ -f "$JNI/libandroidshmem.so" ] && cmp -s "$sso" "$JNI/libandroidshmem.so"; then
    log "  libandroid-shmem 已是最新 $sver，无需更新。"
  else
    [ "$( check_align "$sso" )" -ge 16384 ] || warn "警告: libandroid-shmem 的 PT_LOAD p_align 不足 16KB"
    cp "$sso" "$JNI/libandroidshmem.so"
    chmod 644 "$JNI/libandroidshmem.so"
    log "  libandroid-shmem 已更新到 $sver"
  fi
fi

# 替换（保持 644；容器验证 --version 时临时 755）
cp "$bin" "$JNI/libproot.so"
cp "$loader" "$JNI/libprootloader.so"
chmod 644 "$JNI/libproot.so" "$JNI/libprootloader.so"

# 验证
log "替换完成，验证:"
log "  version: $(current)"
log "  loader 对齐: $(check_align "$JNI/libprootloader.so")"
log "已更新 libproot.so + libprootloader.so 到 $target"
log "更新 docs/pitfalls/proot-runtime.md 与 docs/RID.md 的版本记录后提交。"
