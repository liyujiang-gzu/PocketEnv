# 三、增量备份 tar 符号链接循环：`/.l2s`（proot link2symlink）★ 运行时最坑

> 返回 [index.md](index.md)
>
> 背景：给口袋环境写增量备份脚本 `ubox-backup`——打包 Ubuntu Base 之上新增/改动的文件。首次真机运行，扫描、打包跑了近 4 分钟、归档涨到 2.9G，最后却 `归档失败`。

**现象**：`tar --no-recursion -czf ... -T files` 报满屏：

```
tar: /.l2s/.l2s.tmp_obj_bk2tJG0001: Cannot open: Too many levels of symbolic links
...
tar: Exiting with failure status due to previous errors
归档失败
```

且残留一个 2.9G 的**损坏**归档（无 `.sha256`），白跑一趟。

**根因**：当 Android 存储拒绝创建硬链接时（SELinux 策略，`Proot.hardlinksSupported()` 探测失败），proot 会启用 `--link2symlink`——用**符号链接模拟硬链接**（`dpkg` 依赖硬链接）。它把模拟出的链接集中写到 rootfs 下的 `.l2s` 目录（`-b` bind 进容器、`PROOT_L2S_DIR` 指向它），链接目标是宿主绝对路径：

```
.l2s.index0001 -> /data/.../rootfs/.l2s/.l2s.index0001.0001
```

`/.l2s` 于是既是 bind mount 点、又塞满这类链接。`find /` 照常枚举出这些路径（不在任何虚拟目录黑名单里），交给 tar 后，tar 解引用时撞上链接环，报 `Too many levels`。脚本原本排除了 `/proc`、`/sys`、`/dev`、`/sdcard` 等虚拟/挂载目录，**偏偏漏了 `/.l2s` 这个 proot 私有目录**。

**解法**：在 `ubox-backup` 的两处都补上 `/.l2s`——excludes 清单（供 awk 过滤）和 find 剪枝条件（`-o -path /.l2s`）。另加固 `trap ... EXIT INT TERM HUP`，中断时连半成品归档一起清理。

**验证**：修复后重跑，备份顺利完成，`sha256sum -c` 通过、`tar -t` 列出 76907 条目、归档内 0 条 `l2s` 记录。

> 教训：
> 1. **proot 环境里 `find /` 并不「干净」**。除常规虚拟文件系统（`/proc`、`/sys`、`/dev`），还要主动排除 proot 自建目录 `/.l2s`——它是符号链接环的重灾区，任何「遍历全盘打包/统计」的脚本都会踩。
> 2. **「成功跑很久再失败」比「立刻失败」更贵**。归档 2.9G 才报错，说明错误在打包末端才暴露。写遍历类脚本，先把必然要跳过的路径想全（挂载点、运行时私有目录），或先 `find` 干跑确认清单无异常路径，再进 tar。
> 3. **失败要能自清理**。长任务中途失败若留下半成品（这里是损坏的 2.9G 归档），既占空间又容易被误当有效备份。用 trap 兜底清理，产物只在校验通过后落地。
