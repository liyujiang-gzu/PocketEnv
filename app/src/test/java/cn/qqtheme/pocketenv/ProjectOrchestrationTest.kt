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
import android.net.Uri
import cn.qqtheme.pocketenv.project.repository.ProjectRepository
import cn.qqtheme.pocketenv.project.ui.GitState
import cn.qqtheme.pocketenv.project.ui.ProjectMenuKeys
import cn.qqtheme.pocketenv.project.ui.ProjectViewModel
import cn.qqtheme.pocketenv.project.ui.checkGitInstalled
import cn.qqtheme.pocketenv.project.ui.checkReleaseSigning
import cn.qqtheme.pocketenv.project.ui.confirmGitDelete
import cn.qqtheme.pocketenv.project.ui.createHyperframesProject
import cn.qqtheme.pocketenv.project.ui.discardGit
import cn.qqtheme.pocketenv.project.ui.ensureBuildEnv
import cn.qqtheme.pocketenv.project.ui.ensureHyperframes
import cn.qqtheme.pocketenv.project.ui.exportProject
import cn.qqtheme.pocketenv.project.ui.gitInit
import cn.qqtheme.pocketenv.project.ui.gitPush
import cn.qqtheme.pocketenv.project.ui.openGitManagement
import cn.qqtheme.pocketenv.project.ui.refreshGitDrawer
import cn.qqtheme.pocketenv.project.ui.showGitChanges
import cn.qqtheme.pocketenv.project.ui.showGitDiff
import cn.qqtheme.pocketenv.project.ui.showGitRename
import cn.qqtheme.pocketenv.project.ui.stageAllGit
import cn.qqtheme.pocketenv.project.ui.stageGit
import cn.qqtheme.pocketenv.project.ui.unstageAllGit
import cn.qqtheme.pocketenv.project.ui.unstageGit
import cn.qqtheme.pocketenv.runtime.storage.DownloadsStore
import cn.qqtheme.pocketenv.runtime.storage.ExportedFile
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.shared.model.GitChangeFile
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitChanges
import cn.qqtheme.pocketenv.shared.model.GitFileNode
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.state.ChangeSetMode
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.InputStream
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.function.Consumer

