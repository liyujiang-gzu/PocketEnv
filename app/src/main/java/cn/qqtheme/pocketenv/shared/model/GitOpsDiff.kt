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
            " && git log -n 30" +
            " --pretty=format:'%h%x1f%ad%x1f%an%x1f%s' --date=format:'%Y-%m-%d %H:%M:%S' 2>/dev/null || true"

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

    /** 历史记录字段分隔符：ASCII 单元分隔符，说明文本中不会出现。 */
    private const val LOG_FIELD_SEPARATOR = '\u001f'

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
