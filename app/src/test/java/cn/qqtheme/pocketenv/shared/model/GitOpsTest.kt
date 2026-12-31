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

/** GitOps 纯逻辑单测：porcelain -z 解析、提交/配置命令拼装。 */
class GitOpsTest {
    @Test
    fun `changedFiles 解析修改新增未跟踪`() {
        val porcelain = " M src/App.vue\u0000A  new.ts\u0000?? README.md\u0000"
        assertEquals(listOf("src/App.vue", "new.ts", "README.md"), GitOpsStatus.changedFiles(porcelain))
    }

    @Test
    fun `changedFiles 重命名取新路径并跳过旧路径`() {
        assertEquals(listOf("new name.ts"), GitOpsStatus.changedFiles("R  new name.ts\u0000old.ts\u0000"))
    }

    @Test
    fun `changedFiles 特殊路径保持原样`() {
        // -z 不做引号转义：含换行的路径原样返回，可直接回传给 git add
        assertEquals(listOf("line\nbreak.txt"), GitOpsStatus.changedFiles("?? line\nbreak.txt\u0000"))
    }

    @Test
    fun `parseDirectories 去空行并排序`() {
        assertEquals(listOf("alpha", "beta"), GitOpsTree.parseDirectories(" beta \n\nalpha\n  \n"))
    }

    @Test
    fun `parseDirectories 空输入`() {
        assertTrue(GitOpsTree.parseDirectories("").isEmpty())
    }

    @Test
    fun `changedFiles 空输入`() {
        assertTrue(GitOpsStatus.changedFiles("").isEmpty())
        assertTrue(GitOpsStatus.changedFiles(null).isEmpty())
    }

    @Test
    fun `暂存脚本只操作指定内容`() {
        assertEquals(
            "cd '/root/work/web' && git add -- 'a b.txt'",
            GitOpsStatus.stageScript("/root/work/web", "a b.txt"),
        )
    }

    @Test
    fun `勾选提交脚本全选已暂存时只提交不增删暂存`() {
        val changes = GitChanges(staged = listOf(GitChangeFile("a.kt", 'M'), GitChangeFile("b.kt", 'A')))
        assertEquals(
            "cd '/root/work/web' && git commit -m 'fix: x'",
            GitOpsStatus.commitSelectionScript("/root/work/web", "fix: x", changes, setOf("a.kt", "b.kt")),
        )
    }

    @Test
    fun `勾选提交脚本自动暂存勾选的未暂存与未跟踪`() {
        val changes =
            GitChanges(
                unstaged = listOf(GitChangeFile("m.txt", 'M')),
                untracked = listOf(GitChangeFile("u.txt", '?')),
            )
        assertEquals(
            "cd '/root/work/web' && git add -- 'm.txt' 'u.txt' && git commit -m 'fix: x'",
            GitOpsStatus.commitSelectionScript("/root/work/web", "fix: x", changes, setOf("m.txt", "u.txt")),
        )
    }

    @Test
    fun `勾选提交脚本取消未勾选的已暂存`() {
        val changes = GitChanges(staged = listOf(GitChangeFile("keep.kt", 'A'), GitChangeFile("drop.kt", 'M')))
        assertEquals(
            "cd '/root/work/web'" +
                " && (git restore --staged -- 'drop.kt' 2>/dev/null || git rm --cached -q -- 'drop.kt')" +
                " && git commit -m 'fix: x'",
            GitOpsStatus.commitSelectionScript("/root/work/web", "fix: x", changes, setOf("keep.kt")),
        )
    }

    @Test
    fun `勾选提交脚本重命名取消暂存同时带旧路径`() {
        val changes = GitChanges(staged = listOf(GitChangeFile("new.ts", 'R', "old.ts")))
        assertEquals(
            "cd '/root/work/web'" +
                " && (git restore --staged -- 'new.ts' 'old.ts' 2>/dev/null || git rm --cached -q -- 'new.ts' 'old.ts')" +
                " && git commit -m 'fix: x'",
            GitOpsStatus.commitSelectionScript("/root/work/web", "fix: x", changes, setOf()),
        )
    }

