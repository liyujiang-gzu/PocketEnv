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

import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.DocumentsProvider
import cn.qqtheme.pocketenv.BuildConfig
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.URLConnection

/**
 * 通过 SAF（存储访问框架）把 rootfs 暴露给 Android 文件管理器。
 *
 * <p>rootfs 不能直接放到 /sdcard：共享存储的 FUSE 不支持符号链接和执行权限，proot 会起不来。所以文件仍保存在应用内部存储，由这个
 * DocumentsProvider 提供给系统文件管理器和其他支持 SAF 的应用浏览、复制。
 *
 * <p>除 /root 外都只读：宿主持有的文件句柄绕过了 proot 的权限映射，改动系统文件可能破坏 apt/dpkg 的状态。/root 是用户自己的目录，允许文件管理器读写，方便把文件拷进拷出。
 */
class RootfsProvider : DocumentsProvider() {
    private var rootfs: Rootfs? = null

    override fun onCreate(): Boolean {
        val context = context
        if (context != null) {
            rootfs = Rootfs(context)
        }
        return true
    }

    override fun queryRoots(projection: Array<String>?): Cursor {
        val columns = projection ?: ROOT_COLUMNS
        val cursor = MatrixCursor(columns)
        // 「授权访问 Ubuntu」关闭时不声明 root，第三方 SAF 客户端看不到「口袋环境」。
        if (safAccessNotGranted()) return cursor
        val row = cursor.newRow()
        for (column in columns) {
            when (column) {
                DocumentsContract.Root.COLUMN_ROOT_ID -> row.add(ROOT_ID)
                DocumentsContract.Root.COLUMN_DOCUMENT_ID -> row.add(ROOT_ID)
                DocumentsContract.Root.COLUMN_TITLE -> row.add(ROOT_NAME)
                DocumentsContract.Root.COLUMN_SUMMARY -> row.add("容器文件与个人数据")
                DocumentsContract.Root.COLUMN_FLAGS ->
                    row.add(
                        DocumentsContract.Root.FLAG_LOCAL_ONLY
                            or DocumentsContract.Root.FLAG_SUPPORTS_CREATE
                            or DocumentsContract.Root.FLAG_SUPPORTS_IS_CHILD,
                    )
                DocumentsContract.Root.COLUMN_ICON -> row.add(R.drawable.ic_launcher)
                DocumentsContract.Root.COLUMN_MIME_TYPES -> row.add("*/*")
                DocumentsContract.Root.COLUMN_AVAILABLE_BYTES -> row.add(allocatableBytes())
                else -> row.add(null)
            }
        }
        return cursor
    }

    @Throws(FileNotFoundException::class)
    override fun queryDocument(
        documentId: String,
        projection: Array<String>?,
    ): Cursor {
        // 关闭时不只隐藏 root：已缓存 documentId 的客户端仍不该读到内容
        val file = fileFor(documentId)
        if (safAccessNotGranted() || file == null || !file.exists()) {
            throw FileNotFoundException(documentId)
        }
        val columns = projection ?: DOCUMENT_COLUMNS
        val cursor = MatrixCursor(columns)
        addDocument(cursor, columns, documentId, file)
        return cursor
    }

