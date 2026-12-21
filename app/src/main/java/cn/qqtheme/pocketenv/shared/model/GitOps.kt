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

import java.io.File

/**
 * Git 项目操作的纯逻辑：变更列表查询与解析、暂存并提交的命令拼装、全局身份读写命令。
 *
 * <p>纯字符串 + 纯函数，无 Android 依赖，可单元测试。实际执行由调用方经
 * [cn.qqtheme.pocketenv.runtime.UbuntuProcess.runScript] 完成，本类只负责生成脚本与解析输出。
 */
class GitOps private constructor() {
    companion object {
        /**
         * 查询工作区变更（porcelain v1 的 `-z` 格式，NUL 分隔且路径不做引号转义）。
         *
         * <p>用 `-z` 而非按行输出：含换行/引号/反斜杠的路径在普通格式下会被 C 风格
         * 转义，回传给 `git add` 时无法还原；`-z` 直接给原始字节，原样回传即可。
         * `-uall` 把未跟踪目录展开到具体文件，仍不含被 .gitignore 忽略的文件。
         */
        @JvmStatic
        fun statusScript(dir: String): String = "cd " + Shell.quote(dir) + " && git status --porcelain -z -uall --ignored"

        /**
         * 逐个产出 porcelain 状态项：`(x, y, path, originPath)`。
         *
         * <p>每项格式为两列状态 + 空格 + 路径，以 NUL 分隔；重命名/复制项是
         * `XY new\0old\0`，产出新路径与旧路径并跳过紧随其后的旧路径。空项忽略。
         */
        private fun forEachStatusEntry(
            porcelain: String?,
            action: (x: Char, y: Char, path: String, originPath: String?) -> Unit,
        ) {
            if (porcelain.isNullOrEmpty()) return
            val entries = porcelain.split("\u0000")
            var i = 0
            while (i < entries.size) {
                val entry = entries[i]
                i++
                if (entry.length < 4) continue
                val x = entry[0]
                val y = entry[1]
                // -z 下重命名/复制的旧路径作为下一项单独出现，取出后跳过它
                var originPath: String? = null
                if (x == 'R' || x == 'C' || y == 'R' || y == 'C') {
                    originPath = entries.getOrNull(i)?.takeIf { it.isNotEmpty() }
                    i++
                }
                val path = entry.substring(3)
                if (path.isNotEmpty()) action(x, y, path, originPath)
            }
        }

        /** 解析 `git status --porcelain -z` 输出为变更文件路径列表（保持 status 输出顺序）。 */
        @JvmStatic
        fun changedFiles(porcelain: String?): List<String> {
            val files = ArrayList<String>()
            forEachStatusEntry(porcelain) { _, _, path, _ -> files.add(path) }
            return files
        }

        /**
         * 解析 `git status --porcelain -z -uall` 为已暂存/未暂存/未跟踪三组文件条目。
         *
         * <p>`??` 为未跟踪并标为 `?`；其余项 X/Y 任一非空则分别计入已暂存/未暂存（`MM` 两边都有），
         * 状态字母取对应列（如暂存新增为 `A`，未暂存修改为 `M`）；`R`/`C` 条目携带旧路径。
         */
        @JvmStatic
        fun parseChanges(porcelain: String?): GitChanges {
            val staged = ArrayList<GitChangeFile>()
            val unstaged = ArrayList<GitChangeFile>()
            val untracked = ArrayList<GitChangeFile>()
            forEachStatusEntry(porcelain) { x, y, path, originPath ->
                when {
                    // 忽略项由文件树单独标 !，不进入暂存/未暂存分组
                    x == '!' && y == '!' -> Unit
                    x == '?' && y == '?' -> untracked.add(GitChangeFile(path, '?'))
                    else -> {
                        if (x != ' ') {
                            staged.add(GitChangeFile(path, statusOf(x), originPath.takeIf { x == 'R' || x == 'C' }))
                        }
                        if (y != ' ') {
                            unstaged.add(GitChangeFile(path, statusOf(y), originPath.takeIf { y == 'R' || y == 'C' }))
                        }
                    }
                }
            }
            return GitChanges(staged, unstaged, untracked)
        }

        /**
         * 解析 `git status --porcelain -z -uall --ignored` 为文件路径 → 状态标记。
         *
         * <p>干净已跟踪文件不出现；`??` 记未跟踪 `?`，`!!` 记忽略 `!`，`ADU` 两列的组合（`AA`/`DD`/`UU` 等）
         * 为未合并冲突并记 `U`；其余按暂存/未暂存列
         * 记录标志，状态字母优先取暂存列（`T` 类型变更归为 `M`），重命名/复制保留旧路径。
         * 同一路径可能有多条记录（如暂存删除后工作区又出现同名未跟踪/忽略文件），
         * 按 [mergeFileStatus] 合并，不能后写覆盖前写。
         */
        @JvmStatic
        fun parseFileStatuses(porcelain: String?): Map<String, GitFileStatus> {
            val statuses = LinkedHashMap<String, GitFileStatus>()
            forEachStatusEntry(porcelain) { x, y, path, originPath ->
                val status =
                    when {
                        x == '!' && y == '!' -> GitFileStatus('!', ignored = true)
                        x == '?' && y == '?' -> GitFileStatus('?', untracked = true)
                        x == ' ' && y == ' ' -> null
                        // 未合并组合（AA/DD/AU/UA/UD/DU/UU）统一标 U，避免冲突被显示成新增或删除
                        x in "ADU" && y in "ADU" -> GitFileStatus('U', staged = true, unstaged = true)
                        else -> {
                            val marker = statusOf(if (x != ' ') x else y)
                            val staged = x != ' '
                            val unstaged = y != ' '
                            val origin =
                                originPath.takeIf { x == 'R' || x == 'C' || y == 'R' || y == 'C' }
                            GitFileStatus(
                                marker = marker,
                                staged = staged,
                                unstaged = unstaged,
                                originPath = origin,
                            )
                        }
                    }
                if (status != null) {
                    val existing = statuses[path]
                    statuses[path] = if (existing == null) status else mergeFileStatus(existing, status)
                }
            }
            return statuses
        }

        /**
         * 合并同一路径的状态记录：已跟踪变动优先决定展示字母，各列标志取并集；
         * 已跟踪变动与忽略/未跟踪同名状态并存时仍保留忽略/未跟踪事实，供菜单限制操作。
         */
        private fun mergeFileStatus(
            first: GitFileStatus,
            second: GitFileStatus,
        ): GitFileStatus {
            val firstTracked = first.staged || first.unstaged
            val secondTracked = second.staged || second.unstaged
            val primary = if (!firstTracked && secondTracked) second else first
            val other = if (primary === first) second else first
            return GitFileStatus(
                marker = primary.marker,
                staged = first.staged || second.staged,
                unstaged = first.unstaged || second.unstaged,
                untracked = first.untracked || second.untracked,
                ignored = first.ignored || second.ignored,
                originPath = primary.originPath ?: other.originPath,
            )
        }

        /** porcelain 状态列转为界面状态字母；类型变更 `T` 与未知列均归入修改 `M`。 */
        private fun statusOf(column: Char): Char =
            when (column) {
                'A', 'M', 'D', 'R', 'C', 'U' -> column
                else -> 'M'
            }

        /**
         * 差异弹窗展示用文本：超过 [DIFF_DISPLAY_LIMIT] 字符时截断并附 [marker]，
         * 避免未跟踪的大文件整份塞进弹窗。
         */
        @JvmStatic
        fun clipDiff(
            text: String,
            marker: String,
        ): String = if (text.length <= DIFF_DISPLAY_LIMIT) text else text.substring(0, DIFF_DISPLAY_LIMIT) + "\n\n" + marker

        /** 差异弹窗上限（字符）。 */
        const val DIFF_DISPLAY_LIMIT = 100_000

        /**
         * 查看单个文件的差异：已暂存对索引（`--cached`），未暂存对工作区，未跟踪对空文件。
         *
         * <p>`--no-index` 在两文件不同时退出码为 1，末尾 `|| true` 避免被当作执行失败。
         */
        @JvmStatic
        fun fileDiffScript(
            dir: String,
            path: String,
            kind: GitChangeKind,
        ): String {
            val command =
                when (kind) {
                    GitChangeKind.STAGED -> "git diff --cached --"
                    GitChangeKind.UNSTAGED -> "git diff --"
                    GitChangeKind.UNTRACKED -> "git diff --no-index -- /dev/null"
                }
            val tolerate = if (kind == GitChangeKind.UNTRACKED) " || true" else ""
            return "cd " + Shell.quote(dir) + " && " + command + " " + Shell.quote(path) + tolerate
        }

        /**
         * 查询 origin 远端地址；未配置时输出为空。
         *
         * <p>`git remote get-url` 在远端不存在时退出码非 0，末尾 `|| true` 让其返回空串。
         */
        @JvmStatic
        fun remoteUrlScript(dir: String): String = "cd " + Shell.quote(dir) + " && git remote get-url origin 2>/dev/null || true"

        /** 添加 origin 远端并首次推送当前分支（`-u` 建立 upstream，否则无 upstream 时 `git push` 会失败）。 */
        @JvmStatic
        fun remoteAddPushScript(
            dir: String,
            url: String,
        ): String =
            "cd " +
                Shell.quote(dir) +
                " && git remote add origin " +
                Shell.quote(url) +
                " && git push -u origin HEAD"

        /** 暂存单个文件的全部工作区改动（含未跟踪文件）。 */
        @JvmStatic
        fun stageScript(
            dir: String,
            path: String,
        ): String = "cd " + Shell.quote(dir) + " && git add -- " + Shell.quote(path)

        /** 重命名/移动条目到新的相对路径：已跟踪走 `git mv`，未跟踪/忽略走普通 `mv`；目标已存在时拒绝。 */
        @JvmStatic
        fun renameScript(
            dir: String,
            path: String,
            newPath: String,
        ): String =
            "cd " +
                Shell.quote(dir) +
                " && { [ ! -e " +
                Shell.quote(newPath) +
                " ] && [ ! -L " +
                Shell.quote(newPath) +
                " ] || { echo '目标路径已存在' >&2; exit 1; }; }" +
                " && mkdir -p -- \"$(dirname -- " +
                Shell.quote(newPath) +
                ")\"" +
                " && if [ -n \"$(git ls-files -- " +
                Shell.quote(path) +
                ")\" ]; then git mv -- " +
                Shell.quote(path) +
                " " +
                Shell.quote(newPath) +
                "; else mv -- " +
                Shell.quote(path) +
                " " +
                Shell.quote(newPath) +
                "; fi"

        /** 删除条目并暂存：先递归删除文件/目录，再从索引移除已跟踪部分（未跟踪/忽略项忽略）。 */
        @JvmStatic
        fun deleteScript(
            dir: String,
            path: String,
        ): String =
            "cd " + Shell.quote(dir) + " && rm -rf -- " + Shell.quote(path) +
                " && git rm -r -f --cached --ignore-unmatch -- " + Shell.quote(path)

        /**
         * 校验重命名目标相对路径：空值、绝对路径或含空段/`.`/`..` 拒绝；
         * 与来源相同时提示未变化；通过返回 null。
         */
        @JvmStatic
        fun renamePathError(
            from: String,
            to: String,
        ): GitRenameError? {
            val source = from.trim()
            val target = to.trim()
            if (target.isEmpty()) return GitRenameError.BLANK
            val valid =
                !target.startsWith("/") &&
                    !target.contains('\\') &&
                    !target.contains('\u0000') &&
                    target.split("/").all { it.isNotEmpty() && it != "." && it != ".." }
            if (!valid) return GitRenameError.INVALID
            if (target == source) return GitRenameError.UNCHANGED
            return null
        }

        /** 解析一级目录清单输出：逐行去空白、丢弃空行并排序。 */
        @JvmStatic
        fun parseDirectories(output: String): List<String> =
            output
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .sorted()
                .toList()

        /** 拼接一个或两个路径（重命名/复制同时带新路径与旧路径），逐项 shell 转义。 */
        private fun pathArgs(
            path: String,
            originPath: String?,
        ): String = if (originPath.isNullOrEmpty()) Shell.quote(path) else Shell.quote(path) + " " + Shell.quote(originPath)

        /**
         * 取消暂存单个文件：有 HEAD 时用 `git restore --staged`；
         * 空仓库无 HEAD 时回退 `git rm --cached`，否则 restore 报 could not resolve HEAD。
         *
         * <p>重命名/复制条目传入 [originPath] 时同时取消新旧路径，避免旧路径删除仍留在暂存区。
         */
        @JvmStatic
        fun unstageScript(
            dir: String,
            path: String,
            originPath: String? = null,
        ): String {
            val paths = pathArgs(path, originPath)
            return "cd " +
                Shell.quote(dir) +
                " && (git restore --staged -- " +
                paths +
                " 2>/dev/null || git rm --cached -q -- " +
                paths +
                ")"
        }

        /**
         * 暂存全部变动（含未跟踪与删除）：`git add -A` 覆盖整个仓库。
         *
         * <p>对应分组标题的「全部暂存」，避免多文件时逐行点击。
         */
        @JvmStatic
        fun stageAllScript(dir: String): String = "cd " + Shell.quote(dir) + " && git add -A -- ."

        /**
         * 取消暂存全部文件：有 HEAD 时用 `git restore --staged`，
         * 空仓库无 HEAD 时回退 `git rm --cached`；不吞掉有效失败，便于上层提示错误。
         */
        @JvmStatic
        fun unstageAllScript(dir: String): String =
            "cd " +
                Shell.quote(dir) +
                " && if git rev-parse --verify -q HEAD >/dev/null 2>&1;" +
                " then git restore --staged -- .;" +
                " else git rm --cached -q -r -- .; fi"

        /**
         * 放弃单个文件的未提交改动：未跟踪删除文件，未暂存恢复工作区，已暂存同时恢复索引与工作区。
         *
         * <p>重命名/复制条目传入 [originPath] 时同时恢复新旧路径，避免旧文件被误删。
         */
        @JvmStatic
        fun discardScript(
            dir: String,
            path: String,
            kind: GitChangeKind,
            originPath: String? = null,
        ): String {
            val paths = pathArgs(path, originPath)
            val command =
                when (kind) {
                    GitChangeKind.UNTRACKED -> "rm -f -- " + Shell.quote(path)
                    GitChangeKind.UNSTAGED -> "git restore -- $paths"
                    GitChangeKind.STAGED -> "git restore --staged --worktree -- $paths"
                }
            return "cd " + Shell.quote(dir) + " && " + command
        }

        /**
         * 校验能否提交已暂存内容：无暂存内容、提交信息为空白时分别拒绝；
         * 通过时返回修剪后的提交信息，供项目台与终端页共用同一判定。
         */
        @JvmStatic
        fun checkCommit(
            changes: GitChanges?,
            message: String,
        ): GitCommitCheck {
            if (changes == null || changes.staged.isEmpty()) return GitCommitCheck.NothingStaged
            val text = message.trim()
            if (text.isEmpty()) return GitCommitCheck.BlankMessage
            return GitCommitCheck.Ready(text)
        }

        /** 提交已暂存内容（不自动 add 工作区其余文件）。 */
        @JvmStatic
        fun commitStagedScript(
            dir: String,
            message: String,
        ): String = "cd " + Shell.quote(dir) + " && git commit -m " + Shell.quote(message)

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

        /**
         * 查询最近提交历史，每条一行：`<短hash>\u001f<日期>\u001f<作者>\u001f<说明>`。
         *
         * <p>字段用 `%x1f`（单元分隔符）连接，说明里即使含空格也能完整还原；解析见 [parseLog]。
         * 空仓库（尚无提交）时 git 退出码非 0，加 `2>/dev/null || true` 吞掉错误、
         * 返回空输出，由调用方判空给出「暂无提交」提示。
         */
        @JvmStatic
        fun logScript(dir: String): String =
            "cd " +
                Shell.quote(dir) +
                " && git log -n 30" +
                " --pretty=format:'%h%x1f%ad%x1f%an%x1f%s' --date=short 2>/dev/null || true"

        /** 解析 [logScript] 输出；字段不足或空行跳过，避免坏行污染列表。 */
        @JvmStatic
        fun parseLog(output: String): List<GitCommit> =
            output
                .lineSequence()
                .map { it.trimEnd('\r') }
                .filter { it.isNotBlank() }
                .mapNotNull { line ->
                    // limit = 4 保留空说明（行尾分隔符），说明里若含分隔符也并入末段
                    val parts = line.split(LOG_FIELD_SEPARATOR, limit = 4)
                    if (parts.size != 4) return@mapNotNull null
                    GitCommit(
                        shortHash = parts[0],
                        date = parts[1],
                        author = parts[2],
                        subject = parts[3],
                    )
                }.toList()

        /**
         * 单个提交的完整补丁（提交信息 + 逐文件 diff）。
         *
         * <p>`--first-parent` 让合并提交也能看到对第一父提交的改动；否则 `git show` 对合并提交
         * 只输出提交信息、不产生补丁。`--no-color` 去掉转义序列；hash 取自本应用解析的
         * 历史记录，仍经 [Shell.quote] 防止注入。失败时抛出异常，由调用方提示，不吞成空差异。
         */
        @JvmStatic
        fun commitDiffScript(
            dir: String,
            hash: String,
        ): String = "cd " + Shell.quote(dir) + " && git show --no-color --first-parent " + Shell.quote(hash)

        /** 提交补丁正文：空补丁给统一提示，超长按 [clipDiff] 策略截断。 */
        @JvmStatic
        fun commitDiffBody(
            output: String,
            emptyLabel: String,
            truncatedLabel: String,
        ): String {
            val text = output.trim()
            return if (text.isEmpty()) emptyLabel else clipDiff(text, truncatedLabel)
        }

        /** 历史记录字段分隔符：ASCII 单元分隔符，说明文本中不会出现。 */
        private const val LOG_FIELD_SEPARATOR = '\u001f'

        /**
         * 判断 guest 目录是否位于某个 Git 仓库内：目录自身或其任一上级含 `.git`。
         *
         * <p>[rootfsBase] 为 rootfs 在 Android 文件系统的根（如 files/ubox/rootfs），
         * [guestDir] 为 guest 内绝对路径（如 /root/work）；将 guest 路径映射到 rootfs
         * 下逐级向上探测 `.git`。空路径或未安装（rootfs 不存在）返回 false。
         */
        @JvmStatic
        fun isInsideGitRepo(
            rootfsBase: File?,
            guestDir: String?,
        ): Boolean {
            val root = rootfsBase ?: return false
            if (!root.isDirectory) return false
            var path = guestDir?.trim().orEmpty()
            if (path.isEmpty()) return false
            if (path.startsWith("~")) path = "/root" + path.substring(1)
            while (true) {
                if (File(root, path.trimStart('/')).resolve(".git").exists()) return true
                // 到达根目录仍无 .git 则返回 false
                val next = path.trim('/').substringBeforeLast('/', "")
                if (next.isEmpty()) return false
                path = "/" + next
            }
        }

        /**
         * 仓库根目录（guest 绝对路径）脚本。
         *
         * <p>非仓库目录下 `git rev-parse` 退出码为 128，错误信息还会混进合并输出；
         * 加 `2>/dev/null || true` 让它以空串表示「不是仓库」，与调用方的空根判断保持一致。
         */
        @JvmStatic
        fun topLevelScript(dir: String): String = "cd " + Shell.quote(dir) + " && git rev-parse --show-toplevel 2>/dev/null || true"

        /** 列出受版本管理的文件（`-z` NUL 分隔，相对仓库根路径）脚本。 */
        @JvmStatic
        fun listFilesScript(dir: String): String = "cd " + Shell.quote(dir) + " && git ls-files -z --cached --others"

        /**
         * 在受版本管理文件中搜内容：字面量、跳过二进制、`-z` NUL 分隔路径与行号
         * （路径含冒号也能正确解析），最多 300 条。
         *
         * <p>无命中时 git 退出码为 1，末尾 `|| true` 避免被当作执行失败。
         */
        @JvmStatic
        fun grepScript(
            dir: String,
            keyword: String,
        ): String =
            "cd " +
                Shell.quote(dir) +
                " && git grep -n -F -I -z --no-color -e " +
                Shell.quote(keyword) +
                " 2>/dev/null | head -n 300 || true"

        /** 解析 `git grep -n -F -z` 输出：`路径\0行号\0行内容\n` 三元组，残缺记录丢弃。 */
        @JvmStatic
        fun parseGrep(output: String?): List<GitSearchHit> {
            val hits = ArrayList<GitSearchHit>()
            if (output.isNullOrEmpty()) return hits
            // 逐条扫描而非按 \0 切分：路径可能含换行，只能靠记录尾部的 \n 定界
            var i = 0
            while (i < output.length) {
                val pathEnd = output.indexOf('\u0000', i)
                if (pathEnd < 0) break
                val lineEnd = output.indexOf('\u0000', pathEnd + 1)
                if (lineEnd < 0) break
                val contentEnd = output.indexOf('\n', lineEnd + 1)
                val path = output.substring(i, pathEnd)
                val line = output.substring(pathEnd + 1, lineEnd).toIntOrNull()
                val text = if (contentEnd < 0) output.substring(lineEnd + 1) else output.substring(lineEnd + 1, contentEnd)
                if (path.isNotEmpty() && line != null) hits.add(GitSearchHit(path, line, text))
                i = if (contentEnd < 0) output.length else contentEnd + 1
            }
            return hits
        }

        /**
         * 按关键字过滤文件树：文件按相对路径包含匹配（忽略大小写），目录保留含命中文件的
         * 祖先链；空关键字返回原树。
         */
        @JvmStatic
        fun filterTree(
            nodes: List<GitFileNode>,
            query: String,
        ): List<GitFileNode> {
            if (query.isBlank()) return nodes

            fun filter(items: List<GitFileNode>): List<GitFileNode> =
                items.mapNotNull { node ->
                    if (node.isDir) {
                        val children = filter(node.children)
                        if (children.isEmpty()) null else node.copy(children = children)
                    } else if (node.path.contains(query, ignoreCase = true)) {
                        node
                    } else {
                        null
                    }
                }

            return filter(nodes)
        }

        /** 树内全部目录路径：过滤结果据此全展开。 */
        @JvmStatic
        fun dirPaths(nodes: List<GitFileNode>): Set<String> {
            val paths = LinkedHashSet<String>()

            fun walk(items: List<GitFileNode>) {
                for (item in items) {
                    if (!item.isDir) continue
                    paths.add(item.path)
                    walk(item.children)
                }
            }
            walk(nodes)
            return paths
        }

        /** 解析 `git ls-files -z` 输出为相对仓库根的文件路径列表。 */
        @JvmStatic
        fun listFiles(output: String?): List<String> = if (output.isNullOrEmpty()) emptyList() else output.split("\u0000").filter { it.isNotEmpty() }

        /** 由相对仓库根的路径列表构建目录树（目录在前、同层按名称排序）。 */
        @JvmStatic
        fun buildTree(paths: List<String>): List<GitFileNode> = buildTreeNodes(paths, null)

        /**
         * 由文件清单与状态映射构建目录树：文件节点挂载对应状态，干净已跟踪文件记为 `H`，
         * 目录聚合子树内最强状态（`D > M > A > R > C > U > I > H`）。
         *
         * <p>状态映射里存在而清单中缺失的路径（如暂存删除后已不在 `ls-files` 输出）
         * 也一并纳入树，避免暂存删除项不可见。
         */
        @JvmStatic
        fun buildTree(
            paths: List<String>,
            statuses: Map<String, GitFileStatus>,
        ): List<GitFileNode> = buildTreeNodes(paths, statuses)

        private fun buildTreeNodes(
            paths: List<String>,
            statuses: Map<String, GitFileStatus>?,
        ): List<GitFileNode> {
            val allPaths = LinkedHashSet<String>(paths)
            statuses?.keys?.let { allPaths.addAll(it) }
            val roots = ArrayList<MutableNode>()
            for (path in allPaths) {
                if (path.isBlank()) continue
                insert(roots, path.split("/"), 0)
            }
            val tree = sortNodes(roots.map { it.freeze() })
            return attachFileStatuses(tree, statuses)
        }

        /**
         * 用最新状态映射覆写文件节点状态并补入缺失路径（用于刷新状态而不预先重建树）。
         */
        @JvmStatic
        fun withFileStatuses(
            nodes: List<GitFileNode>,
            statuses: Map<String, GitFileStatus>,
        ): List<GitFileNode> {
            val paths = ArrayList<String>()

            fun collect(items: List<GitFileNode>) {
                for (item in items) {
                    if (item.isDir) collect(item.children) else paths.add(item.path)
                }
            }
            collect(nodes)
            paths.addAll(statuses.keys)
            return buildTree(paths, statuses)
        }

        /**
         * 将状态映射挂载到已有文件节点（不新增路径）；`statuses` 为 null 表示状态尚未加载，
         * 所有节点保持无状态；否则干净已跟踪文件记为 `H`，目录聚合子树最强状态。
         */
        private fun attachFileStatuses(
            nodes: List<GitFileNode>,
            statuses: Map<String, GitFileStatus>?,
        ): List<GitFileNode> =
            nodes.map { node ->
                if (node.isDir) {
                    val children = attachFileStatuses(node.children, statuses)
                    node.copy(children = children, status = statuses?.let { strongestStatus(children) })
                } else {
                    node.copy(status = statuses?.let { it[node.path] ?: GitFileStatus('H') })
                }
            }

        /** 目录聚合状态：取子树内最强状态字母，优先级见 [statusPriority]；无子节点时为 null。 */
        private fun strongestStatus(nodes: List<GitFileNode>): GitFileStatus? {
            var best: GitFileStatus? = null
            var bestPriority = Int.MIN_VALUE
            for (node in nodes) {
                val candidate = if (node.isDir) strongestStatus(node.children) else node.status
                if (candidate == null) continue
                val priority = statusPriority(candidate.marker)
                if (priority > bestPriority) {
                    best = candidate
                    bestPriority = priority
                }
            }
            return best
        }

        /** 状态字母的聚合优先级：数值越大越优先在目录上展示。 */
        private fun statusPriority(marker: Char): Int =
            when (marker) {
                'U' -> 8
                'D' -> 7
                'M' -> 6
                'A' -> 5
                'R' -> 4
                'C' -> 3
                '?' -> 2
                '!' -> 1
                else -> 0
            }

        private fun insert(
            siblings: MutableList<MutableNode>,
            parts: List<String>,
            index: Int,
        ) {
            val part = parts[index]
            val last = index == parts.lastIndex
            var node = siblings.firstOrNull { it.name == part }
            if (node == null) {
                node = MutableNode(part, parts.subList(0, index + 1).joinToString("/"), !last)
                siblings.add(node)
            }
            if (!last) insert(node.children, parts, index + 1)
        }

        private fun sortNodes(nodes: List<GitFileNode>): List<GitFileNode> =
            nodes
                .sortedWith(compareByDescending<GitFileNode> { it.isDir }.thenBy { it.name })
                .map { node -> node.copy(children = sortNodes(node.children)) }

        /** 展平可见树节点（含深度）；目录在 [expanded]（其 path 集合）中时展开子级。 */
        @JvmStatic
        fun visibleRows(
            nodes: List<GitFileNode>,
            expanded: Set<String>,
        ): List<GitTreeRow> {
            val rows = ArrayList<GitTreeRow>()

            fun walk(
                items: List<GitFileNode>,
                depth: Int,
            ) {
                for (item in items) {
                    rows.add(GitTreeRow(item, depth))
                    if (item.isDir && expanded.contains(item.path)) walk(item.children, depth + 1)
                }
            }
            walk(nodes, 0)
            return rows
        }
    }
}

