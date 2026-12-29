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

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.tar.TarConstants
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Paths

/** Rootfs 安装：tar 解压、软链安全转换、硬链回填、目录权限延后与原子替换。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RootfsInstallTest {
    private val context = RuntimeEnvironment.getApplication()
    private val rootfs = Rootfs(context)
    private val archiveDir = File(context.cacheDir, "rootfs-install-test")

    @Before
    fun setUp() {
        rootfs.delete()
        rootfs.rootfs.deleteRecursively()
        rootfs.base.deleteRecursively()
        archiveDir.deleteRecursively()
        archiveDir.mkdirs()
    }

    @After
    fun tearDown() {
        rootfs.base.deleteRecursively()
        archiveDir.deleteRecursively()
    }

    @Test
    fun `安装解压文件软链硬链并跳过越界链接`() {
        val tarball = File(archiveDir, "rootfs.tar.gz")
        writeArchive(
            tarball,
            ArchiveItem.dir("etc/", 0b111101101),
            ArchiveItem.dir("bin/", 0b111101101),
            ArchiveItem.dir("opt/private/", 0b100000000),
            ArchiveItem.file("etc/base-file", "base", 0b110100100),
            ArchiveItem.file("bin/bash", "#!/bin/sh\necho hi\n", 0b111101101),
            ArchiveItem.file("opt/private/inside.txt", "inner", 0b110100100),
            ArchiveItem.file("root/.bashrc", "alias ll='ls -l'\n", 0b110100100),
            ArchiveItem.symlink("bin/sh", "bash", 0b111111111),
            ArchiveItem.symlink("usr/lib/absolute", "/bin/bash", 0b111111111),
            ArchiveItem.symlink("escape", "../../etc/passwd", 0b111111111),
            ArchiveItem.hardlink("bin/bash-hard", "bin/bash", 0b111101101),
            ArchiveItem.raw("../outside.txt", "evil", 0b110100100),
        )
        val progress = mutableListOf<Triple<String, Long, Long>>()

        rootfs.install(context, tarball, Rootfs.Progress { stage, done, total -> progress.add(Triple(stage, done, total)) })

        val installed = rootfs.rootfs
        assertTrue("应标记已安装", rootfs.isInstalled())
        assertTrue("应写入安装状态", rootfs.installState.readText().trim() == Rootfs.STATE_INSTALLED)
        assertEquals("base", File(installed, "etc/base-file").readText())
        assertTrue("应写入 bash 标记文件", File(installed, ".ubox-installed").isFile)
        assertEquals("#!/bin/sh\necho hi\n", File(installed, "bin/bash").readText())
        assertTrue("可执行文件应保留执行位", File(installed, "bin/bash").canExecute())
        assertTrue("目录权限应延后恢复可写", File(installed, "opt/private").canWrite())
        assertEquals("inner", File(installed, "opt/private/inside.txt").readText())
        assertEquals("解压时应延后套用目录权限，内含文件不应被只读目录挡住", 0b111000000, Rootfs.dirMode(0b100000000))
        assertEquals("普通文件补齐属主读写", 0b110000000, Rootfs.fileMode(0b100000000))
        assertEquals("普通文件保留执行位", 0b111101101, Rootfs.fileMode(0b111101101))

        val sh = Paths.get(installed.absolutePath, "bin/sh")
        assertTrue("应创建符号链接", Files.isSymbolicLink(sh))
        assertEquals("bash", Files.readSymbolicLink(sh).toString())
        assertEquals(
            "../../bin/bash",
            Files.readSymbolicLink(Paths.get(installed.absolutePath, "usr/lib/absolute")).toString(),
        )
        assertFalse("越界软链应跳过", Files.exists(Paths.get(installed.absolutePath, "escape"), java.nio.file.LinkOption.NOFOLLOW_LINKS))
        assertFalse("越界路径应跳过", File(rootfs.base, "outside.txt").exists())
        assertFalse("父目录外的文件不应落盘", File(installed.parentFile, "outside.txt").exists())

        val hard = File(installed, "bin/bash-hard")
        assertTrue("硬链应回填为可读文件", hard.isFile)
        assertEquals(File(installed, "bin/bash").readText(), hard.readText())
        assertTrue(
            "支持硬链时应共享同一 inode",
            Files.isSameFile(File(installed, "bin/bash").toPath(), hard.toPath()),
        )

        assertTrue("应报告配置进度", progress.any { it.second == tarball.length() && it.third == tarball.length() })
        assertFalse("staging 应已重命名", File(rootfs.base, "rootfs.staging").exists())
    }

    @Test
    fun `重新安装替换已有 rootfs 且失败时保持未安装状态`() {
        val first = File(archiveDir, "first.tar.gz")
        writeArchive(
            first,
            ArchiveItem.dir("bin/", 0b111101101),
            ArchiveItem.file("bin/bash", "old", 0b111101101),
            ArchiveItem.file("etc/old.txt", "old", 0b110100100),
        )
        rootfs.install(context, first, Rootfs.Progress { _, _, _ -> })
        assertTrue(File(rootfs.rootfs, "etc/old.txt").isFile)

        val second = File(archiveDir, "second.tar.gz")
        writeArchive(
            second,
            ArchiveItem.dir("bin/", 0b111101101),
            ArchiveItem.file("bin/bash", "new", 0b111101101),
            ArchiveItem.file("etc/new.txt", "new", 0b110100100),
        )
        rootfs.install(context, second, Rootfs.Progress { _, _, _ -> })

        assertFalse("旧环境残留应被清理", File(rootfs.rootfs, "etc/old.txt").exists())
        assertEquals("new", File(rootfs.rootfs, "bin/bash").readText())
        assertEquals("new", File(rootfs.rootfs, "etc/new.txt").readText())

        // 无效 gzip：staging 失败不应破坏已安装环境，状态仍为 installed
        val broken = File(archiveDir, "broken.tar.gz").apply { writeText("not gzip") }
        assertThrows(IOException::class.java) { rootfs.install(context, broken, Rootfs.Progress { _, _, _ -> }) }
        assertTrue("失败不应误标记为重置中", rootfs.isInstalled())
        assertEquals("new", File(rootfs.rootfs, "bin/bash").readText())
    }

    @Test
    fun `符号链接目标与路径规范化保持安全边界`() {
        assertEquals("bin/sh", Rootfs.normalize("./bin/sh"))
        assertEquals("bin/sh", Rootfs.normalize("/bin/sh"))
        assertEquals(null, Rootfs.normalize("../../etc/passwd"))
        assertEquals(null, Rootfs.normalize("."))
        assertEquals(null, Rootfs.normalize(""))

        // 安全链接换算为相对目标
        assertEquals("bash", Rootfs.symlinkTarget("bin/sh", "bash"))
        assertEquals("../../bin/bash", Rootfs.symlinkTarget("usr/bin/awk", "../../bin/bash"))
        assertEquals("bash", Rootfs.symlinkTarget("bin/sh", "/bin/bash"))
        // 逃出 rootfs 的链接被拒绝
        assertEquals(null, Rootfs.symlinkTarget("escape", "../../etc/passwd"))
        assertEquals(null, Rootfs.symlinkTarget("bin/x", "../../../etc/passwd"))
        assertEquals(null, Rootfs.symlinkTarget("bin/x", ""))
        // 相对目标按链接目录解析
        assertEquals("bash", Rootfs.symlinkTarget("bin/x", "../bin/bash"))
    }

    private fun writeArchive(
        target: File,
        vararg items: ArchiveItem,
    ) {
        GzipCompressorOutputStream(FileOutputStream(target)).use { gzip ->
            TarArchiveOutputStream(gzip).use { tar ->
                tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                for (item in items) {
                    val entry = TarArchiveEntry(item.name, item.typeFlag)
                    entry.mode = item.mode
                    when {
                        item.typeFlag == TarConstants.LF_SYMLINK || item.typeFlag == TarConstants.LF_LINK -> {
                            entry.linkName = item.linkTarget
                            entry.size = 0
                        }
                        item.typeFlag == TarConstants.LF_DIR -> {
                            entry.size = 0
                        }
                        else -> {
                            val bytes = item.content!!.toByteArray()
                            entry.size = bytes.size.toLong()
                            tar.putArchiveEntry(entry)
                            tar.write(bytes)
                            tar.closeArchiveEntry()
                            continue
                        }
                    }
                    tar.putArchiveEntry(entry)
                    tar.closeArchiveEntry()
                }
            }
        }
    }

    private data class ArchiveItem(
        val name: String,
        val mode: Int,
        val typeFlag: Byte,
        val content: String? = null,
        val linkTarget: String = "",
    ) {
        companion object {
            fun dir(
                name: String,
                mode: Int,
            ) = ArchiveItem(name, mode, TarConstants.LF_DIR)

            fun file(
                name: String,
                content: String,
                mode: Int,
            ) = ArchiveItem(name, mode, TarConstants.LF_NORMAL, content)

            fun symlink(
                name: String,
                target: String,
                mode: Int,
            ) = ArchiveItem(name, mode, TarConstants.LF_SYMLINK, linkTarget = target)

            fun hardlink(
                name: String,
                target: String,
                mode: Int,
            ) = ArchiveItem(name, mode, TarConstants.LF_LINK, linkTarget = target)

            fun raw(
                name: String,
                content: String,
                mode: Int,
            ) = ArchiveItem(name, mode, TarConstants.LF_NORMAL, content)
        }
    }
}
