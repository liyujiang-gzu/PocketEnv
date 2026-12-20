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
package cn.qqtheme.pocketenv.shared.git

import cn.qqtheme.pocketenv.shared.model.GitOps
import cn.qqtheme.pocketenv.shared.model.Projects

/** 工作区一级目录：展示名 + 点击后要切换到的 guest 绝对路径。 */
data class GitWorkspaceDir(
    val name: String,
    val path: String,
)

/**
 * 无受版本管理文件时填补 Git 分组空态的目录清单。
 *
 * <p>终端页与项目台共用这里：根目录取哪个、目录名如何补成绝对路径都只定义一次，
 * 避免两侧各自拼接导致规则分叉。
 */
object GitWorkspaceDirs {
    /** 列表根：优先配置的工作区，缺失时回退到当前目录所在工作区。 */
    @JvmStatic
    fun root(
        workspace: String?,
        fallbackDir: String?,
    ): String = Projects.resolveWorkspace(workspace?.takeIf { it.isNotBlank() } ?: fallbackDir)

    /** 解析一级目录清单并补成绝对路径；[root] 须经 [root] 规整，顺序沿用已排序输出。 */
    @JvmStatic
    fun dirs(
        root: String,
        output: String,
    ): List<GitWorkspaceDir> = GitOps.parseDirectories(output).map { GitWorkspaceDir(it, "$root/$it") }
}
