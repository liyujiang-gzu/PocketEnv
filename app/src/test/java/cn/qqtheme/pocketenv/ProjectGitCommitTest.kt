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

import cn.qqtheme.pocketenv.project.ui.ProjectViewModel
import cn.qqtheme.pocketenv.project.ui.showGitCommit
import cn.qqtheme.pocketenv.project.ui.showGitLogDialog
import cn.qqtheme.pocketenv.shared.model.GitChangeFile
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** ProjectViewModel 的 Git 提交/日志校验逻辑：brooks-health T1 补的聚焦单测。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectGitCommitTest {
    private val app = RuntimeEnvironment.getApplication()

    // 全局投递端是进程单例：逐方法重置，避免上一条提示被本用例断言到。
    @Before
    fun clearSnackbar() {
        SnackbarManager.clearQueue()
    }

    @Test
    fun 提交弹窗已暂存默认勾选且按路径去重() {
        val viewModel = ProjectViewModel(app)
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
        viewModel.showGitCommit("/tmp/demo")

        val checklist = viewModel.ui.dialog as? DialogState.Checklist
        assertNotNull("应弹出提交勾选弹窗，实际：${viewModel.ui.dialog}", checklist)
        assertEquals("同路径文件应去重且已暂存在前", listOf("a.txt", "b.txt", "c.txt"), checklist?.options?.map { it.id })
        assertEquals("已暂存文件应默认勾选", setOf(0), checklist?.initialSelected)
        assertEquals("未暂存与未跟踪文件应默认不勾选", setOf<Int>(), checklist?.initialSelected?.intersect(setOf(1, 2)))
    }

    @Test
    fun 提交弹窗未勾选文件时提示无可提交且保留弹窗() {
        val viewModel = ProjectViewModel(app)
        viewModel.ui.gitDrawer =
            GitDrawerState(
                repoRoot = "/tmp/demo",
                changes = GitChanges(untracked = listOf(GitChangeFile("notes.txt", '?'))),
            )
        viewModel.showGitCommit("/tmp/demo")
        viewModel.onDialogEvent(DialogEvent.ChecklistConfirmed(emptyList(), "feat: x"))

        val expected = app.getString(R.string.project_commit_empty)
        assertEquals("未勾选文件应提示无可提交，实际：${SnackbarManager.lastMessage?.message}", expected, SnackbarManager.lastMessage?.message)
        assertTrue("校验失败应保留弹窗，实际：${viewModel.ui.dialog}", viewModel.ui.dialog != null)
    }

    @Test
    fun 提交信息为空白时提示need_message且不提交() {
        val viewModel = ProjectViewModel(app)
        viewModel.ui.gitDrawer =
            GitDrawerState(
                repoRoot = "/tmp/demo",
                changes = GitChanges(staged = listOf(GitChangeFile("a.txt", 'A'))),
            )
        viewModel.showGitCommit("/tmp/demo")
        viewModel.onDialogEvent(DialogEvent.ChecklistConfirmed(listOf("a.txt"), "   "))

        val expected = app.getString(R.string.project_commit_need_message)
        assertEquals("空提交信息应提示 need_message，实际：${SnackbarManager.lastMessage?.message}", expected, SnackbarManager.lastMessage?.message)
        assertTrue("校验失败不应进入执行弹窗，实际：${viewModel.ui.dialog}", viewModel.ui.dialog !is DialogState.Output)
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
}
