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
import org.junit.Assert.assertTrue
import org.junit.Test

/** Git 文件树：ls-files 解析、建树、展平。 */
class GitOpsTreeTest {
    @Test
    fun `解析 ls-files 零分隔输出`() {
        assertEquals(listOf("a.txt", "src/main.kt"), GitOps.listFiles("a.txt\u0000src/main.kt\u0000"))
        assertEquals(listOf("README.md"), GitOps.listFiles("README.md"))
        assertEquals(emptyList<String>(), GitOps.listFiles(null))
        assertEquals(emptyList<String>(), GitOps.listFiles(""))
    }

    @Test
    fun `构建目录树按目录优先与名称排序`() {
        val tree = GitOps.buildTree(listOf("README.md", "src/ui/App.kt", "src/main.kt", "build.gradle.kts"))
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
        val tree = GitOps.buildTree(listOf("a/b/c.txt"))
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
        val tree = GitOps.buildTree(listOf("src/main.kt", "src/main.kt"))
        assertEquals(listOf("src"), tree.map { it.name })
        assertEquals(listOf("main.kt"), tree.single().children.map { it.name })
    }

    @Test
    fun `展平默认只显示顶层`() {
        val tree = GitOps.buildTree(listOf("src/main.kt", "README.md"))
        val rows = GitOps.visibleRows(tree, emptySet())
        assertEquals(listOf("src", "README.md"), rows.map { it.node.name })
        assertEquals(listOf(0, 0), rows.map { it.depth })
    }

    @Test
    fun `展平展开目录带缩进层级`() {
        val tree = GitOps.buildTree(listOf("src/ui/App.kt", "README.md"))
        val rows = GitOps.visibleRows(tree, setOf("src"))
        assertEquals(listOf("src", "ui", "README.md"), rows.map { it.node.name })
        assertEquals(listOf(0, 1, 0), rows.map { it.depth })
    }

    @Test
    fun `脚本生成包含目标命令`() {
        assertTrue(GitOps.topLevelScript("/root/work").contains("git rev-parse --show-toplevel"))
        assertTrue(GitOps.listFilesScript("/root/work").contains("git ls-files -z"))
    }
}