/**
 * 项目动作编排链的单测：注入 fake [ProjectRepository]，验证
 * build→install→refresh、release 检测→构建、git status→commit、删除→refresh
 * 各链的调用顺序与错误回调。script 内容由 Projects 与 GitOps{Status,Diff,Credentials,Tree}
 * 纯函数承担，不在此复测。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectOrchestrationTest {
    private val app = RuntimeEnvironment.getApplication()
    private val repo = FakeRepository(app)
    private val viewModel = ProjectViewModel(app).also { it.repository = repo }
    private val downloads = FakeDownloads()
    private val storage = StorageBridge(app, downloads).also { it.prepareGuestDirs() }

    @Before
    fun setUp() {
        runBlocking {
            Prefs(app).clear()
            ConsentSection.setConsentGranted(app, false)
        }
        viewModel.workspace = Projects.DEFAULT_WORKSPACE
        SnackbarManager.clearQueue()
        repo.reset()
    }

    @Test
    fun `commitGit 无暂存内容时提示且不提交`() {
        viewModel.ui.gitDrawer = GitDrawerState(repoRoot = "/work/app", changes = GitChanges())
        viewModel.showGitChanges("/work/app")
        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(emptyList(), ChangeSetMode.COMMIT, "feat: x"))

        assertEquals(app.getString(R.string.project_commit_empty), SnackbarManager.lastMessage?.message)
        assertTrue(repo.events().isEmpty())
        assertTrue("校验失败应保留弹窗", viewModel.ui.dialog != null)
    }

    @Test
    fun `commitGit 空提交信息提示且不提交`() {
        viewModel.ui.gitDrawer =
            GitDrawerState(
                repoRoot = "/work/app",
                changes = GitChanges(staged = listOf(GitChangeFile("app/src/File.kt", 'M'))),
            )
        viewModel.showGitChanges("/work/app")
        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(listOf("app/src/File.kt"), ChangeSetMode.COMMIT, "   "))

        assertEquals(app.getString(R.string.project_commit_need_message), SnackbarManager.lastMessage?.message)
        assertTrue(repo.events().isEmpty())
        assertTrue("校验失败应保留弹窗", viewModel.ui.dialog != null)
    }

    @Test
    fun `commitGit 未勾选任何文件提示且不提交`() {
        viewModel.ui.gitDrawer =
            GitDrawerState(
                repoRoot = "/work/app",
                changes = GitChanges(untracked = listOf(GitChangeFile("notes.txt", '?'))),
            )
        viewModel.showGitChanges("/work/app")
        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(emptyList(), ChangeSetMode.COMMIT, "feat: x"))

        assertEquals(app.getString(R.string.project_commit_empty), SnackbarManager.lastMessage?.message)
        assertTrue(repo.events().isEmpty())
        assertTrue("校验失败应保留弹窗", viewModel.ui.dialog != null)
    }

    @Test
    fun `commitGit 提交勾选内容并清空草稿`() {
        repo.gitTopLevelResult = "/home/ubuntu/work/web\n"
        repo.gitListFilesResult = "README.md\u0000"
        repo.gitStatusResult = "M  README.md\u0000"
        viewModel.openGitManagement("/home/ubuntu/work/web")
        await {
            viewModel.ui.gitDrawer.changes
                ?.staged
                ?.isNotEmpty() == true
        }
        viewModel.ui.gitDrawer = viewModel.ui.gitDrawer.copy(commitMessage = "  feat: x  ")

        repo.gitStatusResult = ""
        viewModel.showGitChanges("/home/ubuntu/work/web")
        val dialog = viewModel.ui.dialog as DialogState.ChangeSet
        assertEquals("已暂存文件应进入弹窗选项", listOf("README.md"), dialog.entries.map { it.id })
        assertEquals("已暂存文件应默认勾选", setOf("README.md"), dialog.initialSelected)
        viewModel.onDialogEvent(
            DialogEvent.ChangeSetConfirmed(
                dialog.entries.map {
                    it.id
                },
                ChangeSetMode.COMMIT,
                "  feat: x  ",
            ),
        )
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        await {
            repo.events().contains(Call.ScanProjects(viewModel.workspace)) &&
                viewModel.ui.gitDrawer.changes
                    ?.isEmpty == true &&
                viewModel.ui.dialog is DialogState.Output
        }
        assertEquals(listOf("feat: x"), repo.commitMessages)
        assertEquals("应按勾选范围提交", listOf(setOf("README.md")), repo.commitSelections)
        assertEquals("提交成功后应清空草稿", "", viewModel.ui.gitDrawer.commitMessage)
    }

    @Test
    fun `commitGit 提交失败时保留草稿并刷新分组`() {
        repo.gitTopLevelResult = "/home/ubuntu/work/fail\n"
        repo.gitListFilesResult = "README.md\u0000"
        repo.gitStatusResult = "M  README.md\u0000"
        viewModel.openGitManagement("/home/ubuntu/work/fail")
        await {
            viewModel.ui.gitDrawer.changes
                ?.staged
                ?.isNotEmpty() == true
        }
        viewModel.ui.gitDrawer = viewModel.ui.gitDrawer.copy(commitMessage = "feat: keep")
        repo.commitError = IllegalStateException("boom")

        viewModel.showGitChanges("/home/ubuntu/work/fail")
        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(listOf("README.md"), ChangeSetMode.COMMIT, "feat: keep"))
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        await {
            repo.commitMessages.contains("feat: keep") &&
                (viewModel.ui.dialog as? DialogState.Output)?.let { !it.busy && it.text.contains("boom") } == true &&
                !viewModel.ui.gitDrawer.busy
        }
        assertEquals(listOf("feat: keep"), repo.commitMessages)
        assertEquals("提交失败应保留草稿", "feat: keep", viewModel.ui.gitDrawer.commitMessage)
        assertEquals(
            app.getString(R.string.project_run_failed, "boom"),
            (viewModel.ui.dialog as DialogState.Output).text,
        )
    }

    @Test
    fun `stageGit 暂存单文件后刷新变动分组`() {
        repo.gitTopLevelResult = "/home/ubuntu/work/stage\n"
        repo.gitListFilesResult = ""
        repo.gitStatusResult = "?? README.md\u0000"
        viewModel.openGitManagement("/home/ubuntu/work/stage")
        await {
            viewModel.ui.gitDrawer.changes
                ?.untracked
                ?.map { it.path } == listOf("README.md")
        }

        repo.gitStatusResult = "A  README.md\u0000"
        viewModel.stageGit("/home/ubuntu/work/stage", "README.md")

        await {
            viewModel.ui.gitDrawer.changes
                ?.staged
                ?.map { it.path } == listOf("README.md")
        }
        assertEquals(listOf(Staged("/home/ubuntu/work/stage", "README.md")), repo.staged)
    }

    @Test
    fun `stageAllGit 与 unstageAllGit 批量操作后刷新`() {
        viewModel.ui.gitDrawer =
            GitDrawerState(
                repoRoot = "/home/ubuntu/work/web",
                changes =
                    GitChanges(
                        unstaged = listOf(GitChangeFile("a.txt", 'M')),
                        untracked = listOf(GitChangeFile("b.txt", 'U')),
                    ),
            )

        viewModel.stageAllGit("/home/ubuntu/work/web")
        await { repo.events().contains(Call.StageAll("/home/ubuntu/work/web")) }
        assertTrue(repo.events().contains(Call.StageAll("/home/ubuntu/work/web")))
        assertEquals(
            "批量暂存应覆盖全部",
            emptyList<GitChangeFile>(),
            viewModel.ui.gitDrawer.changes
                ?.staged
                .orEmpty(),
        )

        viewModel.unstageAllGit("/home/ubuntu/work/web")
        await { repo.events().contains(Call.UnstageAll("/home/ubuntu/work/web")) }
        assertTrue(repo.events().contains(Call.UnstageAll("/home/ubuntu/work/web")))
    }

    @Test
    fun `unstageGit 取消暂存后刷新变动分组`() {
        repo.gitTopLevelResult = "/home/ubuntu/work/unstage\n"
        repo.gitListFilesResult = "README.md\u0000"
        repo.gitStatusResult = "A  README.md\u0000"
        viewModel.openGitManagement("/home/ubuntu/work/unstage")
        await {
            viewModel.ui.gitDrawer.changes
                ?.staged
                ?.map { it.path } == listOf("README.md")
        }

        repo.gitStatusResult = "?? README.md\u0000"
        viewModel.unstageGit("/home/ubuntu/work/unstage", "README.md")

        await {
            viewModel.ui.gitDrawer.changes
                ?.untracked
                ?.map { it.path } == listOf("README.md")
        }
        assertEquals(listOf(Staged("/home/ubuntu/work/unstage", "README.md")), repo.unstaged)
    }

    @Test
    fun `重命名条目解析与取消暂存放弃均携带旧路径`() {
        val root = "/home/ubuntu/work/rename"
        repo.gitTopLevelResult = "$root\n"
        repo.gitListFilesResult = "new.txt\u0000old.txt\u0000"
        repo.gitStatusResult = "R  new.txt\u0000old.txt\u0000"
        viewModel.openGitManagement(root)
        await {
            viewModel.ui.gitDrawer.changes
                ?.staged
                ?.singleOrNull()
                ?.originPath == "old.txt"
        }

        repo.gitStatusResult = " D old.txt\u0000?? new.txt\u0000"
        viewModel.unstageGit(root, "new.txt", "old.txt")
        await {
            viewModel.ui.gitDrawer.changes
                ?.untracked
                ?.map { it.path } == listOf("new.txt")
        }
        assertEquals(listOf("old.txt"), repo.unstageOrigins)

        repo.gitStatusResult = ""
        viewModel.discardGit(root, "new.txt", GitChangeKind.STAGED, "old.txt")
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        await {
            repo.events().contains(Call.Discard(root, "new.txt", GitChangeKind.STAGED, "old.txt")) &&
                viewModel.ui.gitDrawer.changes
                    ?.isEmpty == true
        }
        assertEquals(listOf("old.txt"), repo.discardOrigins)
    }

    @Test
    fun `discardGit 二次确认后回退并刷新`() {
        repo.gitTopLevelResult = "/home/ubuntu/work/discard\n"
        repo.gitListFilesResult = "README.md\u0000"
        repo.gitStatusResult = " M README.md\u0000"
        viewModel.openGitManagement("/home/ubuntu/work/discard")
        await {
            viewModel.ui.gitDrawer.changes
                ?.unstaged
                ?.map { it.path } == listOf("README.md")
        }

        viewModel.discardGit("/home/ubuntu/work/discard", "README.md", GitChangeKind.UNSTAGED)
        val confirm = viewModel.ui.dialog as DialogState.Confirm
        assertTrue("回退应为危险确认", confirm.danger)
        assertTrue("确认文案应包含文件路径", confirm.message.contains("README.md"))
        viewModel.onDialogEvent(DialogEvent.Dismiss)
        assertTrue("取消后不应执行放弃", repo.discarded.isEmpty())

        repo.gitStatusResult = ""
        viewModel.discardGit("/home/ubuntu/work/discard", "README.md", GitChangeKind.UNSTAGED)
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        await {
            viewModel.ui.gitDrawer.changes
                ?.isEmpty == true
        }
        assertEquals(
            listOf(Discarded("/home/ubuntu/work/discard", "README.md", GitChangeKind.UNSTAGED)),
            repo.discarded,
        )
    }

    @Test
    fun `showGitDiff 只展示差异内容不展示命令`() {
        repo.gitFileDiffResult = "@@ -1 +1 @@\n-old\n+new"
        viewModel.showGitDiff("/home/ubuntu/work/diff", "src/A.kt", GitChangeKind.UNSTAGED)

        await { viewModel.ui.dialog is DialogState.Output }
        val output = viewModel.ui.dialog as DialogState.Output
        assertEquals("src/A.kt", output.title)
        assertEquals(repo.gitFileDiffResult, output.text)
        assertTrue("差异应以等宽展示", output.monospace)
        assertTrue("标题不应展示命令", !output.title.contains("git diff"))
        assertTrue("正文不应展示命令", !output.text.contains("git diff"))
    }

    @Test
    fun `deleteProject 删除目录后刷新列表`() {
        viewModel.deleteProject("/work/app")

        await { repo.events().contains(Call.ScanProjects(viewModel.workspace)) }
        assertEquals(
            listOf(Call.DeleteProject("/work/app"), Call.ScanProjects(viewModel.workspace)),
            repo.events(),
        )
    }

    @Test
    fun `renameProject 成功后提示 snackbar 并刷新列表`() {
        viewModel.renameProject("/work/app", "site")

        // 等待被断言的后果本身：刷新列表是异步 runTask，snackbar 先于它投递
        await { repo.events().contains(Call.ScanProjects(viewModel.workspace)) }
        assertEquals(
            listOf(Call.RenameProject("/work/app", "/work/site"), Call.ScanProjects(viewModel.workspace)),
            repo.events(),
        )
        assertNull("重命名不应再弹底部半屏", viewModel.ui.dialog)
        assertEquals(app.getString(R.string.project_action_rename_done, "site"), SnackbarManager.lastMessage?.message)
        assertEquals(SnackbarType.SUCCESS, SnackbarManager.lastMessage?.type)
    }

    @Test
    fun `renameProject 失败时提示错误且不刷新列表`() {
        repo.renameError = IllegalStateException("目标目录已存在")

        viewModel.renameProject("/work/app", "site")

        await { SnackbarManager.lastMessage != null }
        assertEquals(listOf(Call.RenameProject("/work/app", "/work/site")), repo.events())
        assertNull("失败也不弹底部半屏", viewModel.ui.dialog)
        assertEquals(
            app.getString(R.string.project_run_failed, "目标目录已存在"),
            SnackbarManager.lastMessage?.message,
        )
        assertEquals(SnackbarType.ERROR, SnackbarManager.lastMessage?.type)
    }

    @Test
    fun `checkGitInstalled 未安装返回 MISSING`() {
        var state: GitState? = null
        repo.gitInstalledStatusResult = "git=0"

        viewModel.checkGitInstalled { state = it }

        await { state != null }
        assertEquals(GitState.MISSING, state)
        assertEquals(listOf(Call.GitInstalledStatus), repo.events())
    }

    @Test
    fun `openGitManagement 定位仓库根并加载带状态的文件树`() {
        repo.gitTopLevelResult = "/home/ubuntu/work/web\n"
        repo.gitListFilesResult = "README.md\u0000src/main.kt\u0000ignored.log\u0000"
        repo.gitStatusResult = "A  src/main.kt\u0000!! ignored.log\u0000"

        viewModel.openGitManagement("/home/ubuntu/work/web")

        await {
            viewModel.ui.gitDrawer.files
                .isNotEmpty() &&
                repo.events().contains(Call.GitStatus("/home/ubuntu/work/web"))
        }
        assertEquals("/home/ubuntu/work/web", viewModel.ui.gitDrawer.repoRoot)
        assertTrue("抽屉应打开", viewModel.ui.drawerOpen)
        assertEquals(
            listOf(
                Call.GitTopLevel("/home/ubuntu/work/web"),
                Call.GitListFiles("/home/ubuntu/work/web"),
                Call.GitStatus("/home/ubuntu/work/web"),
            ),
            repo.events(),
        )
        val nodes =
            viewModel.ui.gitDrawer.files
                .flatten()
                .associateBy { it.path }
        assertEquals('A', nodes.getValue("src/main.kt").status?.marker)
        assertEquals('!', nodes.getValue("ignored.log").status?.marker)
        assertEquals("干净已跟踪文件应标记为 H", 'H', nodes.getValue("README.md").status?.marker)
        assertTrue(viewModel.ui.gitDrawer.statusKnown)
    }

    @Test
    fun `openGitManagement 非仓库目录提示并保留抽屉`() {
        repo.gitTopLevelResult = ""
        repo.listWorkspaceDirsResult = "alpha\nbeta\n"

        viewModel.openGitManagement("/home/ubuntu/work/plain")

        await {
            SnackbarManager.lastMessage != null &&
                viewModel.ui.gitDrawer.workspaceDirs
                    .isNotEmpty()
        }
        assertEquals(app.getString(R.string.terminal_git_not_repo), SnackbarManager.lastMessage?.message)
        assertTrue("非仓库仍保留统一抽屉", viewModel.ui.drawerOpen)
        assertNull(viewModel.ui.gitDrawer.repoRoot)
        assertEquals(
            "非仓库应列出工作区一级目录",
            listOf("alpha", "beta"),
            viewModel.ui.gitDrawer.workspaceDirs
                .map { it.name },
        )
    }

    @Test
    fun `openGitManagement 仓库无跟踪文件时列出工作区目录`() {
        repo.gitTopLevelResult = "/home/ubuntu/work/empty\n"
        repo.gitListFilesResult = ""
        repo.gitStatusResult = ""
        repo.listWorkspaceDirsResult = "alpha\n"

        viewModel.openGitManagement("/home/ubuntu/work/empty")

        await {
            viewModel.ui.gitDrawer.workspaceDirs
                .isNotEmpty()
        }
        assertEquals("/home/ubuntu/work/empty", viewModel.ui.gitDrawer.repoRoot)
        assertEquals(
            listOf("alpha"),
            viewModel.ui.gitDrawer.workspaceDirs
                .map { it.name },
        )
    }

    @Test
    fun `showGitRename 校验路径并执行后刷新文件树`() {
        val root = "/home/ubuntu/work/web"
        repo.gitTopLevelResult = "$root\n"
        repo.gitListFilesResult = "a.txt\u0000"
        repo.gitStatusResult = ""
        viewModel.openGitManagement(root)
        await {
            viewModel.ui.gitDrawer.files
                .any { it.path == "a.txt" }
        }

        viewModel.showGitRename(root, "a.txt")
        val form = viewModel.ui.gitDrawer.let { viewModel.ui.dialog as? DialogState.Form }
        assertTrue("应弹出重命名表单，实际：${viewModel.ui.dialog}", form != null)
        assertEquals("a.txt", form?.fields?.single()?.initial)

        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("")))
        assertTrue("空路径应保留弹窗", viewModel.ui.dialog is DialogState.Form)
        assertEquals(app.getString(R.string.terminal_git_rename_invalid), SnackbarManager.lastMessage?.message)

        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("a.txt")))
        assertTrue("未变化路径应保留弹窗", viewModel.ui.dialog is DialogState.Form)
        assertEquals(app.getString(R.string.terminal_git_rename_unchanged), SnackbarManager.lastMessage?.message)
        assertTrue(repo.events().none { it is Call.RenameFile })

        repo.gitListFilesResult = "dir/b.txt\u0000"
        repo.gitStatusResult = "R  dir/b.txt\u0000a.txt\u0000"
        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("dir/b.txt")))

        await {
            repo.events().contains(Call.RenameFile(root, "a.txt", "dir/b.txt")) &&
                viewModel.ui.gitDrawer.files
                    .flatten()
                    .any { it.path == "dir/b.txt" } &&
                !viewModel.ui.gitDrawer.busy
        }
        assertNull(viewModel.ui.dialog)
        assertEquals(
            'R',
            viewModel.ui.gitDrawer.files
                .flatten()
                .first { it.path == "dir/b.txt" }
                .status
                ?.marker,
        )
    }

    @Test
    fun `confirmGitDelete 需确认后执行并刷新`() {
        val root = "/home/ubuntu/work/web"
        repo.gitTopLevelResult = "$root\n"
        repo.gitListFilesResult = "a.txt\u0000"
        repo.gitStatusResult = ""
        viewModel.openGitManagement(root)
        await {
            viewModel.ui.gitDrawer.files
                .any { it.path == "a.txt" }
        }

        viewModel.confirmGitDelete(root, "a.txt")
        val confirm = viewModel.ui.dialog as? DialogState.Confirm
        assertTrue("删除应弹确认，实际：${viewModel.ui.dialog}", confirm != null)
        assertTrue("删除应为危险确认", confirm!!.danger)
        assertTrue("确认文案应包含路径", confirm.message.contains("a.txt"))
        viewModel.onDialogEvent(DialogEvent.Dismiss)
        assertTrue("取消不应删除", repo.events().none { it is Call.DeleteFile })

        repo.gitListFilesResult = ""
        repo.gitStatusResult = "D  a.txt\u0000"
        viewModel.confirmGitDelete(root, "a.txt")
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        await {
            repo.events().contains(Call.DeleteFile(root, "a.txt")) &&
                viewModel.ui.gitDrawer.changes
                    ?.staged
                    ?.map { it.path } == listOf("a.txt") &&
                !viewModel.ui.gitDrawer.busy
        }
        val deleted =
            viewModel.ui.gitDrawer.files
                .flatten()
                .single { it.path == "a.txt" }
        assertEquals('D', deleted.status?.marker)
        assertTrue(viewModel.ui.gitDrawer.statusKnown)
        assertNull(viewModel.ui.dialog)
    }

    private fun List<GitFileNode>.flatten(): List<GitFileNode> =
        flatMap {
            if (it.isDir) it.children.flatten() else listOf(it)
        }

    @Test
    fun `Git变动加载失败仍打开抽屉并提示`() {
        repo.gitTopLevelResult = "/home/ubuntu/work/web\n"
        repo.gitListFilesResult = "README.md\u0000"
        repo.gitStatusError = IllegalStateException("boom")

        viewModel.openGitManagement("/home/ubuntu/work/web")

        await { SnackbarManager.lastMessage != null }
        assertTrue("抽屉应打开", viewModel.ui.drawerOpen)
        assertEquals("/home/ubuntu/work/web", viewModel.ui.gitDrawer.repoRoot)
        assertTrue(
            "文件树应已加载",
            viewModel.ui.gitDrawer.files
                .isNotEmpty(),
        )
        assertNull("变动失败时保持未加载", viewModel.ui.gitDrawer.changes)
        assertFalse("状态失败后应标记为未知", viewModel.ui.gitDrawer.statusKnown)
        assertTrue("状态失败不应残留加载中", !viewModel.ui.gitDrawer.loading && !viewModel.ui.gitDrawer.busy)
        assertNull(
            "状态未知时文件不应挂状态",
            viewModel.ui.gitDrawer.files
                .single()
                .status,
        )
    }

    @Test
    fun `刷新时状态读取失败清理旧变动并标记状态未知`() {
        repo.gitTopLevelResult = "/home/ubuntu/work/web\n"
        repo.gitListFilesResult = "README.md\u0000"
        repo.gitStatusResult = "M  README.md\u0000"
        viewModel.openGitManagement("/home/ubuntu/work/web")
        await {
            viewModel.ui.gitDrawer.statusKnown &&
                viewModel.ui.gitDrawer.changes
                    ?.staged
                    ?.isNotEmpty() == true
        }

        repo.gitStatusError = IllegalStateException("boom")
        viewModel.refreshGitDrawer()

        await {
            !viewModel.ui.gitDrawer.busy &&
                !viewModel.ui.gitDrawer.loading &&
                !viewModel.ui.gitDrawer.statusKnown
        }
        assertNull("状态失败应清理旧变动", viewModel.ui.gitDrawer.changes)
        assertEquals(
            listOf("README.md"),
            viewModel.ui.gitDrawer.files
                .map { it.path },
        )
        assertNull(
            "状态未知时文件不应挂状态",
            viewModel.ui.gitDrawer.files
                .single()
                .status,
        )
    }

    @Test
    fun `空仓库暂存并提交后刷新文件树与变动分组`() {
        repo.gitTopLevelResult = "/home/ubuntu/work/web\n"
        repo.gitListFilesResult = ""
        repo.gitStatusResult = "?? README.md\u0000"
        viewModel.openGitManagement("/home/ubuntu/work/web")
        await {
            viewModel.ui.gitDrawer.changes
                ?.untracked
                ?.map { it.path } == listOf("README.md")
        }
        val initial =
            viewModel.ui.gitDrawer.files
                .single()
        assertEquals("README.md", initial.path)
        assertEquals('?', initial.status?.marker)
        assertTrue(viewModel.ui.gitDrawer.statusKnown)

        repo.gitStatusResult = "A  README.md\u0000"
        viewModel.stageGit("/home/ubuntu/work/web", "README.md")
        await {
            viewModel.ui.gitDrawer.changes
                ?.staged
                ?.map { it.path } == listOf("README.md")
        }

        // 提交完成后仓库有了受版本管理文件：刷新结果改写为已提交状态
        repo.gitListFilesResult = "README.md\u0000"
        repo.gitStatusResult = ""
        viewModel.ui.gitDrawer = viewModel.ui.gitDrawer.copy(commitMessage = "init")
        viewModel.showGitChanges("/home/ubuntu/work/web")
        viewModel.onDialogEvent(DialogEvent.ChangeSetConfirmed(listOf("README.md"), ChangeSetMode.COMMIT, "init"))
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        await {
            viewModel.ui.gitDrawer.files
                .isNotEmpty() &&
                viewModel.ui.gitDrawer.changes
                    ?.isEmpty == true
        }
        assertEquals(
            listOf("README.md"),
            viewModel.ui.gitDrawer.files
                .map { it.path },
        )
        assertEquals(listOf("init"), repo.commitMessages)
    }

    @Test
    fun `已有远端地址时直接推送`() {
        repo.gitRemoteUrlResult = "https://example.com/repo.git\n"

        viewModel.gitPush("/home/ubuntu/work/web")

        await { repo.events().contains(Call.ScanProjects(viewModel.workspace)) }
        assertEquals(
            listOf(
                Call.GitRemoteUrl("/home/ubuntu/work/web"),
                Call.GitPush("/home/ubuntu/work/web"),
                Call.ScanProjects(viewModel.workspace),
            ),
            repo.events(),
        )
    }

    @Test
    fun `未配置远端时弹窗输入地址后添加远端并推送`() {
        repo.gitRemoteUrlResult = ""
        viewModel.gitPush("/home/ubuntu/work/web")
        await { viewModel.ui.dialog is DialogState.Form }

        // 空地址保留弹窗并提示，不发起推送
        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("   ")))
        assertEquals(listOf(Call.GitRemoteUrl("/home/ubuntu/work/web")), repo.events())
        assertTrue(viewModel.ui.dialog is DialogState.Form)
        assertEquals(app.getString(R.string.project_git_remote_need_url), SnackbarManager.lastMessage?.message)

        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf(" git@github.com:me/repo.git ")))
        await { repo.events().contains(Call.ScanProjects(viewModel.workspace)) }
        assertEquals(
            listOf(
                Call.GitRemoteUrl("/home/ubuntu/work/web"),
                Call.GitPushToRemote("/home/ubuntu/work/web", "git@github.com:me/repo.git"),
                Call.ScanProjects(viewModel.workspace),
            ),
            repo.events(),
        )
        assertTrue("确认后应关闭输入弹窗", viewModel.ui.dialog is DialogState.Output)
    }

    @Test
    fun `gitInit 执行后刷新项目列表`() {
        viewModel.gitInit("/home/ubuntu/work/web")

        await { repo.events().contains(Call.ScanProjects(viewModel.workspace)) }
        assertTrue("应执行 git init", repo.events().contains(Call.GitInit("/home/ubuntu/work/web")))
    }

    @Test
    fun `生成发布包前签名缺失则弹窗且不构建`() {
        repo.releaseSigningResult = "SIGNING=0\nDETAIL=未找到 signingConfigs.release 签名配置"
        var started = false
        val project = Projects.Project("app", "Android · Gradle")

        viewModel.checkReleaseSigning(project) { started = true }

        await { viewModel.ui.projectMenu != null }
        assertFalse("缺签名不应进入构建", started)
        val menu = viewModel.ui.projectMenu!!
        assertEquals("app", menu.project.name())
        assertEquals(
            listOf(ProjectMenuKeys.SIGNING_CANCEL, ProjectMenuKeys.SIGNING_GENERATE),
            menu.items.map { it.key },
        )
        assertEquals(setOf(ProjectMenuKeys.SIGNING_GENERATE), menu.warningKeys)
        assertTrue("菜单应说明缺失原因", menu.message.orEmpty().contains("未找到 signingConfigs.release 签名配置"))
        assertEquals(
            listOf(Call.ReleaseSigningCheck(Projects.projectDir(viewModel.workspace, project))),
            repo.events(),
        )
    }

    @Test
    fun `签名就绪或判断不了时直接构建`() {
        var started = 0
        repo.releaseSigningResult = "SIGNING=1"
        viewModel.checkReleaseSigning(Projects.Project("app", "Android · Gradle")) { started++ }
        await { started == 1 }

        repo.reset()
        repo.releaseSigningResult = "SIGNING=?"
        viewModel.checkReleaseSigning(Projects.Project("app", "Android · Gradle")) { started++ }
        await { started == 2 }
        assertNull("判断不了时不拦构建", viewModel.ui.projectMenu)
    }

    @Test
    fun `缺签名弹窗选先生成签名提示开发中`() {
        repo.releaseSigningResult = "SIGNING=0"
        viewModel.checkReleaseSigning(Projects.Project("app", "Android · Gradle")) {}
        await { viewModel.ui.projectMenu != null }

        viewModel.onProjectMenuAction(ProjectMenuKeys.SIGNING_GENERATE)

        assertEquals(app.getString(R.string.project_coming_soon), SnackbarManager.lastMessage?.message)
        assertNull("提示后关闭菜单", viewModel.ui.projectMenu)
    }

    @Test
    fun `缺签名弹窗选放弃直接关闭且不提示`() {
        repo.releaseSigningResult = "SIGNING=0"
        viewModel.checkReleaseSigning(Projects.Project("app", "Android · Gradle")) {}
        await { viewModel.ui.projectMenu != null }

        viewModel.onProjectMenuAction(ProjectMenuKeys.SIGNING_CANCEL)

        assertNull(viewModel.ui.projectMenu)
        assertNull(SnackbarManager.lastMessage)
    }

    // ---------------- 构建环境预检 ----------------

    @Test
    fun `缺 JDK 时弹窗且不启动构建`() {
        repo.buildEnvStatusResult = "DIR=1\nJDK=0\nMVNW=1\nMVN=0\nGRADLEW=0\ngradle9=0"
        var started = false
        val project = Projects.Project("svc", "Spring Boot · Maven")

        viewModel.ensureBuildEnv(project) { started = true }

        await { viewModel.ui.dialog is DialogState.Confirm }
        assertFalse("缺 JDK 不应启动构建", started)
        val dialog = viewModel.ui.dialog as DialogState.Confirm
        assertEquals(app.getString(R.string.build_env_missing_title), dialog.title)
        assertTrue("正文应列出缺失的 JDK", dialog.message.contains(app.getString(R.string.build_env_jdk)))
        assertEquals(app.getString(R.string.build_env_missing_install), dialog.confirmLabel)
        assertEquals(
            listOf(Call.BuildEnvStatus(Projects.projectDir(viewModel.workspace, project))),
            repo.events(),
        )
    }

    @Test
    fun `有 wrapper 时 JDK 就绪直接启动`() {
        repo.buildEnvStatusResult = "DIR=1\nJDK=1\nMVNW=1\nMVN=0\nGRADLEW=0\ngradle9=0"
        var started = 0

        viewModel.ensureBuildEnv(Projects.Project("svc", "Maven")) { started++ }

        await { started == 1 }
        assertNull("环境就绪不应弹窗", viewModel.ui.dialog)
    }

    @Test
    fun `无 wrapper 且未装 Maven 时提示安装 Maven 3`() {
        repo.buildEnvStatusResult = "DIR=1\nJDK=1\nMVNW=0\nMVN=0\nGRADLEW=0\ngradle9=0"

        viewModel.ensureBuildEnv(Projects.Project("svc", "Maven")) {}

        await { viewModel.ui.dialog is DialogState.Confirm }
        val dialog = viewModel.ui.dialog as DialogState.Confirm
        assertTrue(dialog.message.contains(app.getString(R.string.tool_maven3_title)))
    }

    @Test
    fun `Gradle 项目无 gradlew 且未装 Gradle 时提示安装`() {
        repo.buildEnvStatusResult = "DIR=1\nJDK=1\nMVNW=0\nMVN=0\nGRADLEW=0\ngradle9=0"
        var started = false

        viewModel.ensureBuildEnv(Projects.Project("app", "Android · Gradle")) { started = true }

        await { viewModel.ui.dialog is DialogState.Confirm }
        assertFalse(started)
        val dialog = viewModel.ui.dialog as DialogState.Confirm
        assertTrue(dialog.message.contains(app.getString(R.string.tool_gradle9_title)))
    }

    @Test
    fun `Gradle 项目有 gradlew 时无需系统 Gradle`() {
        repo.buildEnvStatusResult = "DIR=1\nJDK=1\nMVNW=0\nMVN=0\nGRADLEW=1\ngradle9=0"
        var started = 0

        viewModel.ensureBuildEnv(Projects.Project("app", "Android · Gradle")) { started++ }

        await { started == 1 }
        assertNull(viewModel.ui.dialog)
    }

    @Test
    fun `预检失败不拦构建`() {
        repo.buildEnvError = IllegalStateException("boom")
        var started = 0

        viewModel.ensureBuildEnv(Projects.Project("svc", "Maven")) { started++ }

        await { started == 1 }
        assertNull("检测失败交给终端脚本兜底", viewModel.ui.dialog)
    }

    @Test
    fun `项目目录不存在时不做安装引导`() {
        repo.buildEnvStatusResult = "DIR=0"
        var started = 0

        viewModel.ensureBuildEnv(Projects.Project("svc", "Maven")) { started++ }

        await { started == 1 }
        assertNull("目录不存在应由终端脚本报告，不弹安装引导", viewModel.ui.dialog)
    }

    @Test
    fun `构建环境弹窗确认后跳去安装`() {
        var installed = false
        viewModel.onOpenBuildInstall = { installed = true }
        repo.buildEnvStatusResult = "DIR=1\nJDK=0\nMVNW=1\nMVN=0"

        viewModel.ensureBuildEnv(Projects.Project("svc", "Maven")) {}
        await { viewModel.ui.dialog is DialogState.Confirm }
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        assertTrue("确认后应触发去安装", installed)
    }

    // ---------------- HyperFrames 新建 ----------------

    @Test
    fun `ensureHyperframes 命令可用时继续流程`() {
        repo.hyperframesStatusResult = "hyperframes=1"
        var ready = false

        viewModel.ensureHyperframes { ready = true }

        await { ready }
        assertNull("命令可用不应提示安装", SnackbarManager.lastMessage)
    }

    @Test
    fun `ensureHyperframes 命令缺失时提示先安装且不继续`() {
        repo.hyperframesStatusResult = "hyperframes=0"
        var ready = false

        viewModel.ensureHyperframes { ready = true }

        await { SnackbarManager.lastMessage != null }
        assertFalse("命令缺失不应进入创建流程", ready)
        assertEquals(
            app.getString(R.string.project_hyperframes_missing),
            SnackbarManager.lastMessage?.message,
        )
        assertEquals(SnackbarType.WARNING, SnackbarManager.lastMessage?.type)
    }

    @Test
    fun `ensureHyperframes 检测失败时同样提示先安装`() {
        repo.hyperframesStatusError = IllegalStateException("boom")
        var ready = false

        viewModel.ensureHyperframes { ready = true }

        await { SnackbarManager.lastMessage != null }
        assertFalse("检测失败不应进入创建流程", ready)
        assertEquals(
            app.getString(R.string.project_hyperframes_missing),
            SnackbarManager.lastMessage?.message,
        )
    }

    @Test
    fun `createHyperframesProject 执行 init 并在完成后刷新列表`() {
        viewModel.workspace = "~/work/"

        viewModel.createHyperframesProject("hello-video")

        await {
            repo.events().contains(Call.CreateHyperframes("~/work/", "hello-video")) &&
                repo.events().contains(Call.ScanProjects("~/work/"))
        }
        assertEquals("应按输入名称执行 init", listOf("hello-video"), repo.hyperframesNames)
        assertEquals(
            listOf(Call.CreateHyperframes("~/work/", "hello-video"), Call.ScanProjects("~/work/")),
            repo.events(),
        )
    }

    // ---------------- 导出 ----------------

    @Test
    fun `导出项目把归档发布到公共下载目录并提示完成`() {
        val archive = exportArchive("/sdcard/Download/backups/demo-20261223-120000.tar.gz")
        repo.exportResult = "${Projects.EXPORT_MARKER}/sdcard/Download/backups/demo-20261223-120000.tar.gz"
        viewModel.storage = storage
        val project = Projects.Project("demo", "Maven")

        viewModel.exportProject(project, false)

        await {
            repo.events().contains(Call.ExportProject(Projects.projectDir(viewModel.workspace, project), false))
        }
        await { viewModel.ui.dialog is DialogState.Output }
        val dialog = viewModel.ui.dialog as DialogState.Output
        assertTrue("弹窗应展示归档路径", dialog.text.contains("demo-20261223-120000.tar.gz"))
        await { downloads.exported.size == 1 }
        assertEquals(StorageBridge.BACKUP_RELATIVE_PATH, downloads.exported.single().second)
        await { SnackbarManager.lastMessage != null }
        assertFalse("发布成功后应删除应用内副本", archive.exists())
        assertEquals(
            app.getString(R.string.project_export_done, Projects.EXPORT_DIR),
            SnackbarManager.lastMessage?.message,
        )
        assertEquals(SnackbarType.SUCCESS, SnackbarManager.lastMessage?.type)
    }

    @Test
    fun `导出成功输出弹窗补打开按钮点击经回调拉起归档`() {
        exportArchive("/sdcard/Download/backups/demo-20261223-120000.tar.gz")
        repo.exportResult = "${Projects.EXPORT_MARKER}/sdcard/Download/backups/demo-20261223-120000.tar.gz"
        viewModel.storage = storage
        var opened: String? = null

        viewModel.exportProject(Projects.Project("demo", "Maven"), false) { opened = it }

        await { (viewModel.ui.dialog as? DialogState.Output)?.openUri != null }
        val dialog = viewModel.ui.dialog as DialogState.Output
        assertEquals("content://downloads/demo-20261223-120000.tar.gz", dialog.openUri)

        viewModel.onDialogEvent(DialogEvent.OpenPressed)
        assertEquals("content://downloads/demo-20261223-120000.tar.gz", opened)
    }

    @Test
    fun `导出归档发布失败时不报成功并保留本地副本`() {
        val archive = exportArchive("/sdcard/Download/backups/demo-20261223-120000.tar.gz")
        repo.exportResult = "${Projects.EXPORT_MARKER}/sdcard/Download/backups/demo-20261223-120000.tar.gz"
        viewModel.storage = storage
        downloads.fail = true

        viewModel.exportProject(Projects.Project("demo", "Maven"), false)

        await { SnackbarManager.lastMessage != null }
        assertEquals(
            app.getString(R.string.project_export_failed),
            SnackbarManager.lastMessage?.message,
        )
        assertEquals(SnackbarType.ERROR, SnackbarManager.lastMessage?.type)
        assertTrue("发布失败应保留本地副本", archive.exists())
    }

    @Test
    fun `导出脚本失败时弹窗展示原因且不提示成功`() {
        repo.exportError = IllegalStateException("未安装 zip")
        viewModel.storage = storage

        viewModel.exportProject(Projects.Project("demo", "Maven"), false)

        await { (viewModel.ui.dialog as? DialogState.Output)?.busy == false }
        val dialog = viewModel.ui.dialog as DialogState.Output
        assertTrue("弹窗应展示失败原因", dialog.text.contains("未安装 zip"))
        assertNull("脚本失败不应提示导出成功", SnackbarManager.lastMessage)
    }

    /** 在应用专属 `/sdcard` 目录造一个导出脚本产出的归档。 */
    private fun exportArchive(guestPath: String): File =
        storage.guestToHost(guestPath)!!.apply {
            parentFile?.mkdirs()
            writeText("archive")
        }

    // ---------------- 测试替身 ----------------

    private class FakeDownloads : DownloadsStore {
        val exported = ArrayList<Triple<File, String, String>>()
        var fail = false

        override fun export(
            source: File,
            relativePath: String,
            mime: String,
        ): Uri? {
            if (fail) return null
            exported.add(Triple(source, relativePath, mime))
            return Uri.parse("content://downloads/${source.name}")
        }

        override fun list(
            relativePath: String,
            namePrefix: String,
            suffix: String,
        ): List<ExportedFile> = emptyList()

        override fun open(uri: Uri): InputStream? = null

        override fun delete(uri: Uri): Boolean = true
    }

    /** 仓库侧结构化事件，按发生顺序记录，供断言调用顺序与参数。 */
    private sealed interface Call {
        data class GitTopLevel(
            val dir: String,
        ) : Call

        data class GitListFiles(
            val dir: String,
        ) : Call

        data class GitStatus(
            val dir: String,
        ) : Call

        data class ListWorkspaceDirs(
            val dir: String,
        ) : Call

        data class GitFileDiff(
            val dir: String,
            val path: String,
            val kind: GitChangeKind,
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

        data class RenameFile(
            val dir: String,
            val path: String,
            val newPath: String,
        ) : Call

        data class DeleteFile(
            val dir: String,
            val path: String,
        ) : Call

        data class CommitSelection(
            val dir: String,
            val message: String,
            val selectedPaths: Set<String>,
        ) : Call

        data class GitRemoteUrl(
            val dir: String,
        ) : Call

        data class GitPush(
            val dir: String,
        ) : Call

        data class GitPushToRemote(
            val dir: String,
            val url: String,
        ) : Call

        data class GitInit(
            val dir: String,
        ) : Call

        data class DeleteProject(
            val dir: String,
        ) : Call

        data class RenameProject(
            val from: String,
            val to: String,
        ) : Call

        data class ScanProjects(
            val workspace: String?,
        ) : Call

        data object GitInstalledStatus : Call

        data object HyperframesStatus : Call

        data class CreateHyperframes(
            val workspace: String?,
            val name: String,
        ) : Call

        data object AgentsStatus : Call

        data class ReleaseSigningCheck(
            val dir: String,
        ) : Call

        data class BuildEnvStatus(
            val dir: String,
        ) : Call

        data class ExportProject(
            val dir: String,
            val zip: Boolean,
        ) : Call
    }

    private data class Staged(
        val dir: String,
        val path: String,
    )

    private data class Discarded(
        val dir: String,
        val path: String,
        val kind: GitChangeKind,
    )

    /** 记录调用顺序的 fake repository；未覆盖的方法会抛错，避免误调真实 IO。 */
    private class FakeRepository(
        context: Context,
    ) : ProjectRepository(context) {
        private val recorded = ConcurrentLinkedQueue<Call>()
        var gitStatusResult: String = ""
        var gitStatusError: Exception? = null
        var gitInstalledStatusResult: String = ""
        var gitTopLevelResult: String = ""
        var gitListFilesResult: String = ""
        var listWorkspaceDirsResult: String = ""
        var releaseSigningResult: String = "SIGNING=1"
        var buildEnvStatusResult: String = "DIR=1\nJDK=1\nMVNW=1\nMVN=1\nGRADLEW=1\ngradle9=1"
        var buildEnvError: Exception? = null
        var exportResult: String = ""
        var exportError: Exception? = null
        var gitFileDiffResult: String = ""
        val staged = ArrayList<Staged>()
        val unstaged = ArrayList<Staged>()
        val discarded = ArrayList<Discarded>()
        val unstageOrigins = ArrayList<String?>()
        val discardOrigins = ArrayList<String?>()
        val commitMessages = ArrayList<String>()
        val commitSelections = ArrayList<Set<String>>()
        var commitError: Exception? = null
        var renameError: Exception? = null
        var hyperframesStatusResult: String = "hyperframes=1"
        var hyperframesStatusError: Exception? = null
        val hyperframesNames = ArrayList<String>()

        fun reset() {
            recorded.clear()
            gitStatusError = null
            buildEnvError = null
            exportError = null
            staged.clear()
            unstaged.clear()
            discarded.clear()
            unstageOrigins.clear()
            discardOrigins.clear()
            commitMessages.clear()
            commitSelections.clear()
            commitError = null
            renameError = null
            gitFileDiffResult = ""
            hyperframesStatusResult = "hyperframes=1"
            hyperframesStatusError = null
            hyperframesNames.clear()
        }

        /** 按发生顺序返回结构化事件。 */
        fun events(): List<Call> = ArrayList(recorded)

        private fun record(
            event: Call,
            result: String = "",
        ): String {
            recorded.add(event)
            return result
        }

        override fun gitStatus(dir: String): String {
            recorded.add(Call.GitStatus(dir))
            gitStatusError?.let { throw it }
            return gitStatusResult
        }

        override fun renameFile(
            dir: String,
            path: String,
            newPath: String,
        ): String = record(Call.RenameFile(dir, path, newPath))

        override fun deleteFile(
            dir: String,
            path: String,
        ): String = record(Call.DeleteFile(dir, path))

        var gitRemoteUrlResult: String = ""

        override fun gitRemoteUrl(dir: String): String = record(Call.GitRemoteUrl(dir), gitRemoteUrlResult)

        override fun gitPush(
            dir: String,
            onLine: Consumer<String>?,
        ): String = record(Call.GitPush(dir))

        override fun gitPushToRemote(
            dir: String,
            url: String,
            onLine: Consumer<String>?,
        ): String = record(Call.GitPushToRemote(dir, url))

        override fun gitTopLevel(dir: String): String = record(Call.GitTopLevel(dir), gitTopLevelResult)

        override fun gitListFiles(dir: String): String = record(Call.GitListFiles(dir), gitListFilesResult)

        override fun listWorkspaceDirs(dir: String): String = record(Call.ListWorkspaceDirs(dir), listWorkspaceDirsResult)

        override fun gitInit(
            dir: String,
            onLine: Consumer<String>?,
        ): String = record(Call.GitInit(dir))

        override fun gitFileDiff(
            dir: String,
            path: String,
            kind: GitChangeKind,
        ): String = record(Call.GitFileDiff(dir, path, kind), gitFileDiffResult)

        override fun stage(
            dir: String,
            path: String,
        ): String {
            staged.add(Staged(dir, path))
            return record(Call.Stage(dir, path))
        }

        override fun stageAll(dir: String): String = record(Call.StageAll(dir))

        override fun unstage(
            dir: String,
            path: String,
            originPath: String?,
        ): String {
            unstaged.add(Staged(dir, path))
            unstageOrigins.add(originPath)
            return record(Call.Unstage(dir, path, originPath))
        }

        override fun unstageAll(dir: String): String = record(Call.UnstageAll(dir))

        override fun discard(
            dir: String,
            path: String,
            kind: GitChangeKind,
            originPath: String?,
        ): String {
            discarded.add(Discarded(dir, path, kind))
            discardOrigins.add(originPath)
            return record(Call.Discard(dir, path, kind, originPath))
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
            val result = record(Call.CommitSelection(dir, message, selectedPaths))
            commitError?.let { throw it }
            return result
        }

        override fun deleteProject(
            dir: String,
            onLine: Consumer<String>?,
        ): String = record(Call.DeleteProject(dir))

        override fun renameProject(
            from: String,
            to: String,
            onLine: Consumer<String>?,
        ): String {
            val result = record(Call.RenameProject(from, to))
            renameError?.let { throw it }
            return result
        }

        override fun scanProjects(workspace: String?): String = record(Call.ScanProjects(workspace))

        override fun gitInstalledStatus(): String = record(Call.GitInstalledStatus, gitInstalledStatusResult)

        override fun hyperframesStatus(): String {
            recorded.add(Call.HyperframesStatus)
            hyperframesStatusError?.let { throw it }
            return hyperframesStatusResult
        }

        override fun createHyperframes(
            workspace: String?,
            name: String,
            onLine: Consumer<String>?,
        ): String {
            hyperframesNames.add(name)
            return record(Call.CreateHyperframes(workspace, name))
        }

        override fun agentsStatus(): String = record(Call.AgentsStatus)

        override fun releaseSigningCheck(dir: String): String = record(Call.ReleaseSigningCheck(dir), releaseSigningResult)

        override fun buildEnvStatus(dir: String): String {
            recorded.add(Call.BuildEnvStatus(dir))
            buildEnvError?.let { throw it }
            return buildEnvStatusResult
        }

        override fun exportProject(
            dir: String,
            zip: Boolean,
            onLine: Consumer<String>?,
        ): String {
            val result = record(Call.ExportProject(dir, zip), exportResult)
            exportError?.let { throw it }
            return result
        }
    }
}
