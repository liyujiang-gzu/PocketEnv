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
package cn.qqtheme.pocketenv.settings.repository

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.system.Os
import android.util.Base64
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.GuestScriptApi
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.runtime.container.RootfsArchive
import cn.qqtheme.pocketenv.runtime.container.RootfsDownloader
import cn.qqtheme.pocketenv.runtime.container.UbuntuProcess
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.shared.model.BackupPaths
import cn.qqtheme.pocketenv.shared.model.CjkFonts
import cn.qqtheme.pocketenv.shared.model.GenImageModels
import cn.qqtheme.pocketenv.shared.model.GitCredential
import cn.qqtheme.pocketenv.shared.model.GitOpsCredentials
import cn.qqtheme.pocketenv.shared.model.MirrorOption
import cn.qqtheme.pocketenv.shared.model.Shell
import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.util.Io
import cn.qqtheme.pocketenv.shared.util.UpdateSupport
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

/** rootfs 下载结果：应用内文件 + 是否已成功导出到公共下载目录。 */
data class RootfsDownloadResult(
    val file: File,
    val exported: Boolean,
)

/** 待恢复副本：文件名、可选校验值、大小（字节）与修改时间（毫秒）。 */
data class RestoreCopy(
    val name: String,
    val sha256: String?,
    val size: Long,
    val modifiedAt: Long,
)

/**
 * 设置页数据源：封装对 guest（UbuntuProcess 脚本）与本地 prefs/文件/网络的访问。
 *
 * <p>从 SettingsController 抽出的数据访问层，使 Controller/ViewModel 只依赖本接口，
 * 便于测试与后续迁协程/DataStore。所有方法当前为同步调用（由调用方在后台线程执行）。
 */
