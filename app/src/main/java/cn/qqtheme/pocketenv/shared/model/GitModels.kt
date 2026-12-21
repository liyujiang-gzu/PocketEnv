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

/*
 * Git 操作的领域类型：变更项、文件树、提交、搜索结果与凭据。
 *
 * <p>纯数据 + 纯函数，无 Android 依赖，供 GitOpsStatus/GitOpsDiff/GitOpsCredentials/GitOpsTree 共用。
 */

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

/** 提交校验结果：通过时带修剪后的提交信息；两端 ViewModel 共用 [GitOpsStatus.checkCommit]。 */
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
