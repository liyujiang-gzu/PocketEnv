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

/** Git 差异与历史：diff 脚本、截断、log 解析与单次提交补丁。
 *
 * <p>纯字符串 + 纯函数，无 Android 依赖。
 */
object GitOpsDiff {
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

    /** 历史列表拉取的提交条数上限。 */
    const val LOG_DISPLAY_LIMIT = 100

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
     * 查询最近提交历史，每条一行：`<短hash>\u001f<日期>\u001f<作者>\u001f<说明>`。
     *
     * <p>字段用 `%x1f`（单元分隔符）连接，说明里即使含空格也能完整还原；解析见 [parseLog]。
     * 日期用本地时区的 `%Y-%m-%d %H:%M:%S`（到秒），历史列表直接展示。
     * 空仓库（尚无提交）时 git 退出码非 0，加 `2>/dev/null || true` 吞掉错误、
     * 返回空输出，由调用方判空给出「暂无提交」提示。
     */
    @JvmStatic
    fun logScript(dir: String): String =
        "cd " +
            Shell.quote(dir) +
            " && git log -n $LOG_DISPLAY_LIMIT --graph" +
            " --pretty=format:'%x1e%h%x1f%at%x1f%an%x1f%s%x1f%d' 2>/dev/null || true"

    /**
     * 探测顶行提交是否未推送：输出 HEAD 上不在任何远程分支、且具有父提交的最近一个短 hash，
     * 非空即顶行可撤销（根提交无父提交，不提供撤销）。未配置远程时 `--remotes` 为空集，
     * 全部提交均视为未推送。
     */
    @JvmStatic
    fun unpushedHeadScript(dir: String): String =
        "cd " +
            Shell.quote(dir) +
            " && git log -n 1 --format=%h HEAD --not --remotes --min-parents=1 2>/dev/null || true"

    /** 解析 [logScript] 输出；提交行还原字段（含分支装饰），图线独占行作为占位保留，坏行跳过。 */
    @JvmStatic
    fun parseLog(output: String): List<GitCommit> =
        output
            .lineSequence()
            .map { it.trimEnd('\r') }
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val marker = line.indexOf(GRAPH_COMMIT_MARKER)
                if (marker >= 0) {
                    // 提交行：<图线前缀>\u001e<短hash>\u001f<Unix秒>\u001f<作者>\u001f<说明>\u001f<装饰>（limit=5 保留空说明/空装饰）
                    val graph = line.substring(0, marker)
                    val parts = line.substring(marker + 1).split(LOG_FIELD_SEPARATOR, limit = 5)
                    if (parts.size != 5) return@mapNotNull null
                    val timestamp = parts[1].toLongOrNull() ?: return@mapNotNull null
                    GitCommit(parts[0], timestamp, parts[2], parts[3], graph, parseRefs(parts[4]))
                } else {
                    // 图线独占行（如 "|\"、"|/"）：仅由图线字符组成，作为占位行保留；其余坏行跳过
                    if (GRAPH_LINE.matches(line)) GitCommit("", 0L, "", "", line) else null
                }
            }.toList()

    /** 解析 `%d` 装饰字段（形如 ` (HEAD -> main, tag: v1.0)`）为 ref 名列表；空装饰返回空列表。 */
    private fun parseRefs(raw: String): List<String> {
        val body =
            raw
                .trim()
                .removePrefix("(")
                .removeSuffix(")")
                .trim()
        if (body.isEmpty()) return emptyList()
        return body.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** 历史记录字段分隔符：ASCII 单元分隔符，说明文本中不会出现。 */
    private const val LOG_FIELD_SEPARATOR = '\u001f'

    /** 提交行标记：`git log --graph` 在图线前缀后原样输出 format，用记录分隔符定位字段起点。 */
    private const val GRAPH_COMMIT_MARKER = '\u001e'

    /** 图线独占行：只含 `* | \ /` 与空格。 */
    private val GRAPH_LINE = Regex("^[ *|\\\\/]+$")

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
}
