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

/** Git 文件树与搜索：ls-files/grep 脚本、树构建、状态聚合与工作区目录解析。
 *
 * <p>纯字符串 + 纯函数，无 Android 依赖；树节点由 [GitFileNode] 表达。
 */
object GitOpsTree {
    /** 解析一级目录清单输出：逐行去空白、丢弃空行并排序。 */
    @JvmStatic
    fun parseDirectories(output: String): List<String> =
        output
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .sorted()
            .toList()

    /** 列出受版本管理的文件（`-z` NUL 分隔，相对仓库根路径）脚本。 */
    @JvmStatic
    fun listFilesScript(dir: String): String = "cd " + Shell.quote(dir) + " && git ls-files -z --cached --others"

    /** 解析 `git ls-files -z` 输出为相对仓库根的文件路径列表。 */
    @JvmStatic
    fun listFiles(output: String?): List<String> = if (output.isNullOrEmpty()) emptyList() else output.split("\u0000").filter { it.isNotEmpty() }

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

    /**
     * 压缩单子项链：目录仅有一个子项且该子项也是目录时，合并为 `a/b/c` 复合路径
     * （[GitFileNode.name] 与 [GitFileNode.path] 均取合并后的完整段）；一旦目录有多个子项、
     * 或唯一子项是文件，即停止合并，文件行始终独立。
     *
     * <p>仅用于展示层，不改动状态聚合（合并节点沿用最深目录的聚合状态）。
     */
    @JvmStatic
    fun compact(nodes: List<GitFileNode>): List<GitFileNode> = nodes.map(::compactNode)

    private fun compactNode(node: GitFileNode): GitFileNode {
        if (!node.isDir) return node
        var current = node
        var name = current.name
        var path = current.path
        while (current.children.size == 1 && current.children.single().isDir) {
            val child = current.children.single()
            name = "$name/${child.name}"
            path = child.path
            current = child
        }
        return current.copy(
            name = name,
            path = path,
            children = current.children.map(::compactNode),
        )
    }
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