/**
 * Git 文件树节点；[path] 为相对仓库根的完整路径，[status] 为 null 表示状态尚未成功加载
 * （由界面的状态已知标记区分），`H` 表示无变动，目录节点携带子树聚合状态。
 */
data class GitFileNode(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val children: List<GitFileNode> = emptyList(),
    val status: GitFileStatus? = null,
)

/** 文件树状态标记与操作元数据：`A/M/D/R/C/U/I`、暂存/未暂存/未跟踪/忽略及重命名旧路径。 */
data class GitFileStatus(
    val marker: Char,
    val staged: Boolean = false,
    val unstaged: Boolean = false,
    val untracked: Boolean = false,
    val ignored: Boolean = false,
    val originPath: String? = null,
)

/** 重命名目标路径校验失败原因。 */
enum class GitRenameError {
    BLANK,
    INVALID,
    UNCHANGED,
}

/** 单个变动文件：相对仓库根的路径、VSCode 风格状态字母（M/A/D/R/C/U）与重命名/复制前的旧路径。 */
data class GitChangeFile(
    val path: String,
    val status: Char,
    /** 重命名/复制来源路径；仅状态列为 `R`/`C` 时非空，用于行内取消暂存/放弃同时操作新旧路径。 */
    val originPath: String? = null,
)

