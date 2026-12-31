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

/** Git 状态、变更列表、暂存/提交与远端脚本。
 *
 * <p>纯字符串 + 纯函数，无 Android 依赖；实际执行由调用方经
 * [cn.qqtheme.pocketenv.api.GuestScriptApi] 完成，本对象只生成脚本与解析输出。
 */
object GitOpsStatus {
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
     * 撤销未推送提交：mixed reset 到该提交的父提交——分支退回、该提交效果保留为工作区未提交更改，
     * 后续可用既有舍弃流程处置。仅对未推送提交调用（推送判断见 [GitOpsDiff.unpushedHeadScript]）。
     */
    @JvmStatic
    fun undoCommitScript(
        dir: String,
        hash: String,
    ): String = "cd " + Shell.quote(dir) + " && git reset --mixed " + Shell.quote(hash) + "^"

    /**
     * 批量回退脚本：按勾选文件的变更分组拼装——未跟踪 `rm -f`、未暂存 `git restore`、
     * 已暂存 `git restore --staged --worktree`（重命名/复制同时带旧路径）；组间以 `&&` 连接。
     * 已暂存项先探测 HEAD：空仓库（无 HEAD）restore 会报 could not resolve HEAD，
     * 此时改用 `git rm -f` 一并清掉索引与工作区（与有 HEAD 时 restore 的结果等价）。
     * 勾选为空返回空串（调用方不做无操作执行）。
     */
    @JvmStatic
    fun discardSelectionScript(
        dir: String,
        changes: GitChanges,
        selectedPaths: Set<String>,
    ): String {
        val hit = { file: GitChangeFile -> file.path in selectedPaths || file.originPath in selectedPaths }
        // 去重口径与 commitOptions 对齐：同路径已暂存优先，未暂存分组不再重复命中
        val stagedPaths = changes.staged.map { it.path }.toSet()
        val untracked = changes.untracked.filter(hit)
        val unstaged = changes.unstaged.filter { hit(it) && it.path !in stagedPaths }
        val staged = changes.staged.filter(hit)
        val commands =
            buildList {
                if (untracked.isNotEmpty()) add("rm -f -- " + untracked.joinToString(" ") { Shell.quote(it.path) })
                if (unstaged.isNotEmpty()) add("git restore -- " + unstaged.joinToString(" ") { pathArgs(it.path, it.originPath) })
                if (staged.isNotEmpty()) {
                    val stagedArgs = staged.joinToString(" ") { pathArgs(it.path, it.originPath) }
                    val stagedOnly = staged.joinToString(" ") { Shell.quote(it.path) }
                    add(
                        "if git rev-parse --verify -q HEAD >/dev/null; then " +
                            "git restore --staged --worktree -- $stagedArgs; " +
                            "else git rm -f -- $stagedOnly; fi",
                    )
                }
            }
        if (commands.isEmpty()) return ""
        return "cd " + Shell.quote(dir) + " && " + commands.joinToString(" && ")
    }

    /**
     * 提交弹窗选项：变更文件按路径去重（已暂存在前、未暂存次之、未跟踪最后），
     * 顺序即弹窗展示顺序；`MM` 同路径只保留已暂存条目，默认勾选语义随分组次序成立。
     */
    @JvmStatic
    fun commitOptions(changes: GitChanges): List<GitChangeFile> {
        val seen = LinkedHashMap<String, GitChangeFile>()
        (changes.staged + changes.unstaged + changes.untracked).forEach { entry ->
            seen.putIfAbsent(entry.path, entry)
        }
        return seen.values.toList()
    }

    /**
     * 勾选提交脚本：先同步暂存区到勾选范围，再提交。
     *
     * <p>「勾选 = 本次提交范围」：勾选的未暂存/未跟踪文件先 `git add`，未勾选的已暂存文件先
     * 取消暂存（重命名/复制同时带旧路径；空仓库无 HEAD 时回退 `git rm --cached`），
     * 之后 `git commit` 提交整个暂存区即恰好是勾选内容。全选已暂存时不含多余的暂存区操作。
     */
    @JvmStatic
    fun commitSelectionScript(
        dir: String,
        message: String,
        changes: GitChanges,
        selectedPaths: Set<String>,
    ): String {
        val addPaths =
            (changes.unstaged + changes.untracked)
                .filter { it.path in selectedPaths }
                .joinToString(" ") { Shell.quote(it.path) }
        val unstagePaths =
            changes.staged
                .filter { it.path !in selectedPaths }
                .joinToString(" ") { pathArgs(it.path, it.originPath) }
        val steps =
            listOf(
                if (addPaths.isEmpty()) null else "git add -- $addPaths",
                if (unstagePaths.isEmpty()) {
                    null
                } else {
                    "(git restore --staged -- $unstagePaths 2>/dev/null || git rm --cached -q -- $unstagePaths)"
                },
                "git commit -m " + Shell.quote(message),
            ).filterNotNull()
        return "cd " + Shell.quote(dir) + " && " + steps.joinToString(" && ")
    }

    /**
     * 查询 origin 远端地址；未配置时输出为空。
     *
     * <p>`git remote get-url` 在远端不存在时退出码非 0，末尾 `|| true` 让其返回空串。
     */
    @JvmStatic
    fun remoteUrlScript(dir: String): String = "cd " + Shell.quote(dir) + " && git remote get-url origin 2>/dev/null || true"

    /** 添加 origin 远端并首次推送当前分支（`-u` 建立 upstream，否则无 upstream 时 `git push` 会失败；`--progress` 管道下也打印进度）。 */
    @JvmStatic
    fun remoteAddPushScript(
        dir: String,
        url: String,
    ): String =
        "cd " +
            Shell.quote(dir) +
            " && git remote add origin " +
            Shell.quote(url) +
            " && git push --progress -u origin HEAD"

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
}
