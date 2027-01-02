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
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import cn.qqtheme.pocketenv.shared.model.BackupPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** 批量发布导出产物的结果计数；[uris] 为已发布文件的 content:// 地址，供「打开」经 Intent 拉起。 */
data class ExportOutcome(
    val exported: Int,
    val failed: Int,
    val uris: List<Uri> = emptyList(),
)

/** 外置存储卷的空间：available=false 表示不可用（未挂载或无法读取）。 */
data class StorageSpace(
    val available: Boolean,
    val free: Long,
    val total: Long,
)

/** 应用专属备份目录中尚未持久化到公共存储的文件分类。 */
enum class LocalBackupKind { UBUNTU_ENV, ROOTFS, PROJECT }

/** 公共备份目录中可恢复的 Ubuntu 增量备份及其校验值。 */
data class ExportedBackup(
    val name: String,
    val uri: Uri,
    val checksumUri: Uri?,
    val hash: String,
    val timestamp: Long,
    val size: Long,
)

/** 应用专属备份目录中尚未持久化到公共存储的备份文件。 */
data class LocalBackup(
    val name: String,
    val kind: LocalBackupKind,
    val hash: String,
    val timestamp: Long,
    val size: Long,
)

/**
 * 应用可写目录与 guest `/sdcard` 的桥。
 *
 * <p>guest 的 `/sdcard` 映射到应用专属外部目录下的 `sdcard/`；公共 `Download/backups` 由
 * [DownloadsStore] 经 MediaStore 导出，不需要全文件访问。
 */