    @Test
    fun `commitOptions 按路径去重且已暂存在前`() {
        val changes =
            GitChanges(
                staged = listOf(GitChangeFile("a.kt", 'M')),
                unstaged = listOf(GitChangeFile("a.kt", 'M'), GitChangeFile("b.kt", 'M')),
                untracked = listOf(GitChangeFile("c.kt", '?')),
            )
        assertEquals(listOf("a.kt", "b.kt", "c.kt"), GitOpsStatus.commitOptions(changes).map { it.path })
    }

    @Test
    fun `批量暂存全部与取消暂存全部脚本`() {
        assertEquals(
            "cd '/root/work/web' && git add -A -- .",
            GitOpsStatus.stageAllScript("/root/work/web"),
        )
        assertEquals(
            "cd '/root/work/web' && if git rev-parse --verify -q HEAD >/dev/null 2>&1;" +
                " then git restore --staged -- .; else git rm --cached -q -r -- .; fi",
            GitOpsStatus.unstageAllScript("/root/work/web"),
        )
    }

    @Test
    fun `取消暂存空仓库回退 git rm cached`() {
        assertEquals(
            "cd '/root/work/web' && (git restore --staged -- 'a b.txt' 2>/dev/null" +
                " || git rm --cached -q -- 'a b.txt')",
            GitOpsStatus.unstageScript("/root/work/web", "a b.txt"),
        )
        assertEquals(
            "cd '/root/work/web' && (git restore --staged -- 'a b.txt' 'old.txt' 2>/dev/null" +
                " || git rm --cached -q -- 'a b.txt' 'old.txt')",
            GitOpsStatus.unstageScript("/root/work/web", "a b.txt", "old.txt"),
        )
    }

    @Test
    fun `回退按分组删除未跟踪或恢复工作区与索引`() {
        assertEquals(
            "cd '/root/work/web' && rm -f -- 'a b.txt'",
            GitOpsStatus.discardScript("/root/work/web", "a b.txt", GitChangeKind.UNTRACKED),
        )
        assertEquals(
            "cd '/root/work/web' && git restore -- 'a b.txt'",
            GitOpsStatus.discardScript("/root/work/web", "a b.txt", GitChangeKind.UNSTAGED),
        )
        assertEquals(
            "cd '/root/work/web' && git restore --staged --worktree -- 'a b.txt'",
            GitOpsStatus.discardScript("/root/work/web", "a b.txt", GitChangeKind.STAGED),
        )
        assertEquals(
            "cd '/root/work/web' && git restore -- 'a b.txt' 'old.txt'",
            GitOpsStatus.discardScript("/root/work/web", "a b.txt", GitChangeKind.UNSTAGED, "old.txt"),
        )
        assertEquals(
            "cd '/root/work/web' && git restore --staged --worktree -- 'a b.txt' 'old.txt'",
            GitOpsStatus.discardScript("/root/work/web", "a b.txt", GitChangeKind.STAGED, "old.txt"),
        )
    }

    @Test
    fun `批量回退脚本按分组拼装恢复与删除命令`() {
        val changes =
            GitChanges(
                staged = listOf(GitChangeFile("s.kt", 'M'), GitChangeFile("r.kt", 'R', originPath = "r-old.kt")),
                unstaged = listOf(GitChangeFile("u.kt", 'M')),
                untracked = listOf(GitChangeFile("n.kt", '?')),
            )
        val script =
            GitOpsStatus.discardSelectionScript("/work", changes, setOf("s.kt", "r.kt", "u.kt", "n.kt"))

        assertTrue(script.startsWith("cd '/work' && "))
        assertTrue("未跟踪走 rm", script.contains("rm -f -- 'n.kt'"))
        assertTrue("未暂存走 restore", script.contains("git restore -- 'u.kt'"))
        assertTrue("已暂存走双参 restore", script.contains("git restore --staged --worktree -- 's.kt'"))
        assertTrue("重命名带新旧双路径", script.contains("'r.kt' 'r-old.kt'"))
        assertTrue(
            "分组顺序应为 删除未跟踪 → 恢复未暂存 → 恢复已暂存",
            script.indexOf("rm -f --") < script.indexOf("git restore -- 'u.kt'") &&
                script.indexOf("git restore -- 'u.kt'") < script.indexOf("git restore --staged"),
        )
    }

