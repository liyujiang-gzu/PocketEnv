# proot 升级与运行时踩坑（`.91 → .105 → .107`）★ 升级最坑

> 返回 [index.md](index.md)
>
> 背景：把随包 proot 从 Termux 分支 `v5.1.107.91` 升到 `v5.1.107.107`。这两版之间 64 位 loader 的固定映射地址变了，**只换 `libproot.so` 不换 loader 会启动失败**。逐条记下升级时查到的坑（真机运行时行为标「需真机验证」）。

---

## 坑 1：只换 `libproot.so` 不换 loader，启动即失败

**现象**：

```
the loader was not found or doesn't work.
```

任何 guest 命令都起不来，proot 自身 `--version` 正常。

**根因**：`.105` 把 64 位 loader 的固定映射地址改了：

| 版本 | `LOADER_ADDRESS`（`src/arch.h`，64 位） |
|---|---|
| `.91` | `0x2000000000` |
| `.105` | `0x5400000000` |

proot 在 `ptrace(PTRACE_POKEDATA)` 阶段按编译期常量去找 loader 入口。**`proot` 二进制和 `loader` 必须用同一个版本编出来**，单独换一个就会地址错位。

**解法**：`libproot.so` + `libprootloader.so` **成对替换**。升级脚本里用同一份 `.deb` 解包，别手工混版本。

**验证**：

```bash
readelf -l app/src/main/jniLibs/arm64-v8a/libprootloader.so | grep LOAD
# .105 应看到 p_vaddr = 0x5400000000；.91 是 0x2000000000
```

> 32 位 loader 地址 `.91 → .105` **没变**（都是 `0x20000000`），所以现有 `libprootloader32.so` 可以保留；PocketEnv 只发 arm64，本来也不触发。

---

## 坑 2：`.deb` 产物是 16KB 对齐，但 32 位 loader 不是

**现象**：升级后 64 位正常，但若把 `.deb` 里的 `loader32` 也一起换进来，32 位路径在 Android 15+ 的 16KB 页设备上可能 `exec format error`。

**根因**：Termux `.deb` 的产物对齐情况并不一致：

| 文件 | `PT_LOAD p_align` | 满足 16KB |
|---|---|---|
| `bin/proot`（`.105`） | `0x4000` | ✅ |
| `libexec/proot/loader`（`.105`） | `0x4000` | ✅ |
| `libexec/proot/loader32`（`.105`） | `0x1000`（4KB） | ❌ |

Android 15+ 的 16KB 页设备要求 `.so` 的 `p_align ≥ 0x4000`。**AGP 打包时的重对齐只改 zip 内偏移，不改 ELF 自身 `p_align`**，所以运行时加载仍读 ELF 头。

**解法**：只替换 `proot` + 64 位 `loader`；`libprootloader32.so` 保留现有 16KB 对齐版本（地址未变，兼容）。若未来要发 32 位，得自己用 `-Wl,-z,max-page-size=16384` 重编 `loader32`。

**验证**：

```bash
python3 - <<'PY'
import struct
for p in ["libproot.so", "libprootloader.so"]:
    d = open(p, "rb").read()
    phoff = struct.unpack_from("<Q", d, 32)[0]
    es = struct.unpack_from("<H", d, 54)[0]
    n = struct.unpack_from("<H", d, 56)[0]
    for i in range(n):
        o = phoff + i * es
        if struct.unpack_from("<I", d, o)[0] == 1:  # PT_LOAD
            print(p, hex(struct.unpack_from("<Q", d, o + 48)[0]))
            break
PY
# 期望：libproot.so 0x4000，libprootloader.so 0x4000
```

---

## 坑 3：seccomp 加速静默降级，性能差一个量级且无告警

**现象**：同一台设备、同一份 rootfs，`find /` 有时 2 秒、有时 20 秒；`tar` 打包从几十秒变几分钟。日志里没有任何提示。

**根因**：proot 默认尝试安装 seccomp 过滤器（只对 111 个系统调用设停点，其中 33 个要求 exit 停点）。安装失败时**静默降级**为全量 ptrace——`src/tracee/event.c` 里就是 `(void) enable_syscall_filtering`，错误被丢弃。降级后每个 `close(2)`、`stat(2)` 都停一次，`find` 的停点里 57% 是 `close`。

**解法**：

- 升级到 `.105`：`48c903d` 让 `close` 不再停、`32defc0` 让 fake_id0 复用 lstat、`c071fbd` 让 statx 仅在 `ENOSYS/EPERM` 时模拟，都是直接砍停点的提交。
- 自己验证是否降级：`PROOT_NO_SECCOMP=1` 与默认耗时接近，说明当前走的是全量 ptrace 降级路径（本机容器实测 9.91 s vs 9.98 s）。
- 真机排查：对比 `find` 耗时，或在 proot 启动日志里找 seccomp 相关输出。

