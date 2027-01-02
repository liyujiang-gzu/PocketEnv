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

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import cn.qqtheme.pocketenv.shared.model.BackupPaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.time.LocalDateTime
import java.time.ZoneId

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
    fun `恢复副本映射到 guest 临时目录且拒绝目录外文件`() {
        bridge.restoreDir.mkdirs()
        val copy = File(bridge.restoreDir, "ubuntu-delta.tar.gz").apply { writeText("backup") }

        assertEquals(
            StorageBridge.RESTORE_GUEST_DIR + "/ubuntu-delta.tar.gz",
            bridge.restoreGuestPath(copy),
        )
        assertNull("目录外文件不得映射", bridge.restoreGuestPath(File(bridge.restoreDir.parentFile, "other.tar.gz")))
        assertNull("不存在的文件不得映射", bridge.restoreGuestPath(File(bridge.restoreDir, "missing.tar.gz")))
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
        assertNull(bridge.exportGuest("/sdcard/Download/backups/none.apk", deleteLocal = false))
        assertTrue(downloads.exported.isEmpty())
    }

    @Test
    fun `批量发布按策略保留本地副本并返回计数`() {
        val apk =
            File(bridge.guestRoot, "Download/backups/app.apk").apply {
                parentFile?.mkdirs()
                writeText("apk")
            }
        val archive =
            File(bridge.guestRoot, "Download/backups/backup.tar.gz").apply {
                parentFile?.mkdirs()
                writeText("backup")
            }

        val outcome =
            bridge.publishExports(
                listOf("/sdcard/Download/backups/app.apk", "/sdcard/Download/backups/backup.tar.gz"),
            ) { it.endsWith(".apk") }

        assertEquals(2, outcome.exported)
        assertEquals(0, outcome.failed)
        assertEquals("成功发布应携带 content:// 地址供「打开」拉起", 2, outcome.uris.size)
        assertTrue("按策略保留 APK 本地副本", apk.exists())
        assertTrue("归档发布后删除本地副本", !archive.exists())
        assertTrue("统一发布到公共备份目录", downloads.exported.all { it.second == StorageBridge.BACKUP_RELATIVE_PATH })
    }

    @Test
    fun `批量发布缺失文件计入失败`() {
        val outcome = bridge.publishExports(listOf("/sdcard/Download/backups/missing.tar.gz"))

        assertEquals(0, outcome.exported)
        assertEquals(1, outcome.failed)
        assertTrue(downloads.exported.isEmpty())
    }

    @Test
    fun `发布下载根目录下的直系文件到公共Download根目录`() {
        val file =
            File(bridge.guestRoot, "Download/app.apk").apply {
                parentFile?.mkdirs()
                writeText("apk")
            }

        val outcome = bridge.publishExports(listOf("/sdcard/Download/app.apk"))

        assertEquals(1, outcome.exported)
        assertEquals(0, outcome.failed)
        assertEquals(StorageBridge.DOWNLOAD_RELATIVE_PATH, downloads.exported.single().second)
        assertTrue("发布成功后删除本地副本", !file.exists())
    }

    @Test
    fun `不发布下载根目录下未知子目录的文件`() {
        val file =
            File(bridge.guestRoot, "Download/other/app.apk").apply {
                parentFile?.mkdirs()
                writeText("apk")
            }

        val outcome = bridge.publishExports(listOf("/sdcard/Download/other/app.apk"))

        assertEquals(0, outcome.exported)
        assertEquals(1, outcome.failed)
        assertTrue(downloads.exported.isEmpty())
        assertTrue("拒绝发布时不应删除本地文件", file.exists())
    }

    @Test
    fun `准备目录会创建 Download 与 backups`() {
        assertTrue(File(bridge.guestRoot, "Download/backups").isDirectory)
    }

    @Test
    fun `本地备份扫描列出全部文件并按时间降序归类`() {
        val dir = BackupPaths.localDir(bridge.guestRoot).apply { mkdirs() }
        File(dir, "ubuntu-delta-20260101-120000.tar.gz").writeText("old")
        File(dir, "ubuntu-delta-20260101-120000.tar.gz.sha256").writeText("hash-1  ubuntu-delta-20260101-120000.tar.gz\n")
        File(dir, "ubuntu-delta-20260102-120000.tar.gz").writeText("newer")
        File(dir, "rootfs.tar.gz").writeText("rootfs")
        File(dir, "rootfs.tar.gz.sha256").writeText("hash-rootfs  rootfs.tar.gz\n")
        File(dir, "rootfs.tar.gz").setLastModified(stamp(2026, 1, 3))
        File(dir, "demo-project-20260104-120000.zip").writeText("project")
        File(dir, "demo-project-20260104-120000.zip").setLastModified(stamp(2026, 1, 4))
        File(dir, "orphan.sha256").writeText("orphan-hash")

        val backups = bridge.listLocalBackups()

        assertEquals(
            listOf(
                "demo-project-20260104-120000.zip",
                "rootfs.tar.gz",
                "ubuntu-delta-20260102-120000.tar.gz",
                "ubuntu-delta-20260101-120000.tar.gz",
            ),
            backups.map { it.name },
        )
        assertEquals(
            listOf(LocalBackupKind.PROJECT, LocalBackupKind.ROOTFS, LocalBackupKind.UBUNTU_ENV, LocalBackupKind.UBUNTU_ENV),
            backups.map { it.kind },
        )
        assertEquals("缺失校验文件时显示占位符", "—", backups[0].hash)
        assertEquals("hash-rootfs", backups[1].hash)
        assertEquals("hash-1", backups[3].hash)
        assertEquals(5L, backups[2].size)
        val expected =
            LocalDateTime
                .of(2026, 1, 1, 12, 0, 0)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        assertEquals(expected, backups[3].timestamp)
    }

    private fun stamp(
        year: Int,
        month: Int,
        day: Int,
    ): Long =
        LocalDateTime
            .of(year, month, day, 12, 0, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    @Test
    fun `持久保存本地备份导出归档与校验并删除应用内副本`() {
        val dir = BackupPaths.localDir(bridge.guestRoot).apply { mkdirs() }
        val name = "ubuntu-delta-20260101-120000.tar.gz"
        File(dir, name).writeText("backup")
        File(dir, "$name.sha256").writeText("abc  $name\n")

        val ok = bridge.persistLocalBackup(name)

        assertTrue(ok)
        assertEquals(
            setOf(name, "$name.sha256"),
            downloads.exported.map { it.first.name }.toSet(),
        )
        assertTrue(downloads.exported.all { it.second == StorageBridge.BACKUP_RELATIVE_PATH })
        assertEquals(
            "校验文件按文本导出",
            "text/plain",
            downloads.exported.first { it.first.name.endsWith(".sha256") }.third,
        )
        assertFalse("持久保存后应删除应用内归档", File(dir, name).exists())
        assertFalse("持久保存后应删除应用内校验文件", File(dir, "$name.sha256").exists())
        assertTrue(bridge.listLocalBackups().isEmpty())
    }

    @Test
    fun `删除本地备份同时删除归档与校验文件`() {
        val dir = BackupPaths.localDir(bridge.guestRoot).apply { mkdirs() }
        val name = "ubuntu-delta-20260101-120000.tar.gz"
        File(dir, name).writeText("backup")
        File(dir, "$name.sha256").writeText("abc  $name\n")

        val ok = bridge.deleteLocalBackup(name)

        assertTrue(ok)
        assertFalse(File(dir, name).exists())
        assertFalse(File(dir, "$name.sha256").exists())
    }

    @Test
    fun `持久保存与删除支持根文件系统及项目导出备份`() {
        val dir = BackupPaths.localDir(bridge.guestRoot).apply { mkdirs() }
        val rootfs = File(dir, "rootfs.tar.gz").apply { writeText("rootfs") }
        File(dir, "rootfs.tar.gz.sha256").writeText("abc  rootfs.tar.gz\n")
        val project = File(dir, "demo-20260101-120000.zip").apply { writeText("project") }

        assertTrue(bridge.persistLocalBackup("rootfs.tar.gz"))
        assertFalse(rootfs.exists())
        assertFalse(File(dir, "rootfs.tar.gz.sha256").exists())
        assertTrue(bridge.deleteLocalBackup("demo-20260101-120000.zip"))
        assertFalse(project.exists())
    }

    @Test
    fun `拒绝越界或校验旁文件作为备份操作`() {
        assertFalse(bridge.persistLocalBackup("../evil.tar.gz"))
        assertFalse(bridge.deleteLocalBackup("../evil.tar.gz"))
        assertFalse(bridge.deleteLocalBackup("rootfs.tar.gz.sha256"))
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
    fun `导入根目录名取SAF目录末段并拒绝越界`() {
        assertEquals(
            "MyApp",
            StorageBridge.importRootName(Uri.parse("content://a/tree/primary%3ADownload%2FMyApp")),
        )
        assertNull(StorageBridge.importRootName(Uri.parse("content://a/tree/primary%3A..")))
        assertNull(StorageBridge.importRootName(Uri.parse("content://a/tree/")))
    }

    @Test
    fun `导入目录树复制文件并跳过越界名`() =
        kotlinx.coroutines.runBlocking {
            org.robolectric.Robolectric.setupContentProvider(ImportTreeProvider::class.java, IMPORT_AUTHORITY)
            val treeUri = DocumentsContract.buildTreeDocumentUri(IMPORT_AUTHORITY, "root")
            Shadows.shadowOf(context.contentResolver).registerInputStream(
                DocumentsContract.buildDocumentUriUsingTree(treeUri, "doc1"),
                java.io.ByteArrayInputStream("hello".toByteArray()),
            )
            val dest = File(context.cacheDir, "import-dest")

            val count = bridge.importTree(treeUri, dest)

            assertEquals(1, count)
            assertEquals("hello", File(dest, "a.txt").readText())
            assertTrue("应拒绝路径穿越", !File(dest.parentFile, "evil.txt").exists())
        }

    @Test
    fun `guest 路径统一映射到公共下载目录并推断 MIME`() {
        assertEquals(
            StorageBridge.BACKUP_RELATIVE_PATH,
            StorageBridge.relativePathOf("/sdcard/Download/backups/a.tar.gz"),
        )
        assertEquals(
            StorageBridge.DOWNLOAD_RELATIVE_PATH,
            StorageBridge.relativePathOf("/sdcard/Download/a.apk"),
        )
        assertNull(StorageBridge.relativePathOf("/sdcard/Download/other/a.apk"))
        assertNull(StorageBridge.relativePathOf("/sdcard/Music/a.mp3"))
        assertEquals("application/gzip", StorageBridge.mimeOf("a.tar.gz"))
        assertEquals("application/vnd.android.package-archive", StorageBridge.mimeOf("a.apk"))
    }

    private class ImportTreeProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            val cursor = MatrixCursor(projection ?: arrayOf())
            if (uri.toString().contains("/children")) {
                cursor.addRow(arrayOf<Any?>("doc1", "a.txt", "text/plain", 5L))
                cursor.addRow(arrayOf<Any?>("doc3", "../evil.txt", "text/plain", 1L))
            }
            return cursor
        }

        override fun openFile(
            uri: Uri,
            mode: String,
        ): ParcelFileDescriptor {
            val file = File.createTempFile("import", ".txt")
            file.writeText("hello")
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        override fun getType(uri: Uri): String? = null

        override fun insert(
            uri: Uri,
            values: ContentValues?,
        ): Uri? = null

        override fun delete(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0
    }

    @Test
    fun `列出公共备份目录的增量备份并按时间降序合并校验值`() {
        val backupOld = ExportedFile("ubuntu-delta-20260101-120000.tar.gz", Uri.parse("content://downloads/old"), 100, 0)
        val backupNew = ExportedFile("ubuntu-delta-20260102-120000.tar.gz", Uri.parse("content://downloads/new"), 200, 0)
        val checksum = ExportedFile("ubuntu-delta-20260102-120000.tar.gz.sha256", Uri.parse("content://downloads/new.sha256"), 70, 0)
        val rootfs = ExportedFile("rootfs.tar.gz", Uri.parse("content://downloads/rootfs"), 300, 0)
        val project = ExportedFile("demo-20260101.zip", Uri.parse("content://downloads/demo"), 400, 0)
        val store =
            PublicBackupsDownloads(
                files = listOf(backupOld, backupNew, checksum, rootfs, project),
                texts = mapOf(checksum.uri to "hash-new  ubuntu-delta-20260102-120000.tar.gz\n"),
            )
        val bridge = StorageBridge(context, store)

        val backups = bridge.listExportedBackups()

        assertEquals(
            listOf("ubuntu-delta-20260102-120000.tar.gz", "ubuntu-delta-20260101-120000.tar.gz"),
            backups.map { it.name },
        )
        assertEquals("hash-new", backups[0].hash)
        assertEquals("缺失校验旁文件应显示占位符", StorageBridge.HASH_MISSING, backups[1].hash)
        assertEquals(checksum.uri, backups[0].checksumUri)
        assertNull(backups[1].checksumUri)
        assertEquals(200L, backups[0].size)
        assertEquals(100L, backups[1].size)
        val expectedOld =
            LocalDateTime
                .of(2026, 1, 1, 12, 0, 0)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        assertEquals(expectedOld, backups[1].timestamp)
    }

    private class PublicBackupsDownloads(
        private val files: List<ExportedFile>,
        private val texts: Map<Uri, String> = emptyMap(),
    ) : DownloadsStore {
        override fun export(
            source: File,
            relativePath: String,
            mime: String,
        ): Uri? = null

        override fun list(
            relativePath: String,
            namePrefix: String,
            suffix: String,
        ): List<ExportedFile> = files.filter { it.name.startsWith(namePrefix) && it.name.endsWith(suffix, ignoreCase = true) }

        override fun open(uri: Uri): InputStream? = texts[uri]?.byteInputStream()

        override fun delete(uri: Uri): Boolean = true
    }

    @Test
    fun `外置存储不可用时返回不可用`() {
        val space = StorageBridge.externalSpace(context, null)
        assertFalse("null 目录应判定为不可用", space.available)
        assertEquals(0L, space.total)
    }

    @Test
    fun `外置存储可用时返回可用空间`() {
        val space = StorageBridge.externalSpace(context, context.cacheDir)
        assertTrue("真实目录应判定为可用", space.available)
        assertTrue("总空间应大于 0", space.total > 0L)
    }

    companion object {
        private const val IMPORT_AUTHORITY = "cn.qqtheme.pocketenv.test.documents"
    }
}