    @Test
    fun `批量回退脚本无HEAD时回退已暂存改用rm`() {
        val changes = GitChanges(staged = listOf(GitChangeFile("a.txt", 'A')))
        val script = GitOpsStatus.discardSelectionScript("/work", changes, setOf("a.txt"))

        assertTrue("应探测 HEAD", script.contains("git rev-parse --verify -q HEAD"))
        assertTrue("无 HEAD 分支用 rm -f", script.contains("git rm -f -- 'a.txt'"))
        assertTrue("有 HEAD 分支用 restore", script.contains("git restore --staged --worktree -- 'a.txt'"))
    }

    @Test
    fun `批量回退脚本勾选为空返回空串且未勾选不进命令`() {
        val changes =
            GitChanges(
                staged = listOf(GitChangeFile("s.kt", 'M')),
                untracked = listOf(GitChangeFile("n.kt", '?')),
            )
        assertEquals("", GitOpsStatus.discardSelectionScript("/work", changes, emptySet()))
        val script = GitOpsStatus.discardSelectionScript("/work", changes, setOf("n.kt"))
        assertFalse(script.contains("s.kt"))
    }

    @Test
    fun `status 脚本使用 NUL 分隔并展开未跟踪与忽略文件`() {
        assertEquals(
            "cd '/root/work/web' && git status --porcelain -z -uall --ignored",
            GitOpsStatus.statusScript("/root/work/web"),
        )
    }

    @Test
    fun `忽略项不计入暂存或未暂存变动`() {
        val changes = GitOpsStatus.parseChanges("!! ignored.log\u0000?? new.txt\u0000 M a.txt\u0000")
        assertTrue(changes.staged.isEmpty())
        assertEquals(listOf(GitChangeFile("a.txt", 'M')), changes.unstaged)
        assertEquals(listOf(GitChangeFile("new.txt", '?')), changes.untracked)
    }

    @Test
    fun `重命名与删除脚本兼容已跟踪与未跟踪条目`() {
        assertEquals(
            "cd '/root/work/web'" +
                " && { [ ! -e 'dir/new name.txt' ] && [ ! -L 'dir/new name.txt' ]" +
                " || { echo '目标路径已存在' >&2; exit 1; }; }" +
                " && mkdir -p -- \"$(dirname -- 'dir/new name.txt')\"" +
                " && if [ -n \"$(git ls-files -- 'old name.txt')\" ];" +
                " then git mv -- 'old name.txt' 'dir/new name.txt';" +
                " else mv -- 'old name.txt' 'dir/new name.txt'; fi",
            GitOpsStatus.renameScript("/root/work/web", "old name.txt", "dir/new name.txt"),
        )
        assertEquals(
            "cd '/root/work/web' && rm -rf -- 'dir/old name.txt'" +
                " && git rm -r -f --cached --ignore-unmatch -- 'dir/old name.txt'",
            GitOpsStatus.deleteScript("/root/work/web", "dir/old name.txt"),
        )
    }

    @Test
    fun `log 脚本带分支图并容忍空仓库`() {
        assertEquals(
            "cd '/root/work/web' && git log -n 100 --graph" +
                " --pretty=format:'%x1e%h%x1f%at%x1f%an%x1f%s%x1f%d' 2>/dev/null || true",
            GitOpsDiff.logScript("/root/work/web"),
        )
    }

    @Test
    fun `未推送探测脚本只取顶行并排除远程分支`() {
        assertEquals(
            "cd '/root/work/web' && git log -n 1 --format=%h HEAD --not --remotes --min-parents=1 2>/dev/null || true",
            GitOpsDiff.unpushedHeadScript("/root/work/web"),
        )
    }

    @Test
    fun `撤销未推送提交脚本为 mixed reset 到父提交`() {
        assertEquals(
            "cd '/root/work/web' && git reset --mixed 'abc1234'^",
            GitOpsStatus.undoCommitScript("/root/work/web", "abc1234"),
        )
    }

