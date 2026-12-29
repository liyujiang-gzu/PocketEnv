/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */
package cn.qqtheme.pocketenv.runtime.container

import android.content.Context
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructStat
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.BackupPaths
import cn.qqtheme.pocketenv.shared.util.Io
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes

/**
 * Ubuntu rootfs 的目录布局、首次解压和每次启动前的修正。
 *
 * <p>rootfs 外置（不打进 APK），首次启动按需远程下载到应用私有目录；解压自下载好的
 * gzip tarball，不再读取 APK 内置资产。
 */
class Rootfs(
    context: Context,
) {
    @JvmField
    val base: File = File(context.filesDir, "ubox")

    @JvmField
    val rootfs: File = File(base, "rootfs")

    @JvmField
    val lib: File = File(base, "lib")

    @JvmField
    val tmp: File = File(base, "tmp")

    /** 持久化安装状态文件：放在 rootfs 外，重置半删残留目录或进程被杀时仍能判定真实状态。 */
    @JvmField
    val installState: File = File(base, INSTALL_STATE_FILE)

    fun isInstalled(): Boolean {
        val state = if (installState.isFile) read(installState).trim() else null
        if (state == STATE_RESETTING) return false
        // 状态文件存在时必须是 installed；缺失仅为升级前老环境，按目录布局兼容识别
        if (state != null && state != STATE_INSTALLED) return false
        return File(rootfs, MARKER).isFile && File(rootfs, "bin/bash").exists()
    }

    /** rootfs 已解压但初始化未完成：用于应用被杀/重启后回到初始化步骤。 */
    fun isSetupPending(): Boolean = isInstalled() && File(rootfs, SETUP_MARKER).isFile

    /** 把宿主绝对路径（如终端会话 `/proc/pid/cwd`）换算为 guest 内路径；不在 rootfs 内返回 null。
     * 宿主与 rootfs 均按规范路径比较，避免 `/data` 与 `/data/user/0` 符号链接别名不一致。 */
    fun toGuestPath(host: String): String? =
        try {
            toGuestPath(rootfs.canonicalPath, File(host).canonicalPath)
        } catch (error: IOException) {
            null
        }

    /** guest 路径（`~/` 或 `/...`）换算为 rootfs 内的宿主文件；拒绝越界路径。 */
    fun hostPath(guestPath: String): File = hostPath(rootfs, guestPath)

    /** rootfs 解压完成后调用，标记初始化待完成。 */
    @Throws(IOException::class)
    fun markSetupPending() {
        write(File(rootfs, SETUP_MARKER), "1")
    }

    /** 初始化完成或用户跳过后调用；随 rootfs 一起删除，重置环境时自动失效。 */
    fun clearSetupPending() {
        File(rootfs, SETUP_MARKER).delete()
    }

    fun interface Progress {
        fun update(
            stage: String,
            done: Long,
            total: Long,
        )
    }

    /** 从已下载的 tarball 解压到临时目录，全部完成后再替换，中途失败不会留下半套环境。 */
    @Throws(IOException::class)
    fun install(
        context: Context,
        tarball: File,
        progress: Progress,
    ) {
        val staging = File(base, "rootfs.staging")
        deleteRecursively(staging)
        if (!staging.mkdirs()) throw IOException("无法创建 $staging")

        val total = tarball.length()
        val hardlinks = ArrayList<Array<String>>()
        val directoryModes = ArrayList<Pair<File, Int>>()
        extractArchive(context, tarball, staging, total, hardlinks, directoryModes, progress)
        progress.update(context.getString(R.string.settings_install_configuring), total, total)
        applyHardlinks(staging, hardlinks)
        applyDirectoryModes(directoryModes)
        configure(staging)
        writeBaseManifest(context, staging)
        write(File(staging, MARKER), "Ubuntu 24.04")
        commitStaging(staging)
    }

    /** 解压 tar 到 staging，收集硬链接与目录 mode 供后续阶段处理。 */
    @Throws(IOException::class)
    private fun extractArchive(
        context: Context,
        tarball: File,
        staging: File,
        total: Long,
        hardlinks: MutableList<Array<String>>,
        directoryModes: MutableList<Pair<File, Int>>,
        progress: Progress,
    ) {
        CountingInputStream(BufferedInputStream(FileInputStream(tarball), BUFFER_SIZE)).use { counted ->
            TarArchiveInputStream(GzipCompressorInputStream(counted)).use { tar ->
                val buffer = ByteArray(BUFFER_SIZE)
                var lastReport = 0L
                var entry = tar.nextTarEntry
                while (entry != null) {
                    extractEntry(tar, entry, staging, buffer, hardlinks, directoryModes)
                    // 设备节点、FIFO 在 proot 里由宿主 /dev 提供，直接跳过
                    if (counted.count - lastReport > PROGRESS_REPORT_BYTES) {
                        lastReport = counted.count
                        progress.update(
                            context.getString(R.string.settings_install_extracting),
                            counted.count,
                            total,
                        )
                    }
                    entry = tar.nextTarEntry
                }
            }
        }
    }

    /** 解压单个 tar 条目：目录、软链、硬链与普通文件；越界路径直接跳过。 */
    @Throws(IOException::class)
    private fun extractEntry(
        tar: TarArchiveInputStream,
        entry: TarArchiveEntry,
        staging: File,
        buffer: ByteArray,
        hardlinks: MutableList<Array<String>>,
        directoryModes: MutableList<Pair<File, Int>>,
    ) {
        val name = normalize(entry.name) ?: return
        val target = File(staging, name)
        when {
            entry.isDirectory -> {
                mkdirs(target)
                directoryModes.add(Pair(target, entry.mode))
            }
            entry.isSymbolicLink -> {
                // 目标解析后逃出 rootfs（如过多 ..）时跳过，避免链接指向宿主任意位置
                val linkTarget = symlinkTarget(name, entry.linkName) ?: return
                mkdirs(target.parentFile)
                target.delete()
                symlink(linkTarget, target)
            }
            entry.isLink -> {
                normalize(entry.linkName)?.let { hardlinks.add(arrayOf(it, name)) }
            }
            entry.isFile -> {
                mkdirs(target.parentFile)
                target.delete()
                FileOutputStream(target).use { out ->
                    var n = tar.read(buffer)
                    while (n != -1) {
                        out.write(buffer, 0, n)
                        n = tar.read(buffer)
                    }
                }
                chmod(target, fileMode(entry.mode))
            }
        }
    }

    /** 回填硬链接；文件系统不支持时退回复制，保留可执行位。 */
    @Throws(IOException::class)
    private fun applyHardlinks(
        staging: File,
        hardlinks: List<Array<String>>,
    ) {
        for (link in hardlinks) {
            val source = File(staging, link[0])
            val target = File(staging, link[1])
            mkdirs(target.parentFile)
            target.delete()
            try {
                Files.createLink(target.toPath(), source.toPath())
            } catch (denied: IOException) {
                copyFile(source, target)
            } catch (unsupported: UnsupportedOperationException) {
                copyFile(source, target)
            }
        }
    }

    /** 目录 mode 延后到全部条目解压后再套用，避免后续写文件被只读权限挡住。 */
    private fun applyDirectoryModes(directoryModes: List<Pair<File, Int>>) {
        for (directory in directoryModes) {
            chmod(directory.first, dirMode(directory.second))
        }
    }

    /** 原子启用新环境：先落重置中再删除旧目录，最后标记已安装并 rename。 */
    @Throws(IOException::class)
    private fun commitStaging(staging: File) {
        // 替换前先落重置中：删除旧环境半途失败也不会被当成已安装
        write(installState, STATE_RESETTING)
        deleteRecursively(rootfs)
        // 先标记已安装再启用新目录：rename 失败时 rootfs 不存在仍判定未安装
        write(installState, STATE_INSTALLED)
        if (!staging.renameTo(rootfs)) throw IOException("无法启用新的 rootfs")
    }

    /** 只在首次安装时写入，之后归用户管理。 */
    @Throws(IOException::class)
    private fun configure(root: File) {
        val resolv = File(root, "etc/resolv.conf")
        resolv.delete() // 原本是指向 systemd-resolved 的符号链接
        write(resolv, "nameserver 223.5.5.5\nnameserver 8.8.8.8\nnameserver 1.1.1.1\n")
        write(
            File(root, "etc/hosts"),
            "127.0.0.1 localhost\n::1 localhost ip6-localhost ip6-loopback\n",
        )
        // proot 里没有真正的 setgroups/setuid，apt 降权到 _apt 会失败
        write(
            File(root, "etc/apt/apt.conf.d/99ubox"),
            "APT::Sandbox::User \"root\";\nAcquire::Retries \"3\";\n",
        )
        val tmpDir = File(root, "tmp")
        mkdirs(tmpDir)
        chmod(tmpDir, STICKY_ALL_RWX)
    }

    /** 记录 Ubuntu Base 基线文件的类型、大小和 mtime，供增量备份识别被改动的 Base 文件。 */
    @Throws(IOException::class)
    private fun writeBaseManifest(
        context: Context,
        root: File,
    ) {
        val out = StringBuilder()
        val dirs = java.util.TreeSet<String>()
        for (line in readAsset(context).split("\n")) {
            var path = line.trim()
            if (path.isEmpty()) continue
            var slash = path.indexOf('/')
            while (slash > 0) {
                dirs.add(path.substring(0, slash))
                slash = path.indexOf('/', slash + 1)
            }
            try {
                val stat: StructStat = Os.lstat(File(root, path).absolutePath)
                val type: Char =
                    if (OsConstants.S_ISDIR(stat.st_mode)) {
                        'd'
                    } else if (OsConstants.S_ISLNK(stat.st_mode)) {
                        'l'
                    } else if (OsConstants.S_ISREG(stat.st_mode)) {
                        'f'
                    } else {
                        continue
                    }
                out
                    .append(type)
                    .append('\t')
                    .append(if (type == 'd') 0 else stat.st_size)
                    .append('\t')
                    .append(if (type == 'd') 0 else stat.st_mtime)
                    .append('\t')
                    .append(path)
                    .append('\n')
            } catch (missing: ErrnoException) {
                // 基线清单与当前环境存在版本差异时，个别路径可能不存在
            }
        }
        for (dir in dirs) out.append("d\t0\t0\t").append(dir).append('\n')
        write(File(root, "usr/local/lib/ubox/base-manifest.txt"), out.toString())
    }

    /** 把应用进程的补充组写进 /etc/group，否则 bash 会反复提示 cannot find name for group ID。 */
    @Throws(IOException::class)
    private fun addAndroidGroups(root: File) {
        val gids = LinkedHashSet<String>()
        FileInputStream("/proc/self/status").use { `in` ->
            for (line in String(Io.readAllBytes(`in`), StandardCharsets.UTF_8).split("\n")) {
                if (line.startsWith("Groups:")) {
                    for (gid in line.substring(7).trim().split("\\s+".toRegex())) {
                        if (gid.isNotEmpty()) gids.add(gid)
                    }
                }
            }
        }
        gids.add((android.os.Process.myUid() % 100000).toString())
        val group = StringBuilder()
        val gshadow = StringBuilder()
        val known = groupGids(read(File(root, "etc/group")))
        for (gid in gids) {
            if (known.contains(gid)) continue
            group
                .append("aid_")
                .append(gid)
                .append(":x:")
                .append(gid)
                .append(":root\n")
            gshadow.append("aid_").append(gid).append(":*::root\n")
        }
        append(File(root, "etc/group"), group.toString())
        append(File(root, "etc/gshadow"), gshadow.toString())
    }

    /** 每次启动会话前执行：刷新随 APK 更新的脚本和兼容文件。 */
    @Throws(IOException::class)
    fun refreshGuestFiles(context: Context) {
        mkdirs(lib)
        mkdirs(tmp)
        val local = File(rootfs, "usr/local/bin")
        writeAsset(context, "guest/ubox-mirror", File(local, "ubox-mirror"), OWNER_RWX_GROUP_OTHER_RX)
        writeAsset(context, "guest/ubox-npm-registry", File(local, "ubox-npm-registry"), OWNER_RWX_GROUP_OTHER_RX)
        writeAsset(context, "guest/ubox-pypi-mirror", File(local, "ubox-pypi-mirror"), OWNER_RWX_GROUP_OTHER_RX)
        writeAsset(context, "guest/ubox-goproxy", File(local, "ubox-goproxy"), OWNER_RWX_GROUP_OTHER_RX)
        writeAsset(context, "guest/ubox-fetch", File(local, "ubox-fetch"), OWNER_RWX_GROUP_OTHER_RX)
        writeAsset(context, "guest/ubox-curl", File(local, "ubox-curl"), OWNER_RWX_GROUP_OTHER_RX)
        linkCurlWrapper(local)
        writeAsset(context, "guest/ubox-node", File(local, "ubox-node"), OWNER_RWX_GROUP_OTHER_RX)
        writeAsset(context, "guest/ubox-python", File(local, "ubox-python"), OWNER_RWX_GROUP_OTHER_RX)
        writeAsset(context, "guest/ubox-rust", File(local, "ubox-rust"), OWNER_RWX_GROUP_OTHER_RX)
        writeAsset(context, "guest/ubox-install", File(local, "ubox-install"), OWNER_RWX_GROUP_OTHER_RX)
        writeAsset(context, "guest/ubox-android-sdk", File(local, "ubox-android-sdk"), OWNER_RWX_GROUP_OTHER_RX)
        writeAsset(context, "guest/ubox-android-ndk", File(local, "ubox-android-ndk"), OWNER_RWX_GROUP_OTHER_RX)
        writeAsset(context, "guest/ubox-sshd", File(local, "ubox-sshd"), OWNER_RWX_GROUP_OTHER_RX)
        writeTemplateAsset(context, "guest/ubox-backup", File(local, "ubox-backup"), OWNER_RWX_GROUP_OTHER_RX)
        writeAsset(context, "guest/ubox-restore", File(local, "ubox-restore"), OWNER_RWX_GROUP_OTHER_RX)
        writeAsset(context, "guest/ubox-release-upgrade", File(local, "ubox-release-upgrade"), OWNER_RWX_GROUP_OTHER_RX)
        if (File("/system/bin/ping").exists()) {
            writeAsset(context, "guest/ping", File(local, "ping"), OWNER_RWX_GROUP_OTHER_RX)
        }
        writeAsset(
            context,
            "guest/node-compat.cjs",
            File(rootfs, "usr/local/lib/ubox/node-compat.cjs"),
            OWNER_RW_GROUP_OTHER_R,
        )
        writeAsset(
            context,
            "guest/ubox-jsonc.cjs",
            File(rootfs, "usr/local/lib/ubox/ubox-jsonc.cjs"),
            OWNER_RW_GROUP_OTHER_R,
        )
        // Gen Image 连接器服务脚本：随 APK 版本化，零 npm 依赖，由启动器以 node 直接执行。
        writeAsset(
            context,
            "guest/gen-image-mcp.cjs",
            File(rootfs, "usr/local/lib/ubox/gen-image-mcp.cjs"),
            OWNER_RW_GROUP_OTHER_R,
        )
        val uboxLib = File(rootfs, "usr/local/lib/ubox")
        writeAsset(context, "guest/base-files.txt", File(uboxLib, "base-files.txt"), OWNER_RW_GROUP_OTHER_R)
        writeAsset(context, "guest/base-packages.txt", File(uboxLib, "base-packages.txt"), OWNER_RW_GROUP_OTHER_R)
        // 旧环境升级后补生成基线清单；新环境在 install 时已生成
        if (!File(uboxLib, "base-manifest.txt").isFile) writeBaseManifest(context, rootfs)
        writeAsset(context, "guest/profile.sh", File(rootfs, "etc/profile.d/ubox.sh"), OWNER_RW_GROUP_OTHER_R)
        writeAsset(context, "guest/motd", File(rootfs, "etc/ubox-motd"), OWNER_RW_GROUP_OTHER_R)
        // 授权（如存储）后应用会获得新的补充组，每次都补齐
        addAndroidGroups(rootfs)
        writeFakeProc()
    }

    fun fakeProc(name: String): File = File(base, "proc/" + name)

    /** Android 10+ 不允许应用读取这些文件，读不到时用假数据绑定过去（与 proot-distro 做法一致）。 */
    @Throws(IOException::class)
    private fun writeFakeProc() {
        write(fakeProc("loadavg"), "0.12 0.07 0.02 2/165 765\n")
        write(
            fakeProc("stat"),
            """
            cpu  1957 0 2877 93280 262 342 254 87 0 0
            cpu0 31 0 226 12027 82 10 4 9 0 0
            intr 63361 0 0 0 0 0 0 0 0 0
            ctxt 38014093
            btime 1694292441
            processes 26442
            procs_running 1
            procs_blocked 0
            softirq 75663 0 5903 6 25375 10774 0 243 11685 0 21677
            """.trimIndent(),
        )
        write(fakeProc("uptime"), "124.08 932.80\n")
        write(fakeProc("version"), "Linux version 6.1.0-ubox (proot) #1 SMP PREEMPT\n")
        write(fakeProc("vmstat"), "nr_free_pages 1743136\nnr_zone_inactive_anon 179281\n")
    }

    @Throws(IOException::class)
    fun delete() {
        // 先持久化重置状态再删目录：半删残留或进程被杀后仍按未安装处理
        write(installState, STATE_RESETTING)
        deleteRecursively(File(base, "rootfs.staging"))
        deleteRecursively(rootfs)
    }

    // ---------------------------------------------------------------- 工具方法

    companion object {
        private const val MARKER = ".ubox-installed"

        /** 持久化安装状态文件名：值见 [STATE_INSTALLED] / [STATE_RESETTING]。 */
        private const val INSTALL_STATE_FILE = ".ubox-install-state"
        internal const val STATE_INSTALLED = "installed"
        internal const val STATE_RESETTING = "resetting"

        /** 600: 所有者读写，组和其他人无权限 -> rw------- */
        private const val ALL_RWX = 511

        /** 644: 所有者读写，组和其他人只读 -> rw-r--r-- */
        private const val OWNER_RW_GROUP_OTHER_R = 420

        /** 700: 所有者读写执行，组和其他人无权限 -> rwx------ */
        private const val OWNER_RWX = 448

        /** 755: 所有者读写执行，组和其他人读执行 -> rwxr-xr-x */
        private const val OWNER_RWX_GROUP_OTHER_RX = 493

        /** 777: 所有者、组、其他人均可读写执行 -> rwxrwxrwx */
        private const val OWNER_RW = 384

        /** 1777: 粘滞位 + 所有人读写执行 -> rwxrwxrwt */
        private const val STICKY_ALL_RWX = 1023

        /** 首装初始化（APT 源、常用工具）尚未完成的标记文件名。 */
        private const val SETUP_MARKER = ".ubox-setup-pending"

        /** 解压缓冲区大小。 */
        private const val BUFFER_SIZE = 1 shl 16

        /** 全局 curl 包装器：资产文件名、软链名与包装器脚本名。 */
        private const val CURL_WRAPPER = "curl"
        private const val CURL_WRAPPER_TARGET = "ubox-curl"

        /** 解压进度节流阈值。 */
        private const val PROGRESS_REPORT_BYTES = 256 * 1024L

        /** tar 普通文件权限：保留可执行位，并保证属主可读写以便后续配置。 */
        internal fun fileMode(mode: Int): Int = (mode and ALL_RWX) or OWNER_RW

        /** tar 目录权限：保留可执行位，并保证属主可读写以容纳后续条目。 */
        internal fun dirMode(mode: Int): Int = (mode and ALL_RWX) or OWNER_RWX

        /** POSIX 权限位到 NIO 权限集合的映射（Android API 26+ 与 JVM 通用）。 */
        private val POSIX_PERMISSIONS =
            listOf(
                0b100000000 to java.nio.file.attribute.PosixFilePermission.OWNER_READ,
                0b010000000 to java.nio.file.attribute.PosixFilePermission.OWNER_WRITE,
                0b001000000 to java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE,
                0b000100000 to java.nio.file.attribute.PosixFilePermission.GROUP_READ,
                0b000010000 to java.nio.file.attribute.PosixFilePermission.GROUP_WRITE,
                0b000001000 to java.nio.file.attribute.PosixFilePermission.GROUP_EXECUTE,
                0b000000100 to java.nio.file.attribute.PosixFilePermission.OTHERS_READ,
                0b000000010 to java.nio.file.attribute.PosixFilePermission.OTHERS_WRITE,
                0b000000001 to java.nio.file.attribute.PosixFilePermission.OTHERS_EXECUTE,
            )

        /** 去掉 ./ 前缀，拒绝绝对路径和 ..，防止解压到 rootfs 外面。 */
        @JvmStatic
        fun normalize(name: String): String? {
            var normalized = name
            while (normalized.startsWith("./")) normalized = normalized.substring(2)
            while (normalized.startsWith("/")) normalized = normalized.substring(1)
            if (normalized.endsWith("/")) normalized = normalized.substring(0, normalized.length - 1)
            if (normalized.isEmpty() || normalized == ".") return null
            for (part in normalized.split("/")) if (part == "..") return null
            return normalized
        }

        /**
         * 把 tar 软链目标换算成 rootfs 内可安全解析的相对目标。
         *
         * <p>绝对目标按 rootfs 根解析，相对目标按链接所在目录解析；解析结果逃出 rootfs
         * 时返回 null（跳过该链接）。返回相对路径而非原样目标，避免宿主机侧访问 rootfs
         * 时绝对链接指到 rootfs 外。
         */
        @JvmStatic
        internal fun symlinkTarget(
            link: String,
            target: String,
        ): String? {
            if (target.isEmpty()) return null
            val linkDir = link.substringBeforeLast('/', "")
            val combined = if (target.startsWith("/")) target else "$linkDir/$target"
            val resolved = ArrayList<String>()
            for (part in combined.split("/")) {
                when (part) {
                    "", "." -> Unit
                    ".." -> {
                        if (resolved.isEmpty()) return null
                        resolved.removeAt(resolved.size - 1)
                    }
                    else -> resolved.add(part)
                }
            }
            if (resolved.isEmpty()) return null
            val from = if (linkDir.isEmpty()) emptyList() else linkDir.split("/")
            var common = 0
            while (common < from.size && common < resolved.size && from[common] == resolved[common]) common++
            val parts = ArrayList<String>(from.size - common + resolved.size - common)
            repeat(from.size - common) { parts.add("..") }
            for (index in common until resolved.size) parts.add(resolved[index])
            return parts.joinToString("/")
        }

        /**
         * 启动兜底：修复旧环境遗留的坏软链。
         *
         * <p>早期解压把绝对目标当成相对路径写回（如 `/usr/bin/awk -> etc/alternatives/awk`），
         * 链接因此指向 rootfs 内不存在的位置；这里把目标先按链接目录、再按 rootfs 根解析，
         * 能落到真实文件就改写成正确的相对软链。绝对目标也统一改成相对，避免宿主侧访问时
         * 指到 rootfs 外。解析不出来的保持原样。
         *
         * @return 修复的软链数量
         */
        @JvmStatic
        fun repairSymlinks(root: File): Int {
            val rootPath = root.absoluteFile.toPath().normalize()
            if (!Files.isDirectory(rootPath)) return 0
            var repaired = 0
            Files.walkFileTree(
                rootPath,
                object : SimpleFileVisitor<Path>() {
                    override fun visitFile(
                        file: Path,
                        attrs: BasicFileAttributes,
                    ): FileVisitResult {
                        if (attrs.isSymbolicLink && fixSymlink(rootPath, file)) repaired++
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(
                        file: Path,
                        exc: IOException,
                    ): FileVisitResult = FileVisitResult.CONTINUE
                },
            )
            return repaired
        }

        private fun fixSymlink(
            root: Path,
            link: Path,
        ): Boolean {
            val target = runCatching { Files.readSymbolicLink(link) }.getOrNull() ?: return false
            val resolved = resolveSymlinkTarget(root, link.parent, target) ?: return false
            val wanted = link.parent.relativize(resolved).toString()
            if (wanted == target.toString()) return false
            return relink(link, wanted)
        }

        /** 目标先按链接所在目录解析，再按 rootfs 根解析（旧环境把绝对目标写成了相对路径）。 */
        private fun resolveSymlinkTarget(
            root: Path,
            linkDir: Path,
            target: Path,
        ): Path? {
            val candidates =
                if (target.isAbsolute) {
                    listOf(root.resolve(target.toString().trimStart('/')))
                } else {
                    listOf(linkDir.resolve(target), root.resolve(target))
                }
            for (candidate in candidates) {
                val resolved = candidate.normalize()
                if (resolved.startsWith(root) && Files.exists(resolved)) return resolved
            }
            return null
        }

        /** 先建临时链接再替换，避免删除后创建失败把链接弄丢。 */
        private fun relink(
            link: Path,
            target: String,
        ): Boolean {
            val temp = link.resolveSibling(link.fileName.toString() + ".ubox-new")
            try {
                Files.deleteIfExists(temp)
                Files.createSymbolicLink(temp, Paths.get(target))
            } catch (error: IOException) {
                return false
            }
            return try {
                Files.move(temp, link, StandardCopyOption.REPLACE_EXISTING)
                true
            } catch (error: IOException) {
                runCatching { Files.deleteIfExists(temp) }
                false
            }
        }

        /** guest 路径（`~/` 或 `/...`）换算为 rootfs 内的宿主文件；拒绝相对路径与 `..`。 */
        @JvmStatic
        fun hostPath(
            rootfs: File,
            guestPath: String,
        ): File {
            val expanded =
                when {
                    guestPath == "~" -> "/root"
                    guestPath.startsWith("~/") -> "/root/" + guestPath.removePrefix("~/")
                    else -> guestPath
                }
            require(expanded.startsWith("/")) { "guest 路径必须是绝对路径：$guestPath" }
            val parts = expanded.removePrefix("/").split("/").filter { it.isNotEmpty() }
            require(parts.none { it == "." || it == ".." }) { "guest 路径不能包含 . 或 ..：$guestPath" }
            return if (parts.isEmpty()) rootfs else File(rootfs, parts.joinToString("/"))
        }

        /** 宿主绝对路径换算为 guest 内路径（rootfs 即 guest `/`）；不在 rootfs 内返回 null。 */
        @JvmStatic
        fun toGuestPath(
            base: String,
            host: String,
        ): String? {
            if (host == base) return "/"
            if (!host.startsWith(base + "/")) return null
            return "/" + host.removePrefix(base + "/")
        }

        /** 解析 /etc/group 文本，返回已存在的 gid（第三字段）集合，供补写 Android 补充组时去重。
         *  注意：Kotlin 的 split 要求 limit >= 0，不能套用 Java 的 -1 写法，默认 0 即「无限制、保留末尾空字段」。 */
        @JvmStatic
        internal fun groupGids(content: String): Set<String> {
            val gids = java.util.HashSet<String>()
            for (line in content.split("\n")) {
                val fields = line.split(":")
                if (fields.size > 2) gids.add(fields[2])
            }
            return gids
        }

        @JvmStatic
        @Throws(IOException::class)
        fun deleteRecursively(file: File) {
            if (!file.exists() && !isSymlink(file)) return
            if (file.isDirectory && !isSymlink(file)) {
                file.setWritable(true)
                file.setExecutable(true)
                val children = file.listFiles()
                if (children != null) for (child in children) deleteRecursively(child)
            }
            if (!file.delete() && (file.exists() || isSymlink(file))) {
                throw IOException("无法删除 $file")
            }
        }

        private fun isSymlink(file: File): Boolean =
            try {
                Files.isSymbolicLink(file.toPath())
            } catch (error: Exception) {
                false
            }

        @Throws(IOException::class)
        private fun mkdirs(directory: File?) {
            if (directory == null) return
            if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
                throw IOException("无法创建目录 $directory")
            }
        }

        /** 把 /usr/local/bin/curl 软链到本包装器；只接管本包装器的软链，不覆盖用户自建文件。 */
        @Throws(IOException::class)
        private fun linkCurlWrapper(binDir: File) {
            val link = File(binDir, CURL_WRAPPER)
            val target = File(binDir, CURL_WRAPPER_TARGET)
            if (isSymlink(link)) {
                val current =
                    try {
                        Files.readSymbolicLink(link.toPath()).toString()
                    } catch (error: IOException) {
                        return
                    }
                if (current == CURL_WRAPPER_TARGET || current == target.absolutePath) return
                return
            }
            if (link.exists()) return
            symlink(CURL_WRAPPER_TARGET, link)
        }

        @Throws(IOException::class)
        private fun symlink(
            target: String,
            link: File,
        ) {
            try {
                Files.createSymbolicLink(link.toPath(), Paths.get(target))
            } catch (unsupported: UnsupportedOperationException) {
                try {
                    Os.symlink(target, link.absolutePath)
                } catch (error: ErrnoException) {
                    throw IOException("创建符号链接失败 $link -> $target", error)
                }
            } catch (error: IOException) {
                throw IOException("创建符号链接失败 $link -> $target", error)
            }
        }

        private fun chmod(
            file: File,
            mode: Int,
        ) {
            try {
                val permissions = POSIX_PERMISSIONS.filter { mode and it.first != 0 }.map { it.second }.toSet()
                Files.setPosixFilePermissions(file.toPath(), permissions)
            } catch (unsupported: UnsupportedOperationException) {
                legacyChmod(file, mode)
            } catch (error: IOException) {
                legacyChmod(file, mode)
            }
        }

        private fun legacyChmod(
            file: File,
            mode: Int,
        ) {
            try {
                Os.chmod(file.absolutePath, mode)
            } catch (ignored: ErrnoException) {
                // 权限位不是致命问题，保持默认即可
            }
        }

        @Throws(IOException::class)
        private fun copyFile(
            source: File,
            target: File,
        ) {
            FileInputStream(source).use { `in` ->
                FileOutputStream(target).use { out -> Io.transferTo(`in`, out) }
            }
            chmod(target, if (source.canExecute()) OWNER_RWX_GROUP_OTHER_RX else OWNER_RW_GROUP_OTHER_R)
        }

        private fun read(file: File): String =
            try {
                FileInputStream(file).use { `in` -> String(Io.readAllBytes(`in`), StandardCharsets.UTF_8) }
            } catch (missing: IOException) {
                ""
            }

        @Throws(IOException::class)
        private fun write(
            file: File,
            text: String,
        ) {
            mkdirs(file.parentFile)
            file.delete()
            FileOutputStream(file).use { out -> out.write(text.toByteArray(StandardCharsets.UTF_8)) }
        }

        @Throws(IOException::class)
        private fun append(
            file: File,
            text: String,
        ) {
            if (text.isEmpty()) return
            FileOutputStream(file, true).use { out -> out.write(text.toByteArray(StandardCharsets.UTF_8)) }
        }

        @Throws(IOException::class)
        private fun readAsset(context: Context): String =
            context.assets.open("guest/base-files.txt").use { `in` ->
                String(Io.readAllBytes(`in`), StandardCharsets.UTF_8).trim()
            }

        @Throws(IOException::class)
        private fun writeAsset(
            context: Context,
            asset: String,
            target: File,
            mode: Int,
        ) {
            mkdirs(target.parentFile)
            target.delete()
            context.assets.open(asset).use { `in` ->
                FileOutputStream(target).use { out -> Io.transferTo(`in`, out) }
            }
            chmod(target, mode)
        }

        /** 写入脚本类资产：按 [BackupPaths] 契约渲染占位符后再落盘。 */
        @Throws(IOException::class)
        private fun writeTemplateAsset(
            context: Context,
            asset: String,
            target: File,
            mode: Int,
        ) {
            val rendered =
                context.assets.open(asset).use { `in` ->
                    BackupPaths.renderGuestScript(String(Io.readAllBytes(`in`), StandardCharsets.UTF_8))
                }
            write(target, rendered)
            chmod(target, mode)
        }
    }

    private class CountingInputStream(
        `in`: InputStream,
    ) : FilterInputStream(`in`) {
        var count: Long = 0
            private set

        @Throws(IOException::class)
        override fun read(): Int {
            val b = super.read()
            if (b != -1) count++
            return b
        }

        @Throws(IOException::class)
        override fun read(
            b: ByteArray,
            off: Int,
            len: Int,
        ): Int {
            val n = super.read(b, off, len)
            if (n > 0) count += n
            return n
        }

        @Throws(IOException::class)
        override fun skip(n: Long): Long {
            val skipped = super.skip(n)
            count += skipped
            return skipped
        }
    }
}