/** 提交校验结果：通过时带修剪后的提交信息；两端 ViewModel 共用 [GitOps.checkCommit]。 */
sealed interface GitCommitCheck {
    /** 可以提交。 */
    data class Ready(
        val message: String,
    ) : GitCommitCheck

    /** 没有已暂存内容。 */
    data object NothingStaged : GitCommitCheck

    /** 提交信息为空白。 */
    data object BlankMessage : GitCommitCheck
}

/** 工作区变动：已暂存、未暂存与未跟踪文件，均来自 git status。 */
data class GitChanges(
    val staged: List<GitChangeFile> = emptyList(),
    val unstaged: List<GitChangeFile> = emptyList(),
    /** 未跟踪文件（状态固定为 `U`，相对仓库根，不含 .gitignore 忽略项）。 */
    val untracked: List<GitChangeFile> = emptyList(),
) {
    val isEmpty: Boolean get() = staged.isEmpty() && unstaged.isEmpty() && untracked.isEmpty()

    /** 去重后的变动文件数：`MM` 同时出现在已暂存与未暂存，不能直接相加。 */
    val fileCount: Int get() = (staged + unstaged + untracked).map { it.path }.toSet().size
}

/** 变动分组：决定点击文件时用哪种 git diff 查看差异。 */
enum class GitChangeKind {
    STAGED,
    UNSTAGED,
    UNTRACKED,
}

