# 手机上的 Ubuntu 为什么用 proot，慢在哪

> PocketEnv 手记 · 03
>
> 免 root 在安卓上跑完整 Ubuntu，靠的是 proot。它能装 apt、跑 Gradle、开 sshd，代价是 ptrace 带来的 I/O 开销。这篇讲清楚这套方案怎么工作、慢在哪、边界在哪，以及怎么自己验证。

在本机容器里跑过一次 `find /usr/share/doc`。584 个文件，原生 0.68 秒，proot 里 10 秒，差了 14.8 倍。

这个数字不能直接当成真机常态。那台容器的 seccomp 加速没有生效，走的是全量 ptrace 的降级路径，属于最慢的情况。但它足够说明一件事，手机上的 Ubuntu 慢，通常慢在系统调用和文件路径上，不在 CPU 算力上。

## 一、为什么是 proot

想在普通安卓 App 里跑 Linux，能选的路线其实不多。

`chroot` 要 root，直接出局。QEMU 整机模拟在 stock Android 上拿不到 KVM，只能走 TCG 软件翻译，公开测量慢 8 到 12 倍，交互体验没法用。Android 13 起有 AVF，也就是 pKVM 虚拟化，性能和隔离都最好，但相关 API 是系统级接口，需要受限权限，第三方商店 APK 拿不到。Termux 加 proot-distro 是常见答案，可它的包管理、文件布局和 Ubuntu 不是一回事，智能体跑进去常要额外调教。

proot 的位置在中间。它用 `ptrace` 截住 guest 进程的系统调用，把路径改写后再放行，配合 `-0` 模拟 root，让一个普通 App 拥有一个看起来完整的 Ubuntu 根文件系统。glibc、apt、dpkg、sshd、JDK、Gradle 都能跑，APK 本身仍然只要几 MB。

代价也在这里。每一次带路径的系统调用都要停一下，这个停顿就是性能开销的来源。

还有个容易被忽略的限制。rootfs 必须放在应用私有存储里，因为共享存储的 FUSE 不支持符号链接和执行权限。文件管理器想访问，得靠应用自己开一个只读的 SAF 入口，`/root` 除外。

## 二、一次系统调用要过几道手

PocketEnv 启动 guest 时，交给 proot 的参数大致是这些。

- `-L`，修正符号链接 `lstat` 返回的大小。
- `--kill-on-exit`，proot 退出时清掉 guest 进程。
- `-0`，用 fake_id0 模拟 root。
- `--rootfs` 和 `--cwd=/root`，指定根文件系统和工作目录。
- 一组 `-b`，把 `/system`、`/apex`、`/dev`、`/proc`、`/sys`、`/sdcard` 这些目录映射进去。
- 最后用 `env -i` 重建干净的环境变量，不继承宿主 App 的进程环境。

如果设备存储拒绝创建硬链接，proot 还会加上 `--link2symlink`，用符号链接模拟硬链接，把模拟出来的链接集中放到 rootfs 下的 `/.l2s` 目录。dpkg 依赖硬链接，这一步在部分机型上是必需的。

真正花时间的是中间的路径翻译。一个 guest 进程调用 `open`、`stat`、`execve`，proot 都要停下来，逐段解析路径，做一次或多次 `lstat`、`readlink`、`stat`，再写回寄存器继续跑。

仓库里整理过四类主要开销。

- 停点次数。带路径的系统调用都要停。`find` 的停点里，升级前有 57% 是 `close(2)`。
- 路径逐组件解析。每个路径组件都要查一次，`-0` 模式下 fake_id0 还会多一次 `stat`。
- 缺失文件探测。`statx` 失败时，旧版本会把整条路径再翻译一遍。构建工具很喜欢探测不存在的文件。
- 进程启动。`execve` 要逐字搬运 auxv、逐个读 ELF program header。上游测过，100 次 fork 加 exec 会产生 3 万次 `process_vm_readv`。

所以纯 CPU 计算受影响很小。外部基准里，proot 5.4.0 的纯 CPU 和编译大约是原生的 1.06 倍。文件系统遍历、`git status`、`tar` 这类 I/O 操作，差距能到数倍到数十倍。

## 三、慢在哪，什么时候有感觉