class StorageBridge(
    context: Context,
    private val downloads: DownloadsStore = MediaStoreDownloads(context),
) {
    private val appContext: Context = context.applicationContext

    /** guest `/sdcard` 对应的宿主目录。 */
    val guestRoot: File =
        File(
            appContext.getExternalFilesDir(null) ?: appContext.filesDir,
            GUEST_ROOT_NAME,
        )

    /** 待恢复副本目录（应用专属外部目录下的 `restore/`）。 */
    val restoreDir: File =
        File(
            appContext.getExternalFilesDir(null) ?: appContext.filesDir,
            RESTORE_DIR_NAME,
        )

    /** 确保 guest 可见的 Download 与 backups 目录存在。 */
    fun prepareGuestDirs(): Boolean {
        val download = File(guestRoot, DOWNLOAD_DIR_NAME)
        val backups = File(download, BACKUP_DIR_NAME)
        return (download.isDirectory || download.mkdirs()) && (backups.isDirectory || backups.mkdirs())
    }

    /** guest 路径（`/sdcard/...` 或 `/storage/emulated/0/...`）换算为宿主文件；越界返回 null。 */
    fun guestToHost(path: String): File? {
        val rest =
            when {
                path == SDCARD || path == SDCARD + "/" -> ""
                path.startsWith(SDCARD + "/") -> path.removePrefix(SDCARD + "/")
                path == EXTERNAL_STORAGE || path == EXTERNAL_STORAGE + "/" -> ""
                path.startsWith(EXTERNAL_STORAGE + "/") -> path.removePrefix(EXTERNAL_STORAGE + "/")
                else -> return null
            }
        if (rest.isEmpty()) return guestRoot
        val parts = rest.split("/")
        if (parts.any { it == ".." || it.isEmpty() }) return null
        return File(guestRoot, rest)
    }

    /** 宿主文件换算为 guest 路径；不在应用目录内返回 null。 */
    fun hostToGuest(file: File): String? {
        val root = runCatching { guestRoot.canonicalFile }.getOrElse { return null }
        val target = runCatching { file.canonicalFile }.getOrElse { return null }
        val rootPath = root.path
        return when {
            target.path == rootPath -> SDCARD
            target.path.startsWith(rootPath + File.separator) ->
                SDCARD + "/" + target.path.removePrefix(rootPath + File.separator)
            else -> null
        }
    }

    /** 待恢复副本换算为 guest 路径；必须为 [restoreDir] 直属的现存文件，否则返回 null。 */
    fun restoreGuestPath(file: File): String? {
        val root = runCatching { restoreDir.canonicalFile }.getOrElse { return null }
        val target = runCatching { file.canonicalFile }.getOrElse { return null }
        if (!target.isFile) return null
        if (target.parentFile != root) return null
        return RESTORE_GUEST_DIR + "/" + target.name
    }

    /** 把 guest 文件导出到公共 Download/backups；[deleteLocal] 为 true 时导出成功后删除应用内副本。 */
    fun exportGuest(
        guestPath: String,
        deleteLocal: Boolean,
    ): Uri? {
        val source = guestToHost(guestPath) ?: return null
        if (!source.isFile) return null
        val relative = relativePathOf(guestPath) ?: return null
        val uri = downloads.export(source, relative, mimeOf(source.name)) ?: return null
        if (deleteLocal) source.delete()
        return uri
    }

    /** 批量发布脚本导出产物到公共 Download/backups，返回成功与失败计数；[keepLocal] 为 true 的保留应用内副本。 */
    fun publishExports(
        paths: List<String>,
        keepLocal: (String) -> Boolean = { false },
    ): ExportOutcome {
        var exported = 0
        var failed = 0
        val uris = ArrayList<Uri>(paths.size)
        for (path in paths) {
            val uri = exportGuest(path, deleteLocal = !keepLocal(path))
            if (uri != null) {
                exported++
                uris += uri
            } else {
                failed++
            }
        }
        return ExportOutcome(exported, failed, uris)
    }

    /** 导出宿主文件到公共 Download。 */
    fun export(
        source: File,
        relativePath: String,
        mime: String,
    ): Uri? = downloads.export(source, relativePath, mime)

    /** 列出公共 Download 下本应用自有的导出文件。 */
    fun listExported(
        relativePath: String,
        namePrefix: String,
        suffix: String,
    ): List<ExportedFile> = downloads.list(relativePath, namePrefix, suffix)

    /** 列出公共备份目录中的 Ubuntu 增量备份（合并 .sha256 校验值），按时间降序。 */
    fun listExportedBackups(): List<ExportedBackup> {
        val entries = downloads.list(BACKUP_RELATIVE_PATH, BackupPaths.INCREMENTAL_PREFIX, "")
        val checksums =
            entries
                .filter { it.name.endsWith(BackupPaths.CHECKSUM_SUFFIX, ignoreCase = true) }
                .associateBy { it.name }
        return entries
            .filter { BackupPaths.isIncrementalBackup(it.name) }
            .map { file ->
                val sidecar = checksums[file.name + BackupPaths.CHECKSUM_SUFFIX]
                ExportedBackup(
                    name = file.name,
                    uri = file.uri,
                    checksumUri = sidecar?.uri,
                    hash = sidecar?.let { readExportedChecksum(it.uri) } ?: HASH_MISSING,
                    timestamp = BackupPaths.backupTimestamp(file.name) ?: file.lastModified,
                    size = file.size,
                )
            }.sortedWith(compareByDescending<ExportedBackup> { it.timestamp }.thenByDescending { it.name })
    }

    /** 列出应用专属备份目录中的备份文件（.sha256 校验旁文件合并到对应归档），按时间降序。 */
    fun listLocalBackups(): List<LocalBackup> {
        val files = BackupPaths.localDir(guestRoot).listFiles() ?: return emptyList()
        return files
            .filter { it.isFile && !it.name.endsWith(BackupPaths.CHECKSUM_SUFFIX, ignoreCase = true) }
            .map { file ->
                LocalBackup(
                    name = file.name,
                    kind = localBackupKind(file.name),
                    hash = readChecksum(File(file.parentFile, file.name + BackupPaths.CHECKSUM_SUFFIX)),
                    timestamp = BackupPaths.backupTimestamp(file.name) ?: file.lastModified(),
                    size = file.length(),
                )
            }.sortedWith(compareByDescending<LocalBackup> { it.timestamp }.thenByDescending { it.name })
    }

    /** 把应用内备份文件及同名校验文件持久化到公共 Download/backups；主文件导出成功后删除应用内副本。 */
    fun persistLocalBackup(name: String): Boolean {
        val file = localBackupFile(name) ?: return false
        if (!file.isFile) return false
        val guestPath = hostToGuest(file) ?: return false
        exportGuest(guestPath, deleteLocal = false) ?: return false
        val checksum = File(file.parentFile, name + BackupPaths.CHECKSUM_SUFFIX)
        if (checksum.isFile) {
            hostToGuest(checksum)?.let { exportGuest(it, deleteLocal = false) }
        }
        file.delete()
        checksum.delete()
        return true
    }

    /** 删除应用内备份文件及同名校验文件。 */
    fun deleteLocalBackup(name: String): Boolean {
        val file = localBackupFile(name) ?: return false
        val removed = file.delete()
        File(file.parentFile, name + BackupPaths.CHECKSUM_SUFFIX).delete()
        return removed
    }

    /** 校验备份名并定位应用内文件；越界、校验旁文件或目录返回 null。 */
    private fun localBackupFile(name: String): File? {
        if (name.endsWith(BackupPaths.CHECKSUM_SUFFIX, ignoreCase = true)) return null
        if (name.isBlank() || name.contains('/') || name.contains('\\') || name == "." || name == "..") return null
        return File(BackupPaths.localDir(guestRoot), name)
    }

    /** 读取 sha256sum 旁文件首行首列哈希；缺失或读取失败返回占位符。 */
    private fun readChecksum(file: File): String {
        if (!file.isFile) return HASH_MISSING
        return runCatching {
            parseChecksumLine(file.bufferedReader().use { it.readLine() })
        }.getOrDefault(HASH_MISSING)
    }

    /** 读取公共备份校验文件首行首列哈希；缺失或读取失败返回占位符。 */
    private fun readExportedChecksum(uri: Uri): String =
        runCatching {
            parseChecksumLine(openExported(uri)?.bufferedReader()?.use { it.readLine() })
        }.getOrDefault(HASH_MISSING)

    private fun parseChecksumLine(line: String?): String =
        line
            ?.trim()
            ?.substringBefore(' ')
            ?.takeIf { it.isNotEmpty() }
            ?: HASH_MISSING

    /** 读取公共 Download 里的本应用文件。 */
    fun openExported(uri: Uri): java.io.InputStream? = downloads.open(uri)

    /** 递归导入 SAF 目录树到 [destDir]；拒绝越界名与超过 2 GB 的内容。返回复制文件数。 */
    suspend fun importTree(
        treeUri: Uri,
        destDir: File,
        onProgress: (Int) -> Unit = {},
    ): Int =
        withContext(Dispatchers.IO) {
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)
            var count = 0
            var bytes = 0L

            fun walk(
                docId: String,
                parent: File,
            ) {
                val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                appContext.contentResolver.query(children, IMPORT_PROJECTION, null, null, null)?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0) ?: continue
                        val name = safeImportName(cursor.getString(1)) ?: continue
                        val mime = cursor.getString(2)
                        val size = cursor.getLong(3)
                        val child = File(parent, name)
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (child.mkdirs() || child.isDirectory) walk(id, child)
                        } else {
                            bytes += size
                            require(bytes <= MAX_IMPORT_BYTES) { "导入内容超过 2 GB" }
                            child.parentFile?.mkdirs()
                            val input =
                                appContext.contentResolver.openInputStream(
                                    DocumentsContract.buildDocumentUriUsingTree(treeUri, id),
                                ) ?: continue
                            input.use { source -> child.outputStream().use { source.copyTo(it) } }
                            count++
                            onProgress(count)
                        }
                    }
                }
            }
            walk(rootId, destDir)
            count
        }

    companion object {
        /** guest 里 `/sdcard` 的名称。 */
        const val SDCARD = "/sdcard"

        /** guest 里公共存储的绝对路径别名。 */
        const val EXTERNAL_STORAGE = "/storage/emulated/0"

        /** 应用专属目录下承载 guest `/sdcard` 的子目录名。 */
        private const val GUEST_ROOT_NAME = "sdcard"

        /** 待恢复副本子目录名。 */
        const val RESTORE_DIR_NAME = "restore"

        /** 待恢复副本在 guest 内的挂载点。 */
        const val RESTORE_GUEST_DIR = "/tmp/pocketenv-restore"

        /** 公共下载目录名。 */
        const val DOWNLOAD_DIR_NAME = BackupPaths.DOWNLOAD_DIR

        /** 备份子目录名。 */
        const val BACKUP_DIR_NAME = BackupPaths.BACKUP_DIR

        /** 公共备份目录的 MediaStore 相对路径。 */
        const val BACKUP_RELATIVE_PATH = BackupPaths.RELATIVE_PATH

        /** 缺少 .sha256 旁文件时的哈希占位符。 */
        const val HASH_MISSING = "—"

        /** 固定宿主备份目录（guest 可见路径）：构建、备份与导入/导出共用。 */
        const val BACKUP_DIR_PATH = BackupPaths.GUEST_DIR + "/"

        /** 公共下载根目录（guest 可见路径）：Vite dist 发布包直接导出到 SD 卡 Download。 */
        const val DOWNLOAD_DIR_PATH = BackupPaths.DOWNLOAD_GUEST_DIR + "/"

        /** 公共下载根目录的 MediaStore 相对路径。 */
        const val DOWNLOAD_RELATIVE_PATH = BackupPaths.DOWNLOAD_RELATIVE_PATH

        /** guest 路径对应的 MediaStore 相对路径：备份目录或下载根目录直系文件，其余返回 null。 */
        fun relativePathOf(guestPath: String): String? =
            when {
                guestPath.startsWith(BACKUP_DIR_PATH) -> BACKUP_RELATIVE_PATH
                guestPath.startsWith(DOWNLOAD_DIR_PATH) ->
                    guestPath
                        .removePrefix(DOWNLOAD_DIR_PATH)
                        .takeIf { it.isNotEmpty() && !it.contains('/') }
                        ?.let { DOWNLOAD_RELATIVE_PATH }
                else -> null
            }

        /** 按文件名契约归类备份目录中的文件。 */
        @JvmStatic
        fun localBackupKind(name: String): LocalBackupKind =
            when {
                BackupPaths.isIncrementalBackup(name) -> LocalBackupKind.UBUNTU_ENV
                name == BackupPaths.ROOTFS_NAME -> LocalBackupKind.ROOTFS
                else -> LocalBackupKind.PROJECT
            }

        /** 目录所在卷的可用/总空间；dir 为 null 或无法读取（total<=0）时 available=false。可用字节取 StorageManager 的可分配字节。 */
        @JvmStatic
        fun externalSpace(
            context: Context,
            dir: File?,
        ): StorageSpace {
            if (dir == null) return StorageSpace(false, 0L, 0L)
            val total = dir.totalSpace
            if (total <= 0L) return StorageSpace(false, 0L, 0L)
            val free =
                try {
                    context.getSystemService(StorageManager::class.java)?.getAllocatableBytes(StorageManager.UUID_DEFAULT) ?: 0L
                } catch (error: IOException) {
                    0L
                }
            return StorageSpace(true, free, total)
        }

        /** 单次导入上限：2 GB。 */
        private const val MAX_IMPORT_BYTES = 2L * 1024 * 1024 * 1024

        private val IMPORT_PROJECTION =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
            )

        /** 系统目录选择器 Intent（项目导入选择目录）。 */
        @JvmStatic
        fun treePickerIntent(): Intent =
            Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                addFlags(Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
            }

        /** 从目录树 Uri 取根目录名；无法识别或越界返回 null。 */
        fun importRootName(treeUri: Uri): String? {
            val id = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
            val decoded = Uri.decode(id.substringAfterLast(':'))
            return safeImportName(decoded.substringAfterLast('/'))
        }

        /** 清洗 SAF 文件名：拒绝空名、`.`、`..` 与路径分隔符。 */
        internal fun safeImportName(name: String?): String? {
            if (name == null) return null
            val trimmed = name.trim()
            if (trimmed.isEmpty() || trimmed == "." || trimmed == "..") return null
            if (trimmed.contains('/') || trimmed.contains('\\')) return null
            return trimmed
        }

        /** 按扩展名推断 MediaStore MIME。 */
        fun mimeOf(name: String): String =
            when {
                name.endsWith(".apk", ignoreCase = true) -> "application/vnd.android.package-archive"
                name.endsWith(".jar", ignoreCase = true) -> "application/java-archive"
                name.endsWith(".tar.gz", ignoreCase = true) || name.endsWith(".tgz", ignoreCase = true) -> "application/gzip"
                name.endsWith(".zip", ignoreCase = true) -> "application/zip"
                name.endsWith(".sha256", ignoreCase = true) -> "text/plain"
                else -> "application/octet-stream"
            }
    }
}
