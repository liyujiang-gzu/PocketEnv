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

/** 真实 git 临时仓库回归：重命名条目的取消暂存/放弃必须同时处理新旧路径。 */
class GitOpsRenameGitTest {
    @get:Rule val tmp = TemporaryFolder()

    @Before
    fun requireTools() {
        assumeTrue("需要本机 git 与 bash", commandAvailable("git") && commandAvailable("bash"))
    }

    @Test
    fun `取消暂存重命名同时清理新旧路径`() {
        val repo = renamedRepo("unstage-rename")
        val before = GitOps.parseChanges(runGit(repo, "status", "--porcelain", "-z", "-uall"))
        assertEquals(listOf(GitChangeFile("new.txt", 'R', "old.txt")), before.staged)

        runBash(repo, GitOps.unstageScript(repo.absolutePath, "new.txt", "old.txt"))

        val after = GitOps.parseChanges(runGit(repo, "status", "--porcelain", "-z", "-uall"))
        assertTrue("取消暂存后不应留在已暂存分组，实际：${after.staged}", after.staged.isEmpty())
        assertEquals(listOf(GitChangeFile("old.txt", 'D')), after.unstaged)
        assertEquals(listOf(GitChangeFile("new.txt", 'U')), after.untracked)
        assertFalse("旧路径不应残留已暂存删除", File(repo, "old.txt").exists())
        assertEquals("hello\n", File(repo, "new.txt").readText())
    }

    @Test
    fun `放弃已暂存重命名恢复旧文件并移除新文件`() {
        val repo = renamedRepo("discard-rename")

        runBash(repo, GitOps.discardScript(repo.absolutePath, "new.txt", GitChangeKind.STAGED, "old.txt"))

        val after = GitOps.parseChanges(runGit(repo, "status", "--porcelain", "-z", "-uall"))
        assertTrue("放弃后工作区应干净，实际：$after", after.isEmpty)
        assertEquals("hello\n", File(repo, "old.txt").readText())
        assertFalse("新路径应被移除", File(repo, "new.txt").exists())
    }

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