/** 建树过程中的可变节点；[freeze] 后转为不可变 [GitFileNode]。 */
private class MutableNode(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val children: MutableList<MutableNode> = ArrayList(),
) {
    fun freeze(): GitFileNode = GitFileNode(name, path, isDir, children.map { it.freeze() })
}

/** 内容搜索命中：相对仓库根路径、行号（1 起）、整行内容。 */
data class GitSearchHit(
    val path: String,
    val line: Int,
    val text: String,
)

/** 一条提交历史：短 hash、日期、作者与说明，供历史列表展示与查 diff。 */
data class GitCommit(
    val shortHash: String,
    val date: String,
    val author: String,
    val subject: String,
)

/**
 * Git 抽屉搜索状态：关键字、已发起搜索的关键字、进行中与命中。
 *
 * <p>终端页与项目台共用同一形状，输入变化统一经 [withQuery] 清空上次结果，
 * 避免两页各自维护重置策略而漂移。
 */
data class GitSearchState(
    val query: String = "",
    val searched: String? = null,
    val searching: Boolean = false,
    val hits: List<GitSearchHit> = emptyList(),
) {
    /** 输入变化：清空上次命中，等待防抖后重新搜索。 */
    fun withQuery(query: String): GitSearchState = copy(query = query, searched = null, searching = false, hits = emptyList())
}

/** 文件树展平后的一行：[depth] 为缩进层级（0 为根）。 */
data class GitTreeRow(
    val node: GitFileNode,
    val depth: Int,
)

/**
 * 本机保存的 HTTPS Git 凭据（对应 `~/.git-credentials` 一行）。
 *
 * <p>[password] 为令牌/密码，仅用于写入与编辑时沿用，界面不回显。
 */
data class GitCredential(
    val protocol: String = "https",
    val host: String,
    val username: String,
    val password: String = "",
) {
    /** 展示用地址（不带用户名与令牌）。 */
    val url: String get() = "$protocol://$host"

    /** 去重/匹配键：协议 + 主机 + 用户名。 */
    val key: String get() = "$protocol|$host|$username"
}

/** 凭据表单校验失败原因。 */
enum class GitCredentialError {
    BLANK_HOST,
    INVALID_HOST,
    BLANK_USER,
    BLANK_TOKEN,
}
