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

import android.net.Uri
import cn.qqtheme.pocketenv.runtime.storage.DownloadsStore
import cn.qqtheme.pocketenv.runtime.storage.ExportedFile
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/** rootfs 本地归档定位、校验与导出。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RootfsArchiveTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var downloads: FakeDownloads
    private lateinit var storage: StorageBridge
    private lateinit var archive: RootfsArchive

    private class FakeDownloads : DownloadsStore {
        val exported = ArrayList<Pair<File, String>>()
        var listed: List<ExportedFile> = emptyList()
        var content: ByteArray = ByteArray(0)

        override fun export(
            source: File,
            relativePath: String,
            mime: String,
        ): Uri {
            exported.add(source to relativePath)
            return Uri.parse("content://downloads/${source.name}")
        }

        override fun list(
            relativePath: String,
            namePrefix: String,
            suffix: String,
        ): List<ExportedFile> = listed

        override fun open(uri: Uri): InputStream = ByteArrayInputStream(content)

        override fun delete(uri: Uri): Boolean = true
    }

    @Before
    fun setUp() {
        downloads = FakeDownloads()
        storage = StorageBridge(context, downloads)
        storage.prepareGuestDirs()
        archive = RootfsArchive(context, storage)
    }

    @Test
    fun `本地归档固定在应用目录的 Download 下`() {
        assertEquals(File(storage.guestRoot, "Download/backups/rootfs.tar.gz"), archive.localFile())
        assertEquals(File(storage.guestRoot, "Download/backups/rootfs.tar.gz.sha256"), archive.sha256File())
    }

    @Test
    fun `存在时返回大小与修改时间`() {
        assertNull(archive.localInfo())

        archive.localFile().writeText("rootfs")

        val info = archive.localInfo()!!
        assertEquals("rootfs.tar.gz", info.name)
        assertTrue(info.size > 0)
    }

    @Test
    fun `本地缺失时从 MediaStore 自有文件复制回来`() =
        kotlinx.coroutines.runBlocking {
            downloads.listed =
                listOf(ExportedFile("rootfs.tar.gz", Uri.parse("content://downloads/1"), 3, 0))
            downloads.content = "abc".toByteArray()

            val located = archive.locate()

            assertEquals(archive.localFile(), located)
            assertEquals("abc", archive.localFile().readText())
        }

    @Test
    fun `导出本地归档到公共备份目录`() {
        archive.localFile().writeText("rootfs")
        archive.sha256File().writeText("abc  rootfs.tar.gz\n")

        val uri = archive.export()

        assertEquals("content://downloads/rootfs.tar.gz", uri.toString())
        assertEquals(2, downloads.exported.size)
        assertTrue(downloads.exported.all { it.second == StorageBridge.BACKUP_RELATIVE_PATH })
    }

    @Test
    fun `有校验旁文件时按旁文件校验`() {
        val file = archive.localFile().apply { writeText("hello") }
        archive.sha256File().writeText("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824  rootfs.tar.gz\n")

        archive.verifyIfPossible(file)

        archive.sha256File().writeText("bad  rootfs.tar.gz\n")
        assertThrows(IOException::class.java) { archive.verifyIfPossible(file) }
    }

    @Test
    fun `本地缺失时LOCAL从MediaStore复制且不联网`() =
        kotlinx.coroutines.runBlocking {
            downloads.listed =
                listOf(ExportedFile("rootfs.tar.gz", Uri.parse("content://downloads/2"), 3, 0))
            downloads.content = "abc".toByteArray()

            val result =
                RootfsDownloader(context, archive).download(RootfsDownloader.LOCAL, null, null) { _, _ ->
                    throw AssertionError("MediaStore 有副本时不应联网")
                }

            assertEquals(archive.localFile(), result)
            assertEquals("abc", archive.localFile().readText())
        }

    @Test
    fun `本地归档优先且不联网`() =
        kotlinx.coroutines.runBlocking {
            archive.localFile().writeText("hello")
            archive.sha256File().writeText("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824  rootfs.tar.gz\n")

            val result =
                RootfsDownloader(context, archive).download(RootfsDownloader.LOCAL, null, null) { _, _ ->
                    throw AssertionError("本地归档存在时不应联网")
                }

            assertEquals(archive.localFile(), result)
        }

    @Test
    fun `没有校验旁文件时放行`() {
        val file = archive.localFile().apply { writeText("hello") }

        archive.verifyIfPossible(file)
    }
}
