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
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

/** 真实 git 临时仓库回归：重命名条目的取消暂存/放弃、批量取消暂存与失败退出码。 */
class GitOpsRenameGitTest {
    @get:Rule val tmp = TemporaryFolder()

    @Before
    fun requireTools() {
        assumeTrue("需要本机 git 与 bash", commandAvailable("git") && commandAvailable("bash"))
    }

    @Test
    fun `取消暂存重命名同时清理新旧路径`() {
        val repo = renamedRepo("unstage-rename")
        val before = GitOpsStatus.parseChanges(runGit(repo, "status", "--porcelain", "-z", "-uall"))
        assertEquals(listOf(GitChangeFile("new.txt", 'R', "old.txt")), before.staged)

        runBash(repo, GitOpsStatus.unstageScript(repo.absolutePath, "new.txt", "old.txt"))

        val after = GitOpsStatus.parseChanges(runGit(repo, "status", "--porcelain", "-z", "-uall"))
        assertTrue("取消暂存后不应留在已暂存分组，实际：${after.staged}", after.staged.isEmpty())
        assertEquals(listOf(GitChangeFile("old.txt", 'D')), after.unstaged)
        assertEquals(listOf(GitChangeFile("new.txt", '?')), after.untracked)
        assertFalse("旧路径不应残留已暂存删除", File(repo, "old.txt").exists())
        assertEquals("hello\n", File(repo, "new.txt").readText())
    }

    @Test
    fun `放弃已暂存重命名恢复旧文件并移除新文件`() {
        val repo = renamedRepo("discard-rename")

        runBash(repo, GitOpsStatus.discardScript(repo.absolutePath, "new.txt", GitChangeKind.STAGED, "old.txt"))

        val after = GitOpsStatus.parseChanges(runGit(repo, "status", "--porcelain", "-z", "-uall"))
        assertTrue("放弃后工作区应干净，实际：$after", after.isEmpty)
        assertEquals("hello\n", File(repo, "old.txt").readText())
        assertFalse("新路径应被移除", File(repo, "new.txt").exists())
    }

    @Test
    fun `批量取消暂存在空仓库与有提交仓库均清空暂存`() {
        val emptyRepo = tmp.newFolder("unstage-all-empty")
        runGit(emptyRepo, "init", "-q")
        File(emptyRepo, "a.txt").writeText("a\n")
        runGit(emptyRepo, "add", "a.txt")
        runBash(emptyRepo, GitOpsStatus.unstageAllScript(emptyRepo.absolutePath))
        assertTrue(GitOpsStatus.parseChanges(runGit(emptyRepo, "status", "--porcelain", "-z", "-uall")).staged.isEmpty())

        val repo = basicRepo("unstage-all-committed")
        File(repo, "a.txt").appendText("changed\n")
        runGit(repo, "add", "a.txt")
        runBash(repo, GitOpsStatus.unstageAllScript(repo.absolutePath))
        val after = GitOpsStatus.parseChanges(runGit(repo, "status", "--porcelain", "-z", "-uall"))
        assertTrue("批量取消暂存后不应留在已暂存分组，实际：${after.staged}", after.staged.isEmpty())
        assertEquals(listOf("a.txt"), after.unstaged.map { it.path })
    }

    @Test
    fun `批量取消暂存失败时返回非零退出码且保留暂存状态`() {
        val repo = basicRepo("unstage-all-failure")
        File(repo, "a.txt").appendText("changed\n")
        runGit(repo, "add", "a.txt")
        val lock = File(repo, ".git/index.lock")
        assertTrue("应能创建索引锁模拟并发 git", lock.createNewFile())

        val process =
            ProcessBuilder("bash", "-c", GitOpsStatus.unstageAllScript(repo.absolutePath))
                .directory(repo)
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        assertTrue("命令超时", process.waitFor(30, TimeUnit.SECONDS))
        assertTrue("索引锁定应返回非零退出码，实际 ${process.exitValue()}，输出：$output", process.exitValue() != 0)
        lock.delete()
        val after = GitOpsStatus.parseChanges(runGit(repo, "status", "--porcelain", "-z", "-uall"))
        assertEquals(listOf("a.txt"), after.staged.map { it.path })
    }

