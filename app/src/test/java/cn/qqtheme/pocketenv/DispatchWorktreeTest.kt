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
package cn.qqtheme.pocketenv

import cn.qqtheme.pocketenv.shared.model.DispatchWorktree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 派活 worktree 纯逻辑：分支名、路径、脚本与解析。 */
class DispatchWorktreeTest {
    @Test
    fun `分支名按时间戳生成`() {
        assertEquals("feat/task-20270101-120000", DispatchWorktree.branchName("20270101-120000"))
    }

    @Test
    fun `worktree 落在工作区隐藏目录且目录名无斜杠`() {
        val dir = DispatchWorktree.worktreeDir("~/work/", "PocketEnv", "feat/task-20270101-120000")
        assertEquals(
            "/root/work/.worktrees/PocketEnv-feat-task-20270101-120000",
            dir,
        )
    }

    @Test
    fun `任务标题取首行并截断`() {
        assertEquals("修复登录限流", DispatchWorktree.taskTitle("  修复登录限流 \n第二行"))
        assertEquals(24, DispatchWorktree.taskTitle("a".repeat(40)).length)
    }

    @Test
    fun `解析分支列表去空行去重保序`() {
        assertEquals(
            listOf("main", "develop", "feature/x"),
            DispatchWorktree.parseBranches(" main \n\ndevelop\nmain\nfeature/x\n"),
        )
        assertEquals(emptyList<String>(), DispatchWorktree.parseBranches(null))
    }

    @Test
    fun `解析当前分支忽略游离HEAD`() {
        assertEquals("develop", DispatchWorktree.parseCurrentBranch("develop\n"))
        assertEquals(null, DispatchWorktree.parseCurrentBranch("HEAD"))
        assertEquals(null, DispatchWorktree.parseCurrentBranch(""))
    }

    @Test
    fun `创建脚本校验仓库与基线并开新分支`() {
        val script =
            DispatchWorktree.createScript(
                projectDir = "/root/work/PocketEnv",
                baseBranch = "main",
                branch = "feat/task-20270101-120000",
                worktreeDir = "/root/work/.worktrees/PocketEnv-feat-task-20270101-120000",
            )
        assertTrue("进入项目目录", script.startsWith("cd '/root/work/PocketEnv' || exit 1"))
        assertTrue("校验 Git 仓库", script.contains("git rev-parse --is-inside-work-tree"))
        assertTrue("校验基线分支", script.contains("git rev-parse --verify 'main'"))
        assertTrue("防止目录冲突", script.contains("[ -e '/root/work/.worktrees/PocketEnv-feat-task-20270101-120000' ]"))
        assertTrue("创建父目录", script.contains("mkdir -p '/root/work/.worktrees'"))
        assertTrue(
            "创建 worktree 并开新分支",
            script.contains(
                "git worktree add -b 'feat/task-20270101-120000' '/root/work/.worktrees/PocketEnv-feat-task-20270101-120000' 'main'",
            ),
        )
        assertFalse("不应硬编码 HOME", script.contains("\$HOME"))
    }

    @Test
    fun `分支脚本引用项目目录`() {
        assertTrue(DispatchWorktree.branchesScript("/root/work/demo").contains("cd '/root/work/demo'"))
        assertTrue(DispatchWorktree.branchesScript("/root/work/demo").contains("git branch"))
        assertTrue(DispatchWorktree.currentBranchScript("/root/work/demo").contains("git symbolic-ref --short HEAD"))
    }
}
