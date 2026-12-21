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
import org.junit.Assert.assertTrue
import org.junit.Test

/** 源码控制抽屉搜索：grep 命令拼装、-z 输出解析、文件树过滤。 */
class GitOpsSearchTest {
    @Test
    fun `grep 脚本按字面量搜索并限制条数`() {
        val script = GitOpsTree.grepScript("/root/work/demo", "hello")
        assertTrue(script.contains("git grep -n -F -I -z"))
        assertTrue(script.contains("'hello'"))
        assertTrue(script.contains("head -n 300"))
        // 无命中时 git 退出码为 1，必须吞掉以免被当作执行失败
        assertTrue(script.endsWith("|| true"))
    }

    @Test
    fun `grep 关键字转义单引号`() {
        assertTrue(GitOpsTree.grepScript("/root", "it's").contains("'it'\\''s'"))
    }

    @Test
    fun `解析 -z 命中支持含冒号的路径`() {
        val output = "src/a:b/x.kt\u00001\u0000hello world\nREADME.md\u000012\u0000hello again\n"
        assertEquals(
            listOf(
                GitSearchHit("src/a:b/x.kt", 1, "hello world"),
                GitSearchHit("README.md", 12, "hello again"),
            ),
            GitOpsTree.parseGrep(output),
        )
    }

    @Test
    fun `解析空输出与残缺记录`() {
        assertTrue(GitOpsTree.parseGrep(null).isEmpty())
        assertTrue(GitOpsTree.parseGrep("").isEmpty())
        // 末尾记录被 head 截断（缺行号/内容）时丢弃，不抛异常
        assertTrue(GitOpsTree.parseGrep("a.kt\u0000").isEmpty())
        assertEquals(listOf(GitSearchHit("a.kt", 3, "x")), GitOpsTree.parseGrep("a.kt\u00003\u0000x"))
    }

    @Test
    fun `过滤文件树保留命中与祖先目录`() {
        val tree = GitOpsTree.buildTree(listOf("src/ui/App.kt", "src/main.kt", "README.md"))
        val filtered = GitOpsTree.filterTree(tree, "app")
        assertEquals(listOf("src"), filtered.map { it.name })
        val ui = filtered.single().children.single()
        assertEquals("ui", ui.name)
        assertEquals("App.kt", ui.children.single().name)
    }

    @Test
    fun `过滤命中目录名时保留其下文件`() {
        val tree = GitOpsTree.buildTree(listOf("src/ui/App.kt", "README.md"))
        val filtered = GitOpsTree.filterTree(tree, "ui")
        assertEquals(
            "src/ui/App.kt",
            filtered
                .single()
                .children
                .single()
                .children
                .single()
                .path,
        )
    }

    @Test
    fun `过滤忽略大小写且空关键字返回原树`() {
        val tree = GitOpsTree.buildTree(listOf("src/Main.kt"))
        assertEquals(tree, GitOpsTree.filterTree(tree, "main"))
        assertEquals(tree, GitOpsTree.filterTree(tree, " "))
    }

    @Test
    fun `输入变化清空上次搜索`() {
        val state = GitSearchState(query = "old", searched = "old", searching = true, hits = listOf(GitSearchHit("a.kt", 1, "x")))
        assertEquals(GitSearchState(query = "new"), state.withQuery("new"))
    }

    @Test
    fun `目录路径集合用于过滤结果全展开`() {
        val tree = GitOpsTree.buildTree(listOf("src/ui/App.kt", "README.md"))
        assertEquals(setOf("src", "src/ui"), GitOpsTree.dirPaths(tree))
    }
}
