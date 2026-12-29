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
package cn.qqtheme.pocketenv.runtime.provider

import android.content.pm.ProviderInfo
import android.database.Cursor
import android.provider.DocumentsContract
import cn.qqtheme.pocketenv.runtime.container.Rootfs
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
import java.io.FileNotFoundException
import java.nio.file.Files
import java.nio.file.Paths

/** SAF 安全边界：授权开关、/root 写边界、路径穿越与符号链接逃逸。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RootfsProviderTest {
    private val app = RuntimeEnvironment.getApplication()
    private val rootfs = Rootfs(app)
    private val root get() = rootfs.rootfs
    private var provider: RootfsProvider? = null

    private val docColumns =
        arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        )

    @Before
    fun setUp() {
        Rootfs.deleteRecursively(root)
        root.mkdirs()
        File(root, "etc").mkdirs()
        File(root, "root").mkdirs()
        File(root, "etc/passwd").writeText("root:x:0:0")
        File(root, "root/note.txt").writeText("hello")
        SafAccess.setCached(true)
        val info =
            ProviderInfo().apply {
                authority = RootfsProvider.AUTHORITY
                exported = true
                grantUriPermissions = true
                readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
                writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
            }
        provider =
            RootfsProvider().also {
                it.attachInfo(app, info)
                it.onCreate()
            }
    }

    @After
    fun tearDown() {
        SafAccess.setCached(false)
        Rootfs.deleteRecursively(root)
        provider = null
    }

    @Test
    fun `关闭授权后隐藏root并拒绝所有访问入口`() {
        SafAccess.setCached(false)
        val p = provider!!

        CursorReader(p.queryRoots(null)).use { cursor ->
            assertEquals("关闭授权时不应声明 root", 0, cursor.count)
        }
        assertThrows(FileNotFoundException::class.java) { p.queryDocument("root", null) }
        assertThrows(FileNotFoundException::class.java) { p.queryDocument("etc/passwd", null) }
        assertThrows(FileNotFoundException::class.java) { p.queryChildDocuments("rootfs", docColumns, "") }
        assertThrows(FileNotFoundException::class.java) { p.openDocument("etc/passwd", "r", null) }
        assertThrows(FileNotFoundException::class.java) { p.openDocument("root/note.txt", "w", null) }
        assertThrows(FileNotFoundException::class.java) { p.createDocument("root", "text/plain", "new.txt") }
        assertThrows(FileNotFoundException::class.java) { p.deleteDocument("root/note.txt") }
        assertThrows(FileNotFoundException::class.java) { p.renameDocument("root/note.txt", "renamed.txt") }
        assertFalse(p.isChildDocument("root", "root/note.txt"))
    }

    @Test
    fun `授权开启后root可写而系统目录只读`() {
        val p = provider!!

        CursorReader(p.queryRoots(null)).use { cursor ->
            assertEquals(1, cursor.count)
            assertTrue(cursor.moveToFirst())
            assertEquals(RootfsProvider.ROOT_ID, cursor.getString(cursor.getColumnIndexOrThrow(DocumentsContract.Root.COLUMN_ROOT_ID)))
        }
        p.openDocument("etc/passwd", "r", null).close()
        assertThrows(FileNotFoundException::class.java) { p.openDocument("etc/passwd", "w", null) }
        assertThrows(FileNotFoundException::class.java) { p.openDocument("etc/passwd", "rw", null) }
        p.openDocument("root/note.txt", "r", null).close()
        p.openDocument("root/note.txt", "w", null).close()

        val created = p.createDocument("root", "text/plain", "new.txt")
        assertEquals("root/new.txt", created)
        assertTrue(File(root, "root/new.txt").isFile)
        assertEquals("root/new (1).txt", p.createDocument("root", "text/plain", "new.txt"))
        assertThrows(FileNotFoundException::class.java) { p.createDocument("etc", "text/plain", "evil.txt") }
        assertThrows(FileNotFoundException::class.java) { p.createDocument("rootfs", "text/plain", "top.txt") }
        assertFalse("系统目录不应被创建文件", File(root, "etc/evil.txt").exists())
    }

    @Test
    fun `拒绝路径穿越与非法documentId`() {
        val p = provider!!
        val badIds =
            listOf(
                "",
                "/etc/passwd",
                "../outside",
                "root/../../etc/passwd",
                "root/./note.txt",
                "root//note.txt",
                "root/",
            )
        for (id in badIds) {
            assertThrows("应拒绝非法 documentId: $id", FileNotFoundException::class.java) {
                p.queryDocument(id, null)
            }
            assertThrows("应拒绝非法 documentId: $id", FileNotFoundException::class.java) {
                p.openDocument(id, "r", null)
            }
        }
    }

    @Test
    fun `拒绝非法文件名`() {
        val p = provider!!
        val badNames = listOf("", ".", "..", "../evil.txt", "a/b.txt", "bad\u0000name")
        for (name in badNames) {
            assertThrows("新建应拒绝非法文件名: $name", FileNotFoundException::class.java) {
                p.createDocument("root", "text/plain", name)
            }
            assertThrows("改名应拒绝非法文件名: $name", FileNotFoundException::class.java) {
                p.renameDocument("root/note.txt", name)
            }
        }
    }

    @Test
    fun `隐藏指向rootfs外的符号链接且不可写入`() {
        val p = provider!!
        val outside = File(app.cacheDir, "outside-${System.nanoTime()}.txt").apply { writeText("secret") }
        try {
            Files.createSymbolicLink(File(root, "etc/outside").toPath(), outside.toPath())
            Files.createSymbolicLink(File(root, "root/outside").toPath(), outside.toPath())
            // 指向 rootfs 内部但位于 /root 之外：不得经 /root 写入
            Files.createSymbolicLink(File(root, "root/passwd-link").toPath(), Paths.get("../etc/passwd"))

            assertThrows(FileNotFoundException::class.java) { p.queryDocument("etc/outside", null) }
            assertThrows(FileNotFoundException::class.java) { p.openDocument("etc/outside", "r", null) }
            assertThrows(FileNotFoundException::class.java) { p.openDocument("root/outside", "w", null) }
            assertThrows(FileNotFoundException::class.java) { p.openDocument("root/passwd-link", "w", null) }

            CursorReader(p.queryChildDocuments("root", docColumns, "")).use { cursor ->
                val ids = cursor.ids()
                assertTrue(ids.contains("root/note.txt"))
                assertFalse("rootfs 外链接不应可见", ids.contains("root/outside"))
                assertTrue("rootfs 内只读链接可列出但不可写", ids.contains("root/passwd-link"))
            }
            CursorReader(p.queryChildDocuments("etc", docColumns, "")).use { cursor ->
                val names = cursor.names()
                assertFalse("rootfs 外链接不应可见", names.contains("outside"))
            }
            assertThrows(FileNotFoundException::class.java) { p.createDocument("root/passwd-link", "text/plain", "x.txt") }
            assertFalse(p.isChildDocument("root", "root/outside"))
            assertEquals("secret", outside.readText())
        } finally {
            outside.delete()
        }
    }

    @Test
    fun `删除与重命名只允许root下节点`() {
        val p = provider!!
        assertThrows(FileNotFoundException::class.java) { p.deleteDocument("root") }
        assertThrows(FileNotFoundException::class.java) { p.deleteDocument("etc/passwd") }
        assertThrows(FileNotFoundException::class.java) { p.renameDocument("root", "renamed") }
        assertThrows(FileNotFoundException::class.java) { p.renameDocument("etc/passwd", "shadow") }
        assertTrue(File(root, "etc/passwd").isFile)

        assertEquals("root/renamed.txt", p.renameDocument("root/note.txt", "renamed.txt"))
        assertTrue(File(root, "root/renamed.txt").isFile)
        assertFalse(File(root, "root/note.txt").exists())

        p.deleteDocument("root/renamed.txt")
        assertFalse(File(root, "root/renamed.txt").exists())
    }

    @Test
    fun `isChildDocument按规范化路径判断`() {
        val p = provider!!
        assertTrue(p.isChildDocument(RootfsProvider.ROOT_ID, "root"))
        assertTrue(p.isChildDocument("root", "root/note.txt"))
        assertFalse(p.isChildDocument("root", "etc/passwd"))
        assertFalse(p.isChildDocument("root", "root"))
    }

    private class CursorReader(
        private val cursor: Cursor,
    ) : AutoCloseable {
        val count: Int get() = cursor.count

        fun moveToFirst(): Boolean = cursor.moveToFirst()

        fun getString(index: Int): String = cursor.getString(index)

        fun getColumnIndexOrThrow(name: String): Int = cursor.getColumnIndexOrThrow(name)

        fun ids(): List<String> = column(DocumentsContract.Document.COLUMN_DOCUMENT_ID)

        fun names(): List<String> = column(DocumentsContract.Document.COLUMN_DISPLAY_NAME)

        private fun column(name: String): List<String> {
            val index = cursor.getColumnIndexOrThrow(name)
            return buildList {
                while (cursor.moveToNext()) add(cursor.getString(index))
            }
        }

        override fun close() = cursor.close()
    }
}
