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

import android.content.Context
import android.net.Uri
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import java.io.File
import java.io.IOException

/**
 * rootfs 归档在应用可写目录与公共 Download 之间的定位/校验/导出。
 *
 * <p>guest 与安装都优先使用应用目录下的 `Download/backups/rootfs.tar.gz`；缺失时再从 MediaStore
 * 自有文件或 SAF 授权目录（旧版本文件）复制回来。
 */
class RootfsArchive(
    context: Context,
    private val storage: StorageBridge = StorageBridge(context),
) {
    /** 本地归档的展示信息。 */
    data class LocalArchiveInfo(
        val name: String,
        val size: Long,
        val lastModified: Long,
    )

    fun localFile(): File = File(storage.guestRoot, "Download/backups/$FILE_NAME")

    fun sha256File(): File = File(localFile().path + ".sha256")

    fun localInfo(): LocalArchiveInfo? =
        localFile()
            .takeIf { it.isFile }
            ?.let { LocalArchiveInfo(it.name, it.length(), it.lastModified()) }

    /** 本地优先；其次 MediaStore 自有文件；最后 SAF 授权目录。后两者复制回本地。 */
    suspend fun locate(): File? {
        val local = localFile()
        if (local.isFile) return local
        val exported =
            storage
                .listExported(StorageBridge.BACKUP_RELATIVE_PATH, FILE_NAME, ".tar.gz")
                .firstOrNull { it.name == FILE_NAME }
        if (exported != null) {
            copyToLocal(storage.openExported(exported.uri))
            if (local.isFile) return local
        }
        val treeFile = storage.tree.listArchives().firstOrNull { it.name == FILE_NAME }
        if (treeFile != null) {
            copyToLocal(storage.tree.openInput(treeFile.uri))
            if (local.isFile) return local
        }
        return null
    }

    suspend fun exists(): Boolean = locate() != null

    /** 导出本地归档与校验旁文件到公共 `Download/backups`；返回主文件的 Uri。 */
    fun export(): Uri? {
        val local = localFile()
        if (!local.isFile) return null
        val uri = storage.export(local, StorageBridge.BACKUP_RELATIVE_PATH, StorageBridge.mimeOf(local.name)) ?: return null
        sha256File()
            .takeIf { it.isFile }
            ?.let { storage.export(it, StorageBridge.BACKUP_RELATIVE_PATH, StorageBridge.mimeOf(it.name)) }
        return uri
    }

    /** 旁文件存在时按旁文件校验；缺失时接受（用户自行放入/旧版本归档）。 */
    @Throws(IOException::class)
    fun verifyIfPossible(file: File) {
        val sidecar = sha256File()
        if (!sidecar.isFile) return
        val expected = sidecar.readText().trim().substringBefore(' ')
        if (expected.isEmpty()) return
        RootfsDownloader.verify(file, expected)
    }

    private fun copyToLocal(input: java.io.InputStream?) {
        if (input == null) return
        val local = localFile()
        val partial = File(local.path + ".part")
        local.parentFile?.mkdirs()
        input.use { source -> partial.outputStream().use { source.copyTo(it) } }
        local.delete()
        if (!partial.renameTo(local)) throw IOException("无法保存 rootfs 归档")
    }

    companion object {
        /** 本地 rootfs 归档文件名。 */
        const val FILE_NAME = "rootfs.tar.gz"
    }
}