    @Test
    fun `历史解析按分隔符还原字段并跳过坏行`() {
        val output = "* \u001eabc1234\u001f1766100030\u001falice\u001f修复 登录\u001f\n坏行\n"
        assertEquals(
            listOf(GitCommit("abc1234", 1766100030L, "alice", "修复 登录", "* ")),
            GitOpsDiff.parseLog(output),
        )
        assertTrue(GitOpsDiff.parseLog("").isEmpty())
    }

    @Test
    fun `提交补丁脚本按 hash 展示完整补丁`() {
        assertEquals(
            "cd '/root/work/web' && git show --no-color --first-parent 'abc1234'",
            GitOpsDiff.commitDiffScript("/root/work/web", "abc1234"),
        )
    }

    @Test
    fun `历史解析保留空说明提交`() {
        val output = "* \u001eabc1234\u001f1766100030\u001falice\u001f\u001f\n"
        assertEquals(
            listOf(GitCommit("abc1234", 1766100030L, "alice", "", "* ")),
            GitOpsDiff.parseLog(output),
        )
    }

    @Test
    fun `历史解析分支装饰为refs列表且空装饰为空列表`() {
        val output =
            "* \u001eabc1234\u001f1766100030\u001falice\u001f修复 登录\u001f (HEAD -> main, tag: v1.0)\n" +
                "| * \u001edef5678\u001f1766100000\u001fbob\u001f特性\u001f (origin/feat)\n"
        val commits = GitOpsDiff.parseLog(output)
        assertEquals(listOf("HEAD -> main", "tag: v1.0"), commits[0].refs)
        assertEquals(listOf("origin/feat"), commits[1].refs)
    }

    @Test
    fun `历史解析保留图线独占行`() {
        // 合并点：提交行 -> "|\" 图线独占行 -> 另一分支提交行
        val output =
            "* \u001eabc1234\u001f1766100030\u001falice\u001f合并\u001f\n|\\\n| * \u001edef5678\u001f1766100000\u001fbob\u001f特性\u001f\n"
        val commits = GitOpsDiff.parseLog(output)
        assertEquals(3, commits.size)
        assertTrue("图线独占行应保留为占位", commits[1].shortHash.isEmpty())
        assertEquals("|\\", commits[1].graph)
        assertEquals("def5678", commits[2].shortHash)
    }

    @Test
    fun `提交补丁正文空时给提示且超长截断`() {
        assertEquals("无差异", GitOpsDiff.commitDiffBody("  \n", "无差异", "已截断"))
        assertEquals("diff", GitOpsDiff.commitDiffBody("diff", "无差异", "已截断"))
        val long = "x".repeat(GitOpsDiff.DIFF_DISPLAY_LIMIT + 10)
        assertTrue("超长补丁应截断", GitOpsDiff.commitDiffBody(long, "无差异", "已截断").endsWith("已截断"))
    }

    @Test
    fun `变动解析按 status 分为已暂存未暂存未跟踪并带状态字母`() {
        val porcelain =
            "A  new.ts\u0000 M src/App.vue\u0000MM both.kt\u0000" +
                "R  renamed.ts\u0000old.ts\u0000?? notes.md\u0000D  gone.ts\u0000"
        val diff = GitOpsStatus.parseChanges(porcelain)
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
        assertEquals(listOf(GitChangeFile("notes.md", '?')), diff.untracked)
        assertEquals(6, diff.fileCount)
    }

    @Test
    fun `重命名复制条目在暂存或未暂存分组均保留旧路径`() {
        val diff =
            GitOpsStatus.parseChanges(
                "C  copy.ts\u0000origin.ts\u0000 R moved.ts\u0000before.ts\u0000",
            )
        assertEquals(listOf(GitChangeFile("copy.ts", 'C', "origin.ts")), diff.staged)
        assertEquals(listOf(GitChangeFile("moved.ts", 'R', "before.ts")), diff.unstaged)
        assertTrue(diff.untracked.isEmpty())
    }

