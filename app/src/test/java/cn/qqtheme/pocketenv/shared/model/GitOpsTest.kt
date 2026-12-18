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
    fun `暂存与提交脚本只操作指定内容`() {
        assertEquals(
            "cd '/root/work/web' && git add -- 'a b.txt'",
            GitOps.stageScript("/root/work/web", "a b.txt"),
        )
        val commit = GitOps.commitStagedScript("/root/work/web", "fix: x")
        assertEquals("cd '/root/work/web' && git commit -m 'fix: x'", commit)
        assertTrue(!commit.contains("git add"))
    }

    @Test
    fun `批量暂存全部与取消暂存全部脚本`() {
        assertEquals(
            "cd '/root/work/web' && git add -A -- .",
            GitOps.stageAllScript("/root/work/web"),
        )
        assertEquals(
            "cd '/root/work/web' && if git rev-parse --verify -q HEAD >/dev/null 2>&1;" +
                " then git restore --staged -- .; else git rm --cached -q -r -- .; fi",
            GitOps.unstageAllScript("/root/work/web"),
        )
    }

    @Test
    fun `取消暂存空仓库回退 git rm cached`() {
        assertEquals(
            "cd '/root/work/web' && (git restore --staged -- 'a b.txt' 2>/dev/null" +
                " || git rm --cached -q -- 'a b.txt')",
            GitOps.unstageScript("/root/work/web", "a b.txt"),
        )
        assertEquals(
            "cd '/root/work/web' && (git restore --staged -- 'a b.txt' 'old.txt' 2>/dev/null" +
                " || git rm --cached -q -- 'a b.txt' 'old.txt')",
            GitOps.unstageScript("/root/work/web", "a b.txt", "old.txt"),
        )
    }

    @Test
    fun `放弃更改按分组删除未跟踪或恢复工作区与索引`() {
        assertEquals(
            "cd '/root/work/web' && rm -f -- 'a b.txt'",
            GitOps.discardScript("/root/work/web", "a b.txt", GitChangeKind.UNTRACKED),
        )
        assertEquals(
            "cd '/root/work/web' && git restore -- 'a b.txt'",
            GitOps.discardScript("/root/work/web", "a b.txt", GitChangeKind.UNSTAGED),
        )
        assertEquals(
            "cd '/root/work/web' && git restore --staged --worktree -- 'a b.txt'",
            GitOps.discardScript("/root/work/web", "a b.txt", GitChangeKind.STAGED),
        )
        assertEquals(
            "cd '/root/work/web' && git restore -- 'a b.txt' 'old.txt'",
            GitOps.discardScript("/root/work/web", "a b.txt", GitChangeKind.UNSTAGED, "old.txt"),
        )
        assertEquals(
            "cd '/root/work/web' && git restore --staged --worktree -- 'a b.txt' 'old.txt'",
            GitOps.discardScript("/root/work/web", "a b.txt", GitChangeKind.STAGED, "old.txt"),
        )
    }

    @Test
    fun `status 脚本使用 NUL 分隔并展开未跟踪与忽略文件`() {
        assertEquals(
            "cd '/root/work/web' && git status --porcelain -z -uall --ignored",
            GitOps.statusScript("/root/work/web"),
        )
    }

    @Test
    fun `忽略项不计入暂存或未暂存变动`() {
        val changes = GitOps.parseChanges("!! ignored.log\u0000?? new.txt\u0000 M a.txt\u0000")
        assertTrue(changes.staged.isEmpty())
        assertEquals(listOf(GitChangeFile("a.txt", 'M')), changes.unstaged)
        assertEquals(listOf(GitChangeFile("new.txt", 'U')), changes.untracked)
    }

    @Test
    fun `重命名与删除脚本使用 git mv 与 git rm`() {
        assertEquals(
            "cd '/root/work/web' && mkdir -p -- \"$(dirname -- 'dir/new name.txt')\" && git mv -- 'old name.txt' 'dir/new name.txt'",
            GitOps.renameScript("/root/work/web", "old name.txt", "dir/new name.txt"),
        )
        assertEquals(
            "cd '/root/work/web' && git rm -f -- 'dir/old name.txt'",
            GitOps.deleteScript("/root/work/web", "dir/old name.txt"),
        )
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
    fun `变动解析按 status 分为已暂存未暂存未跟踪并带状态字母`() {
        val porcelain =
            "A  new.ts\u0000 M src/App.vue\u0000MM both.kt\u0000" +
                "R  renamed.ts\u0000old.ts\u0000?? notes.md\u0000D  gone.ts\u0000"
        val diff = GitOps.parseChanges(porcelain)
        assertEquals(
            listOf(
                GitChangeFile("new.ts", 'A'),
                GitChangeFile("both.kt", 'M'),
                GitChangeFile("renamed.ts", 'R', "old.ts"),
                GitChangeFile("gone.ts", 'D'),
            ),
            diff.staged,
        )
        assertEquals(
            listOf(GitChangeFile("src/App.vue", 'M'), GitChangeFile("both.kt", 'M')),
            diff.unstaged,
        )
        assertEquals(listOf(GitChangeFile("notes.md", 'U')), diff.untracked)
        assertEquals(6, diff.fileCount)
    }

    @Test
    fun `重命名复制条目在暂存或未暂存分组均保留旧路径`() {
        val diff =
            GitOps.parseChanges(
                "C  copy.ts\u0000origin.ts\u0000 R moved.ts\u0000before.ts\u0000",
            )
        assertEquals(listOf(GitChangeFile("copy.ts", 'C', "origin.ts")), diff.staged)
        assertEquals(listOf(GitChangeFile("moved.ts", 'R', "before.ts")), diff.unstaged)
        assertTrue(diff.untracked.isEmpty())
    }

    @Test
    fun `变动解析容忍空输入`() {
        assertTrue(GitOps.parseChanges("").isEmpty)
        assertTrue(GitOps.parseChanges(null).isEmpty)
    }

    @Test
    fun `变动文件数按去重统计`() {
        val changes = GitOps.parseChanges("MM both.kt\u0000 M other.kt\u0000?? notes.md\u0000")
        assertEquals(listOf(GitChangeFile("both.kt", 'M')), changes.staged)
        assertEquals(listOf(GitChangeFile("both.kt", 'M'), GitChangeFile("other.kt", 'M')), changes.unstaged)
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