    @Test
    fun `重命名脚本移动已跟踪文件`() {
        val repo = basicRepo("rename-file")
        runBash(repo, GitOpsStatus.renameScript(repo.absolutePath, "a.txt", "dir/b.txt"))

        assertFalse(File(repo, "a.txt").exists())
        assertEquals("a\n", File(repo, "dir/b.txt").readText())
        val changes = GitOpsStatus.parseChanges(runGit(repo, "status", "--porcelain", "-z", "-uall", "--ignored"))
        assertEquals(listOf(GitChangeFile("dir/b.txt", 'R', "a.txt")), changes.staged)
    }

    @Test
    fun `删除脚本移除已跟踪文件并删除修改后的工作区版本`() {
        val repo = basicRepo("delete-file")
        File(repo, "a.txt").appendText("modified\n")

        runBash(repo, GitOpsStatus.deleteScript(repo.absolutePath, "a.txt"))

        assertFalse(File(repo, "a.txt").exists())
        val output = runGit(repo, "status", "--porcelain", "-z", "-uall", "--ignored")
        val changes = GitOpsStatus.parseChanges(output)
        assertEquals(listOf(GitChangeFile("a.txt", 'D')), changes.staged)
        assertTrue(changes.unstaged.isEmpty())

        val paths = GitOpsTree.listFiles(runGit(repo, "ls-files", "-z", "--cached", "--others"))
        val statuses = GitOpsStatus.parseFileStatuses(output)
        val tree = GitOpsTree.withFileStatuses(GitOpsTree.buildTree(paths), statuses)
        val deleted = tree.flatten().single { it.path == "a.txt" }
        assertEquals('D', deleted.status?.marker)
        assertTrue(deleted.status?.staged == true)
    }

    @Test
    fun `重命名到已存在路径时拒绝且不覆盖`() {
        val repo = basicRepo("rename-collision")
        File(repo, "notes.md").writeText("n\n")

        val process =
            ProcessBuilder("bash", "-c", GitOpsStatus.renameScript(repo.absolutePath, "notes.md", "a.txt"))
                .directory(repo)
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        assertTrue("命令超时", process.waitFor(30, TimeUnit.SECONDS))
        assertTrue("目标已存在时应拒绝覆盖，实际 ${process.exitValue()}，输出：$output", process.exitValue() != 0)
        assertEquals("a\n", File(repo, "a.txt").readText())
        assertEquals("n\n", File(repo, "notes.md").readText())
    }

    @Test
    fun `重命名未跟踪文件不依赖 git 索引`() {
        val repo = basicRepo("rename-untracked")
        File(repo, "notes.md").writeText("n\n")

        runBash(repo, GitOpsStatus.renameScript(repo.absolutePath, "notes.md", "docs/notes.md"))

        assertFalse(File(repo, "notes.md").exists())
        assertEquals("n\n", File(repo, "docs/notes.md").readText())
        val changes = GitOpsStatus.parseChanges(runGit(repo, "status", "--porcelain", "-z", "-uall"))
        assertEquals(listOf("docs/notes.md"), changes.untracked.map { it.path })
    }

    @Test
    fun `删除未跟踪文件不产生暂存改动`() {
        val repo = basicRepo("delete-untracked")
        File(repo, "notes.md").writeText("n\n")

        runBash(repo, GitOpsStatus.deleteScript(repo.absolutePath, "notes.md"))

        assertFalse(File(repo, "notes.md").exists())
        assertTrue(GitOpsStatus.parseChanges(runGit(repo, "status", "--porcelain", "-z", "-uall")).isEmpty)
    }

    @Test
    fun `重命名目录携带未跟踪文件并暂存已跟踪改名`() {
        val repo = basicRepo("rename-dir")
        File(repo, "dir").mkdirs()
        File(repo, "dir/tracked.txt").writeText("t\n")
        runGit(repo, "add", "dir/tracked.txt")
        runGit(repo, "commit", "-qm", "dir")
        File(repo, "dir/untracked.txt").writeText("u\n")

        runBash(repo, GitOpsStatus.renameScript(repo.absolutePath, "dir", "moved"))

        assertFalse(File(repo, "dir").exists())
        assertEquals("t\n", File(repo, "moved/tracked.txt").readText())
        assertEquals("u\n", File(repo, "moved/untracked.txt").readText())
        val changes = GitOpsStatus.parseChanges(runGit(repo, "status", "--porcelain", "-z", "-uall"))
        assertEquals(listOf(GitChangeFile("moved/tracked.txt", 'R', "dir/tracked.txt")), changes.staged)
        assertEquals(listOf("moved/untracked.txt"), changes.untracked.map { it.path })
    }

