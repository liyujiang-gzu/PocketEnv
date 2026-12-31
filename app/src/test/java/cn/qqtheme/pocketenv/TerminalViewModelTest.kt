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

import cn.qqtheme.pocketenv.project.repository.ProjectRepository
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.state.ChangeSetMode
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.util.GitFailure
import cn.qqtheme.pocketenv.terminal.ui.TerminalViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.function.Consumer

/** TerminalViewModel 的单向数据流契约：状态不可变、事件驱动副作用。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TerminalViewModelTest {
    private val app = RuntimeEnvironment.getApplication()
    private val viewModel = TerminalViewModel(app)

    @Before
    fun clearSnackbar() {
        SnackbarManager.clearQueue()
    }

    @Test
    fun `终端推送已有远端时直接推送`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitRemoteUrlResult = "https://example.com/repo.git\n"
        viewModel.repository = repo

        viewModel.gitPush("/r")

        await { repo.events().contains(Call.GitPush("/r")) }
        assertEquals(
            listOf(Call.GitInstalledStatus, Call.GitRemoteUrl("/r"), Call.GitPush("/r")),
            repo.events(),
        )
        assertTrue(viewModel.ui.value.dialog is DialogState.Output)
    }

    @Test
    fun `终端推送无远端时弹窗输入地址后添加远端并推送`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitRemoteUrlResult = ""
        viewModel.repository = repo

        viewModel.gitPush("/r")
        await { viewModel.ui.value.dialog is DialogState.Form }

        // 空地址保留弹窗并提示，不发起推送
        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf(" ")))
        assertEquals(listOf(Call.GitInstalledStatus, Call.GitRemoteUrl("/r")), repo.events())
        assertTrue("空地址应保留弹窗", viewModel.ui.value.dialog is DialogState.Form)
        assertEquals(app.getString(R.string.project_git_remote_need_url), SnackbarManager.lastMessage?.message)

        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf(" git@github.com:me/repo.git ")))
        await { repo.events().contains(Call.GitPushToRemote("/r", "git@github.com:me/repo.git")) }
        assertEquals(
            listOf(
                Call.GitInstalledStatus,
                Call.GitRemoteUrl("/r"),
                Call.GitPushToRemote("/r", "git@github.com:me/repo.git"),
            ),
            repo.events(),
        )
        assertTrue("确认后应进入推送输出弹窗", viewModel.ui.value.dialog is DialogState.Output)
    }

    @Test
    fun `终端拉取执行中实时展示日志并在完成后保留全文`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        val release = CountDownLatch(1)
        repo.gitPullHandler = { onLine ->
            onLine.accept("From origin/main")
            release.await(5, TimeUnit.SECONDS)
            onLine.accept("Fast-forward")
            "From origin/main\nFast-forward\n"
        }
        viewModel.repository = repo

        viewModel.gitPull("/repo")

        await { (viewModel.ui.value.dialog as? DialogState.Output)?.text?.contains("From origin/main") == true }
        val running = viewModel.ui.value.dialog as DialogState.Output
        assertEquals(app.getString(R.string.project_action_pull_started), running.title)
        assertTrue("拉取执行中弹窗应保持忙碌", running.busy)
        assertTrue("拉取日志应以等宽展示", running.monospace)
        release.countDown()
        await { (viewModel.ui.value.dialog as? DialogState.Output)?.busy == false }
        assertEquals("From origin/main\nFast-forward\n", (viewModel.ui.value.dialog as DialogState.Output).text)
        assertTrue(repo.events().contains(Call.GitPull("/repo")))
    }

    @Test
    fun `终端推送失败展示错误并保留日志尾巴`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitRemoteUrlResult = "https://example.com/repo.git\n"
        repo.gitPushHandler = { onLine ->
            onLine.accept("remote: rejected")
            throw IllegalStateException("exit 1")
        }
        viewModel.repository = repo

        viewModel.gitPush("/repo")

        await { (viewModel.ui.value.dialog as? DialogState.Output)?.busy == false }
        val done = viewModel.ui.value.dialog as DialogState.Output
        assertEquals(app.getString(R.string.project_action_push_started), done.title)
        assertEquals(
            app.getString(R.string.project_run_failed, "exit 1") + "\n\nremote: rejected",
            done.text,
        )
    }

    @Test
    fun `终端推送失败信息已含日志时不重复追加`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitRemoteUrlResult = "https://example.com/repo.git\n"
        repo.gitPushHandler = { onLine ->
            onLine.accept("remote: rejected")
            throw IllegalStateException("exit 1\nremote: rejected")
        }
        viewModel.repository = repo

        viewModel.gitPush("/repo")

        await { (viewModel.ui.value.dialog as? DialogState.Output)?.busy == false }
        val done = viewModel.ui.value.dialog as DialogState.Output
        assertEquals(
            app.getString(R.string.project_run_failed, "exit 1\nremote: rejected"),
            done.text,
        )
        assertEquals("日志只出现一次", 1, Regex("remote: rejected").findAll(done.text).count())
    }

    @Test
    fun `终端提交未勾选文件时提示且不提交`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = "")
        viewModel.mutate { it.copy(repoCommitMessage = "feat: x") }

        viewModel.showGitChanges("/repo")
        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(emptyList(), ChangeSetMode.COMMIT, "feat: x"))

        assertEquals(app.getString(R.string.project_commit_empty), SnackbarManager.lastMessage?.message)
        assertTrue(repo.events().none { it is Call.CommitSelection })
        assertEquals("未发起提交不应清空草稿", "feat: x", viewModel.ui.value.repoCommitMessage)
    }

    @Test
    fun `终端提交信息为空时提示且不提交`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = "A  a.txt\u0000")

        viewModel.showGitChanges("/repo")
        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(listOf("a.txt"), ChangeSetMode.COMMIT, "   "))

        assertEquals(app.getString(R.string.project_commit_need_message), SnackbarManager.lastMessage?.message)
        assertTrue(repo.events().none { it is Call.CommitSelection })
    }

    @Test
    fun `终端提交成功清空草稿并刷新分组`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = "A  a.txt\u0000", files = "a.txt\u0000")
        viewModel.mutate { it.copy(repoCommitMessage = "  feat: x  ") }
        repo.gitStatusResult = ""
        val statusCallsBefore = repo.events().count { it is Call.GitStatus }

        viewModel.showGitChanges("/repo")
        val dialog = viewModel.ui.value.dialog as DialogState.ChangeSet
        assertEquals("已暂存文件应默认勾选", setOf("a.txt"), dialog.initialSelected)
        viewModel.onDialogEvent(
            DialogEvent.ChangeSetConfirmed(
                dialog.entries.map {
                    it.id
                },
                ChangeSetMode.COMMIT,
                "  feat: x  ",
            ),
        )
        // 确定后先进二次确认，确认后才执行提交
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        await {
            repo.commitMessages.contains("feat: x") &&
                repo.events().count { it is Call.GitStatus } > statusCallsBefore &&
                viewModel.ui.value.repoChanges
                    ?.isEmpty == true &&
                (viewModel.ui.value.dialog as? DialogState.Output)?.busy == false &&
                !viewModel.ui.value.repoBusy
        }
        assertEquals("", viewModel.ui.value.repoCommitMessage)
        assertEquals("committed", (viewModel.ui.value.dialog as DialogState.Output).text)
    }

    @Test
    fun `终端提交失败保留草稿并恢复忙碌标记`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = "A  a.txt\u0000", files = "a.txt\u0000")
        repo.commitError = IllegalStateException("boom")
        val statusCallsBefore = repo.events().count { it is Call.GitStatus }

        viewModel.showGitChanges("/repo")
        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(listOf("a.txt"), ChangeSetMode.COMMIT, "feat: keep"))
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        await {
            repo.commitMessages.contains("feat: keep") &&
                repo.events().count { it is Call.GitStatus } > statusCallsBefore &&
                (viewModel.ui.value.dialog as? DialogState.Output)?.busy == false &&
                !viewModel.ui.value.repoBusy
        }
        assertEquals("提交失败应保留草稿", "feat: keep", viewModel.ui.value.repoCommitMessage)
        assertEquals(
            app.getString(R.string.project_run_failed, "boom"),
            (viewModel.ui.value.dialog as DialogState.Output).text,
        )
    }

    @Test
    fun `终端变更弹窗二次确认取消后回到勾选现场`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = "M  a.txt\u0000")

        viewModel.showGitChanges("/repo")
        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(listOf("a.txt"), ChangeSetMode.DISCARD, ""))
        assertTrue("应先进入二次确认", viewModel.ui.value.dialog is DialogState.Confirm)

        viewModel.onDialogEvent(DialogEvent.Dismiss)

        val restored = viewModel.ui.value.dialog as? DialogState.ChangeSet
        assertNotNull("取消确认应回到变更情况弹窗，实际：${viewModel.ui.value.dialog}", restored)
        assertEquals("勾选应保留", setOf("a.txt"), restored?.initialSelected)
        assertEquals("模式应保留", ChangeSetMode.DISCARD, restored?.initialMode)
    }

    @Test
    fun `终端变更弹窗看差异关闭后回到勾选现场`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = "M  a.txt\u0000")
        repo.gitFileDiffResult = "@@ -1 +1 @@\n-old\n+new\n"

        viewModel.showGitChanges("/repo")
        viewModel.onDialogEvent(
            DialogEvent.ChangeSetDiffRequested(
                "a.txt",
                GitChangeKind.UNSTAGED,
                setOf("a.txt"),
                ChangeSetMode.COMMIT,
                "feat: x",
            ),
        )
        await { (viewModel.ui.value.dialog as? DialogState.Output)?.diff == true }

        viewModel.onDialogEvent(DialogEvent.Dismiss)

        val restored = viewModel.ui.value.dialog as? DialogState.ChangeSet
        assertNotNull("差异关闭应回到变更情况弹窗，实际：${viewModel.ui.value.dialog}", restored)
        assertEquals("勾选应保留", setOf("a.txt"), restored?.initialSelected)
        assertEquals("消息草稿应保留", "feat: x", restored?.initialText)
    }

    @Test
    fun `终端变更弹窗取差异前取消后不复活弹窗`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = "M  a.txt\u0000")
        repo.gitFileDiffResult = "@@ -1 +1 @@\n-old\n+new\n"

        viewModel.showGitChanges("/repo")
        viewModel.onDialogEvent(
            DialogEvent.ChangeSetDiffRequested(
                "a.txt",
                GitChangeKind.UNSTAGED,
                setOf("a.txt"),
                ChangeSetMode.COMMIT,
                "",
            ),
        )
        // 取数完成前取消：不得让迟到的 diff 把弹窗重新弹出
        viewModel.onDialogEvent(DialogEvent.Dismiss)

        await { repo.events().contains(Call.GitFileDiff("/repo", "a.txt", GitChangeKind.UNSTAGED)) }
        assertNull("取消后弹窗不应复活，实际：${viewModel.ui.value.dialog}", viewModel.ui.value.dialog)
    }

    @Test
    fun `终端文件树合并忽略与变动状态`() {
        val repo = FakeGitRepository(app)
        openDrawer(
            repo,
            status = " M tracked.txt\u0000?? new.txt\u0000!! ignored.log\u0000",
            files = "tracked.txt\u0000new.txt\u0000ignored.log\u0000",
        )

        val nodes =
            viewModel.ui.value.repoFiles
                .associateBy { it.path }
        assertEquals('M', nodes.getValue("tracked.txt").status?.marker)
        // 未跟踪统一用 `?`（`U` 保留给冲突）
        assertEquals('?', nodes.getValue("new.txt").status?.marker)
        // 忽略项统一用 `!`
        assertEquals('!', nodes.getValue("ignored.log").status?.marker)
        assertTrue(nodes.getValue("ignored.log").status?.ignored == true)
        assertTrue(
            "忽略项不计入提交计数",
            viewModel.ui.value.repoChanges
                ?.staged
                .isNullOrEmpty(),
        )
    }

    @Test
    fun `终端重命名弹窗预填路径校验后执行 git mv 并刷新`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = "", files = "a.txt\u0000")

        viewModel.showGitRename("/repo", "a.txt")
        val form = viewModel.ui.value.dialog as? DialogState.Form
        assertNotNull("应弹出重命名表单", form)
        assertEquals("a.txt", form?.fields?.single()?.initial)

        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("   ")))
        assertTrue("空路径应保留弹窗", viewModel.ui.value.dialog is DialogState.Form)
        assertEquals(app.getString(R.string.terminal_git_rename_invalid), SnackbarManager.lastMessage?.message)

        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("a.txt")))
        assertTrue("未变化路径应保留弹窗", viewModel.ui.value.dialog is DialogState.Form)
        assertEquals(app.getString(R.string.terminal_git_rename_unchanged), SnackbarManager.lastMessage?.message)

        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("../escape.txt")))
        assertTrue("越界路径应保留弹窗", viewModel.ui.value.dialog is DialogState.Form)
        assertEquals(app.getString(R.string.terminal_git_rename_invalid), SnackbarManager.lastMessage?.message)
        assertTrue(repo.events().none { it is Call.RenameFile })

        repo.gitListFilesResult = "dir/b.txt\u0000"
        repo.gitStatusResult = "R  dir/b.txt\u0000a.txt\u0000"
        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf(" dir/b.txt ")))

        await {
            repo.events().contains(Call.RenameFile("/repo", "a.txt", "dir/b.txt")) &&
                viewModel.ui.value.repoFiles
                    .flatten()
                    .any { it.path == "dir/b.txt" } &&
                !viewModel.ui.value.repoBusy
        }
        assertNull("确认后应关闭弹窗", viewModel.ui.value.dialog)
        assertEquals(
            'R',
            viewModel.ui.value.repoFiles
                .flatten()
                .first { it.path == "dir/b.txt" }
                .status
                ?.marker,
        )
    }

    @Test
    fun `终端重命名取消不执行且失败提示恢复忙碌标记`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = "", files = "a.txt\u0000")

        viewModel.showGitRename("/repo", "a.txt")
        viewModel.onDialogEvent(DialogEvent.Dismiss)
        assertNull(viewModel.ui.value.dialog)
        assertTrue(repo.events().none { it is Call.RenameFile })

        repo.mutationError = IllegalStateException("denied")
        viewModel.showGitRename("/repo", "a.txt")
        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("b.txt")))

        await {
            repo.events().contains(Call.RenameFile("/repo", "a.txt", "b.txt")) &&
                SnackbarManager.lastMessage?.message == app.getString(R.string.project_run_failed, "denied") &&
                !viewModel.ui.value.repoBusy
        }
        assertNull(viewModel.ui.value.dialog)
    }

    @Test
    fun `终端删除文件需确认后执行 git rm 并刷新`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = "", files = "a.txt\u0000")

        viewModel.confirmGitDelete("/repo", "a.txt")
        val confirm = viewModel.ui.value.dialog as? DialogState.Confirm
        assertNotNull("应弹出删除确认", confirm)
        assertTrue("删除应为危险确认", confirm!!.danger)
        assertTrue("确认文案应包含路径", confirm.message.contains("a.txt"))

        viewModel.onDialogEvent(DialogEvent.Dismiss)
        assertNull(viewModel.ui.value.dialog)
        assertTrue(repo.events().none { it is Call.DeleteFile })

        repo.gitListFilesResult = ""
        repo.gitStatusResult = "D  a.txt\u0000"
        viewModel.confirmGitDelete("/repo", "a.txt")
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        await {
            repo.events().contains(Call.DeleteFile("/repo", "a.txt")) &&
                viewModel.ui.value.repoChanges
                    ?.staged
                    ?.map { it.path } == listOf("a.txt") &&
                !viewModel.ui.value.repoBusy
        }
        val deleted =
            viewModel.ui.value.repoFiles
                .flatten()
                .single { it.path == "a.txt" }
        assertEquals('D', deleted.status?.marker)
        assertTrue(viewModel.ui.value.repoStatusKnown)
        assertNull("确认后应关闭弹窗", viewModel.ui.value.dialog)
    }

    @Test
    fun `终端打开 Git 管理非仓库时回调失败并清理加载态`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitTopLevelResult = ""
        viewModel.repository = repo
        var failed = false
        var opened = false

        viewModel.openGitManagement("/plain", onError = { failed = true }) { opened = true }

        await { failed }
        assertEquals(app.getString(R.string.terminal_git_not_repo), SnackbarManager.lastMessage?.message)
        assertFalse("非仓库不应回调打开成功", opened)
        assertFalse("失败后不应残留加载态", viewModel.ui.value.repoLoading)
        assertNull(viewModel.ui.value.repoRoot)
    }

    @Test
    fun `终端非仓库时列出工作区一级目录`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitTopLevelResult = ""
        repo.listWorkspaceDirsResult = "beta\nalpha\n"
        viewModel.repository = repo
        var failed = false

        viewModel.openGitManagement("/plain", onError = { failed = true }) {}

        await {
            failed &&
                viewModel.ui.value.repoWorkspaceDirs
                    .isNotEmpty()
        }
        assertEquals(
            listOf("alpha", "beta"),
            viewModel.ui.value.repoWorkspaceDirs
                .map { it.name },
        )
    }

    @Test
    fun `终端仓库无跟踪文件时列出工作区一级目录`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitTopLevelResult = "/empty\n"
        repo.gitListFilesResult = ""
        repo.listWorkspaceDirsResult = "alpha\n"
        viewModel.repository = repo
        var opened = false

        viewModel.openGitManagement("/empty") { opened = true }

        await { opened }
        assertEquals(
            listOf("alpha"),
            viewModel.ui.value.repoWorkspaceDirs
                .map { it.name },
        )
    }

    @Test
    fun `终端自动加载 Git 读取失败时静默不提示`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitTopLevelResult = "/web\n"
        repo.gitListFilesError = IllegalStateException("boom")
        viewModel.repository = repo
        var failed = false

        viewModel.openGitManagement("/web", silent = true, onError = { failed = true }) {}

        await { failed }
        assertNull("自动加载失败不应弹提示", SnackbarManager.lastMessage)
        assertFalse(viewModel.ui.value.repoLoading)
    }

    @Test
    fun `终端显式打开 Git 管理读取失败时提示`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitTopLevelResult = "/web\n"
        repo.gitListFilesError = IllegalStateException("boom")
        viewModel.repository = repo
        var failed = false

        viewModel.openGitManagement("/web", onError = { failed = true }) {}

        await { failed }
        assertEquals(
            GitFailure.message(app, IllegalStateException("boom")),
            SnackbarManager.lastMessage?.message,
        )
    }

    @Test
    fun `终端原地刷新保留提交草稿且仓库变化时清空`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitListFilesResult = "README.md\u0000"
        repo.gitStatusResult = ""
        repo.gitTopLevelResult = "/web\n"
        viewModel.repository = repo

        var opened = false
        viewModel.openGitManagement("/web") { opened = true }
        await { opened }
        assertEquals("/web", viewModel.ui.value.repoRoot)
        viewModel.mutate { it.copy(repoCommitMessage = "feat: x") }

        // 同仓库重开抽屉：原地刷新保留提交草稿
        var reloaded = false
        viewModel.openGitManagement("/web") { reloaded = true }
        await { reloaded }
        assertEquals("同仓库重开应保留提交草稿", "feat: x", viewModel.ui.value.repoCommitMessage)
        assertEquals("/web", viewModel.ui.value.repoRoot)

        // 切到其他仓库：清空草稿，避免串仓库
        repo.gitTopLevelResult = "/other\n"
        var switched = false
        viewModel.openGitManagement("/other") { switched = true }
        await { switched }
        assertEquals("/other", viewModel.ui.value.repoRoot)
        assertEquals("仓库变化应清空提交草稿", "", viewModel.ui.value.repoCommitMessage)
    }

    @Test
    fun `终端重复打开 Git 管理时较早慢请求不覆盖新仓库`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitListFilesResult = "README.md\u0000"
        repo.gitStatusResult = ""
        val oldStarted = CountDownLatch(1)
        val oldReturned = CountDownLatch(1)
        val releaseOld = CountDownLatch(1)
        repo.gitTopLevelHandler = { dir ->
            if (dir == "/old") {
                oldStarted.countDown()
                try {
                    releaseOld.await(5, TimeUnit.SECONDS)
                    "/old-root\n"
                } finally {
                    oldReturned.countDown()
                }
            } else {
                "/new-root\n"
            }
        }
        viewModel.repository = repo
        var oldOpened = false
        viewModel.openGitManagement("/old") { oldOpened = true }
        val oldJob = viewModel.gitOpenJob
        await { oldStarted.count == 0L }
        var newOpened = false
        viewModel.openGitManagement("/new") { newOpened = true }
        await { newOpened }
        assertFalse("旧任务应仍在等待慢请求", oldJob?.isCompleted == true)

        releaseOld.countDown()
        assertTrue("旧请求应已返回", oldReturned.await(5, TimeUnit.SECONDS))
        // 等待旧协程彻底结束（含取消/回到主线程），再断言未被覆盖
        await { oldJob?.isCompleted == true }

        assertFalse("较早慢请求完成不应覆盖新仓库", oldOpened)
        assertEquals("/new-root", viewModel.ui.value.repoRoot)
        assertTrue(
            viewModel.ui.value.repoFiles
                .isNotEmpty(),
        )
        assertFalse(viewModel.ui.value.repoLoading)
    }

    @Test
    fun `终端较早 Git 加载失败不覆盖新仓库也不触发失败回退`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitListFilesResult = "README.md\u0000"
        repo.gitStatusResult = ""
        val oldStarted = CountDownLatch(1)
        val oldReturned = CountDownLatch(1)
        val releaseOld = CountDownLatch(1)
        repo.gitTopLevelHandler = { dir ->
            if (dir == "/old") {
                oldStarted.countDown()
                try {
                    releaseOld.await(5, TimeUnit.SECONDS)
                    throw IllegalStateException("old failed")
                } finally {
                    oldReturned.countDown()
                }
            } else {
                "/new-root\n"
            }
        }
        viewModel.repository = repo
        var oldFailed = false
        viewModel.openGitManagement("/old", onError = { oldFailed = true }) {}
        val oldJob = viewModel.gitOpenJob
        await { oldStarted.count == 0L }
        var newOpened = false
        viewModel.openGitManagement("/new") { newOpened = true }
        await { newOpened }
        assertFalse("旧任务应仍在等待慢请求", oldJob?.isCompleted == true)

        releaseOld.countDown()
        assertTrue("旧请求应已返回", oldReturned.await(5, TimeUnit.SECONDS))
        // 等待旧协程彻底结束（含取消/回到主线程），再断言未触发失败回退
        await { oldJob?.isCompleted == true }

        assertFalse("过期请求失败不应触发页签回退", oldFailed)
        assertNull("过期请求失败不应投递提示", SnackbarManager.lastMessage)
        assertEquals("/new-root", viewModel.ui.value.repoRoot)
        assertFalse(viewModel.ui.value.repoLoading)
    }

    @Test
    fun `终端状态读取失败时清空变动并标记状态未知`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitTopLevelResult = "/repo\n"
        repo.gitListFilesResult = "notes.md\u0000ignored.log\u0000"
        repo.gitStatusError = IllegalStateException("boom")
        viewModel.repository = repo
        var opened = false
        viewModel.openGitManagement("/repo") { opened = true }

        await { opened }

        assertFalse(viewModel.ui.value.repoStatusKnown)
        assertNull(viewModel.ui.value.repoChanges)
        assertEquals(
            listOf("ignored.log", "notes.md"),
            viewModel.ui.value.repoFiles
                .map { it.name },
        )
        assertTrue(
            viewModel.ui.value.repoFiles
                .all { it.status == null },
        )
    }

    @Test
    fun `终端刷新时状态读取失败清理旧状态并标记状态未知`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = " M a.txt\u0000", files = "a.txt\u0000")
        repo.gitStatusError = IllegalStateException("boom")

        viewModel.refreshGitDrawer()

        await { !viewModel.ui.value.repoBusy && !viewModel.ui.value.repoStatusKnown }
        assertNull(viewModel.ui.value.repoChanges)
        val file =
            viewModel.ui.value.repoFiles
                .single { it.path == "a.txt" }
        assertNull(file.status)
    }

    @Test
    fun `终端批量暂存与取消暂存全部并刷新`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = " M a.txt\u0000?? b.txt\u0000", files = "a.txt\u0000")
        repo.gitStatusResult = "A  a.txt\u0000A  b.txt\u0000"

        viewModel.stageAllGit("/repo")
        await {
            repo.events().contains(Call.StageAll("/repo")) &&
                viewModel.ui.value.repoChanges
                    ?.staged
                    ?.size == 2 &&
                !viewModel.ui.value.repoBusy
        }

        repo.gitStatusResult = " M a.txt\u0000"
        viewModel.unstageAllGit("/repo")
        await {
            repo.events().contains(Call.UnstageAll("/repo")) &&
                viewModel.ui.value.repoChanges
                    ?.unstaged
                    ?.map { it.path } == listOf("a.txt") &&
                !viewModel.ui.value.repoBusy
        }
        assertEquals(
            listOf(Call.StageAll("/repo"), Call.UnstageAll("/repo")),
            repo.events().filter { it is Call.StageAll || it is Call.UnstageAll },
        )
    }

    @Test
    fun `终端行内暂存取消暂存携带旧路径并刷新`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = " M a.txt\u0000", files = "a.txt\u0000")
        repo.gitStatusResult = "M  a.txt\u0000"

        viewModel.stageGit("/repo", "a.txt")
        await {
            repo.events().contains(Call.Stage("/repo", "a.txt")) &&
                viewModel.ui.value.repoChanges
                    ?.staged
                    ?.map { it.path } == listOf("a.txt") &&
                !viewModel.ui.value.repoBusy
        }

        repo.gitStatusResult = " D old.txt\u0000?? new.txt\u0000"
        viewModel.unstageGit("/repo", "new.txt", "old.txt")
        await {
            repo.events().contains(Call.Unstage("/repo", "new.txt", "old.txt")) &&
                viewModel.ui.value.repoChanges
                    ?.untracked
                    ?.map { it.path } == listOf("new.txt") &&
                !viewModel.ui.value.repoBusy
        }
        assertEquals(
            listOf(Call.Unstage("/repo", "new.txt", "old.txt")),
            repo.events().filter { it is Call.Unstage },
        )
    }

    @Test
    fun `终端行内操作失败恢复忙碌标记并提示`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = " M a.txt\u0000", files = "a.txt\u0000")
        repo.mutationError = IllegalStateException("denied")

        viewModel.stageGit("/repo", "a.txt")

        await {
            repo.events().contains(Call.Stage("/repo", "a.txt")) &&
                SnackbarManager.lastMessage?.message ==
                app.getString(R.string.project_run_failed, "denied") &&
                !viewModel.ui.value.repoBusy
        }
        assertEquals(
            "失败不应清空当前分组",
            listOf("a.txt"),
            viewModel.ui.value.repoChanges
                ?.unstaged
                ?.map { it.path },
        )
    }

    @Test
    fun `终端回退取消不调用仓库且确认后刷新`() {
        val repo = FakeGitRepository(app)
        openDrawer(repo, status = " M a.txt\u0000", files = "a.txt\u0000")

        viewModel.discardGit("/repo", "a.txt", GitChangeKind.UNSTAGED, "old.txt")
        val confirm = viewModel.ui.value.dialog as DialogState.Confirm
        assertTrue("回退应为危险确认", confirm.danger)
        assertTrue("确认文案应包含文件路径", confirm.message.contains("a.txt"))
        viewModel.onDialogEvent(DialogEvent.Dismiss)
        assertTrue(repo.events().none { it is Call.Discard })

        repo.gitStatusResult = ""
        viewModel.discardGit("/repo", "a.txt", GitChangeKind.UNSTAGED, "old.txt")
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        await {
            repo.events().contains(Call.Discard("/repo", "a.txt", GitChangeKind.UNSTAGED, "old.txt")) &&
                viewModel.ui.value.repoChanges
                    ?.isEmpty == true &&
                !viewModel.ui.value.repoBusy
        }
        assertNull("确认后应关闭弹窗", viewModel.ui.value.dialog)
    }

    @Test
    fun `终端查看差异只展示差异内容不展示命令`() {
        val repo = FakeGitRepository(app)
        repo.gitFileDiffResult = "@@ -1 +1 @@\n-old\n+new\n"
        viewModel.repository = repo

        viewModel.showGitDiff("/repo", "src/A.kt", GitChangeKind.UNSTAGED)

        await { viewModel.ui.value.dialog is DialogState.Output }
        val output = viewModel.ui.value.dialog as DialogState.Output
        assertEquals("src/A.kt", output.title)
        assertEquals("@@ -1 +1 @@\n-old\n+new", output.text)
        assertTrue("差异应以等宽展示", output.monospace)
        assertFalse("差异弹窗不应处于执行中", output.busy)
        assertTrue("标题不应展示命令", !output.title.contains("git diff"))
        assertTrue("正文不应展示命令", !output.text.contains("git diff"))
        assertTrue(repo.events().contains(Call.GitFileDiff("/repo", "src/A.kt", GitChangeKind.UNSTAGED)))
    }

    @Test
    fun `终端历史记录列表点击提交查看完整补丁`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitLogResult = "* \u001eabc1234\u001f1766100030\u001falice\u001f修复登录\u001f\n"
        repo.gitCommitDiffResult = "commit abc1234\n\n    修复登录\n\ndiff --git a/a.kt b/a.kt\n"
        viewModel.repository = repo

        viewModel.startGitLog("/repo")

        await { viewModel.ui.value.dialog is DialogState.GitLogList }
        val list = viewModel.ui.value.dialog as DialogState.GitLogList
        assertEquals(1, list.items.size)
        assertEquals("abc1234", list.items[0].hash)
        assertEquals("修复登录", list.items[0].subject)
        assertTrue("副文案应含作者", list.items[0].meta.contains("alice"))

        viewModel.onDialogEvent(DialogEvent.GitLogItemClicked("abc1234"))

        await { viewModel.ui.value.dialog is DialogState.Output }
        val output = viewModel.ui.value.dialog as DialogState.Output
        assertEquals(app.getString(R.string.project_log_detail_title, "abc1234"), output.title)
        assertTrue("详情应包含补丁内容", output.text.contains("diff --git"))
        assertTrue("补丁应以等宽展示", output.monospace)
        assertTrue(repo.events().contains(Call.GitCommitDiff("/repo", "abc1234")))
    }

    @Test
    fun `历史记录仅顶行未推送提交可撤销且确认后回退刷新`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitLogResult = "* \u001eabc1234\u001f1766100030\u001falice\u001f修复登录\u001f\n* \u001edef5678\u001f1766100000\u001fbob\u001f特性\u001f\n"
        repo.gitUnpushedHeadResult = "abc1234"
        viewModel.repository = repo

        viewModel.startGitLog("/repo")

        await { viewModel.ui.value.dialog is DialogState.GitLogList }
        val list = viewModel.ui.value.dialog as DialogState.GitLogList
        assertTrue("顶行未推送应可撤销", list.items[0].undoable)
        assertFalse("非顶行不提供撤销入口", list.items[1].undoable)
        assertTrue("应探测未推送状态", repo.events().contains(Call.GitUnpushedHead("/repo")))

        viewModel.onDialogEvent(DialogEvent.GitLogUndoClicked("abc1234"))

        val confirm = viewModel.ui.value.dialog as DialogState.Confirm
        assertTrue("撤销确认应为危险样式", confirm.danger)
        assertTrue("确认文案应指明提交", confirm.message.contains("abc1234"))

        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        await { repo.events().contains(Call.UndoHeadCommit("/repo", "abc1234")) }
        await { viewModel.ui.value.dialog is DialogState.GitLogList }
        assertEquals("撤销成功应提示", app.getString(R.string.project_git_undo_done), SnackbarManager.lastMessage?.message)
        assertTrue("撤销后应自动刷新历史", repo.events().count { it is Call.GitUnpushedHead } >= 2)
    }

    @Test
    fun `顶行已推送时历史记录不提供撤销入口`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitLogResult = "* \u001eabc1234\u001f1766100030\u001falice\u001f修复登录\u001f\n"
        repo.gitUnpushedHeadResult = ""
        viewModel.repository = repo

        viewModel.startGitLog("/repo")

        await { viewModel.ui.value.dialog is DialogState.GitLogList }
        val list = viewModel.ui.value.dialog as DialogState.GitLogList
        assertFalse("顶行已推送不应提供撤销入口", list.items.any { it.undoable })
    }

    @Test
    fun `撤销失败时提示错误且不刷新历史`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitLogResult = "* \u001eabc1234\u001f1766100030\u001falice\u001f修复登录\u001f\n"
        repo.gitUnpushedHeadResult = "abc1234"
        repo.gitUndoCommitError = IllegalStateException("boom")
        viewModel.repository = repo

        viewModel.startGitLog("/repo")

        await { viewModel.ui.value.dialog is DialogState.GitLogList }
        viewModel.onDialogEvent(DialogEvent.GitLogUndoClicked("abc1234"))
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        await { SnackbarManager.lastMessage?.message?.contains("boom") == true }
        assertEquals("失败后不应重新探测未推送状态", 1, repo.events().count { it is Call.GitUnpushedHead })
    }

    @Test
    fun `撤销期间打开其他弹窗时迟到刷新不顶掉`() {
        val repo = FakeGitRepository(app)
        repo.gitInstalledStatusResult = "git=1"
        repo.gitLogResult = "* \u001eabc1234\u001f1766100030\u001falice\u001f修复登录\u001f\n"
        repo.gitUnpushedHeadResult = "abc1234"
        viewModel.repository = repo

        viewModel.startGitLog("/repo")
        await { viewModel.ui.value.dialog is DialogState.GitLogList }
        viewModel.onDialogEvent(DialogEvent.GitLogUndoClicked("abc1234"))

        val gate = CountDownLatch(1)
        repo.gitLogGate = gate
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        await { repo.events().count { it is Call.GitLog } >= 2 }

        // 刷新取数期间用户打开其他弹窗，再放行刷新
        viewModel.showExitConfirm()
        gate.countDown()
        await { repo.events().count { it is Call.GitUnpushedHead } >= 2 }
        // 再排空一次主线程，确保刷新协程已执行到写回判断
        await { true }

        assertTrue("迟到刷新不应顶掉新弹窗", viewModel.ui.value.dialog is DialogState.Confirm)
    }

    @Test
    fun `showExitConfirm 产生纯数据退出确认弹窗`() =
        runBlocking {
            viewModel.showExitConfirm()
            val dialog = viewModel.ui.value.dialog as DialogState.Confirm
            assertEquals("退出弹窗标题", app.getString(R.string.terminal_exit_title), dialog.title)
            assertEquals("退出弹窗消息", app.getString(R.string.terminal_exit_message), dialog.message)
            assertEquals("退出弹窗确认文案", app.getString(R.string.terminal_exit), dialog.confirmLabel)
            assertTrue("退出弹窗应为危险样式", dialog.danger)
            assertEquals("退出弹窗取消文案", app.getString(R.string.dialog_cancel), dialog.dismissLabel)

            // ConfirmPressed 由宿主 Controller 收到 TerminalHostEvent.ExitRequested 执行实际退出
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            assertNull("确认后弹窗应关闭（副作用交由宿主）", viewModel.ui.value.dialog)
        }

    @Test
    fun `showRestartConfirm 产生纯数据重启确认弹窗`() =
        runBlocking {
            viewModel.showRestartConfirm()
            val dialog = viewModel.ui.value.dialog as DialogState.Confirm
            assertEquals("重启弹窗标题", app.getString(R.string.terminal_restart_title), dialog.title)
            assertEquals("重启弹窗消息", app.getString(R.string.terminal_restart_message), dialog.message)
            assertEquals("重启弹窗确认文案", app.getString(R.string.terminal_restart), dialog.confirmLabel)
            assertFalse("重启弹窗不应为危险样式", dialog.danger)
            assertTrue("重启弹窗应为警告样式", dialog.warning)
            assertEquals("重启弹窗取消文案", app.getString(R.string.dialog_cancel), dialog.dismissLabel)

            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            assertNull("确认后弹窗应关闭（副作用交由宿主）", viewModel.ui.value.dialog)
        }

    @Test
    fun `confirmStopSession 产生确认弹窗`() =
        runBlocking {
            viewModel.confirmStopSession(2, "1. bash · ~")
            val dialog = viewModel.ui.value.dialog as DialogState.Confirm
            assertTrue("消息包含会话标签", dialog.message.contains("1. bash"))
        }

    @Test
    fun `confirmInstallApk 产生展示路径与大小的确认弹窗`() =
        runBlocking {
            viewModel.confirmInstallApk("/sdcard/Download/backups/app.apk", "1.2 MB")
            val dialog = viewModel.ui.value.dialog as DialogState.Confirm
            assertEquals(app.getString(R.string.terminal_apk_install_title), dialog.title)
            assertTrue("消息包含路径", dialog.message.contains("/sdcard/Download/backups/app.apk"))
            assertTrue("消息包含大小", dialog.message.contains("1.2 MB"))
            assertEquals(app.getString(R.string.terminal_apk_install_confirm), dialog.confirmLabel)
            assertEquals(app.getString(R.string.dialog_cancel), dialog.dismissLabel)

            viewModel.onDialogEvent(DialogEvent.Dismiss)
            assertNull("取消后关闭弹窗", viewModel.ui.value.dialog)
        }

    @Test
    fun `confirmOpenLink 产生展示链接的确认弹窗`() =
        runBlocking {
            viewModel.confirmOpenLink("http://127.0.0.1:3080")
            val dialog = viewModel.ui.value.dialog as DialogState.Confirm
            assertEquals(app.getString(R.string.terminal_link_title), dialog.title)
            assertTrue("消息包含链接", dialog.message.contains("http://127.0.0.1:3080"))
            assertEquals(app.getString(R.string.terminal_link_confirm), dialog.confirmLabel)
            assertEquals(app.getString(R.string.dialog_cancel), dialog.dismissLabel)
        }

    @Test
    fun `confirmExportDist 确认后进入格式选择弹窗`() =
        runBlocking {
            viewModel.confirmExportDist("/root/work/web")
            val confirm = viewModel.ui.value.dialog as DialogState.Confirm
            assertEquals(app.getString(R.string.terminal_dist_export_confirm), confirm.confirmLabel)
            assertTrue("提示 dist 已生成", confirm.message.contains("dist"))

            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            val choose = viewModel.ui.value.dialog as DialogState.Choose
            assertEquals(
                listOf(app.getString(R.string.project_export_tar), app.getString(R.string.project_export_zip)),
                choose.options,
            )
            assertEquals(app.getString(R.string.terminal_dist_export_confirm), choose.confirmLabel)

            viewModel.onDialogEvent(DialogEvent.Picked(1))
            assertNull("选择格式后关闭弹窗", viewModel.ui.value.dialog)
        }

    @Test
    fun `confirmExportDist 取消后关闭弹窗且不进入格式选择`() =
        runBlocking {
            viewModel.confirmExportDist("/root/work/web")
            viewModel.onDialogEvent(DialogEvent.Dismiss)
            assertNull(viewModel.ui.value.dialog)
        }

    @Test
    fun `mutate 状态变更`() =
        runBlocking {
            viewModel.mutate { it.copy(title = "custom title", drawerOpen = true) }
            assertEquals("标题可变更", "custom title", viewModel.ui.value.title)
            assertTrue("抽屉可打开", viewModel.ui.value.drawerOpen)
        }

    private fun openDrawer(
        repo: FakeGitRepository,
        root: String = "/repo",
        status: String,
        files: String = "",
    ) {
        repo.gitInstalledStatusResult = "git=1"
        repo.gitTopLevelResult = "$root\n"
        repo.gitListFilesResult = files
        repo.gitStatusResult = status
        viewModel.repository = repo
        var opened = false
        viewModel.openGitManagement(root) { opened = true }
        await { opened }
    }

    /** 仓库侧结构化事件，按发生顺序记录，供断言调用顺序与参数。 */
    private sealed interface Call {
        data object GitInstalledStatus : Call

        data class GitRemoteUrl(
            val dir: String,
        ) : Call

        data class GitPull(
            val dir: String,
        ) : Call

        data class GitPush(
            val dir: String,
        ) : Call

        data class GitPushToRemote(
            val dir: String,
            val url: String,
        ) : Call

        data class GitTopLevel(
            val dir: String,
        ) : Call

        data class GitListFiles(
            val dir: String,
        ) : Call

        data class ListWorkspaceDirs(
            val dir: String,
        ) : Call

        data class GitStatus(
            val dir: String,
        ) : Call

        data class GitFileDiff(
            val dir: String,
            val path: String,
            val kind: GitChangeKind,
        ) : Call

        data class GitLog(
            val dir: String,
        ) : Call

        data class GitCommitDiff(
            val dir: String,
            val hash: String,
        ) : Call

        data class GitUnpushedHead(
            val dir: String,
        ) : Call

        data class UndoHeadCommit(
            val dir: String,
            val hash: String,
        ) : Call

        data class RenameFile(
            val dir: String,
            val path: String,
            val newPath: String,
        ) : Call

        data class DeleteFile(
            val dir: String,
            val path: String,
        ) : Call

        data class Stage(
            val dir: String,
            val path: String,
        ) : Call

        data class StageAll(
            val dir: String,
        ) : Call

        data class Unstage(
            val dir: String,
            val path: String,
            val originPath: String?,
        ) : Call

        data class UnstageAll(
            val dir: String,
        ) : Call

        data class Discard(
            val dir: String,
            val path: String,
            val kind: GitChangeKind,
            val originPath: String?,
        ) : Call

        data class CommitSelection(
            val dir: String,
            val message: String,
            val selectedPaths: Set<String>,
        ) : Call
    }

    private class FakeGitRepository(
        context: android.content.Context,
    ) : ProjectRepository(context) {
        private val recorded = ConcurrentLinkedQueue<Call>()
        var gitInstalledStatusResult: String = ""
        var gitRemoteUrlResult: String = ""
        var gitTopLevelResult: String = ""
        var gitTopLevelHandler: ((String) -> String)? = null
        var gitListFilesResult: String = ""
        var listWorkspaceDirsResult: String = ""
        var gitListFilesError: Exception? = null
        var gitStatusResult: String = ""
        var gitStatusError: Exception? = null
        var gitFileDiffResult: String = ""
        var gitLogResult: String = ""
        var gitLogGate: CountDownLatch? = null
        var gitUnpushedHeadResult: String = ""
        var gitUndoCommitError: Exception? = null
        var gitCommitDiffResult: String = ""
        var gitCommitDiffError: Exception? = null
        var commitError: Exception? = null
        var mutationError: Exception? = null
        var gitPullHandler: ((Consumer<String>) -> String)? = null
        var gitPushHandler: ((Consumer<String>) -> String)? = null
        val commitMessages = ArrayList<String>()
        val commitSelections = ArrayList<Set<String>>()

        /** 按发生顺序返回结构化事件。 */
        fun events(): List<Call> = ArrayList(recorded)

        private fun record(
            event: Call,
            result: String = "",
        ): String {
            recorded.add(event)
            return result
        }

        override fun gitInstalledStatus(): String = record(Call.GitInstalledStatus, gitInstalledStatusResult)

        override fun gitRemoteUrl(dir: String): String = record(Call.GitRemoteUrl(dir), gitRemoteUrlResult)

        override fun gitPull(
            dir: String,
            onLine: Consumer<String>?,
        ): String {
            recorded.add(Call.GitPull(dir))
            return gitPullHandler?.invoke(onLine!!) ?: ""
        }

        override fun gitPush(
            dir: String,
            onLine: Consumer<String>?,
        ): String {
            recorded.add(Call.GitPush(dir))
            return gitPushHandler?.invoke(onLine!!) ?: ""
        }

        override fun gitPushToRemote(
            dir: String,
            url: String,
            onLine: Consumer<String>?,
        ): String = record(Call.GitPushToRemote(dir, url))

        override fun gitTopLevel(dir: String): String = record(Call.GitTopLevel(dir), gitTopLevelHandler?.invoke(dir) ?: gitTopLevelResult)

        override fun gitListFiles(dir: String): String {
            gitListFilesError?.let { throw it }
            return record(Call.GitListFiles(dir), gitListFilesResult)
        }

        override fun listWorkspaceDirs(dir: String): String = record(Call.ListWorkspaceDirs(dir), listWorkspaceDirsResult)

        override fun gitStatus(dir: String): String {
            recorded.add(Call.GitStatus(dir))
            gitStatusError?.let { throw it }
            return gitStatusResult
        }

        override fun renameFile(
            dir: String,
            path: String,
            newPath: String,
        ): String {
            recorded.add(Call.RenameFile(dir, path, newPath))
            mutationError?.let { throw it }
            return ""
        }

        override fun deleteFile(
            dir: String,
            path: String,
        ): String {
            recorded.add(Call.DeleteFile(dir, path))
            mutationError?.let { throw it }
            return ""
        }

        override fun gitFileDiff(
            dir: String,
            path: String,
            kind: GitChangeKind,
        ): String = record(Call.GitFileDiff(dir, path, kind), gitFileDiffResult)

        override fun gitLog(dir: String): String {
            recorded.add(Call.GitLog(dir))
            gitLogGate?.await(5, TimeUnit.SECONDS)
            return gitLogResult
        }

        override fun gitUnpushedHead(dir: String): String = record(Call.GitUnpushedHead(dir), gitUnpushedHeadResult)

        override fun gitUndoCommit(
            dir: String,
            hash: String,
        ): String {
            recorded.add(Call.UndoHeadCommit(dir, hash))
            gitUndoCommitError?.let { throw it }
            return ""
        }

        override fun gitCommitDiff(
            dir: String,
            hash: String,
        ): String {
            recorded.add(Call.GitCommitDiff(dir, hash))
            gitCommitDiffError?.let { throw it }
            return gitCommitDiffResult
        }

        override fun stage(
            dir: String,
            path: String,
        ): String {
            recorded.add(Call.Stage(dir, path))
            mutationError?.let { throw it }
            return ""
        }

        override fun stageAll(dir: String): String = record(Call.StageAll(dir))

        override fun unstage(
            dir: String,
            path: String,
            originPath: String?,
        ): String {
            recorded.add(Call.Unstage(dir, path, originPath))
            mutationError?.let { throw it }
            return ""
        }

        override fun unstageAll(dir: String): String = record(Call.UnstageAll(dir))

        override fun discard(
            dir: String,
            path: String,
            kind: GitChangeKind,
            originPath: String?,
        ): String {
            recorded.add(Call.Discard(dir, path, kind, originPath))
            mutationError?.let { throw it }
            return ""
        }

        override fun commitSelection(
            dir: String,
            message: String,
            changes: GitChanges,
            selectedPaths: Set<String>,
            onLine: Consumer<String>?,
        ): String {
            commitMessages.add(message)
            commitSelections.add(selectedPaths)
            recorded.add(Call.CommitSelection(dir, message, selectedPaths))
            commitError?.let { throw it }
            return "committed"
        }
    }

    private fun List<GitFileNode>.flatten(): List<GitFileNode> =
        flatMap {
            if (it.isDir) it.children.flatten() else listOf(it)
        }
}
