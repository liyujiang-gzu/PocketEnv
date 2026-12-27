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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Git 文件树：ls-files 解析、建树、展平。 */
class GitOpsTreeTest {
    @Test
    fun `解析 ls-files 零分隔输出`() {
        assertEquals(listOf("a.txt", "src/main.kt"), GitOpsTree.listFiles("a.txt\u0000src/main.kt\u0000"))
        assertEquals(listOf("README.md"), GitOpsTree.listFiles("README.md"))
        assertEquals(emptyList<String>(), GitOpsTree.listFiles(null))
        assertEquals(emptyList<String>(), GitOpsTree.listFiles(""))
    }

    @Test
    fun `构建目录树按目录优先与名称排序`() {
        val tree = GitOpsTree.buildTree(listOf("README.md", "src/ui/App.kt", "src/main.kt", "build.gradle.kts"))
        assertEquals(listOf("src", "README.md", "build.gradle.kts"), tree.map { it.name })
        val src = tree.first { it.name == "src" }
        assertTrue(src.isDir)
        // 目录内也是目录优先、同层名称排序
        assertEquals(listOf("ui", "main.kt"), src.children.map { it.name })
        val ui = src.children.first { it.name == "ui" }
        assertEquals(listOf("App.kt"), ui.children.map { it.name })
        assertFalse(ui.children.single().isDir)
    }

    @Test
    fun `深层嵌套目录逐级构建`() {
        val tree = GitOpsTree.buildTree(listOf("a/b/c.txt"))
        val a = tree.single()
        assertEquals("a", a.name)
        assertEquals("a/b", a.children.single().path)
        assertEquals(
            "a/b/c.txt",
            a.children
                .single()
                .children
                .single()
                .path,
        )
    }

    @Test
    fun `重复路径去重`() {
        val tree = GitOpsTree.buildTree(listOf("src/main.kt", "src/main.kt"))
        assertEquals(listOf("src"), tree.map { it.name })
        assertEquals(listOf("main.kt"), tree.single().children.map { it.name })
    }

    @Test
    fun `展平默认只显示顶层`() {
        val tree = GitOpsTree.buildTree(listOf("src/main.kt", "README.md"))
        val rows = GitOpsTree.visibleRows(tree, emptySet())
        assertEquals(listOf("src", "README.md"), rows.map { it.node.name })
        assertEquals(listOf(0, 0), rows.map { it.depth })
    }

    @Test
    fun `展平展开目录带缩进层级`() {
        val tree = GitOpsTree.buildTree(listOf("src/ui/App.kt", "README.md"))
        val rows = GitOpsTree.visibleRows(tree, setOf("src"))
        assertEquals(listOf("src", "ui", "README.md"), rows.map { it.node.name })
        assertEquals(listOf(0, 1, 0), rows.map { it.depth })
    }

    @Test
    fun `脚本生成包含目标命令`() {
        // 非仓库目录要按空根处理：退出码与 stderr 都不能被当成执行失败或仓库路径
        assertEquals(
            "cd '/root/work' && git rev-parse --show-toplevel 2>/dev/null || true",
            GitOpsStatus.topLevelScript("/root/work"),
        )
        assertEquals(
            "cd '/root/work' && git ls-files -z --cached --others",
            GitOpsTree.listFilesScript("/root/work"),
        )
    }

    @Test
    fun `解析文件状态标记包含忽略项与旧路径`() {
        val porcelain =
            "A  new.ts\u0000 M src/App.vue\u0000MM both.kt\u0000" +
                "R  renamed.ts\u0000old.ts\u0000?? notes.md\u0000" +
                "!! build/out.log\u0000 D gone.ts\u0000T  type.txt\u0000" +
                "UU conflict.txt\u0000AA both-added.txt\u0000DD both-deleted.txt\u0000"
        val statuses = GitOpsStatus.parseFileStatuses(porcelain)
        assertEquals(GitFileStatus('A', staged = true), statuses["new.ts"])
        assertEquals(GitFileStatus('M', unstaged = true), statuses["src/App.vue"])
        assertEquals(GitFileStatus('M', staged = true, unstaged = true), statuses["both.kt"])
        assertEquals(GitFileStatus('R', staged = true, originPath = "old.ts"), statuses["renamed.ts"])
        assertEquals(GitFileStatus('?', untracked = true), statuses["notes.md"])
        assertEquals(GitFileStatus('!', ignored = true), statuses["build/out.log"])
        assertEquals(GitFileStatus('D', unstaged = true), statuses["gone.ts"])
        assertEquals(GitFileStatus('M', staged = true), statuses["type.txt"])
        assertEquals(GitFileStatus('U', staged = true, unstaged = true), statuses["conflict.txt"])
        assertEquals(GitFileStatus('U', staged = true, unstaged = true), statuses["both-added.txt"])
        assertEquals(GitFileStatus('U', staged = true, unstaged = true), statuses["both-deleted.txt"])
        assertFalse(statuses.containsKey("old.ts"))
        assertTrue(GitOpsStatus.parseFileStatuses(null).isEmpty())
    }

