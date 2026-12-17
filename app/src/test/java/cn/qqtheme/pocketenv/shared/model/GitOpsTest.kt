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

/** GitOps 纯逻辑单测：porcelain -z 解析、提交/配置命令拼装。 */
class GitOpsTest {
    @Test
    fun `changedFiles 解析修改新增未跟踪`() {
        val porcelain = " M src/App.vue\u0000A  new.ts\u0000?? README.md\u0000"
        assertEquals(listOf("src/App.vue", "new.ts", "README.md"), GitOps.changedFiles(porcelain))
    }

    @Test
    fun `changedFiles 重命名取新路径并跳过旧路径`() {
        assertEquals(listOf("new name.ts"), GitOps.changedFiles("R  new name.ts\u0000old.ts\u0000"))
    }

    @Test
    fun `changedFiles 特殊路径保持原样`() {
        // -z 不做引号转义：含换行的路径原样返回，可直接回传给 git add
        assertEquals(listOf("line\nbreak.txt"), GitOps.changedFiles("?? line\nbreak.txt\u0000"))
    }

    @Test
    fun `changedFiles 空输入`() {
        assertTrue(GitOps.changedFiles("").isEmpty())
        assertTrue(GitOps.changedFiles(null).isEmpty())
    }

    @Test
    fun `提交脚本只添加并提交指定文件`() {
        val script = GitOps.commitScript("/root/work/web", listOf("a.txt", "b c.txt"), "fix: x")
        assertEquals(
            "cd '/root/work/web' && git add -- 'a.txt' 'b c.txt'" +
                " && git commit -m 'fix: x' -- 'a.txt' 'b c.txt'",
            script,
        )
        assertTrue(!script.contains("git add -A"))
        assertTrue(!script.contains("git add ."))
        // 末尾再限定路径：避免把索引里未勾选的已暂存变更一并提交
        assertTrue(script.contains("git commit -m 'fix: x' -- 'a.txt' 'b c.txt'"))
    }

    @Test
    fun `status 脚本使用 NUL 分隔并展开未跟踪文件`() {
        assertEquals("cd '/root/work/web' && git status --porcelain -z -uall", GitOps.statusScript("/root/work/web"))
    }

    @Test
    fun `log 脚本使用单行格式并容忍空仓库`() {
        assertEquals(
            "cd '/root/work/web' && git log -n 30" +
                " --pretty=format:'%s %ad %an' --date=short 2>/dev/null || true",
            GitOps.logScript("/root/work/web"),
        )
    }

    @Test
    fun `变动解析按 status 分为已暂存未暂存未跟踪`() {
        val porcelain =
            "A  new.ts\u0000 M src/App.vue\u0000MM both.kt\u0000" +
                "R  renamed.ts\u0000old.ts\u0000?? notes.md\u0000"
        val diff = GitOps.parseChanges(porcelain)
        assertEquals(listOf("new.ts", "both.kt", "renamed.ts"), diff.staged)
        assertEquals(listOf("src/App.vue", "both.kt"), diff.unstaged)
        assertEquals(listOf("notes.md"), diff.untracked)
    }

    @Test
    fun `变动解析容忍空输入`() {
        assertTrue(GitOps.parseChanges("").isEmpty)
        assertTrue(GitOps.parseChanges(null).isEmpty)
    }

    @Test
    fun `变动文件数按去重统计`() {
        val changes = GitOps.parseChanges("MM both.kt\u0000 M other.kt\u0000?? notes.md\u0000")
        assertEquals(listOf("both.kt"), changes.staged)
        assertEquals(listOf("both.kt", "other.kt"), changes.unstaged)
        assertEquals(3, changes.fileCount)
    }

    @Test
    fun `变更清单与变动分组共用同一份解析`() {
        val porcelain = "A  new.ts\u0000 M src/App.vue\u0000R  renamed.ts\u0000old.ts\u0000?? notes.md\u0000"
        assertEquals(
            listOf("new.ts", "src/App.vue", "renamed.ts", "notes.md"),
            GitOps.changedFiles(porcelain),
        )
    }

    @Test
    fun `超大差异按上限截断并附提示`() {
        val big = "x".repeat(GitOps.DIFF_DISPLAY_LIMIT + 10)
        val clipped = GitOps.clipDiff(big, "TRUNCATED")
        assertEquals(GitOps.DIFF_DISPLAY_LIMIT + "\n\nTRUNCATED".length, clipped.length)
        assertTrue(clipped.endsWith("TRUNCATED"))
        assertEquals("short", GitOps.clipDiff("short", "TRUNCATED"))
    }

    @Test
    fun `未配置远端时查询为空，配置后先添加 origin 再首次推送`() {
        assertEquals(
            "cd '/root/work/web' && git remote get-url origin 2>/dev/null || true",
            GitOps.remoteUrlScript("/root/work/web"),
        )
        assertEquals(
            "cd '/root/work/web' && git remote add origin 'git@github.com:me/repo.git' && git push -u origin HEAD",
            GitOps.remoteAddPushScript("/root/work/web", "git@github.com:me/repo.git"),
        )
    }

    @Test
    fun `文件差异按分组选择 diff 基准`() {
        assertEquals(
            "cd '/root/work/web' && git diff --cached -- 'a b.txt'",
            GitOps.fileDiffScript("/root/work/web", "a b.txt", GitChangeKind.STAGED),
        )
        assertEquals(
            "cd '/root/work/web' && git diff -- 'a b.txt'",
            GitOps.fileDiffScript("/root/work/web", "a b.txt", GitChangeKind.UNSTAGED),
        )
        assertEquals(
            "cd '/root/work/web' && git diff --no-index -- /dev/null 'a b.txt' || true",
            GitOps.fileDiffScript("/root/work/web", "a b.txt", GitChangeKind.UNTRACKED),
        )
    }

    @Test
    fun `配置写入跳过空值`() {
        assertEquals("git config --global user.name 'Ada'", GitOps.configWriteScript("Ada", "", ""))
        assertEquals(
            "git config --global user.name 'Ada' && git config --global user.email 'a@b.c'",
            GitOps.configWriteScript("Ada", "a@b.c", ""),
        )
        assertEquals(
            "git config --global user.name 'Ada' && git config --global user.email 'a@b.c'" +
                " && git config --global init.defaultBranch 'main'",
            GitOps.configWriteScript("Ada", "a@b.c", "main"),
        )
    }

    @Test
    fun `配置读取使用带前缀的行`() {
        assertEquals(
            "echo \"name=\$(git config --global user.name)\"; " +
                "echo \"email=\$(git config --global user.email)\"; " +
                "echo \"branch=\$(git config --global init.defaultBranch)\"",
            GitOps.configReadScript(),
        )
    }

    @Test
    fun `配置值按名称前缀提取`() {
        val output = "name=Ada\nemail=a@b.c\nbranch=main\n"
        assertEquals("Ada", GitOps.configValue(output, "name"))
        assertEquals("a@b.c", GitOps.configValue(output, "email"))
        assertEquals("main", GitOps.configValue(output, "branch"))
        assertEquals("", GitOps.configValue(output, "missing"))
        assertEquals("", GitOps.configValue(null, "name"))
    }
}