    @Throws(FileNotFoundException::class)
    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        // 关闭时不只隐藏 root：已缓存 parentDocumentId 的客户端仍不该读到内容
        val parent = fileFor(parentDocumentId)
        if (safAccessNotGranted() || parent == null || !parent.isDirectory) {
            throw FileNotFoundException(parentDocumentId)
        }
        val columns = projection ?: DOCUMENT_COLUMNS
        val cursor = MatrixCursor(columns)
        val children = parent.listFiles()
        if (children != null) {
            children.sortWith { a, b ->
                if (a.isDirectory != b.isDirectory) {
                    if (a.isDirectory) -1 else 1
                } else {
                    a.name.compareTo(b.name, ignoreCase = true)
                }
            }
            for (child in children) {
                val id = childId(parentDocumentId, child.name)
                // 指向 rootfs 之外（例如 /proc）的符号链接不对外暴露
                if (fileFor(id) == null) continue
                addDocument(cursor, columns, id, child)
            }
        }
        return cursor
    }

    @Throws(FileNotFoundException::class)
    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?,
    ): ParcelFileDescriptor {
        // 关闭时不只隐藏 root：已缓存 documentId 的客户端仍不该读到内容
        val file = fileFor(documentId)
        if (safAccessNotGranted() || file == null || !file.isFile) {
            throw FileNotFoundException(documentId)
        }
        if (mode != "r" && !writable(file)) throw FileNotFoundException("/root 以外为只读")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    @Throws(FileNotFoundException::class)
    override fun createDocument(
        parentDocumentId: String,
        mimeType: String,
        displayName: String,
    ): String {
        val parent = fileFor(parentDocumentId)
        if (safAccessNotGranted() || parent == null || !parent.isDirectory || !writable(parent) || idCannotWrite(parentDocumentId)) {
            throw FileNotFoundException("只有 /root 可写")
        }
        val name = sanitizeName(displayName)
        if (name == null) throw FileNotFoundException("非法文件名：$displayName")
        val target = uniqueFile(parent, name)
        try {
            if (DocumentsContract.Document.MIME_TYPE_DIR == mimeType) {
                if (!target.mkdir()) throw IOException("无法创建目录")
            } else if (!target.createNewFile()) {
                throw IOException("无法创建文件")
            }
        } catch (error: IOException) {
            throw FileNotFoundException(error.message)
        }
        return childId(parentDocumentId, target.name)
    }

    @Throws(FileNotFoundException::class)
    override fun deleteDocument(documentId: String) {
        val file = fileFor(documentId)
        if (safAccessNotGranted() || file == null || idCannotWrite(documentId) || isRootDir(documentId)) {
            throw FileNotFoundException("只有 /root 下的内容可删除")
        }
        deleteTree(file)
    }

    @Throws(FileNotFoundException::class)
    override fun renameDocument(
        documentId: String,
        displayName: String,
    ): String {
        val file = fileFor(documentId)
        if (safAccessNotGranted() || file == null || idCannotWrite(documentId) || isRootDir(documentId)) {
            throw FileNotFoundException("只有 /root 下的内容可重命名")
        }
        val name = sanitizeName(displayName)
        if (name == null) throw FileNotFoundException("非法文件名：$displayName")
        if (name == file.name) return documentId
        val target = File(file.parentFile, name)
        if (target.exists()) throw FileNotFoundException("同名文件已存在：$name")
        if (!file.renameTo(target)) throw FileNotFoundException("无法重命名：$documentId")
        val slash = documentId.lastIndexOf('/')
        val parentId = if (slash < 0) ROOT_ID else documentId.substring(0, slash)
        return childId(parentId, name)
    }

    override fun isChildDocument(
        parentDocumentId: String,
        documentId: String,
    ): Boolean {
        if (safAccessNotGranted()) return false
        val parent = fileFor(parentDocumentId)
        val child = fileFor(documentId)
        if (parent == null || child == null) return false
        return try {
            child.canonicalPath.startsWith(parent.canonicalPath + File.separator)
        } catch (error: IOException) {
            false
        }
    }

    /** documentId 是相对 rootfs 的路径；ROOT_ID 表示根目录。 */
    private fun fileFor(documentId: String?): File? {
        val root = rootfs?.rootfs ?: return null
        if (documentId == null) return null
        if (ROOT_ID == documentId) return root
        if (documentId.isEmpty() || documentId.startsWith("/") || documentId.endsWith("/")) return null
        for (part in documentId.split('/')) {
            if (part.isEmpty() || part == "." || part == "..") return null
        }
        val file = File(root, documentId)
        return if (insideRootfs(file)) file else null
    }

    private fun insideRootfs(file: File): Boolean {
        return try {
            val root = rootfs?.rootfs?.canonicalPath ?: return false
            val path = file.canonicalPath
            path == root || path.startsWith(root + File.separator)
        } catch (error: IOException) {
            false
        }
    }

    /**
     * 「授权访问 Ubuntu」开关是否开启。各查询入口先调：关闭即隐藏 root、第三方读不到内容。
     * 只管第三方 SAF 可见性，不影响 proot/终端对文件的读写（走 Rootfs 内部路径，不经 SAF）。
     */
    private fun safAccessNotGranted(): Boolean = !SafAccess.granted()

    private fun addDocument(
        cursor: MatrixCursor,
        columns: Array<String>,
        id: String,
        file: File,
    ) {
        val row = cursor.newRow()
        for (column in columns) {
            when (column) {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID -> row.add(id)
                DocumentsContract.Document.COLUMN_DISPLAY_NAME ->
                    row.add(if (ROOT_ID == id) ROOT_NAME else file.name)
                DocumentsContract.Document.COLUMN_MIME_TYPE -> row.add(mimeType(file))
                DocumentsContract.Document.COLUMN_FLAGS -> row.add(flags(id, file))
                DocumentsContract.Document.COLUMN_SIZE -> row.add(if (file.isDirectory) 0 else file.length())
                DocumentsContract.Document.COLUMN_LAST_MODIFIED -> row.add(file.lastModified())
                DocumentsContract.Document.COLUMN_ICON -> row.add(R.drawable.ic_launcher)
                else -> row.add(null)
            }
        }
    }

    /** 只有 /root 下的节点可写。用规范化路径判断，避免 /root 里的符号链接指到别处。 */
    private fun writable(file: File): Boolean {
        val rootfsDir = rootfs?.rootfs ?: return false
        return try {
            val root = File(rootfsDir, "root").canonicalPath
            val path = file.canonicalPath
            path == root || path.startsWith(root + File.separator)
        } catch (error: IOException) {
            false
        }
    }

    private fun flags(
        documentId: String,
        file: File,
    ): Int {
        if (idCannotWrite(documentId)) return 0
        var result = 0
        if (writable(file)) {
            result = result or
                if (file.isDirectory) {
                    DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE
                } else {
                    DocumentsContract.Document.FLAG_SUPPORTS_WRITE
                }
        }
        // /root 本身不允许删除或改名
        if (!isRootDir(documentId)) {
            result = result or
                (DocumentsContract.Document.FLAG_SUPPORTS_DELETE or DocumentsContract.Document.FLAG_SUPPORTS_RENAME)
        }
        return result
    }

    /**
     * 复用 Rootfs.deleteRecursively，避免两套递归删除实现漂移。
     */
    private fun deleteTree(file: File) {
        try {
            Rootfs.deleteRecursively(file)
        } catch (error: IOException) {
            throw FileNotFoundException("无法删除：" + file.name)
        }
    }

    /** 可用空间：优先用 StorageManager 的可分配字节，查询失败时返回 0。 */
    private fun allocatableBytes(): Long =
        try {
            val ctx = context
            val storage = ctx?.getSystemService(StorageManager::class.java)
            storage?.getAllocatableBytes(StorageManager.UUID_DEFAULT) ?: 0L
        } catch (error: IOException) {
            0L
        }

    companion object {
        /** provider authority 随 applicationId 派生：debug 包带 .debug 后缀，避免与 release 声明相同 authority 冲突。 */
        @JvmField
        val AUTHORITY: String = BuildConfig.APPLICATION_ID + ".rootfs"

        @JvmField
        val ROOT_ID: String = "rootfs"
        private const val ROOT_NAME = "口袋环境"

        private val ROOT_COLUMNS =
            arrayOf(
                DocumentsContract.Root.COLUMN_ROOT_ID,
                DocumentsContract.Root.COLUMN_DOCUMENT_ID,
                DocumentsContract.Root.COLUMN_TITLE,
                DocumentsContract.Root.COLUMN_SUMMARY,
                DocumentsContract.Root.COLUMN_FLAGS,
                DocumentsContract.Root.COLUMN_ICON,
                DocumentsContract.Root.COLUMN_MIME_TYPES,
                DocumentsContract.Root.COLUMN_AVAILABLE_BYTES,
            )

        private val DOCUMENT_COLUMNS =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_FLAGS,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )

        private fun childId(
            parentId: String,
            name: String,
        ): String = if (ROOT_ID == parentId) name else "$parentId/$name"

        private fun mimeType(file: File): String {
            if (file.isDirectory) return DocumentsContract.Document.MIME_TYPE_DIR
            val type = URLConnection.guessContentTypeFromName(file.name)
            return type ?: "application/octet-stream"
        }

        private fun isRootDir(documentId: String): Boolean = documentId == "root"

        /** 按路径判断是否在 /root 内；删除/改名针对链接本身，不跟随符号链接。 */
        private fun idCannotWrite(documentId: String): Boolean = documentId != "root" && !documentId.startsWith("root/")

        private fun sanitizeName(raw: String?): String? {
            var name = raw ?: return null
            name = name.trim()
            if (name.isEmpty() ||
                name == "." ||
                name == ".." ||
                name.indexOf('/') >= 0 ||
                name.indexOf('\u0000') >= 0
            ) {
                return null
            }
            return name
        }

        /** SAF 要求新建时不能覆盖已有文件，重名就加序号。 */
        private fun uniqueFile(
            directory: File,
            rawName: String,
        ): File {
            var file = File(directory, rawName)
            if (!file.exists()) return file
            var base = rawName
            var extension = ""
            val dot = rawName.lastIndexOf('.')
            if (dot > 0) {
                base = rawName.substring(0, dot)
                extension = rawName.substring(dot)
            }
            for (index in 1 until 10000) {
                file = File(directory, "$base ($index)$extension")
                if (!file.exists()) return file
            }
            return File(directory, "$rawName." + System.nanoTime())
        }

        /** 供设置/菜单跳转时构造初始目录 URI。 */
        @JvmStatic
        fun rootUri(): Uri = DocumentsContract.buildDocumentUri(AUTHORITY, ROOT_ID)
    }
}