    @Test
    fun `变动解析容忍空输入`() {
        assertTrue(GitOpsStatus.parseChanges("").isEmpty)
        assertTrue(GitOpsStatus.parseChanges(null).isEmpty)
    }

    @Test
    fun `变动文件数按去重统计`() {
        val changes = GitOpsStatus.parseChanges("MM both.kt\u0000 M other.kt\u0000?? notes.md\u0000")
        assertEquals(listOf(GitChangeFile("both.kt", 'M')), changes.staged)
        assertEquals(listOf(GitChangeFile("both.kt", 'M'), GitChangeFile("other.kt", 'M')), changes.unstaged)
        assertEquals(3, changes.fileCount)
    }

    @Test
    fun `变更清单与变动分组共用同一份解析`() {
        val porcelain = "A  new.ts\u0000 M src/App.vue\u0000R  renamed.ts\u0000old.ts\u0000?? notes.md\u0000"
        assertEquals(
            listOf("new.ts", "src/App.vue", "renamed.ts", "notes.md"),
            GitOpsStatus.changedFiles(porcelain),
        )
    }

    @Test
    fun `超大差异按上限截断并附提示`() {
        val big = "x".repeat(GitOpsDiff.DIFF_DISPLAY_LIMIT + 10)
        val clipped = GitOpsDiff.clipDiff(big, "TRUNCATED")
        assertEquals(GitOpsDiff.DIFF_DISPLAY_LIMIT + "\n\nTRUNCATED".length, clipped.length)
        assertTrue(clipped.endsWith("TRUNCATED"))
        assertEquals("short", GitOpsDiff.clipDiff("short", "TRUNCATED"))
    }

    @Test
    fun `未配置远端时查询为空，配置后先添加 origin 再首次推送`() {
        assertEquals(
            "cd '/root/work/web' && git remote get-url origin 2>/dev/null || true",
            GitOpsStatus.remoteUrlScript("/root/work/web"),
        )
        assertEquals(
            "cd '/root/work/web' && git remote add origin 'git@github.com:me/repo.git' && git push --progress -u origin HEAD",
            GitOpsStatus.remoteAddPushScript("/root/work/web", "git@github.com:me/repo.git"),
        )
    }

    @Test
    fun `文件差异按分组选择 diff 基准`() {
        assertEquals(
            "cd '/root/work/web' && git diff --cached -- 'a b.txt'",
            GitOpsDiff.fileDiffScript("/root/work/web", "a b.txt", GitChangeKind.STAGED),
        )
        assertEquals(
            "cd '/root/work/web' && git diff -- 'a b.txt'",
            GitOpsDiff.fileDiffScript("/root/work/web", "a b.txt", GitChangeKind.UNSTAGED),
        )
        assertEquals(
            "cd '/root/work/web' && git diff --no-index -- /dev/null 'a b.txt' || true",
            GitOpsDiff.fileDiffScript("/root/work/web", "a b.txt", GitChangeKind.UNTRACKED),
        )
    }

    @Test
    fun `配置写入跳过空值`() {
        assertEquals("git config --global user.name 'Ada'", GitOpsCredentials.configWriteScript("Ada", "", ""))
        assertEquals(
            "git config --global user.name 'Ada' && git config --global user.email 'a@b.c'",
            GitOpsCredentials.configWriteScript("Ada", "a@b.c", ""),
        )
        assertEquals(
            "git config --global user.name 'Ada' && git config --global user.email 'a@b.c'" +
                " && git config --global init.defaultBranch 'main'",
            GitOpsCredentials.configWriteScript("Ada", "a@b.c", "main"),
        )
    }

    @Test
    fun `配置读取使用带前缀的行`() {
        assertEquals(
            "echo \"name=\$(git config --global user.name)\"; " +
                "echo \"email=\$(git config --global user.email)\"; " +
                "echo \"branch=\$(git config --global init.defaultBranch)\"",
            GitOpsCredentials.configReadScript(),
        )
    }