open class SettingsRepository(
    private val context: Context,
    private val scriptApi: GuestScriptApi = UbuntuProcess,
) {
    // ---------------- 状态检测（guest 脚本） ----------------

    /** 运行状态检测脚本（工具 + 技能包 + 中日韩字体安装状态），返回脚本原始输出。 */
    open fun statusScriptOutput(): String {
        // 各段生成器不保证以换行结尾（Toolbox 结尾是 sshpw=0），直接相加会把下一段首行粘到上一行，
        // 变成 `... || echo sshpw=0[ -d "$HOME/..." ] && echo skill_x=1` 这类错误命令，故显式以换行拼接。
        return scriptApi.runScript(context, statusScriptText(), UbuntuProcess.timeoutMs(30))
    }

    /** 设置页状态检测完整脚本（工具 + 技能包 + 字体），由 [statusScriptOutput] 交给 guest 执行。 */
    open fun statusScriptText(): String =
        listOf(Toolbox.statusScript(), SkillPacks.statusScript(), CjkFonts.statusScript())
            .joinToString("\n")

    /** 切换软件源（apt/npm/pypi/goproxy），返回脚本输出。 */
    open fun switchMirror(option: MirrorOption): String =
        scriptApi.runScript(
            context,
            "ubox-" + option.script + " " + option.id,
            UbuntuProcess.timeoutMs(15),
        )

    /** 设置 Node.js 默认版本（切换 /usr/local/bin 软链；未安装时仅记录配置）。 */
    open fun setNodeDefaultVersion(version: String): String =
        scriptApi.runScript(
            context,
            "ubox-node default " + Shell.quote(version),
            UbuntuProcess.timeoutMs(15),
        )

    /** 设置 Python 默认版本（切换 /usr/local/bin 软链；未安装时仅记录配置）。 */
    open fun setPythonDefaultVersion(version: String): String =
        scriptApi.runScript(
            context,
            "ubox-python default " + Shell.quote(version),
            UbuntuProcess.timeoutMs(15),
        )

    // ---------------- 工具安装/配置 ----------------

    /** 运行连接器配置脚本（MCP 注册等），返回脚本输出。 */
    fun runConnectorScript(script: String): String = scriptApi.runScript(context, script, UbuntuProcess.timeoutMs(120))

    /** 运行连接器注册检测脚本（各智能体 `<id>=1/0`），返回脚本输出；失败由调用方兜底。 */
    open fun mcpDetectOutput(script: String): String = scriptApi.runScript(context, script, UbuntuProcess.timeoutMs(15))

    // ---------------- 局域网 SSH ----------------

    /** 追加写入 authorized_keys 并修正权限（0700 目录 / 0600 文件）。 */
    fun appendAuthorizedKeys(text: String) {
        val ssh = File(Rootfs(context).rootfs, "root/.ssh")
        val file = File(ssh, "authorized_keys")
        ssh.mkdirs()
        Os.chmod(ssh.absolutePath, 0x1C0) // 0700
        FileOutputStream(file, true).use { out ->
            out.write(text.toByteArray(StandardCharsets.UTF_8))
        }
        Os.chmod(file.absolutePath, 0x180) // 0600
    }

    /** 设置 root 密码（base64 传入避免特殊字符被 shell 解释），返回脚本输出。 */
    fun setRootPassword(password: String): String {
        val encoded =
            Base64.encodeToString(
                ("root:" + password).toByteArray(StandardCharsets.UTF_8),
                Base64.NO_WRAP,
            )
        return scriptApi.runScript(
            context,
            "printf %s $encoded | base64 -d | chpasswd && echo ok",
            UbuntuProcess.timeoutMs(20),
        )
    }

    // ---------------- 万维网服务（nginx） ----------------

    /** 保存万维网服务配置：宿主侧直写受管站点配置，再经 nginx -t 校验并 reload；返回脚本输出。 */
    fun saveHttpConfig(
        port: Int,
        root: String,
        proxy: String,
    ): String {
        val conf = File(Rootfs(context).rootfs, "etc/nginx/conf.d/pocketenv.conf")
        conf.parentFile?.mkdirs()
        val proxyBlock =
            if (proxy.isEmpty()) {
                ""
            } else {
                "    location / {\n        proxy_pass http://127.0.0.1:$proxy;\n    }\n"
            }
        conf.writeText(
            "server {\n" +
                "    listen $port;\n" +
                "    server_name _;\n" +
                "    root $root;\n" +
                "    index index.html index.htm;\n" +
                proxyBlock +
                "}\n",
        )
        return scriptApi.runScript(
            context,
            "nginx -t 2>&1 && nginx -s reload 2>&1 && echo $HTTP_CONFIG_OK",
            UbuntuProcess.timeoutMs(20),
        )
    }

    /** 读取受管站点配置当前值；无配置文件时返回默认（端口 8080，根目录与反向代理为空）。 */
    fun httpConfigRead(): HttpConfig {
        val conf = File(Rootfs(context).rootfs, "etc/nginx/conf.d/pocketenv.conf")
        if (!conf.isFile) return HttpConfig(HTTP_DEFAULT_PORT.toString(), "", "")
        val text = conf.readText()
        return HttpConfig(
            port = Regex("listen\\s+(\\d+)").find(text)?.groupValues?.get(1) ?: HTTP_DEFAULT_PORT.toString(),
            root =
                Regex("root\\s+([^;]+);")
                    .find(text)
                    ?.groupValues
                    ?.get(1)
                    ?.trim() ?: "",
            proxy = Regex("proxy_pass\\s+http://127\\.0\\.0\\.1:(\\d+)").find(text)?.groupValues?.get(1) ?: "",
        )
    }

    /** 读取 nginx 访问与错误日志尾部；无日志返回空串。 */
    fun httpLogs(): String {
        val logDir = File(Rootfs(context).rootfs, "var/log/nginx")
        val parts =
            listOf("access.log", "error.log").mapNotNull { name ->
                val file = File(logDir, name)
                if (!file.isFile) return@mapNotNull null
                val tail = tail(file)
                if (tail.isBlank()) return@mapNotNull null
                name + "\n" + tail
            }
        return parts.joinToString("\n\n")
    }

    /** 读文件尾部字节，超出 [maxBytes] 的历史内容丢弃；读失败返回空串。 */
    private fun tail(
        file: File,
        maxBytes: Int = HTTP_LOG_TAIL_BYTES,
    ): String =
        try {
            RandomAccessFile(file, "r").use { input ->
                val start = maxOf(0L, input.length() - maxBytes)
                val bytes = ByteArray((input.length() - start).toInt())
                input.seek(start)
                input.readFully(bytes)
                String(bytes, StandardCharsets.UTF_8)
            }
        } catch (ignored: IOException) {
            ""
        }

    // ---------------- Git 配置 ----------------

    /** 读取 git 全局配置，返回 `name=...`/`email=...`/`branch=...` 行。 */
    fun gitConfigRead(): String = scriptApi.runScript(context, GitOpsCredentials.configReadScript(), UbuntuProcess.timeoutMs(15))

    /** 写 git 全局配置；返回脚本输出。 */
    fun gitConfigWrite(
        name: String,
        email: String,
        branch: String,
    ): String {
        val script = GitOpsCredentials.configWriteScript(name, email, branch)
        return scriptApi.runScript(context, script, UbuntuProcess.timeoutMs(15))
    }

    /** 读取本机 `~/.git-credentials` 文本。 */
    fun gitCredentialRead(): String = scriptApi.runScript(context, GitOpsCredentials.credentialListScript(), UbuntuProcess.timeoutMs(15))

    /** 写入单条 HTTPS 凭据；编辑改主机/用户名时一并清除旧记录。 */
    fun gitCredentialSave(
        credential: GitCredential,
        previous: GitCredential? = null,
    ): String =
        scriptApi.runScript(
            context,
            GitOpsCredentials.credentialApproveScript(credential, previous),
            UbuntuProcess.timeoutMs(15),
        )

    /** 删除单条 HTTPS 凭据。 */
    fun gitCredentialDelete(credential: GitCredential): String =
        scriptApi.runScript(
            context,
            GitOpsCredentials.credentialRejectScript(credential),
            UbuntuProcess.timeoutMs(15),
        )

    // ---------------- 数据库工具 ----------------

    /** 执行建用户/改密脚本；返回脚本输出。 */
    fun saveDbUser(
        toolId: String,
        user: String,
        password: String,
    ): String {
        val script = Toolbox.dbUserScript(toolId, user, password)
        return scriptApi.runScript(context, script, UbuntuProcess.timeoutMs(30))
    }

    // ---------------- Gen Image ----------------

    /** 获取 Gen Image 模型列表，返回解析后的模型 id 列表。 */
    fun fetchGenImageModels(
        baseUrl: String,
        apiKey: String,
    ): List<String> {
        val output =
            scriptApi.runScript(
                context,
                GenImageModels.listScript(baseUrl, apiKey),
                UbuntuProcess.timeoutMs(30),
            )
        return GenImageModels.parse(output)
    }

    // ---------------- 备份/恢复 ----------------

    /** 复制备份文件到待恢复副本目录并校验；返回目标归档文件。 */
    fun copyRestoreArchive(
        uri: Uri,
        name: String,
        checksumUri: Uri? = null,
    ): File {
        val dir = StorageBridge(context).restoreDir
        if (!dir.isDirectory && !dir.mkdirs()) {
            throw IOException(context.getString(R.string.settings_restore_mktmp_failed, dir))
        }
        val archive = File(dir, name)
        val partial = File(dir, "$name.part")
        val sidecar = File(archive.path + ".sha256")
        sidecar.delete() // 避免上一次选择留下的旧校验文件误伤本次归档
        val input =
            context.contentResolver.openInputStream(uri)
                ?: throw IOException(context.getString(R.string.settings_restore_read_failed))
        val out = FileOutputStream(partial)
        try {
            Io.transferTo(input, out)
        } finally {
            input.close()
            out.close()
        }
        archive.delete()
        if (!partial.renameTo(archive)) {
            throw IOException(context.getString(R.string.settings_restore_write_failed, archive))
        }
        copyChecksum(uri, name, archive, checksumUri)
        return archive
    }

    /** 从备份目录选择时顺带复制同名 .sha256；定位不到就跳过，由脚本退化为 gzip 校验。 */
    private fun copyChecksum(
        uri: Uri,
        sourceName: String,
        archive: File,
        checksumUri: Uri?,
    ) {
        if (checksumUri != null) {
            runCatching {
                context.contentResolver.openInputStream(checksumUri)?.use { input ->
                    FileOutputStream(File(archive.path + ".sha256")).use { out -> Io.transferTo(input, out) }
                }
            }
            return
        }
        val source = findChecksum(uri, sourceName) ?: return
        try {
            val input = FileInputStream(source)
            val out = FileOutputStream(File(archive.path + ".sha256"))
            try {
                Io.transferTo(input, out)
            } finally {
                input.close()
                out.close()
            }
        } catch (ignored: Exception) {
            // 无存储权限或文件提供方不支持定位旁文件
        }
    }

    /**
     * 定位归档旁的 `.sha256` 校验文件。
     *
     * <p>先按 SAF 文档 ID 还原绝对路径（系统文件管理器的内部存储/存储卡入口、Downloads 的 raw 形式）；
     * 从「最近使用」等入口选择时提供方可能是 MediaProvider，文档 ID 无法还原路径，再回退到
     * MediaStore 按文件名查询所在目录。
     */
    private fun findChecksum(
        uri: Uri,
        name: String,
    ): File? {
        val expected = name + ".sha256"
        val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
        val path = documentPath(uri.authority, docId)
        if (path != null) {
            val file = File(File(path).parentFile, expected)
            if (file.isFile) return file
        }
        for (dir in mediaDirs(name)) {
            val file = File(dir, expected)
            if (file.isFile) return file
        }
        return null
    }

    /** 按文件名查询 MediaStore 得到所在目录；只能查到本应用自有文件。 */
    private fun mediaDirs(name: String): List<File> {
        val columns = arrayOf(MediaStore.MediaColumns.RELATIVE_PATH)
        val dirs = ArrayList<File>()
        runCatching {
            context.contentResolver
                .query(
                    MediaStore.Files.getContentUri("external"),
                    columns,
                    MediaStore.MediaColumns.DISPLAY_NAME + " = ?",
                    arrayOf(name),
                    null,
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val value = cursor.getString(0) ?: continue
                        dirs.add(File(Environment.getExternalStorageDirectory(), value))
                    }
                }
        }
        return dirs
    }

    /** 是否存在可识别的增量备份：应用目录或 MediaStore 自有文件任一命中。 */
    open suspend fun hasIncrementalBackup(): Boolean {
        val storage = StorageBridge(context)
        val localDir = BackupPaths.localDir(storage.guestRoot)
        if (localDir.listFiles()?.any { isIncrementalBackup(it.name) } == true) return true
        return storage.listExported(StorageBridge.BACKUP_RELATIVE_PATH, INCREMENTAL_PREFIX, ".tar.gz").isNotEmpty()
    }

    /** 根文件系统归档是否存在（本地/MediaStore）。 */
    open suspend fun rootfsArchiveExists(): Boolean = RootfsArchive(context).exists()

    /** 下载 rootfs 归档并导出到公共 Download/backups；[exported] 表示公共副本是否写入成功。 */
    open suspend fun downloadRootfsArchive(progress: RootfsDownloader.Progress): RootfsDownloadResult {
        val file = RootfsDownloader(context).download(0, null, null, progress = progress)
        val exported = RootfsArchive(context).export() != null
        return RootfsDownloadResult(file, exported)
    }

    /** 恢复归档的 shell 命令（guest 路径，带路径转义）；仅恢复成功时清理归档与校验旁文件。 */
    fun restoreCommand(guestPath: String): String {
        val quoted = Shell.quote(guestPath)
        return "ubox-restore $quoted && rm -f $quoted ${Shell.quote(guestPath + ".sha256")}"
    }

    /** 扫描待恢复副本：仅 `.tar.gz`/`.tgz`，按修改时间倒序；校验值取同名 `.sha256` 首字段，缺失为 null。 */
    open fun listRestoreCopies(): List<RestoreCopy> {
        val dir = StorageBridge(context).restoreDir
        val files = dir.listFiles() ?: return emptyList()
        return files
            .asSequence()
            .filter { it.isFile && isRestoreArchiveName(it.name) }
            .map { file ->
                RestoreCopy(
                    name = file.name,
                    sha256 = readRestoreSha256(File(dir, file.name + ".sha256")),
                    size = file.length(),
                    modifiedAt = file.lastModified(),
                )
            }.sortedWith(compareByDescending<RestoreCopy> { it.modifiedAt }.thenBy { it.name })
            .toList()
    }

    private fun readRestoreSha256(sidecar: File): String? {
        if (!sidecar.isFile) return null
        return runCatching {
            sidecar
                .readText()
                .trim()
                .split(Regex("\\s+"))
                .firstOrNull()
                ?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    /** 删除待恢复副本及其校验旁文件；越界名或非归档文件拒绝删除。 */
    open fun deleteRestoreCopy(name: String): Boolean {
        if (!isRestoreArchiveName(name)) return false
        val dir = StorageBridge(context).restoreDir
        val archive = File(dir, name)
        if (archive.parentFile != dir || !archive.isFile) return false
        val sidecar = File(dir, name + ".sha256")
        val removed = archive.delete()
        if (removed && sidecar.isFile) sidecar.delete()
        return removed && !sidecar.exists()
    }

    // ---------------- 版本更新 ----------------

    /** 拉取版本元数据 JSON 文本（复用 [UpdateSupport] 的共用实现）。 */
    fun fetchUpdateMetaText(url: String): String = UpdateSupport.fetch(url)

    companion object {
        /** 增量备份文件名前缀。 */
        private const val INCREMENTAL_PREFIX = "ubuntu-delta-"

        /** 是否为本应用生成的增量备份归档。 */
        @JvmStatic
        fun isIncrementalBackup(name: String): Boolean = name.startsWith(INCREMENTAL_PREFIX) && name.endsWith(".tar.gz", ignoreCase = true)

        /** 是否带可恢复归档扩展名（不校验路径分隔符）。 */
        @JvmStatic
        fun hasBackupExtension(name: String): Boolean {
            val lower = name.lowercase(java.util.Locale.ROOT)
            return lower.endsWith(".tar.gz") || lower.endsWith(".tgz")
        }

        /** 是否为可恢复归档文件名（拒绝路径分隔符与目录逃逸）。 */
        @JvmStatic
        fun isRestoreArchiveName(name: String): Boolean {
            if (name.isEmpty() || name == "." || name == "..") return false
            if (name.contains('/') || name.contains('\\')) return false
            return hasBackupExtension(name)
        }

        private const val AUTHORITY_EXTERNAL = "com.android.externalstorage.documents"
        private const val AUTHORITY_DOWNLOADS = "com.android.providers.downloads.documents"
        private const val VOLUME_PRIMARY = "primary"

        /**
         * 由 SAF 文档 ID 还原共享存储绝对路径；无法还原返回 null。
         *
         * <p>系统文件管理器给出 `<卷>:<相对路径>`（内部存储为 `primary`，存储卡为卷 UUID），
         * Downloads 提供方则可能给出 `raw:<绝对路径>` 或 `msf:<id>`（后者无法还原）。
         *
         * @param primaryRoot 内部存储根目录，测试可注入
         */
        @JvmStatic
        fun documentPath(
            authority: String?,
            docId: String?,
            primaryRoot: File = Environment.getExternalStorageDirectory(),
        ): String? {
            if (docId.isNullOrEmpty()) return null
            return when (authority) {
                AUTHORITY_EXTERNAL -> {
                    val split = docId.indexOf(':')
                    if (split <= 0) return null
                    val volume = docId.substring(0, split)
                    val root = if (volume == VOLUME_PRIMARY) primaryRoot else File("/storage", volume)
                    File(root, docId.substring(split + 1)).absolutePath
                }
                AUTHORITY_DOWNLOADS -> docId.removePrefix("raw:").takeIf { it.startsWith("/") }
                else -> null
            }
        }
    }
}

/** 万维网服务默认监听端口。 */
internal const val HTTP_DEFAULT_PORT = 8080

/** 万维网服务配置保存成功的脚本标记。 */
internal const val HTTP_CONFIG_OK = "http_config_ok"

/** 万维网服务日志尾部读取上限（字节）。 */
private const val HTTP_LOG_TAIL_BYTES = 8192

/** 万维网服务受管站点配置的当前值。 */
data class HttpConfig(
    val port: String,
    val root: String,
    val proxy: String,
)
