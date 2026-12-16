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
import cn.qqtheme.pocketenv.project.ui.showCommitDialog
import cn.qqtheme.pocketenv.project.ui.showGitLogDialog
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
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
    fun 提交未勾选文件提示need_file且不关闭弹窗() {
        val viewModel = ProjectViewModel(app)
        viewModel.showCommitDialog("demo", "/tmp/demo", listOf("a.txt", "b.txt")) { _, _, _, _ -> }
        val dialog = viewModel.ui.dialog as DialogState.Checklist
        viewModel.onDialogEvent(DialogEvent.ChecklistConfirmed(emptyList(), "feat: x"))

        val expected = app.getString(R.string.project_commit_need_file)
        assertEquals("空选择应提示 need_file，实际：${SnackbarManager.lastMessage?.message}", expected, SnackbarManager.lastMessage?.message)
        // 未提交：弹窗仍在，避免空勾选清空弹窗误伤
        assertTrue("空选择不应关闭弹窗，实际：${viewModel.ui.dialog}", viewModel.ui.dialog is DialogState.Checklist)
    }

    @Test
    fun 提交信息为空白时提示need_message且不关闭弹窗() {
        val viewModel = ProjectViewModel(app)
        viewModel.showCommitDialog("demo", "/tmp/demo", listOf("a.txt", "b.txt")) { _, _, _, _ -> }
        val dialog = viewModel.ui.dialog as DialogState.Checklist
        viewModel.onDialogEvent(DialogEvent.ChecklistConfirmed(listOf("a.txt"), "   "))

        val expected = app.getString(R.string.project_commit_need_message)
        assertEquals("空提交信息应提示 need_message，实际：${SnackbarManager.lastMessage?.message}", expected, SnackbarManager.lastMessage?.message)
        assertTrue("空信息不应关闭弹窗，实际：${viewModel.ui.dialog}", viewModel.ui.dialog is DialogState.Checklist)
    }

    @Test
    fun 空Git日志显示暂无提交提示() {
        val viewModel = ProjectViewModel(app)
        viewModel.showGitLogDialog("")

        val output = viewModel.ui.dialog as? DialogState.Output
        assertNotNull("git log 空输出应弹 Output 弹窗，实际：${viewModel.ui.dialog}", output)
        val expected = app.getString(R.string.project_log_empty)
        assertEquals("空日志应显示「暂无提交」，实际：${output?.text}", expected, output?.text)
    }
}