    @Test
    fun `同一路径多条记录合并时保留暂存删除状态`() {
        val ordered = GitOpsStatus.parseFileStatuses("D  b.txt\u0000?? b.txt\u0000")
        assertEquals(GitFileStatus('D', staged = true, untracked = true), ordered["b.txt"])

        val reversed = GitOpsStatus.parseFileStatuses("?? b.txt\u0000D  b.txt\u0000")
        assertEquals(GitFileStatus('D', staged = true, untracked = true), reversed["b.txt"])

        val ignoredDuplicate = GitOpsStatus.parseFileStatuses("D  build/out.log\u0000!! build/out.log\u0000")
        assertEquals(
            GitFileStatus('D', staged = true, ignored = true),
            ignoredDuplicate["build/out.log"],
        )

        val ignoredReversed = GitOpsStatus.parseFileStatuses("!! build/out.log\u0000D  build/out.log\u0000")
        assertEquals(
            GitFileStatus('D', staged = true, ignored = true),
            ignoredReversed["build/out.log"],
        )
    }

    @Test
    fun `暂存删除等状态缺失路径也会补入文件树`() {
        val statuses = GitOpsStatus.parseFileStatuses("D  gone.txt\u0000")

        val built = GitOpsTree.buildTree(listOf("README.md"), statuses).first { it.name == "gone.txt" }
        assertEquals('D', built.status?.marker)
        assertTrue(built.status?.staged == true)

        val merged = GitOpsTree.withFileStatuses(GitOpsTree.buildTree(listOf("README.md")), statuses)
        val inserted = merged.first { it.name == "gone.txt" }
        assertEquals('D', inserted.status?.marker)
        assertTrue(inserted.status?.staged == true)
        assertEquals('H', merged.first { it.name == "README.md" }.status?.marker)
    }

    @Test
    fun `建树时挂载文件状态且忽略文件为 !`() {
        val statuses =
            GitOpsStatus.parseFileStatuses(
                "A  src/main.kt\u0000!! build/out.log\u0000?? notes.md\u0000",
            )
        val tree = GitOpsTree.buildTree(listOf("README.md", "src/main.kt", "build/out.log", "notes.md"), statuses)
        val readme = tree.first { it.name == "README.md" }
        assertEquals("干净已跟踪文件应标记为 H", 'H', readme.status?.marker)
        val main = tree.first { it.name == "src" }.children.single()
        assertEquals('A', main.status?.marker)
        val ignored = tree.first { it.name == "build" }.children.single()
        assertEquals('!', ignored.status?.marker)
        assertTrue(ignored.status?.ignored == true)
        val notes = tree.first { it.name == "notes.md" }
        assertEquals('?', notes.status?.marker)

        val merged =
            GitOpsTree.withFileStatuses(tree, GitOpsStatus.parseFileStatuses(" M src/main.kt\u0000?? notes.md\u0000"))
        val updated = merged.first { it.name == "src" }.children.single()
        assertEquals('M', updated.status?.marker)
        assertTrue(updated.status?.unstaged == true)
        assertEquals('?', merged.first { it.name == "notes.md" }.status?.marker)
        assertEquals('H', merged.first { it.name == "README.md" }.status?.marker)
    }

    @Test
    fun `目录聚合子树最强状态且全干净为 H`() {
        val statuses =
            GitOpsStatus.parseFileStatuses(
                "D  lib/old.kt\u0000 M src/app.kt\u0000A  src/ui/Home.kt\u0000!! build/out.log\u0000?? mix/new.txt\u0000!! mix/skip.log\u0000 M n/x/inner.txt\u0000",
            )
        val tree =
            GitOpsTree.buildTree(
                listOf(
                    "src/app.kt",
                    "src/ui/Home.kt",
                    "lib/old.kt",
                    "build/out.log",
                    "mix/new.txt",
                    "mix/skip.log",
                    "docs/readme.md",
                    "a/b/deep.txt",
                    "n/x/inner.txt",
                ),
                statuses,
            )
        // 修改 > 新增：src 同时含工作区修改与新增，聚合为 M
        assertEquals('M', tree.first { it.name == "src" }.status?.marker)
        // 删除最需关注
        assertEquals('D', tree.first { it.name == "lib" }.status?.marker)
        // 未跟踪 > 忽略
        assertEquals('?', tree.first { it.name == "mix" }.status?.marker)
        // 纯忽略目录聚合为 !
        assertEquals('!', tree.first { it.name == "build" }.status?.marker)
        // 全干净目录与文件均为 H
        assertEquals('H', tree.first { it.name == "docs" }.status?.marker)
        assertEquals(
            'H',
            tree
                .first { it.name == "docs" }
                .children
                .single()
                .status
                ?.marker,
        )
        // 嵌套目录逐层向上聚合：修改从深层冒泡到各级父目录
        assertEquals('M', tree.first { it.name == "n" }.status?.marker)
        assertEquals(
            'M',
            tree
                .first { it.name == "n" }
                .children
                .single()
                .status
                ?.marker,
        )
        assertEquals('H', tree.first { it.name == "a" }.status?.marker)
        assertEquals(
            'H',
            tree
                .first { it.name == "a" }
                .children
                .single()
                .status
                ?.marker,
        )
    }

