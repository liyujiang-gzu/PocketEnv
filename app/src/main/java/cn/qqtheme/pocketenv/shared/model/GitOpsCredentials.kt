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
package cn.qqtheme.pocketenv.shared.model

/** Git 凭据与身份：~/.git-credentials 读写、credential approve/reject 与全局身份配置。
 *
 * <p>纯字符串 + 纯函数，无 Android 依赖；凭据内容只在本对象内编解码。
 */
object GitOpsCredentials {
    /**
     * 读取全局 user.name / user.email / init.defaultBranch，输出 `name=<值>` /
     * `email=<值>` / `branch=<值>` 三行。
     *
     * <p>用 echo + 命令替换：未配置时 git 退出码非 0，直接串联会被当失败且丢失其余项，
     * 加前缀后无论是否配置都能稳定解析。
     */
    @JvmStatic
    fun configReadScript(): String =
        "echo \"name=$(git config --global user.name)\"; " +
            "echo \"email=$(git config --global user.email)\"; " +
            "echo \"branch=$(git config --global init.defaultBranch)\""

    /** 从 [configReadScript] 的输出里取出某项值，缺失返回空串。 */
    @JvmStatic
    fun configValue(
        output: String?,
        key: String,
    ): String {
        val prefix = key + "="
        if (output == null) return ""
        for (line in output.split("\n")) {
            if (line.startsWith(prefix)) return line.substring(prefix.length).trim()
        }
        return ""
    }

    /**
     * 写入全局 user.name / user.email / init.defaultBranch；参数为 null 或空则跳过该项。
     *
     * <p>`branch` 对应 `init.defaultBranch`，决定 `git init`
     * 新建仓库时的默认分支名。
     */
    @JvmStatic
    fun configWriteScript(
        name: String?,
        email: String?,
        branch: String?,
    ): String {
        val parts = ArrayList<String>()
        if (!name.isNullOrBlank()) parts.add("git config --global user.name " + Shell.quote(name))
        if (!email.isNullOrBlank()) parts.add("git config --global user.email " + Shell.quote(email))
        if (!branch.isNullOrBlank()) parts.add("git config --global init.defaultBranch " + Shell.quote(branch))
        return parts.joinToString(" && ")
    }

    /** 读取本机 `~/.git-credentials`；文件不存在时输出为空。 */
    @JvmStatic
    fun credentialListScript(): String = "cat ~/.git-credentials 2>/dev/null || true"

    /**
     * 解析 `~/.git-credentials` 文本（每行 `https://user:token@host`）。
     *
     * <p>用户名与令牌由 git 做百分号编码后写入，这里还原；坏行（缺协议、缺 `@`、
     * 缺用户名或主机）直接跳过，避免一条脏数据拖垮整个列表。
     */
    @JvmStatic
    fun parseCredentials(output: String?): List<GitCredential> {
        if (output.isNullOrEmpty()) return emptyList()
        val credentials = ArrayList<GitCredential>()
        for (raw in output.split("\n")) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val schemeEnd = line.indexOf("://")
            if (schemeEnd <= 0) continue
            val protocol = line.substring(0, schemeEnd).lowercase()
            val rest = line.substring(schemeEnd + 3)
            // 取最后一个 @：主机不含 @，令牌中的 @ 已被编码，但仍按最后一个分隔更稳
            val at = rest.lastIndexOf('@')
            if (at <= 0 || at == rest.length - 1) continue
            val userInfo = rest.substring(0, at)
            val colon = userInfo.indexOf(':')
            if (colon <= 0) continue
            val host = decodeComponent(rest.substring(at + 1))
            val username = decodeComponent(userInfo.substring(0, colon))
            if (host.isBlank() || username.isBlank()) continue
            val password = decodeComponent(userInfo.substring(colon + 1))
            credentials.add(GitCredential(protocol, host, username, password))
        }
        return credentials
    }

    /**
     * 校验凭据表单：主机必填且不能带协议/路径/空白，用户名必填；
     * 新增或原记录无令牌时令牌必填（编辑时留空表示沿用原令牌）。
     */
    @JvmStatic
    fun credentialError(
        host: String,
        username: String,
        token: String,
        hasStoredToken: Boolean,
    ): GitCredentialError? {
        val trimmedHost = host.trim()
        if (trimmedHost.isEmpty()) return GitCredentialError.BLANK_HOST
        val invalidHost =
            trimmedHost.any { it.isWhitespace() } ||
                trimmedHost.contains('/') ||
                trimmedHost.contains('@') ||
                trimmedHost.contains("://")
        if (invalidHost) return GitCredentialError.INVALID_HOST
        if (username.isBlank()) return GitCredentialError.BLANK_USER
        if (token.isBlank() && !hasStoredToken) return GitCredentialError.BLANK_TOKEN
        return null
    }

    /**
     * 写入凭据：先确保 `credential.helper store`，编辑改主机/用户名时先删除旧记录，
     * 再经 `git credential approve` 写回并修正文件权限；凭据载荷经 stdin 交给 git。
     */
    @JvmStatic
    fun credentialApproveScript(
        credential: GitCredential,
        previous: GitCredential? = null,
    ): String {
        val commands = ArrayList<String>()
        commands.add("git config --global credential.helper store")
        if (previous != null && previous.key != credential.key) {
            commands.add(credentialRejectCommand(previous))
        }
        commands.add("printf %s " + Shell.quote(credentialPayload(credential, true)) + " | git credential approve")
        commands.add("chmod 600 ~/.git-credentials")
        return commands.joinToString(" && ")
    }

    /** 删除凭据：`git credential reject` 按协议/主机/用户名擦除存储记录。 */
    @JvmStatic
    fun credentialRejectScript(credential: GitCredential): String = "git config --global credential.helper store && " + credentialRejectCommand(credential)

    private fun credentialRejectCommand(credential: GitCredential): String = "printf %s " + Shell.quote(credentialPayload(credential, false)) + " | git credential reject"

    /** 组装 `git credential` 的 stdin 格式；末尾空行是协议要求的记录结束标记。 */
    private fun credentialPayload(
        credential: GitCredential,
        withPassword: Boolean,
    ): String =
        buildString {
            append("protocol=").append(credential.protocol).append('\n')
            append("host=").append(credential.host).append('\n')
            append("username=").append(credential.username).append('\n')
            if (withPassword) append("password=").append(credential.password).append('\n')
            append('\n')
        }

    /** 还原 git 写入的百分号编码；`+` 在 URL userinfo 中是字面量，先转义再交给标准解码器。 */
    private fun decodeComponent(value: String): String =
        runCatching {
            java.net.URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(value)
}
