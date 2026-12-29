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
package cn.qqtheme.pocketenv.project.ui

import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.host.AppHost
import cn.qqtheme.pocketenv.host.Navigator
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDir
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.ui.GitDrawerAction
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.util.ToGuestPath
import java.util.function.Consumer

/** 项目台 Git 回调适配：把 Git 抽屉动作、文件操作与可用性检查转发给 ViewModel/导航。 */
class GitCallbackAdapter(
    private val host: AppHost,
    private val navigator: Navigator,
    private val viewModel: ProjectViewModel,
) {
    private val ui get() = viewModel.ui
    private val activity get() = host.activity

    fun onGitAction(key: String) {
        // 设置入口不依赖仓库根目录，先于 root 解析处理
        if (key == GitDrawerAction.SETTINGS) {
            navigator.openSettings(tab = 1, openGitConfig = true)
            return
        }
        val root = ui.gitDrawer.repoRoot ?: return
        // 任务名/日志用仓库目录名，便于区分同页多个项目
        val name = root.trimEnd('/').substringAfterLast('/')
        when (key) {
            GitDrawerAction.REFRESH -> viewModel.refreshGitDrawer()
            GitDrawerAction.COMMIT -> viewModel.showGitChanges(root)
            GitDrawerAction.PULL -> gitPull(root)
            GitDrawerAction.PUSH -> gitPush(root)
            GitDrawerAction.LOG -> startGitLog(name, root)
            else -> SnackbarManager.error(activity.getString(R.string.terminal_git_unknown_action, key))
        }
    }

    fun onGitDiff(
        path: String,
        kind: GitChangeKind,
    ) {
        val root = ui.gitDrawer.repoRoot ?: return
        viewModel.showGitDiff(root, path, kind)
    }

    fun onGitStage(path: String) {
        val root = ui.gitDrawer.repoRoot ?: return
        viewModel.stageGit(root, path)
    }

    fun onGitUnstage(
        path: String,
        originPath: String?,
    ) {
        val root = ui.gitDrawer.repoRoot ?: return
        viewModel.unstageGit(root, path, originPath)
    }

    fun onGitDiscard(
        path: String,
        kind: GitChangeKind,
        originPath: String?,
    ) {
        val root = ui.gitDrawer.repoRoot ?: return
        viewModel.discardGit(root, path, kind, originPath)
    }

    fun onOpenGitFile(path: String) {
        val root = ui.gitDrawer.repoRoot ?: return
        navigator.openEditor(ToGuestPath.join(root, path), path)
    }

    fun onGitRename(path: String) {
        val root = ui.gitDrawer.repoRoot ?: return
        viewModel.showGitRename(root, path)
    }

    fun onGitDelete(path: String) {
        val root = ui.gitDrawer.repoRoot ?: return
        viewModel.confirmGitDelete(root, path)
    }

    fun onGitQueryChange(query: String) {
        // 输入变化即清空上次命中：旧关键字的结果不再展示，等待停顿后重新搜索
        ui.gitDrawer = ui.gitDrawer.copy(search = ui.gitDrawer.search.withQuery(query))
    }

    fun onGitSearch(query: String) {
        viewModel.searchGitContent(query)
    }

    /** 点击空态工作区目录：切换到该目录的 Git 分组（仓库展示文件树，非仓库提示可初始化）。 */
    fun onGitWorkspaceDir(dir: GitWorkspaceDir) {
        viewModel.openGitManagement(dir.path)
    }

    /** git 已装则拉取远端更新；未装则引导安装。 */
    fun gitPull(dir: String) {
        ensureGit(Runnable { viewModel.gitPull(dir) })
    }

    /** git 已装则推送本地提交；未装则引导安装。 */
    fun gitPush(dir: String) {
        ensureGit(Runnable { viewModel.gitPush(dir) })
    }

    /** Git 历史记录：拉取最近提交日志，弹窗逐行展示。 */
    fun startGitLog(
        name: String,
        dir: String,
    ) {
        ensureGit(Runnable { viewModel.startGitLog(name, dir) })
    }

    /** 删除确认链的最终动作：真正执行删除。 */
    fun doDelete(
        name: String,
        dir: String,
    ) {
        deleteProject(name, dir)
    }

    /** 真正删除项目目录并刷新列表。 */
    fun deleteProject(
        name: String,
        dir: String,
    ) {
        viewModel.deleteProject(dir)
    }

    /** 检测 git 安装状态：已装关引导弹窗，确认未装且允许提示时弹窗；检测失败不弹。 */
    fun refreshGit(promptIfMissing: Boolean) = viewModel.refreshGit(promptIfMissing, ConsentSection.needsConsent())

    /** git 已装则执行 onReady；未装或检测失败均弹窗引导去设置页安装。 */
    fun ensureGit(onReady: Runnable) = viewModel.ensureGit(ConsentSection.needsConsent(), onReady)

    /** 检测 git 是否已安装，结果回调到 UI 线程。 */
    fun checkGitInstalled(callback: Consumer<GitState>) = viewModel.checkGitInstalled { state -> callback.accept(state) }

    /** 弹出「git 未安装」引导弹窗；首次同意未决时不覆盖同意弹窗。 */
    fun showGitMissingDialog() = viewModel.showGitMissingDialog(ConsentSection.needsConsent())

    /** 「去安装」：先关弹窗，再带环境 Tab 打开设置页。 */
    fun openSettingsForGit() {
        viewModel.dismissGitMissingDialog()
        navigator.openSettings(1)
    }

    /** 「去安装」：关闭构建环境弹窗后带环境 Tab 打开设置页（Maven/Gradle/JDK 都在常用工具）。 */
    fun openSettingsForBuild() {
        viewModel.dismissBuildEnvDialog()
        navigator.openSettings(1)
    }
}
