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
package cn.qqtheme.pocketenv.shared.model

import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 备份目录契约：Kotlin、构建脚本与 guest 脚本必须派生自同一路径。 */
class BackupPathsTest {
    @Test
    fun `各层路径常量保持同一契约`() {
        assertEquals("Download", BackupPaths.DOWNLOAD_DIR)
        assertEquals("Download/", BackupPaths.DOWNLOAD_RELATIVE_PATH)
        assertEquals("/sdcard/Download", BackupPaths.DOWNLOAD_GUEST_DIR)
        assertEquals("Download/backups", BackupPaths.RELATIVE_DIR)
        assertEquals("Download/backups/", BackupPaths.RELATIVE_PATH)
        assertEquals("/sdcard/Download/backups", BackupPaths.GUEST_DIR)
        assertEquals(BackupPaths.GUEST_DIR, Projects.EXPORT_DIR)
        assertEquals(BackupPaths.DOWNLOAD_GUEST_DIR, Projects.DOWNLOAD_DIR)
        assertEquals(BackupPaths.RELATIVE_PATH, StorageBridge.BACKUP_RELATIVE_PATH)
        assertEquals(BackupPaths.DOWNLOAD_RELATIVE_PATH, StorageBridge.DOWNLOAD_RELATIVE_PATH)
        assertEquals(BackupPaths.GUEST_DIR + "/", StorageBridge.BACKUP_DIR_PATH)
        assertEquals(BackupPaths.DOWNLOAD_GUEST_DIR + "/", StorageBridge.DOWNLOAD_DIR_PATH)
        assertEquals(BackupPaths.RELATIVE_PATH, StorageBridge.relativePathOf("${BackupPaths.GUEST_DIR}/a.tar.gz"))
        assertEquals(BackupPaths.DOWNLOAD_RELATIVE_PATH, StorageBridge.relativePathOf("${BackupPaths.DOWNLOAD_GUEST_DIR}/a.apk"))
        assertNull(StorageBridge.relativePathOf("${BackupPaths.DOWNLOAD_GUEST_DIR}/nested/a.apk"))
        assertEquals(File(File("/tmp/guest"), "Download/backups"), BackupPaths.localDir(File("/tmp/guest")))
    }

    @Test
    fun `构建与导出脚本都使用统一备份目录`() {
        val scripts =
            listOf(
                Projects.debugBuildScript("/root/work/app"),
                Projects.releaseBuildScript("/root/work/app"),
                Projects.mavenReleaseScript("/root/work/svc"),
                Projects.exportScript("/root/work/demo", false),
                Projects.exportScript("/root/work/demo", true),
            )
        for (script in scripts) {
            assertTrue("脚本应使用统一备份目录：$script", script.contains(Projects.EXPORT_DIR))
            assertFalse(
                "脚本不应出现其它 Download 目录",
                script.replace(Projects.EXPORT_DIR, "").contains("/sdcard/Download"),
            )
        }
    }

    @Test
    fun `Vite dist导出脚本直接写公共下载根目录`() {
        for (zip in listOf(false, true)) {
            val script = Projects.viteDistExportScript("/root/work/web", zip)
            assertTrue("应使用 Download 根目录：$script", script.contains("OUT=${Projects.DOWNLOAD_DIR}"))
            assertFalse("不应再写备份子目录", script.contains(Projects.EXPORT_DIR))
        }
    }

    @Test
    fun `guest 备份脚本经占位符渲染出统一目录`() {
        val path =
            File("src/main/assets/guest/ubox-backup")
                .let { if (it.isFile) it else File("app/src/main/assets/guest/ubox-backup") }
        assertTrue("应找到 guest 备份脚本", path.isFile)
        val source = path.readText()
        assertTrue("资产保留占位符而非硬编码路径", source.contains(BackupPaths.BACKUP_DIR_TOKEN))
        assertFalse("资产不应硬编码备份目录", source.contains(BackupPaths.GUEST_DIR))

        val rendered = BackupPaths.renderGuestScript(source)
        assertFalse("渲染后不应残留占位符", rendered.contains(BackupPaths.BACKUP_DIR_TOKEN))
        assertTrue(rendered.contains("BACKUP_DIR=${BackupPaths.GUEST_DIR}"))
        assertTrue(rendered.contains("# 输出: ${BackupPaths.GUEST_DIR}/ubuntu-delta-"))
    }
}