把外部基准和仓库里的容器实测放在一起看，大概是这样。

- 外部基准，proot 5.4.0 加 seccomp，Alpine，8 核 arm64 虚拟机，非 Android。文件系统、树遍历、git 的几何平均是原生的 7.44 倍，`find /usr` 33.9 倍，`git status` 22.3 倍，`tar + cp + rm` 10.4 倍。系统调用和进程派生平均 4.57 倍，纯 CPU 和编译 1.06 倍，冷启动 2.60 倍。
- 本机容器，aarch64，7 核，Android 13 内核 `5.15.194-android13`，`rootfs=/`（guest 路径等于宿主路径，属于偏保守的简化），proot `v5.1.107.105` 加 `-0`，seccomp 未生效的降级路径。`find` 14.8 倍，`tar` 8.9 倍，Python 遍历 `os.stat` 6.1 倍。

这些数字只能看量级，不能当承诺。外部基准用的是更老的 proot，没包含 2026 年 11 月的优化批次。本机容器测的是最慢的降级路径，真机在 seccomp 生效时应该会好一些。仓库里目前还缺一组真机基准，这一点得说清楚。

日常体感最明显的是这些操作。

- `apt install` 解包、`npm install` 装依赖。
- `git status`、大仓库的 `git diff`。
- `find /`、`tar` 打大包。
- Gradle 构建里的文件扫描和依赖处理。

纯编译和跑测试反而没那么夸张，CPU 还是那个 CPU。

另一个坑是 seccomp 加速会静默降级。proot 默认尝试安装 seccomp 过滤器，失败时不会报错，直接退回全量 ptrace。代码里那个错误返回值被丢弃了。用户只会觉得「今天怎么特别卡」，日志里什么也没有。

排查方法有两个。在启动 proot 的一侧，对比设置 `PROOT_NO_SECCOMP=1` 和默认配置下同一条命令的耗时，如果差不多，说明本来就在走降级路径。或者打开 `PROOT_VERBOSE=1`，看有没有打印 `ptrace acceleration ... enabled`。这两个办法都来自仓库文档，真机上各机型的开启比例还没统计过。

## 四、升级和运行时的几个坑

proot 从 `v5.1.107.91` 升到 `v5.1.107.105` 时，踩到的坑比想象中多。

- `proot` 和 `loader` 必须成对替换。`.105` 把 64 位 loader 的固定映射地址从 `0x2000000000` 改成了 `0x5400000000`，只换 `libproot.so` 不换 loader，guest 命令直接起不来，报 `the loader was not found or doesn't work`。验证时用 `readelf -l` 看 `LOAD` 段的 `p_vaddr`。
- 16KB 页设备要看 ELF 自身的 `p_align`。Termux `.deb` 里 32 位 loader 的对齐还是 `0x1000`，不满足 Android 15+ 的 16KB 页要求。AGP 打包时的重对齐只改 zip 内偏移，不改 ELF 头。PocketEnv 只发 arm64，暂时不触发，但以后要发 32 位就得自己重编。
- 退出码变了。`.105` 让程序被信号杀死时按 shell 惯例退出 `128 + N`，比如 `kill -TERM` 是 143。界面上的失败提示要跟着改，别把用户主动取消显示成「退出码 1」。
- `/.l2s` 是符号链接环重灾区。写增量备份脚本时，`find /` 会把 `/.l2s` 里的模拟硬链接也枚举出来，交给 tar 后满屏 `Too many levels of symbolic links`。脚本跑了近 4 分钟，归档涨到 2.9G，最后失败，还留了一个损坏的归档。修法是在 excludes 和 find 剪枝里都排除 `/.l2s`，并且用 trap 清理半成品。

这些坑都记在 `docs/pitfalls/` 里，现象、根因、解法都在。

## 五、边界在哪

proot 不是万能的。

- Docker 和内核级虚拟化跑不了。proot 做的是用户态的系统调用重定向，不是内核隔离，容器里再套容器别指望。
- 只支持 arm64-v8a。x86 设备或没有 arm64 的老设备用不了。
- 重 I/O 的任务会慢。`find`、`tar`、`git status`、Gradle 的文件扫描都算。
- 第一次安装必须联网下载 rootfs。rootfs 不随 APK 分发，装好之后环境和项目都能离线用。
- 适配 Android 8 到 Android 17。更老的系统不在支持范围里。

