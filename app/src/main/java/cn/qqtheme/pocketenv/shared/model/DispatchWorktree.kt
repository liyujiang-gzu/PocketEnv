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

/**
 * 派活工作树：按基线分支开新分支并创建隔离 worktree 的纯逻辑。
 *
 * <p>worktree 落在工作区下的隐藏目录 `.worktrees/<项目>-<分支>`，不污染项目目录，
 * 也不会被项目扫描（扫描只遍历非隐藏一级子目录）。
 */
object DispatchWorktree {
    const val WORKTREE_DIR_NAME = ".worktrees"
    const val BRANCH_PREFIX = "feat/task"
    const val TITLE_MAX_CHARS = 24

    /** 分支名：`feat/task-<时间戳>`，时间戳由调用方传入以便测试与保证唯一。 */
    @JvmStatic
    fun branchName(timestamp: String): String = BRANCH_PREFIX + "-" + timestamp

    /** worktree 绝对路径：工作区下的 `.worktrees` 隐藏目录，目录名避免包含斜杠。 */
    @JvmStatic
    fun worktreeDir(
        workspace: String?,
        projectName: String,
        branch: String,
    ): String =
        Projects.resolveWorkspace(workspace) +
            "/" +
            WORKTREE_DIR_NAME +
            "/" +
            projectName +
            "-" +
            branch.replace('/', '-')

    /** 任务标题：取任务描述首行并截断，避免卡片标题过长。 */
    @JvmStatic
    fun taskTitle(task: String): String =
        task
            .trim()
            .lineSequence()
            .firstOrNull()
            ?.trim()
            ?.take(TITLE_MAX_CHARS)
            .orEmpty()

    /** 列出项目本地分支（每行一个短名）。 */
    @JvmStatic
    fun branchesScript(dir: String): String = "cd " + Shell.quote(dir) + " && git branch --format='%(refname:short)'"

    /** 读取项目当前分支；非 Git 仓库或空仓库时由调用方按失败处理。 */
    @JvmStatic
    fun currentBranchScript(dir: String): String = "cd " + Shell.quote(dir) + " && git symbolic-ref --short HEAD 2>/dev/null || git rev-parse --abbrev-ref HEAD"

    /** 解析分支列表：去空白、去空行、保序去重。 */
    @JvmStatic
    fun parseBranches(output: String?): List<String> =
        output
            ?.lineSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.distinct()
            ?.toList()
            .orEmpty()

    /** 解析当前分支名；`HEAD`（游离态）与空输出返回 null。 */
    @JvmStatic
    fun parseCurrentBranch(output: String?): String? =
        output
            ?.trim()
            ?.lineSequence()
            ?.firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != "HEAD" }

    /** 生成创建 worktree 的 guest 脚本：校验仓库/基线分支/目录冲突后 `git worktree add`。 */
    @JvmStatic
    fun createScript(
        projectDir: String,
        baseBranch: String,
        branch: String,
        worktreeDir: String,
    ): String {
        val parent = worktreeDir.substringBeforeLast('/', missingDelimiterValue = "")
        val quotedParent = Shell.quote(parent)
        return "cd " + Shell.quote(projectDir) + " || exit 1\n" +
            "git rev-parse --is-inside-work-tree >/dev/null 2>&1 || { echo " +
            Shell.quote("项目未初始化 Git 仓库") +
            " >&2; exit 1; }\n" +
            "git rev-parse --verify " +
            Shell.quote(baseBranch) +
            " >/dev/null 2>&1 || { echo " +
            Shell.quote("基线分支不存在：" + baseBranch) +
            " >&2; exit 1; }\n" +
            "[ -e " +
            Shell.quote(worktreeDir) +
            " ] && { echo " +
            Shell.quote("工作树目录已存在") +
            " >&2; exit 1; }\n" +
            "mkdir -p " +
            quotedParent +
            " && git worktree add -b " +
            Shell.quote(branch) +
            " " +
            Shell.quote(worktreeDir) +
            " " +
            Shell.quote(baseBranch)
    }
}