    @Test
    fun `删除目录连同未跟踪文件并暂存已跟踪删除`() {
        val repo = basicRepo("delete-dir")
        File(repo, "dir").mkdirs()
        File(repo, "dir/tracked.txt").writeText("t\n")
        runGit(repo, "add", "dir/tracked.txt")
        runGit(repo, "commit", "-qm", "dir")
        File(repo, "dir/untracked.txt").writeText("u\n")

        runBash(repo, GitOpsStatus.deleteScript(repo.absolutePath, "dir"))

        assertFalse(File(repo, "dir").exists())
        val changes = GitOpsStatus.parseChanges(runGit(repo, "status", "--porcelain", "-z", "-uall"))
        assertEquals(listOf(GitChangeFile("dir/tracked.txt", 'D')), changes.staged)
        assertTrue(changes.unstaged.isEmpty())
        assertTrue(changes.untracked.isEmpty())
    }

    @Test
    fun `取消索引后同名未跟踪文件不覆盖暂存删除状态`() {
        val repo = basicRepo("delete-cached")
        runGit(repo, "rm", "--cached", "a.txt")

        val statuses =
            GitOpsStatus.parseFileStatuses(
                runGit(repo, "status", "--porcelain", "-z", "-uall", "--ignored"),
            )
        val status = statuses.getValue("a.txt")
        assertEquals('D', status.marker)
        assertTrue(status.staged)
        assertTrue(status.untracked)
    }

    @Test
    fun `重命名不存在文件返回非零退出码`() {
        val repo = basicRepo("rename-failure")
        val process =
            ProcessBuilder("bash", "-c", GitOpsStatus.renameScript(repo.absolutePath, "missing.txt", "b.txt"))
                .directory(repo)
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        assertTrue("命令超时", process.waitFor(30, TimeUnit.SECONDS))
        assertTrue("重命名失败应返回非零退出码，实际 ${process.exitValue()}，输出：$output", process.exitValue() != 0)
    }

    private fun basicRepo(name: String): File {
        val repo = tmp.newFolder(name)
        runGit(repo, "init", "-q")
        runGit(repo, "config", "user.email", "test@example.com")
        runGit(repo, "config", "user.name", "test")
        File(repo, "a.txt").writeText("a\n")
        runGit(repo, "add", "a.txt")
        runGit(repo, "commit", "-qm", "init")
        return repo
    }

    private fun List<GitFileNode>.flatten(): List<GitFileNode> = flatMap { if (it.isDir) it.children.flatten() else listOf(it) }

    private fun renamedRepo(name: String): File {
        val repo = tmp.newFolder(name)
        runGit(repo, "init", "-q")
        runGit(repo, "config", "user.email", "test@example.com")
        runGit(repo, "config", "user.name", "test")
        File(repo, "old.txt").writeText("hello\n")
        runGit(repo, "add", "old.txt")
        runGit(repo, "commit", "-qm", "init")
        runGit(repo, "mv", "old.txt", "new.txt")
        return repo
    }

    private fun runGit(
        repo: File,
        vararg args: String,
    ): String = runIn(repo, listOf("git") + args)

    private fun runBash(
        repo: File,
        script: String,
    ): String = runIn(repo, listOf("bash", "-c", script))

    private fun runIn(
        repo: File,
        command: List<String>,
    ): String {
        val process = ProcessBuilder(command).directory(repo).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        assertTrue("命令超时：$command", process.waitFor(30, TimeUnit.SECONDS))
        assertEquals("命令失败：$command\n$output", 0, process.exitValue())
        return output
    }

    private fun commandAvailable(command: String): Boolean =
        try {
            val process = ProcessBuilder(command, "--version").redirectErrorStream(true).start()
            process.inputStream.bufferedReader().use { it.readText() }
            val finished = process.waitFor(10, TimeUnit.SECONDS)
            if (!finished) process.destroyForcibly()
            finished && process.exitValue() == 0
        } catch (_: Exception) {
            false
        }
}
