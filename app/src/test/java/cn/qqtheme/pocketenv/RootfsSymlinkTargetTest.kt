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
package cn.qqtheme.pocketenv

import cn.qqtheme.pocketenv.runtime.container.Rootfs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths

/**
 * Rootfs.symlinkTarget 的软链目标换算。
 *
 * <p>Ubuntu Base 里大量软链指向绝对路径或含 `..`，原实现会丢掉它们或建出断链；
 * 这里固定关键路径的换算结果，防止解压逻辑回退。
 */
class RootfsSymlinkTargetTest {
    @Test
    fun `绝对目标换算为链接目录到目标的相对路径`() {
        assertEquals("../../etc/alternatives/awk", Rootfs.symlinkTarget("usr/bin/awk", "/etc/alternatives/awk"))
        assertEquals("../../usr/bin/mawk", Rootfs.symlinkTarget("etc/alternatives/awk", "/usr/bin/mawk"))
        assertEquals("../../etc/alternatives/which", Rootfs.symlinkTarget("usr/bin/which", "/etc/alternatives/which"))
        assertEquals("../run", Rootfs.symlinkTarget("var/run", "/run"))
    }

    @Test
    fun `含上级目录的目标保留并解析`() {
        assertEquals("../usr/lib/os-release", Rootfs.symlinkTarget("etc/os-release", "../usr/lib/os-release"))
        assertEquals("../mail", Rootfs.symlinkTarget("var/spool/mail", "../mail"))
        assertEquals(
            "../LC_MESSAGES/coreutils.mo",
            Rootfs.symlinkTarget("usr/share/locale/af/LC_TIME/coreutils.mo", "../LC_MESSAGES/coreutils.mo"),
        )
    }

    @Test
    fun `顶层软链保持相对目标`() {
        assertEquals("usr/bin", Rootfs.symlinkTarget("bin", "usr/bin"))
    }

    @Test
    fun `目标逃出 rootfs 时返回 null`() {
        assertNull(Rootfs.symlinkTarget("a/b", "../../../etc/passwd"))
        assertNull(Rootfs.symlinkTarget("a", "/../etc/passwd"))
        assertNull(Rootfs.symlinkTarget("a", "/"))
        assertNull(Rootfs.symlinkTarget("a", ""))
    }

    @Test
    fun `启动兜底把旧环境写坏的软链改回相对目标`() {
        val root = Files.createTempDirectory("ubox-repair").toFile()
        try {
            File(root, "usr/bin").mkdirs()
            File(root, "etc/alternatives").mkdirs()
            File(root, "usr/bin/mawk").writeText("#!/bin/sh\n")
            // 旧解压逻辑：绝对目标 /etc/alternatives/awk 被当成相对路径写回
            Files.createSymbolicLink(File(root, "usr/bin/awk").toPath(), Paths.get("etc/alternatives/awk"))
            Files.createSymbolicLink(File(root, "etc/alternatives/awk").toPath(), Paths.get("../../usr/bin/mawk"))
            // 正常的相对链与断链都保持原样
            Files.createSymbolicLink(File(root, "usr/bin/normal").toPath(), Paths.get("mawk"))
            Files.createSymbolicLink(File(root, "usr/bin/dangling").toPath(), Paths.get("missing"))

            assertEquals(1, Rootfs.repairSymlinks(root))

            assertEquals("../../etc/alternatives/awk", readLink(root, "usr/bin/awk"))
            assertEquals("../../usr/bin/mawk", readLink(root, "etc/alternatives/awk"))
            assertEquals("mawk", readLink(root, "usr/bin/normal"))
            assertEquals("missing", readLink(root, "usr/bin/dangling"))
            assertFalse("临时链要清理掉", File(root, "usr/bin/awk.ubox-new").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `启动兜底把绝对目标改成 rootfs 内的相对目标`() {
        val root = Files.createTempDirectory("ubox-repair-abs").toFile()
        try {
            val cacerts =
                File(root, "etc/ssl/certs/java/cacerts").apply {
                    parentFile!!.mkdirs()
                    writeText("keystore")
                }
            val link =
                File(root, "usr/lib/jvm/jdk/lib/security/cacerts").apply {
                    parentFile!!.mkdirs()
                }
            Files.createSymbolicLink(link.toPath(), Paths.get("/etc/ssl/certs/java/cacerts"))

            assertEquals(1, Rootfs.repairSymlinks(root))

            val target = readLink(root, "usr/lib/jvm/jdk/lib/security/cacerts")
            assertFalse("软链不能指到 rootfs 外", target.startsWith("/"))
            assertEquals(cacerts.canonicalPath, File(link.parentFile, target).canonicalPath)
        } finally {
            root.deleteRecursively()
        }
    }

    private fun readLink(
        root: File,
        path: String,
    ): String = Files.readSymbolicLink(File(root, path).toPath()).toString()
}
