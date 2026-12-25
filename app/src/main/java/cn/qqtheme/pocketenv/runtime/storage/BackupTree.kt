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

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import cn.qqtheme.pocketenv.shared.util.Prefs
import java.io.InputStream

/** 已持久化的 SAF 目录权限。 */
data class PersistedTree(
    val uri: Uri,
    val read: Boolean,
    val write: Boolean,
)

/** 有效的备份目录授权。 */
data class TreeAccess(
    val uri: Uri,
)

/** SAF 目录里的一个文件。 */
data class TreeArchive(
    val name: String,
    val uri: Uri,
    val size: Long,
    val lastModified: Long,
)

/**
 * 备份目录 SAF 授权（只读用途）。
 *
 * <p>用于识别旧版本写在公共 `Download/backups` 的备份；所有写入仍走 MediaStore。
 * 授权 Uri 持久化在 DataStore，使用前校验 `persistedUriPermissions` 的读+写位。
 */
open class BackupTree(
    context: Context,
    private val prefs: Prefs = Prefs(context),
    private val permissions: () -> List<PersistedTree> = {
        context.contentResolver.persistedUriPermissions.map {
            PersistedTree(it.uri, it.isReadPermission, it.isWritePermission)
        }
    },
    private val takePermission: (Uri) -> Unit = { uri ->
        context.contentResolver.takePersistableUriPermission(uri, PERMISSION_FLAGS)
    },
    private val releasePermission: (Uri) -> Unit = { uri ->
        runCatching { context.contentResolver.releasePersistableUriPermission(uri, PERMISSION_FLAGS) }
    },
    private val resolver: () -> android.content.ContentResolver = { context.contentResolver },
) {
    /** 系统目录选择器：引导用户选 `Download/backups`。 */
    fun requestIntent(): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
        }

    /** 记住用户选择的目录；持久化失败时抛异常由调用方提示。 */
    suspend fun remember(uri: Uri) {
        takePermission(uri)
        prefs.putBackupTreeUri(uri.toString())
    }

    /** 取消授权并清空记录。 */
    suspend fun clear() {
        uri()?.let { runCatching { releasePermission(it) } }
        prefs.putBackupTreeUri(null)
    }

    suspend fun uri(): Uri? = prefs.backupTreeUri()?.let { runCatching { it.toUri() }.getOrNull() }

    /** 校验当前授权是否仍含读写位；失效则清空记录并返回 null。 */
    open suspend fun valid(): TreeAccess? {
        val stored = uri() ?: return null
        val permission = permissions().firstOrNull { it.uri == stored }
        if (permission == null || !permission.read || !permission.write) {
            prefs.putBackupTreeUri(null)
            return null
        }
        return TreeAccess(stored)
    }

    /** 列出目录里的全部文件。 */
    suspend fun listFiles(): List<TreeArchive> {
        val access = valid() ?: return emptyList()
        val treeId = runCatching { DocumentsContract.getTreeDocumentId(access.uri) }.getOrNull() ?: return emptyList()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(access.uri, treeId)
        val projection =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
        val result = ArrayList<TreeArchive>()
        runCatching {
            resolver().query(children, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    result.add(
                        TreeArchive(
                            name = name,
                            uri = DocumentsContract.buildDocumentUriUsingTree(access.uri, id),
                            size = cursor.getLong(2),
                            lastModified = cursor.getLong(3),
                        ),
                    )
                }
            }
        }
        return result
    }

    /** 列出目录里的 `.tar.gz` 备份。 */
    open suspend fun listArchives(): List<TreeArchive> = listFiles().filter { it.name.endsWith(".tar.gz", ignoreCase = true) || it.name.endsWith(".tgz", ignoreCase = true) }

    /** 找归档同名的 `.sha256` 校验文件。 */
    open suspend fun findChecksum(archiveName: String): TreeArchive? = listFiles().firstOrNull { it.name == archiveName + ".sha256" }

    suspend fun openInput(uri: Uri): InputStream? = runCatching { resolver().openInputStream(uri) }.getOrNull()

    /** 一次性迁移提示是否已完成。 */
    suspend fun migrated(): Boolean = prefs.backupTreeMigrated()

    suspend fun markMigrated() = prefs.markBackupTreeMigrated()

    companion object {
        private const val PERMISSION_FLAGS =
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