仓库里评估过替代方案。Cortex 走 `LD_PRELOAD`，没有 ptrace，Apache-2.0，是唯一值得继续看的候选，但工作量在 63 到 100 人日，JDK 和 Gradle 的兼容性还没在真机验证。Appine 的架构、文件模型和 AGPL 许可都不合适，已经排除。proroot 闭源、专有许可、半年没更新，也没有 JDK/Gradle 证据，不作为依赖。

当前随包的是 `v5.1.107.105`。接下来该补的是 seccomp 自检和真机基准，再决定要不要换运行时。拿一个旧版本 proot 去论证「必须换掉」，结论不可靠。

## 六、怎么验证

想自己看，可以按这几步来。下面的 `proot ...` 代表应用里 `Proot.argv()` 拼出的那串参数，手动调用时还要带上 `PROOT_LOADER`、`LD_LIBRARY_PATH` 这些环境变量。

`PROOT_NO_SECCOMP` 和 `PROOT_VERBOSE` 必须加在 proot 进程上。在 guest 终端里写 `PROOT_NO_SECCOMP=1 find ...` 没用，proot 早就启动了，变量只传给了 `find`。图省事的话，可以在调试构建里临时把变量加进 `Proot.environment()`。

```bash
# 看 64 位 loader 的映射地址
readelf -l app/src/main/jniLibs/arm64-v8a/libprootloader.so | grep LOAD

# 对比默认配置和关闭 seccomp 的耗时，变量加在 proot 进程前
time proot ... /bin/bash -c "find /usr -name '*.so' > /dev/null"
time env PROOT_NO_SECCOMP=1 proot ... /bin/bash -c "find /usr -name '*.so' > /dev/null"

# 看 seccomp 加速有没有生效，日志在 stderr，stdout 丢掉
env PROOT_VERBOSE=1 proot ... /bin/bash -c "true" 2>&1 >/dev/null | grep 'ptrace acceleration'

# 检查备份里有没有混进 l2s
tar -tf backup.tar.gz | grep '\.l2s' | head
```

更完整的推导和数据在仓库里。

- `docs/reports/proot-replacement.md`，开销来源、升级收益、替代方案评估和实测数据。
- `docs/pitfalls/proot-runtime.md`，升级踩坑和排查方法。
- `docs/pitfalls/backup-tar-l2s-loop.md`，`/.l2s` 符号链接循环。
- `docs/HLD.md`，容器边界和关键设计决策。

**PocketEnv 手记 03**

上一篇，[屠龙少年终成恶龙——开源项目的反叛、收编与再分叉](./2026-12-22-屠龙少年终成恶龙.md)。

下一篇，[手机上的编程智能体，卡住它的往往不是模型](./2026-12-26-手机上的编程智能体卡在哪.md)。

PocketEnv 项目地址

- 码云 https://gitee.com/li_yu_jiang/PocketEnv
- GitHub https://github.com/liyujiang-gzu/PocketEnv

本文案例截至 2026 年 12 月。性能数字来自仓库文档，真机表现以实际设备为准。

---

### 发布备注（不发正文）

**系列**

PocketEnv 手记 · 03

**标题备选**

- 手机上的 Ubuntu 为什么用 proot，慢在哪
- 免 root 跑 Ubuntu，proot 的开销到底花在哪
- 手机上跑 find 慢了十几倍，问题出在 ptrace

**摘要**

PocketEnv 用 proot 在免 root 的安卓上跑完整 Ubuntu。它能装 apt、跑 Gradle、开 sshd，代价是 ptrace 带来的 I/O 开销。这篇讲清楚开销从哪来、实测数字怎么读、哪些坑已经踩过，以及怎么自己验证。

**标签**

Android、Ubuntu、Linux、proot、ptrace、PocketEnv、开源

**配图建议**

- 开头用 `site/public/assets/img/screens/1.jpg`，rootfs 下载安装页
- 「一次系统调用要过几道手」配一张 proot 路径改写示意图
- 「升级和运行时的几个坑」配终端报错截图或 `readelf` 输出截图
- 结尾用 `site/public/assets/img/screens/4.jpg`，系统设置页
