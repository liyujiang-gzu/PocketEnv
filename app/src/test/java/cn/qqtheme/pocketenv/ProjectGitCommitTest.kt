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

import android.content.Context
import cn.qqtheme.pocketenv.project.repository.ProjectRepository
import cn.qqtheme.pocketenv.project.ui.ProjectViewModel
import cn.qqtheme.pocketenv.project.ui.showGitChanges
import cn.qqtheme.pocketenv.project.ui.showGitInitConfirm
import cn.qqtheme.pocketenv.project.ui.showGitLogDialog
import cn.qqtheme.pocketenv.project.ui.startGitLog
import cn.qqtheme.pocketenv.shared.model.GitChangeFile
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.state.ChangeSetMode
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.function.Consumer

/** ProjectViewModel 的 Git 变更情况弹窗（提交/回退）校验与执行链路单测。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectGitCommitTest {
    private val app = RuntimeEnvironment.getApplication()

    // 全局投递端是进程单例：逐方法重置，避免上一条提示被本用例断言到。
    @Before
    fun clearSnackbar() {
        SnackbarManager.clearQueue()
    }

    private open class RecordingRepo(
        context: Context,
    ) : ProjectRepository(context) {
        var gitStatusResult: String = ""
        var gitDiffError: Exception? = null
        var gitLogResult: String = ""
        var gitLogGate: CountDownLatch? = null
        var gitUnpushedHeadResult: String = ""
        var gitUndoCommitError: Exception? = null
        var logCalls: Int = 0
        var unpushedHeadCalls: Int = 0
        val commitCalls = ArrayList<Pair<String, Set<String>>>()
        val discardCalls = ArrayList<Set<String>>()
        val undoCalls = ArrayList<Pair<String, String>>()

        override fun gitStatus(dir: String): String = gitStatusResult

        override fun gitLog(dir: String): String {
            logCalls++
            gitLogGate?.await(5, TimeUnit.SECONDS)
            return gitLogResult
        }

        override fun gitUnpushedHead(dir: String): String {
            unpushedHeadCalls++
            return gitUnpushedHeadResult
        }

        override fun gitUndoCommit(
            dir: String,
            hash: String,
        ): String {
            gitUndoCommitError?.let { throw it }
            undoCalls.add(dir to hash)
            return ""
        }

        override fun gitFileDiff(
            dir: String,
            path: String,
            kind: GitChangeKind,
        ): String {
            gitDiffError?.let { throw it }
            return "diff --git a/$path"
        }

        override fun commitSelection(
            dir: String,
            message: String,
            changes: cn.qqtheme.pocketenv.shared.model.GitChanges,
            selectedPaths: Set<String>,
            onLine: Consumer<String>?,
        ): String {
            commitCalls.add(message to selectedPaths)
            return ""
        }

        override fun discardSelection(
            dir: String,
            changes: cn.qqtheme.pocketenv.shared.model.GitChanges,
            selectedPaths: Set<String>,
        ): String {
            discardCalls.add(selectedPaths)
            return ""
        }
    }

    private fun viewModelWith(repo: RecordingRepo): ProjectViewModel = ProjectViewModel(app).also { it.repository = repo }

    @Test
    fun 变更弹窗已暂存默认勾选且条目带状态与分组() {
        val repo = RecordingRepo(app).apply { gitStatusResult = "" }
        val viewModel = viewModelWith(repo)
        viewModel.ui.gitDrawer =
            GitDrawerState(
                repoRoot = "/tmp/demo",
                changes =
                    GitChanges(
                        staged = listOf(GitChangeFile("a.txt", 'M')),
                        unstaged = listOf(GitChangeFile("a.txt", 'M'), GitChangeFile("b.txt", 'M')),
                        untracked = listOf(GitChangeFile("c.txt", '?')),
                    ),
            )
        viewModel.showGitChanges("/tmp/demo")

        val dialog = viewModel.ui.dialog as? DialogState.ChangeSet
        assertNotNull("应弹出变更情况弹窗，实际：${viewModel.ui.dialog}", dialog)
        assertEquals("同路径文件应去重且已暂存在前", listOf("a.txt", "b.txt", "c.txt"), dialog?.entries?.map { it.id })
        assertEquals(
            "条目应携带所属分组的 kind",
            listOf(GitChangeKind.STAGED, GitChangeKind.UNSTAGED, GitChangeKind.UNTRACKED),
            dialog?.entries?.map { it.kind },
        )
        assertEquals("已暂存文件应默认勾选", setOf("a.txt"), dialog?.initialSelected)
        assertEquals(ChangeSetMode.COMMIT, dialog?.initialMode)
    }

    @Test
    fun 变更弹窗确定后提交需二次确认且确认后执行() {
        val repo = RecordingRepo(app)
        val viewModel = viewModelWith(repo)
        viewModel.ui.gitDrawer =
            GitDrawerState(
                repoRoot = "/tmp/demo",
                changes = GitChanges(staged = listOf(GitChangeFile("a.txt", 'M'))),
            )
        viewModel.showGitChanges("/tmp/demo")

        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(listOf("a.txt"), ChangeSetMode.COMMIT, "fix: x"))
        val confirm = viewModel.ui.dialog as? DialogState.Confirm
        assertNotNull("提交应先进入二次确认，实际：${viewModel.ui.dialog}", confirm)
        assertEquals(false, confirm?.danger)
        assertEquals(app.getString(R.string.terminal_git_changeset_commit_title), confirm?.title)

        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        await { repo.commitCalls.isNotEmpty() }
        assertEquals("fix: x", repo.commitCalls.single().first)
        assertEquals(setOf("a.txt"), repo.commitCalls.single().second)
    }

    @Test
    fun 变更弹窗回退模式确认后执行批量回退且danger确认() {
        val repo = RecordingRepo(app)
        val viewModel = viewModelWith(repo)
        viewModel.ui.gitDrawer =
            GitDrawerState(
                repoRoot = "/tmp/demo",
                changes = GitChanges(staged = listOf(GitChangeFile("a.txt", 'M'), GitChangeFile("b.txt", 'D'))),
            )
        viewModel.showGitChanges("/tmp/demo")

        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(listOf("a.txt", "b.txt"), ChangeSetMode.DISCARD, ""))
        val confirm = viewModel.ui.dialog as? DialogState.Confirm
        assertNotNull("回退应先进入二次确认", confirm)
        assertTrue("回退确认应为危险样式", confirm?.danger == true)
        assertEquals(app.getString(R.string.terminal_git_changeset_discard_title), confirm?.title)

        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        await { repo.discardCalls.isNotEmpty() }
        assertEquals(setOf("a.txt", "b.txt"), repo.discardCalls.single())
    }

    @Test
    fun 变更弹窗空勾选提示且保留弹窗() {
        val repo = RecordingRepo(app)
        val viewModel = viewModelWith(repo)
        viewModel.ui.gitDrawer =
            GitDrawerState(
                repoRoot = "/tmp/demo",
                changes = GitChanges(untracked = listOf(GitChangeFile("notes.txt", '?'))),
            )
        viewModel.showGitChanges("/tmp/demo")
        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(emptyList(), ChangeSetMode.COMMIT, "feat: x"))

        assertEquals(app.getString(R.string.project_commit_empty), SnackbarManager.lastMessage?.message)
        assertTrue("校验失败应保留变更弹窗", viewModel.ui.dialog is DialogState.ChangeSet)
        assertTrue(repo.commitCalls.isEmpty() && repo.discardCalls.isEmpty())
    }

    @Test
    fun 提交信息为空白时提示need_message且保留变更弹窗() {
        val repo = RecordingRepo(app)
        val viewModel = viewModelWith(repo)
        viewModel.ui.gitDrawer =
            GitDrawerState(
                repoRoot = "/tmp/demo",
                changes = GitChanges(staged = listOf(GitChangeFile("a.txt", 'A'))),
            )
        viewModel.showGitChanges("/tmp/demo")
        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(listOf("a.txt"), ChangeSetMode.COMMIT, "   "))

        assertEquals(app.getString(R.string.project_commit_need_message), SnackbarManager.lastMessage?.message)
        assertTrue("校验失败应保留变更弹窗", viewModel.ui.dialog is DialogState.ChangeSet)
        assertTrue(repo.commitCalls.isEmpty())
    }

    @Test
    fun 变更弹窗二次确认取消后回到勾选现场() {
        val repo = RecordingRepo(app)
        val viewModel = viewModelWith(repo)
        viewModel.ui.gitDrawer =
            GitDrawerState(
                repoRoot = "/tmp/demo",
                changes =
                    GitChanges(
                        staged = listOf(GitChangeFile("a.txt", 'M')),
                        untracked = listOf(GitChangeFile("b.txt", '?')),
                    ),
            )
        viewModel.showGitChanges("/tmp/demo")
        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(listOf("a.txt", "b.txt"), ChangeSetMode.DISCARD, ""))
        assertTrue("应先进入二次确认", viewModel.ui.dialog is DialogState.Confirm)

        viewModel.onDialogEvent(DialogEvent.Dismiss)

        val restored = viewModel.ui.dialog as? DialogState.ChangeSet
        assertNotNull("取消确认应回到变更情况弹窗，实际：${viewModel.ui.dialog}", restored)
        assertEquals("勾选应保留", setOf("a.txt", "b.txt"), restored?.initialSelected)
        assertEquals("模式应保留", ChangeSetMode.DISCARD, restored?.initialMode)
        assertTrue("未确认不应执行回退", repo.discardCalls.isEmpty())
    }

    @Test
    fun 变更弹窗点条目看差异关闭后回到勾选现场() {
        val repo = RecordingRepo(app)
        val viewModel = viewModelWith(repo)
        viewModel.ui.gitDrawer =
            GitDrawerState(
                repoRoot = "/tmp/demo",
                changes = GitChanges(staged = listOf(GitChangeFile("a.txt", 'M')), untracked = listOf(GitChangeFile("b.txt", '?'))),
            )
        viewModel.showGitChanges("/tmp/demo")

        viewModel.onDialogEvent(
            DialogEvent.ChangeSetDiffRequested("a.txt", GitChangeKind.STAGED, setOf("a.txt", "b.txt"), ChangeSetMode.COMMIT, "feat: x"),
        )
        await { (viewModel.ui.dialog as? DialogState.Output)?.diff == true }

        viewModel.onDialogEvent(DialogEvent.Dismiss)

        val restored = viewModel.ui.dialog as? DialogState.ChangeSet
        assertNotNull("差异关闭应回到变更情况弹窗，实际：${viewModel.ui.dialog}", restored)
        assertEquals("勾选应保留", setOf("a.txt", "b.txt"), restored?.initialSelected)
        assertEquals("消息草稿应保留", "feat: x", restored?.initialText)
    }

    @Test
    fun 变更弹窗看差异失败只提示不崩溃且保留弹窗() {
        val repo = RecordingRepo(app).apply { gitDiffError = IllegalStateException("boom") }
        val viewModel = viewModelWith(repo)
        viewModel.ui.gitDrawer =
            GitDrawerState(
                repoRoot = "/tmp/demo",
                changes = GitChanges(staged = listOf(GitChangeFile("a.txt", 'M'))),
            )
        viewModel.showGitChanges("/tmp/demo")

        viewModel.onDialogEvent(
            DialogEvent.ChangeSetDiffRequested("a.txt", GitChangeKind.STAGED, setOf("a.txt"), ChangeSetMode.COMMIT, ""),
        )
        await { SnackbarManager.lastMessage != null }

        assertTrue("取差异失败应提示", SnackbarManager.lastMessage?.message?.contains("boom") == true)
        assertTrue("失败不应崩溃且应保留变更弹窗", viewModel.ui.dialog is DialogState.ChangeSet)
    }

    @Test
    fun 空Git日志显示暂无提交提示() {
        val viewModel = ProjectViewModel(app)
        viewModel.showGitLogDialog("", "/tmp/demo")

        val list = viewModel.ui.dialog as? DialogState.GitLogList
        assertNotNull("git log 空输出应弹历史列表弹窗，实际：${viewModel.ui.dialog}", list)
        assertEquals("空日志不应有提交项", 0, list?.items?.size)
        assertEquals("空日志应显示「暂无提交」", app.getString(R.string.project_log_empty), list?.emptyLabel)
    }

    @Test
    fun 项目台历史顶行未推送提交可撤销且确认后刷新() {
        val repo = RecordingRepo(app)
        repo.gitLogResult = "* \u001eabc1234\u001f1766100030\u001falice\u001f修复登录\u001f\n* \u001edef5678\u001f1766100000\u001fbob\u001f特性\u001f\n"
        repo.gitUnpushedHeadResult = "abc1234"
        val viewModel = viewModelWith(repo)

        viewModel.startGitLog("demo", "/tmp/demo")

        await { viewModel.ui.dialog is DialogState.GitLogList }
        val list = viewModel.ui.dialog as DialogState.GitLogList
        assertTrue("顶行未推送应可撤销", list.items[0].undoable)
        assertFalse("非顶行不提供撤销入口", list.items[1].undoable)

        viewModel.onDialogEvent(DialogEvent.GitLogUndoClicked("abc1234"))

        val confirm = viewModel.ui.dialog as DialogState.Confirm
        assertTrue("撤销确认应为危险样式", confirm.danger)
        assertTrue("确认文案应指明提交", confirm.message.contains("abc1234"))

        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        await { repo.undoCalls.contains("/tmp/demo" to "abc1234") }
        await { viewModel.ui.dialog is DialogState.GitLogList }
        assertEquals("撤销成功应提示", app.getString(R.string.project_git_undo_done), SnackbarManager.lastMessage?.message)
    }

    @Test
    fun 撤销期间打开其他弹窗时迟到刷新不顶掉() {
        val repo = RecordingRepo(app)
        repo.gitLogResult = "* \u001eabc1234\u001f1766100030\u001falice\u001f修复登录\u001f\n"
        repo.gitUnpushedHeadResult = "abc1234"
        val viewModel = viewModelWith(repo)

        viewModel.startGitLog("demo", "/tmp/demo")
        await { viewModel.ui.dialog is DialogState.GitLogList }
        viewModel.onDialogEvent(DialogEvent.GitLogUndoClicked("abc1234"))

        val gate = CountDownLatch(1)
        repo.gitLogGate = gate
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        await { repo.logCalls >= 2 }

        // 刷新取数期间用户打开其他弹窗，再放行刷新
        viewModel.showGitInitConfirm("demo") {}
        gate.countDown()
        await { repo.unpushedHeadCalls >= 2 }
        // 再排空一次主线程，确保刷新协程已执行到写回判断
        await { true }

        assertTrue("迟到刷新不应顶掉新弹窗", viewModel.ui.dialog is DialogState.Confirm)
    }
}