**验证**：升级前后在同一设备跑同一组命令（`find /usr -name '*.so'`、`tar -cf /dev/null /usr`、`stat` 循环），记录耗时。

> 本机容器（Android 13 内核、seccomp 未生效的降级路径）实测：`find` 14.8×、`tar` 8.9×、`stat` 6.1×。**这是降级路径的数字，不能当真机常态**；真机需在 seccomp 生效的设备上重测。

---

## 坑 4：退出码从 proot 自己退，变成 `128 + N`

**现象**：用户按「终止」中断长任务，或 guest 程序被信号杀死时，界面上原本显示「命令失败（退出码 1）」，升级后变成「命令失败（退出码 130）」之类。

**根因**：`.105` 的 `4f19ecf` 让 proot 在程序被信号杀死时按 shell 惯例退出 `128 + N`（N 为信号编号），而不是 proot 自己直接退。`Proot.ensureSuccess()` 会把非 0 当失败抛 `IOException`，文案里带的就是这个码。

**解法**：

- 行为本身是**修正**（符合 shell 惯例），不要改回。
- 检查 `RunningCommand.kt` 的取消路径文案、`SshManager.kt` 按 cmdline 匹配 sshd 的清理逻辑，确认没有硬编码「退出码 1」。
- 若界面需要区分「用户取消」与「程序崩溃」，用 `128 + N` 反查信号名，而不是猜。

**验证**：真机上用 `kill -TERM` 杀 guest 进程，确认退出码是 `143`（128+15）而不是 `1`。

---

## 坑 5：`.deb` 产物带 Termux 硬编码路径，但**无害**

**现象**：`readelf -d libproot.so` 看到 `DT_RUNPATH=/data/data/com.termux/files/usr/lib`，这是 Termux 的私有路径，APK 里不存在。

**根因**：Termux 打包时把默认 loader 路径和库搜索路径写死进二进制。

**为什么无害**：`Proot.environment()` 已注入 `LD_LIBRARY_PATH=<rootfs>/lib:<nativeLibraryDir>`，**优先于 `DT_RUNPATH`**；`PROOT_LOADER` 也显式指向 `nativeLibraryDir` 里的 `libprootloader.so`。所以 Termux 路径永远不会被用到。

**验证**：

```bash
readelf -d libproot.so | grep -E "RUNPATH|RPATH"
# 看到 Termux 路径是正常的，不需要 patchelf 改
```

---

## 坑 6：容器里验证 `libproot.so` 要手动 `chmod`

**现象**：在开发容器里直接跑 `./libproot.so --version` 报 `Permission denied`。

**根因**：仓库里的 `.so` 是 644（Git 不保留可执行位），但 APK 打包后由 Android 解压到 `nativeLibraryDir` 时会设可执行位。容器里没有这一步。

**解法**：验证前 `chmod 755 libproot.so`，验完改回 `644`。**不要**把可执行位提交进仓库——`jniLibs` 里的文件保持 644 即可。

**验证**：

```bash
chmod 755 libproot.so
LD_LIBRARY_PATH=/path/to/libtalloc-dir ./libproot.so --version
# 应打印 5.1.107.107
chmod 644 libproot.so
```

---

## 坑 7：`.107` 需同步升级 libtalloc（新增 talloc 符号）

**现象**：仅把 `libproot.so` + `libprootloader.so` 换成 `.107` 后，容器里 `proot --version` 报：

```
CANNOT LINK EXECUTABLE "libproot.so": cannot locate symbol
"_talloc_zero_array_size_t" referenced by ".../libproot.so"
```

**根因**：`.105 → .107` 之间 proot 开始引用 `_talloc_zero_array_size_t`，而现有 `libtalloc.so`（`.105` 时代，早先标「无需重编」）**不含此符号**。pitfall 文档记录的「`.105` 无需重编 talloc」不再适用于 `.107`。

**解法**：同步升级 `libtalloc.so` 到 Termux 最新 `2.6.0`（含该符号，16KB 对齐）。`scripts/setup-proot.sh` 已内置此逻辑：下载 proot 后比对 `_talloc_*` 未定义符号，缺失即自动下载最新 libtalloc 一并替换。

**验证**：
```bash
readelf -Ws libtalloc.so | grep -c _talloc_zero_array_size_t   # ≥1
```

---

## 坑 8：libandroid-shmem 也随 proot 走，检查同版本

**现象**：proot `.107` 依赖 `libandroid-shmem.so`；若只升 proot/talloc 而 shmem 落后，运行时同样可能 `cannot locate symbol`。

**解法**：`scripts/setup-proot.sh` 会下载 Termux 最新 `libandroid-shmem`（当前 `0.7`），与现有 `libandroidshmem.so` `cmp` 比对，不同才替换。当前现有已是最新 `0.7`（14432 字节），一般无需更新。

