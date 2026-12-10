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
package dev.ubox.pocketenv.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.system.Os
import android.util.Base64
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.model.GenImageModels
import dev.ubox.pocketenv.model.GitOps
import dev.ubox.pocketenv.model.MirrorOption
import dev.ubox.pocketenv.model.SkillPacks
import dev.ubox.pocketenv.model.Toolbox
import dev.ubox.pocketenv.runtime.Rootfs
import dev.ubox.pocketenv.runtime.UbuntuProcess
import dev.ubox.pocketenv.util.Io
import dev.ubox.pocketenv.util.Shell
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * 设置页数据源：封装对 guest（UbuntuProcess 脚本）与本地 prefs/文件/网络的访问。
 *
 * <p>从 SettingsActivity 抽出的数据访问层，使 Activity/ViewModel 只依赖本接口，
 * 便于测试与后续迁协程/DataStore。所有方法当前为同步调用（由调用方在后台线程执行）。
 */
class SettingsRepository(
    private val context: Context,
) {
    // ---------------- 状态检测（guest 脚本） ----------------

    /** 运行状态检测脚本（工具 + 技能包安装状态），返回脚本原始输出。 */
    fun statusScriptOutput(): String {
        val script = Toolbox.statusScript() + SkillPacks.statusScript()
        return UbuntuProcess.runScript(context, script, UbuntuProcess.timeoutMs(30))
    }

    /** 切换软件源（apt/npm/pypi/goproxy），返回脚本输出。 */
    fun switchMirror(option: MirrorOption): String =
        UbuntuProcess.runScript(
            context,
            "ubox-" + option.script + " " + option.id,
            UbuntuProcess.timeoutMs(15),
        )

    // ---------------- 工具安装/配置 ----------------

    /** 安装工具（可能是耗时安装），返回脚本输出。 */
    fun installTool(command: String): String = UbuntuProcess.runScript(context, command, UbuntuProcess.timeoutMs(600))

    /** 运行连接器配置脚本（MCP 注册等），返回脚本输出。 */
    fun runConnectorScript(script: String): String = UbuntuProcess.runScript(context, script, UbuntuProcess.timeoutMs(120))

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
        return UbuntuProcess.runScript(
            context,
            "printf %s $encoded | base64 -d | chpasswd && echo ok",
            UbuntuProcess.timeoutMs(20),
        )
    }

    // ---------------- Git 配置 ----------------

    /** 读取 git 全局配置，返回 `name=...`/`email=...`/`branch=...` 行。 */
    fun gitConfigRead(): String = UbuntuProcess.runScript(context, GitOps.configReadScript(), UbuntuProcess.timeoutMs(15))

    /** 写 git 全局配置；返回脚本输出。 */
    fun gitConfigWrite(
        name: String,
        email: String,
        branch: String,
    ): String {
        val script = GitOps.configWriteScript(name, email, branch)
        return UbuntuProcess.runScript(context, script, UbuntuProcess.timeoutMs(15))
    }

    // ---------------- 数据库工具 ----------------

    /** 执行建用户/改密脚本；返回脚本输出。 */
    fun saveDbUser(
        toolId: String,
        user: String,
        password: String,
    ): String {
        val script = Toolbox.dbUserScript(toolId, user, password)
        return UbuntuProcess.runScript(context, script, UbuntuProcess.timeoutMs(30))
    }

    // ---------------- Gen Image ----------------

    /** 获取 Gen Image 模型列表，返回解析后的模型 id 列表。 */
    fun fetchGenImageModels(
        baseUrl: String,
        apiKey: String,
    ): List<String> {
        val output =
            UbuntuProcess.runScript(
                context,
                GenImageModels.listScript(baseUrl, apiKey),
                UbuntuProcess.timeoutMs(30),
            )
        return GenImageModels.parse(output)
    }

    // ---------------- 备份/恢复 ----------------

    /** 复制备份文件到应用外部目录并校验；返回目标归档文件。 */
    fun copyRestoreArchive(
        uri: Uri,
        name: String,
    ): File {
        val external =
            context.getExternalFilesDir(null)
                ?: throw IOException(context.getString(R.string.settings_restore_no_storage))
        val dir = File(external, "restore")
        if (!dir.isDirectory && !dir.mkdirs()) {
            throw IOException(context.getString(R.string.settings_restore_mktmp_failed, dir))
        }
        val archive = File(dir, name)
        val partial = File(dir, name + ".part")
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
        copyChecksum(uri, archive)
        return archive
    }

    /** 从标准备份目录选择时顺带复制同名 .sha256；拿不到就跳过。 */
    private fun copyChecksum(
        uri: Uri,
        archive: File,
    ) {
        try {
            if (uri.authority != "com.android.externalstorage.documents") return
            val docId = DocumentsContract.getDocumentId(uri)
            val split = docId.indexOf(':')
            if (split <= 0) return
            val volume = docId.substring(0, split)
            val root = if (volume == "primary") Environment.getExternalStorageDirectory() else File("/storage", volume)
            val source = File(root, docId.substring(split + 1) + ".sha256")
            if (!source.isFile) return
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

    /** 恢复归档的 shell 命令（带路径转义）。 */
    fun restoreCommand(archive: File): String = "ubox-restore " + Shell.quote(archive.absolutePath)

    // ---------------- 版本更新 ----------------

    /** 拉取版本元数据 JSON 文本。 */
    fun fetchUpdateMetaText(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.setRequestProperty("User-Agent", "PocketEnv-UpdateCheck")
        return try {
            val code = connection.responseCode
            if (code != 200) throw IOException("HTTP $code")
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            connection.inputStream.use { input ->
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    out.write(buffer, 0, read)
                }
            }
            out.toString("UTF-8")
        } finally {
            connection.disconnect()
        }
    }
}