    @Test
    fun `配置值按名称前缀提取`() {
        val output = "name=Ada\nemail=a@b.c\nbranch=main\n"
        assertEquals("Ada", GitOpsCredentials.configValue(output, "name"))
        assertEquals("a@b.c", GitOpsCredentials.configValue(output, "email"))
        assertEquals("main", GitOpsCredentials.configValue(output, "branch"))
        assertEquals("", GitOpsCredentials.configValue(output, "missing"))
        assertEquals("", GitOpsCredentials.configValue(null, "name"))
    }

    @Test
    fun `凭据行解析并还原百分号编码`() {
        val output =
            "https://alice:tok%40en@gitee.com\n" +
                "https://%E5%BC%A0%E4%B8%89:p%20w@github.com:8443\n"
        val credentials = GitOpsCredentials.parseCredentials(output)
        assertEquals(2, credentials.size)
        assertEquals(GitCredential("https", "gitee.com", "alice", "tok@en"), credentials[0])
        assertEquals(GitCredential("https", "github.com:8443", "张三", "p w"), credentials[1])
    }

    @Test
    fun `凭据坏行与空行跳过`() {
        val output =
            "\n" +
                "gitee.com/alice\n" +
                "https://gitee.com\n" +
                "https://:tok@gitee.com\n" +
                "https://alice:tok@\n" +
                "  https://ok:tok@example.com  \n"
        assertEquals(listOf(GitCredential("https", "example.com", "ok", "tok")), GitOpsCredentials.parseCredentials(output))
        assertTrue(GitOpsCredentials.parseCredentials(null).isEmpty())
    }

    @Test
    fun `凭据表单校验主机用户名与令牌`() {
        assertEquals(GitCredentialError.BLANK_HOST, GitOpsCredentials.credentialError("", "alice", "tok", false))
        assertEquals(GitCredentialError.INVALID_HOST, GitOpsCredentials.credentialError("https://gitee.com", "alice", "tok", false))
        assertEquals(GitCredentialError.INVALID_HOST, GitOpsCredentials.credentialError("gitee.com/a", "alice", "tok", false))
        assertEquals(GitCredentialError.BLANK_USER, GitOpsCredentials.credentialError("gitee.com", "", "tok", false))
        assertEquals(GitCredentialError.BLANK_TOKEN, GitOpsCredentials.credentialError("gitee.com", "alice", "", false))
        assertNull("编辑时令牌留空沿用原值", GitOpsCredentials.credentialError("gitee.com", "alice", "", true))
        assertNull(GitOpsCredentials.credentialError("gitee.com:8443", "alice", "tok", false))
    }

    @Test
    fun `凭据写入先配置 helper 再 approve`() {
        val credential = GitCredential("https", "gitee.com", "alice", "tok")
        assertEquals(
            "git config --global credential.helper store" +
                " && printf %s 'protocol=https\nhost=gitee.com\nusername=alice\npassword=tok\n\n'" +
                " | git credential approve" +
                " && chmod 600 ~/.git-credentials",
            GitOpsCredentials.credentialApproveScript(credential),
        )
    }

    @Test
    fun `编辑改主机或用户名时先删除旧记录`() {
        val old = GitCredential("https", "gitee.com", "alice", "old")
        val changed = GitCredential("https", "github.com", "alice", "new")
        val script = GitOpsCredentials.credentialApproveScript(changed, old)
        assertTrue("应先 reject 旧记录", script.indexOf("git credential reject") < script.indexOf("git credential approve"))
        assertTrue("旧主机应出现在删除载荷", script.contains("host=gitee.com"))

        val sameKey = GitCredential("https", "gitee.com", "alice", "new")
        assertTrue(
            "同主机同用户名无需删除",
            !GitOpsCredentials.credentialApproveScript(sameKey, old).contains("git credential reject"),
        )
    }

    @Test
    fun `凭据删除走 reject 且不携带令牌`() {
        val script = GitOpsCredentials.credentialRejectScript(GitCredential("https", "gitee.com", "alice", "secret"))
        assertEquals(
            "git config --global credential.helper store" +
                " && printf %s 'protocol=https\nhost=gitee.com\nusername=alice\n\n'" +
                " | git credential reject",
            script,
        )
        assertTrue("删除载荷不应包含令牌", !script.contains("secret"))
    }
}