    @Test
    fun `未加载状态时不产生 H`() {
        val tree = GitOpsTree.buildTree(listOf("README.md", "src/main.kt"))
        assertNull("状态未加载时不应有字母", tree.first { it.name == "README.md" }.status)
        assertNull(tree.first { it.name == "src" }.status)
    }

    @Test
    fun `重命名路径校验拒绝空值绝对路径越界与未变化`() {
        assertEquals(GitRenameError.BLANK, GitOpsStatus.renamePathError("a.txt", "   "))
        assertEquals(GitRenameError.INVALID, GitOpsStatus.renamePathError("a.txt", "/abs.txt"))
        assertEquals(GitRenameError.INVALID, GitOpsStatus.renamePathError("a.txt", "../up.txt"))
        assertEquals(GitRenameError.INVALID, GitOpsStatus.renamePathError("a.txt", "dir//b.txt"))
        assertEquals(GitRenameError.INVALID, GitOpsStatus.renamePathError("a.txt", "dir/./b.txt"))
        assertEquals(GitRenameError.UNCHANGED, GitOpsStatus.renamePathError("a.txt", "a.txt"))
        assertNull(GitOpsStatus.renamePathError("a.txt", "dir/b.txt"))
    }

    @Test
    fun `单子项链压缩为复合路径`() {
        val tree =
            GitOpsTree.buildTree(
                listOf(
                    "src/main/java/com/example/Foo.kt",
                    "src/main/java/com/example/Bar.kt",
                ),
            )
        val dir = GitOpsTree.compact(tree).single()
        assertTrue(dir.isDir)
        assertEquals("src/main/java/com/example", dir.name)
        assertEquals("src/main/java/com/example", dir.path)
        assertEquals(listOf("Bar.kt", "Foo.kt"), dir.children.map { it.name })
    }

    @Test
    fun `目录有多个子项时不压缩`() {
        val compacted = GitOpsTree.compact(GitOpsTree.buildTree(listOf("src/A.kt", "src/main/B.kt")))
        val src = compacted.single { it.name == "src" }
        assertEquals(listOf("main", "A.kt"), src.children.map { it.name })
    }

    @Test
    fun `唯一子项是文件时不压缩`() {
        val src = GitOpsTree.compact(GitOpsTree.buildTree(listOf("src/Only.kt"))).single()
        assertEquals("src", src.name)
        assertEquals("src/Only.kt", src.children.single().path)
    }

    @Test
    fun `压缩后保留文件状态`() {
        val statuses = GitOpsStatus.parseFileStatuses(" M src/main/java/com/example/Foo.kt\u0000")
        val tree = GitOpsTree.buildTree(listOf("src/main/java/com/example/Foo.kt"), statuses)
        val dir = GitOpsTree.compact(tree).single()
        assertEquals("src/main/java/com/example", dir.name)
        // 合并后目录节点的聚合状态应随最深目录保留
        assertEquals('M', dir.status?.marker)
        assertEquals(
            'M',
            dir.children
                .single()
                .status
                ?.marker,
        )
    }

    @Test
    fun `压缩后展平为根层级且子级深度为一`() {
        val tree =
            GitOpsTree.buildTree(
                listOf(
                    "src/main/java/com/example/Foo.kt",
                    "src/main/java/com/example/Bar.kt",
                ),
            )
        val rows = GitOpsTree.visibleRows(GitOpsTree.compact(tree), setOf("src/main/java/com/example"))
        assertEquals(listOf("src/main/java/com/example", "Bar.kt", "Foo.kt"), rows.map { it.node.name })
        assertEquals(listOf(0, 1, 1), rows.map { it.depth })
    }
}
