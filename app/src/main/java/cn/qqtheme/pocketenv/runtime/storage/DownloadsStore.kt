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

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.io.InputStream

/** 公共 Download 目录里本应用导出的一个文件。 */
data class ExportedFile(
    val name: String,
    val uri: Uri,
    val size: Long,
    val lastModified: Long,
)

/**
 * 公共 Download 的导出/查询接口。
 *
 * <p>接口化是为了单测注入 fake；生产实现走 MediaStore，不需要存储权限。
 */
interface DownloadsStore {
    /** 把 [source] 导出到 [relativePath]（如 `Download/backups/`）；同名自有文件会被替换。失败返回 null。 */
    fun export(
        source: File,
        relativePath: String,
        mime: String,
    ): Uri?

    /** 列出 [relativePath] 下本应用自有、文件名以 [namePrefix] 开头且以 [suffix] 结尾的文件。 */
    fun list(
        relativePath: String,
        namePrefix: String,
        suffix: String,
    ): List<ExportedFile>

    fun open(uri: Uri): InputStream?

    fun delete(uri: Uri): Boolean
}

/** MediaStore 实现：API 29+ 写入 Download 不需要任何存储权限。 */
class MediaStoreDownloads(
    private val context: Context,
) : DownloadsStore {
    private val collection: Uri = MediaStore.Downloads.EXTERNAL_CONTENT_URI

    override fun export(
        source: File,
        relativePath: String,
        mime: String,
    ): Uri? {
        if (!source.isFile) return null
        val path = relativePath.ensureTrailingSlash()
        // 同名文件只替换本应用自有的，避免动到用户的其它文件
        list(path, source.name, "").filter { it.name == source.name }.forEach { delete(it.uri) }
        val values =
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, path)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        val uri =
            runCatching { context.contentResolver.insert(collection, values) }.getOrNull()
                ?: return null
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IOException("无法打开输出流")
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            context.contentResolver.update(uri, done, null, null)
            uri
        } catch (error: Exception) {
            runCatching { context.contentResolver.delete(uri, null, null) }
            null
        }
    }

    override fun list(
        relativePath: String,
        namePrefix: String,
        suffix: String,
    ): List<ExportedFile> {
        val path = relativePath.ensureTrailingSlash()
        val projection =
            arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
            )
        val selection =
            MediaStore.MediaColumns.RELATIVE_PATH + " = ? AND " +
                MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?"
        val args = arrayOf(path, namePrefix + "%")
        val result = ArrayList<ExportedFile>()
        runCatching {
            context.contentResolver.query(collection, projection, selection, args, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val name = cursor.getString(1) ?: continue
                    if (!name.endsWith(suffix, ignoreCase = true)) continue
                    result.add(
                        ExportedFile(
                            name = name,
                            uri = Uri.withAppendedPath(collection, id.toString()),
                            size = cursor.getLong(2),
                            lastModified = cursor.getLong(3) * 1000L,
                        ),
                    )
                }
            }
        }
        return result
    }

    override fun open(uri: Uri): InputStream? = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()

    override fun delete(uri: Uri): Boolean = runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
}

/** MediaStore 的 RELATIVE_PATH 约定以 `/` 结尾。 */
internal fun String.ensureTrailingSlash(): String = if (endsWith("/")) this else "$this/"
