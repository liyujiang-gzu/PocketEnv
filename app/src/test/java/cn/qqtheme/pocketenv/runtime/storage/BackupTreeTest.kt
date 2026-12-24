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
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/** 备份目录 SAF 授权：持久化、撤销失效与一次性迁移标记。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupTreeTest {
    private val context = RuntimeEnvironment.getApplication()
    private val uri: Uri = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload%2Fbackups")
    private var permissions: List<PersistedTree> = emptyList()
    private var taken: Uri? = null
    private lateinit var tree: BackupTree

    @Before
    fun setUp() {
        runBlocking { Prefs(context).clear() }
        permissions = emptyList()
        tree =
            BackupTree(
                context,
                permissions = { permissions },
                takePermission = {
                    taken = it
                    permissions = listOf(PersistedTree(it, true, true))
                },
                releasePermission = { permissions = emptyList() },
            )
    }

    @Test
    fun `未授权时目录无效`() =
        runBlocking {
            assertNull(tree.valid())
            assertNull(tree.uri())
        }

    @Test
    fun `授权后持久化并可复用`() =
        runBlocking {
            tree.remember(uri)

            assertEquals(uri, taken)
            assertEquals(uri, tree.uri())
            assertEquals(uri, tree.valid()?.uri)

            // 新实例从持久化读取，模拟重启
            val fresh =
                BackupTree(
                    context,
                    permissions = { permissions },
                    takePermission = { },
                    releasePermission = { },
                )
            assertEquals(uri, fresh.valid()?.uri)
        }

    @Test
    fun `权限被撤销后失效并清理记录`() =
        runBlocking {
            tree.remember(uri)
            permissions = emptyList()

            assertNull(tree.valid())
            assertNull(tree.uri())
        }

    @Test
    fun `列出目录里的归档与校验旁文件`() =
        runBlocking {
            tree.remember(uri)
            ShadowContentResolver.registerProviderInternal(AUTHORITY, FakeTreeProvider())

            val archives = tree.listArchives()

            assertEquals(listOf("ubuntu-delta-1.tar.gz"), archives.map { it.name })
            assertEquals("ubuntu-delta-1.tar.gz.sha256", tree.findChecksum("ubuntu-delta-1.tar.gz")?.name)
        }

    @Test
    fun `迁移标记默认未完成且可置位`() =
        runBlocking {
            assertFalse(tree.migrated())
            tree.markMigrated()
            assertTrue(tree.migrated())
        }

    private class FakeTreeProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            val cursor = MatrixCursor(projection ?: arrayOf())
            cursor.addRow(arrayOf<Any?>("doc1", "ubuntu-delta-1.tar.gz", 10L, 1L))
            cursor.addRow(arrayOf<Any?>("doc2", "ubuntu-delta-1.tar.gz.sha256", 5L, 2L))
            return cursor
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

    companion object {
        private const val AUTHORITY = "com.android.externalstorage.documents"
    }
}
