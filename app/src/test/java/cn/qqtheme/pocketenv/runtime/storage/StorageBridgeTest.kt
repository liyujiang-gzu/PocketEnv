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
package cn.qqtheme.pocketenv.runtime.storage

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/** 应用可写目录与公共 Download 的路径换算/导出桥。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StorageBridgeTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var downloads: FakeDownloads
    private lateinit var bridge: StorageBridge

    private class FakeDownloads : DownloadsStore {
        val exported = ArrayList<Triple<File, String, String>>()
        var deleteCount = 0

        override fun export(
            source: File,
            relativePath: String,
            mime: String,
        ): Uri? {
            exported.add(Triple(source, relativePath, mime))
            return Uri.parse("content://downloads/${source.name}")
        }

        override fun list(
            relativePath: String,
            namePrefix: String,
            suffix: String,
        ): List<ExportedFile> = emptyList()

        override fun open(uri: Uri): InputStream = ByteArrayInputStream(ByteArray(0))

        override fun delete(uri: Uri): Boolean {
            deleteCount++
            return true
        }
    }

    @Before
    fun setUp() {
        downloads = FakeDownloads()
        bridge = StorageBridge(context, downloads)
        bridge.prepareGuestDirs()
    }

    @Test
    fun `guest 的 sdcard 与 storage 路径映射到应用目录`() {
        val sdcard = bridge.guestToHost("/sdcard/Download/backups/a.tar.gz")
        val storage = bridge.guestToHost("/storage/emulated/0/Download/backups/a.tar.gz")

        assertEquals(File(bridge.guestRoot, "Download/backups/a.tar.gz"), sdcard)
        assertEquals(sdcard, storage)
    }

    @Test
    fun `宿主路径往返换算`() {
        val host = File(bridge.guestRoot, "Download/x.apk")
        assertEquals("/sdcard/Download/x.apk", bridge.hostToGuest(host))
        assertEquals(host, bridge.guestToHost(bridge.hostToGuest(host)!!))
    }

    @Test
    fun `拒绝逃逸应用目录的路径`() {
        assertNull(bridge.guestToHost("/root/secret"))
        assertNull(bridge.guestToHost("/sdcard/../root/secret"))
        assertNull(bridge.hostToGuest(File(context.filesDir, "ubox/rootfs/root/x")))
    }

    @Test
    fun `导出 guest 文件走 MediaStore 并在需要时删除本地副本`() {
        val file =
            File(bridge.guestRoot, "Download/backups/ubuntu-delta-1.tar.gz").apply {
                parentFile?.mkdirs()
                writeText("backup")
            }

        val uri = bridge.exportGuest("/sdcard/Download/backups/ubuntu-delta-1.tar.gz", deleteLocal = true)

        assertEquals("content://downloads/ubuntu-delta-1.tar.gz", uri.toString())
        val (source, relative, mime) = downloads.exported.single()
        assertEquals(file, source)
        assertEquals("Download/backups/", relative)
        assertEquals("application/gzip", mime)
        assertTrue("导出成功后应删除本地副本", !file.exists())
    }

    @Test
    fun `导出不存在的文件不触发写入`() {
        assertNull(bridge.exportGuest("/sdcard/Download/none.apk", deleteLocal = false))
        assertTrue(downloads.exported.isEmpty())
    }

    @Test
    fun `准备目录会创建 Download 与 backups`() {
        assertTrue(File(bridge.guestRoot, "Download/backups").isDirectory)
    }

    @Test
    fun `MediaStore 导出后能按目录列出`() {
        val source = File(context.cacheDir, "ubuntu-delta-20260101-000000.tar.gz").apply { writeText("x") }
        val store = MediaStoreDownloads(context)

        val uri = store.export(source, StorageBridge.BACKUP_RELATIVE_PATH, StorageBridge.mimeOf(source.name))

        assertTrue("导出应成功", uri != null)
        val listed = store.list(StorageBridge.BACKUP_RELATIVE_PATH, "ubuntu-delta-", ".tar.gz")
        assertEquals(source.name, listed.single().name)
        assertTrue(store.delete(uri!!))
    }

    @Test
    fun `guest 路径映射到 Download 相对路径并推断 MIME`() {
        assertEquals(
            StorageBridge.BACKUP_RELATIVE_PATH,
            StorageBridge.relativePathOf("/sdcard/Download/backups/a.tar.gz"),
        )
        assertEquals(
            StorageBridge.DOWNLOAD_RELATIVE_PATH,
            StorageBridge.relativePathOf("/sdcard/Download/a.apk"),
        )
        assertNull(StorageBridge.relativePathOf("/sdcard/Music/a.mp3"))
        assertEquals("application/gzip", StorageBridge.mimeOf("a.tar.gz"))
        assertEquals("application/vnd.android.package-archive", StorageBridge.mimeOf("a.apk"))
    }
}
