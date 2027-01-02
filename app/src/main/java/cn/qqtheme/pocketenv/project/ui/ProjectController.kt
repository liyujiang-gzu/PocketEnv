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

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.acp.ProcessStarter
import cn.qqtheme.pocketenv.api.InstallFlowApi
import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.host.AppExit
import cn.qqtheme.pocketenv.host.AppHost
import cn.qqtheme.pocketenv.host.AppRestart
import cn.qqtheme.pocketenv.host.Navigator
import cn.qqtheme.pocketenv.host.TerminalRoute
import cn.qqtheme.pocketenv.project.model.DispatchTask
import cn.qqtheme.pocketenv.project.model.TaskGroup
import cn.qqtheme.pocketenv.project.ui.DispatchController
import cn.qqtheme.pocketenv.project.ui.DispatchState
import cn.qqtheme.pocketenv.runtime.container.ProotProcessStarter
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.runtime.container.RootfsArchive
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.shared.model.DispatchWorktree
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDir
import cn.qqtheme.pocketenv.shared.model.LaunchAction
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Shell
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.acpLaunchCommand
import cn.qqtheme.pocketenv.shared.model.launchCommand
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.state.InstallCallbacks
import cn.qqtheme.pocketenv.shared.state.InstallPhase
import cn.qqtheme.pocketenv.shared.state.LocalArchiveInfo
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.title
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.function.Consumer

/**
 * 项目台 + 首次安装/初始化流程的业务逻辑宿主（单 Activity 下承接原 ProjectActivity）。
 *
 * <p>根目的地由 [MainNavHost] 承载；splash 只在宿主首载时安装一次（OnboardingController）。
 * 系统意图（装 APK、权限页）与跨页导航经 [AppHost]/[Navigator] 编排。
 */
class ProjectController(
    private val host: AppHost,
    private val navigator: Navigator,
    private val viewModel: ProjectViewModel,
    /** 首次安装/初始化向导能力（由 onboarding 实现，与 ProjectViewModel 共享状态）。 */
    private val installFlow: InstallFlowApi,
    /** 进程启动器：用于派活时在 proot guest 内拉起 ACP 智能体。 */
    private val processStarter: ProcessStarter = ProotProcessStarter(host.context),
) : WorkbenchCallbacks,
    InstallCallbacks {
    companion object {
        private const val TAG = "PocketEnv"

        /** 无法从 SAF Uri 取目录名时的导入目录名。 */
        private const val IMPORT_FALLBACK_NAME = "imported"
    }

    private val activity get() = host.activity
    val ui get() = viewModel.ui
    val installUi get() = installFlow.installUi

    private val installHandlers = InstallHandlers(host, installFlow)
    private val gitCallbacks = GitCallbackAdapter(host, navigator, viewModel)
    private val sessionDrawer =
        SessionDrawer(host, viewModel) { name, command, dir, session, newSession, action ->
            enterTerminal(name, command, dir, session, newSession, action)
        }

    /** 用户可见的工作区路径（未解析，如 ~/work/）。 */
    val workspace: String? get() = viewModel.workspace

    /** 是否已进入项目启动台：安装流程未挂 toolbar，不应填充右上角菜单。 */
    private var hubReady = false

    /** 项目台/安装向导返回键回调；仅在根目的地显示时 enabled，离开即禁用（交还 Navigation 返回）。 */
    private var backCallback: androidx.activity.OnBackPressedCallback? = null

    /** 最近一次返回拦截门控值：首帧直接进项目台时门控早于 callback 创建，创建时按它初始化。 */
    private var backInterceptEnabled = false

    /** 派活控制器：封装 ACP 会话状态机。 */
    private val dispatchController =
        DispatchController(
            processStarter = processStarter,
            scope = host.lifecycleScope,
            onStateChange = ::onDispatchStateChange,
        )

    /** 当前派活任务 id：状态机回调据此更新任务列表。 */
    private var dispatchTaskId: String? = null

    /** 任务 id 序号：同一秒内多次派活也保持唯一。 */
    private var dispatchTaskSeq = 0

    /** 项目分支读取协程。 */
    private var dispatchBranchesJob: Job? = null

    private var rootfsRef: Rootfs? = null

    private fun rootfs(): Rootfs {
        val r = rootfsRef
        return if (r == null) {
            Rootfs(activity).also { rootfsRef = it }
        } else {
            r
        }
    }

    /** 首帧渲染依据：rootfs 已就绪且初始化完成（[hubVisible] 的初始值，构造期只读一次）。 */
    private val rootfsPrepared =
        run {
            val r = rootfs()
            r.isInstalled() && !r.isSetupPending()
        }

    init {
        // 已解压但初始化未完成：首帧直接停在权限步骤，避免先闪一帧选源页
        if (!rootfsPrepared && rootfs().isSetupPending()) installUi.phase = InstallPhase.PERMISSIONS
    }

    /** 是否展示项目台（而非安装向导）；由 [MainNavHost] 观察，决定渲染哪页。
     *
     *  <p>初始值直接取 [rootfsPrepared]：已装好的环境首帧就是项目台，
     *  不再先闪一帧安装向导（`onCreate` 要等首次组合后才会设置状态）。
     */
    var hubVisible by androidx.compose.runtime.mutableStateOf(rootfsPrepared)
        private set

    /** 首次 onResume 由 showHub 完成首扫，跳过以免重复扫描；后续返回时刷新列表。 */
    private var firstResume = true

    /** 由宿主在根目的地组合时调用（替代 onCreate）：判断状态并挂载对应 Compose 页。 */
    fun onCreate() {
        viewModel.installUi = installFlow.installUi
        viewModel.loadPersistedTasks()
        host.lifecycleScope.launch {
            val info =
                withContext(Dispatchers.IO) {
                    RootfsArchive(activity)
                        .locate()
                        ?.let { LocalArchiveInfo(it.name, it.length()) }
                }
            installUi.localArchive = info
        }
        installFlow.onSetupDone = {
            rootfs().clearSetupPending()
            showHub()
        }
        installFlow.onStartRootfsInstall = { sourceIndex, customUrl, customSha256 ->
            install(sourceIndex, customUrl, customSha256)
        }
        ensureBackCallback()
        installFlow.onExitApp = { finish() }
        installFlow.onCancelExit = { AppExit.exit(activity, host.terminalSessionApi) }
        viewModel.onInstalled = { installFlow.refreshPermissions() }
        viewModel.onOpenGitInstall = { gitCallbacks.openSettingsForGit() }
        viewModel.onOpenBuildInstall = { gitCallbacks.openSettingsForBuild() }
        // 每次启动检查一次新版本（守卫保证仅首次调用生效）：根入口覆盖项目台与终端恢复两条首帧路径
        viewModel.checkUpdateOnStartup()
        val r = rootfs()
        if (r.isInstalled()) {
            if (r.isSetupPending()) showSetup() else showHub()
            if (ConsentSection.needsConsent()) showConsent()
            return
        }
        showInstall()
        if (ConsentSection.needsConsent()) showConsent()
    }

    /** 由宿主在回到项目台时调用（替代 onResume）：同步真实权限状态 + 重扫。 */
    fun onResume() {
        if (installUi.phase == InstallPhase.PERMISSIONS) installFlow.refreshPermissions()
        if (firstResume) {
            firstResume = false
        } else if (hubReady) {
            gitCallbacks.refreshGit(false)
            refreshSshState()
            sessionDrawer.refreshSessions()
            // 从后台回来时静默重扫项目列表，并顺带刷新仍可见的 Git 抽屉
            onVisible()
        }
    }

    /**
     * 项目页重新可见（如从编辑器/设置返回）时调用：静默重扫项目列表，
     * 加载完成后替换列表；抽屉仍打开时顺带刷新 Git 分组。
     */
    fun onVisible() {
        if (hubReady && hubVisible) {
            viewModel.refreshProjects(workspace, silent = true)
            viewModel.checkUnpersistedBackups()
        }
        if (!ui.drawerOpen) return
        viewModel.openGitManagement(ui.gitDir ?: Projects.resolveWorkspace(workspace), silent = true)
    }

    /** rootfs 已就绪：挂载 Compose 项目台。 */
    fun showHub() {
        hubReady = true
        hubVisible = true
        host.lifecycleScope.launch { viewModel.loadWorkspace() }
        ensureBackCallback()
        refreshAgents()
        refreshProjects()
        gitCallbacks.refreshGit(true)
        refreshSshState()
        sessionDrawer.refreshSessions()
        viewModel.checkUnpersistedBackups()
    }

    /**
     * 注册根目的地（项目台/安装向导）的返回键回调：拦截与否由 [setBackInterceptEnabled] 随栈顶门控。
     * 项目台返回键等同右上角「退出」，安装向导返回键等同右上角「取消」，都直接弹 AppExit 退出确认。
     */
    private fun ensureBackCallback() {
        if (backCallback != null) return
        val act = host.activity as androidx.activity.ComponentActivity
        val cb =
            object : androidx.activity.OnBackPressedCallback(backInterceptEnabled) {
                override fun handleOnBackPressed() {
                    if (hubVisible) {
                        viewModel.showExitConfirm { AppExit.exit(activity, host.terminalSessionApi) }
                    } else {
                        installFlow.onCancelInstall()
                    }
                }
            }
        act.onBackPressedDispatcher.addCallback(act, cb)
        backCallback = cb
    }

    /** 按当前目的地门控根目的地返回拦截：仅在栈顶为项目根目的地（项目台或安装向导）时启用。 */
    fun setBackInterceptEnabled(enabled: Boolean) {
        backInterceptEnabled = enabled
        backCallback?.isEnabled = enabled
    }

    /** 安装向导：默认停在选源阶段。 */
    private fun showInstall() {
        hubVisible = false
        installUi.phase = InstallPhase.SOURCE
        installUi.speedTestState.quickStart = true
    }

    /** rootfs 已解压但初始化未完成（应用被杀/重启）：从权限步骤继续。 */
    private fun showSetup() {
        hubVisible = false
        installUi.phase = InstallPhase.PERMISSIONS
        installUi.status = ""
        installUi.progress = 0f
        installUi.indeterminate = false
        installFlow.refreshPermissions()
    }

    /** 委托 VM 编排首启同意弹窗。 */
    private fun showConsent() {
        val r = rootfs()
        viewModel.showConsent(r.isInstalled() && !r.isSetupPending(), Runnable { finish() })
    }

    // ================================================================ 顶栏菜单回调

    /** 已实现模板的唯一来源：既决定菜单警告色（键集合），也决定点击后的动作。 */
    private val templateActions: Map<String, () -> Unit> =
        mapOf(
            ProjectTemplateKeys.IMPORT to { onImportProject() },
            ProjectTemplateKeys.VUE to { showNewVue3NameDialog() },
            ProjectTemplateKeys.ANDROID to { showNewAndroidNameDialog() },
            ProjectTemplateKeys.HYPERFRAMES to { showNewHyperframesDialog() },
        )

    /** 从 SD 卡导入项目到工作区。 */
    fun onImportProject() {
        host.importLauncher.launch(StorageBridge.treePickerIntent())
    }

    /** 目录选择结果：递归复制到工作区，完成后刷新项目列表。 */
    fun handleImportTreePicked(uri: Uri) {
        val name = StorageBridge.importRootName(uri) ?: IMPORT_FALLBACK_NAME
        val dest = uniqueImportDir(name)
        viewModel.showDialog(
            DialogState.Output(
                activity.getString(R.string.project_import_title),
                activity.getString(R.string.project_import_busy),
                false,
                true,
            ),
        )
        host.lifecycleScope.launch {
            try {
                val count =
                    withContext(Dispatchers.IO) {
                        StorageBridge(activity.applicationContext).importTree(uri, dest)
                    }
                viewModel.clearDialog()
                SnackbarManager.success(activity.getString(R.string.project_import_done, count))
                refreshProjects()
            } catch (error: Exception) {
                viewModel.clearDialog()
                SnackbarManager.error(activity.getString(R.string.project_import_failed, error.message ?: error.toString()))
            }
        }
    }

    override fun onEditWorkspace() {
        editWorkspace()
    }

    override fun onSelectTab(tab: ProjectTab) {
        viewModel.ui.activeTab = tab
        if (tab == ProjectTab.DISPATCH) ensureDispatchProject()
    }

    override fun onDispatchProject(projectName: String) {
        viewModel.ui.dispatch.projectName = projectName
        val project = viewModel.ui.projects.firstOrNull { it.name() == projectName } ?: return
        loadDispatchBranches(project)
    }

    override fun onDispatchAgent(agentId: String) {
        viewModel.ui.dispatch.agentId = agentId
    }

    override fun onDispatchBaseBranch(branch: String) {
        viewModel.ui.dispatch.baseBranch = branch
    }

    override fun onDispatchTaskChange(task: String) {
        viewModel.ui.dispatch.task = task
    }

    /** 进入派活页时确保选中项目并读取其分支基线。 */
    private fun ensureDispatchProject() {
        val ui = viewModel.ui
        val dispatch = ui.dispatch
        val project =
            ui.projects.firstOrNull { it.name() == dispatch.projectName }
                ?: ui.projects.firstOrNull()
                ?: return
        if (dispatch.projectName != project.name()) dispatch.projectName = project.name()
        loadDispatchBranches(project)
    }

    /** 读取项目本地分支与当前分支，默认选中当前分支（失败则首个分支）。 */
    private fun loadDispatchBranches(project: Projects.Project) {
        dispatchBranchesJob?.cancel()
        val dispatch = viewModel.ui.dispatch
        dispatch.branchesLoading = true
        val dir = projectDir(project)
        dispatchBranchesJob =
            host.lifecycleScope.launch {
                try {
                    val (branches, current) =
                        withContext(Dispatchers.IO) {
                            val list = DispatchWorktree.parseBranches(viewModel.repository.gitBranches(dir))
                            val currentBranch =
                                runCatching {
                                    DispatchWorktree.parseCurrentBranch(viewModel.repository.gitCurrentBranch(dir))
                                }.getOrNull()
                            list to currentBranch
                        }
                    if (viewModel.ui.dispatch.projectName == project.name()) {
                        dispatch.branches = branches
                        dispatch.baseBranch =
                            current?.takeIf { it in branches } ?: branches.firstOrNull().orEmpty()
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    if (viewModel.ui.dispatch.projectName == project.name()) {
                        dispatch.branches = emptyList()
                        dispatch.baseBranch = ""
                    }
                } finally {
                    dispatch.branchesLoading = false
                }
            }
    }

    /** 派活：按基线分支创建 worktree 后，在 worktree 目录拉起所选智能体的 ACP 会话。 */
    override fun onDispatchStart() {
        val ui = viewModel.ui
        val dispatch = ui.dispatch
        if (dispatch.preparing || dispatch.running) return
        val project = ui.projects.firstOrNull { it.name() == dispatch.projectName } ?: ui.projects.firstOrNull() ?: return
        val tool =
            ui.installedAgents.firstOrNull { it.id() == dispatch.agentId && it.acpLaunchCommand() != null }
                ?: ui.installedAgents.firstOrNull { it.acpLaunchCommand() != null }
                ?: return
        val command = tool.acpLaunchCommand() ?: return
        val task = dispatch.task.trim()
        if (task.isEmpty()) return
        val baseBranch = dispatch.baseBranch.ifBlank { dispatch.branches.firstOrNull().orEmpty() }
        if (baseBranch.isBlank()) {
            SnackbarManager.error(activity.getString(R.string.pade_dispatch_no_branch))
            return
        }
        val projectDir = projectDir(project)
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val branch = DispatchWorktree.branchName(timestamp)
        val worktreeDir = DispatchWorktree.worktreeDir(workspace, project.name(), branch)
        val taskId = nextTaskId(timestamp)
        val createdAt = System.currentTimeMillis()

        // 先停止现有会话（若有），并把旧任务标记为已停止，再进入新任务准备
        val previousId = dispatchTaskId
        if (dispatchController.isActive()) {
            dispatchController.stop()
            if (previousId != null) {
                val stoppedTask =
                    ui.tasks
                        .firstOrNull { it.id == previousId && it.group == TaskGroup.RUN }
                        ?.copy(group = TaskGroup.DONE, stopped = true)
                if (stoppedTask != null) {
                    ui.tasks = ui.tasks.map { if (it.id == stoppedTask.id) stoppedTask else it }
                    viewModel.persistTask(stoppedTask)
                }
            }
        }
        dispatchTaskId = null

        dispatch.preparing = true
        dispatch.error = null
        host.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    viewModel.repository.createDispatchWorktree(projectDir, baseBranch, branch, worktreeDir)
                }
                dispatch.preparing = false
                val newTask =
                    DispatchTask(
                        id = taskId,
                        title = DispatchWorktree.taskTitle(task),
                        task = task,
                        projectName = project.name(),
                        agentId = tool.id(),
                        agentName = tool.title(activity),
                        workflow = activity.getString(R.string.pade_task_workflow_free),
                        branch = branch,
                        baseBranch = baseBranch,
                        worktreeDir = worktreeDir,
                        group = TaskGroup.RUN,
                        createdAt = createdAt,
                    )
                ui.tasks = listOf(newTask) + ui.tasks
                viewModel.persistTask(newTask)
                dispatchTaskId = taskId
                dispatch.task = ""
                dispatchController.start(project, tool, command, task, worktreeDir)
                ui.activeTab = ProjectTab.TASKS
                ui.taskFilter = TaskFilter.RUN
            } catch (error: Exception) {
                dispatch.preparing = false
                dispatch.error = error.message ?: error.toString()
                SnackbarManager.error(
                    activity.getString(
                        R.string.pade_dispatch_worktree_failed,
                        error.message ?: error.toString(),
                    ),
                )
            }
        }
    }

    override fun onDispatchStop() {
        if (viewModel.ui.dispatch.preparing) return
        val stopped = dispatchController.stop()
        if (stopped) {
            updateCurrentTask { it.copy(group = TaskGroup.DONE, stopped = true) }
        }
    }

    override fun onTaskFilter(filter: TaskFilter) {
        viewModel.ui.taskFilter = filter
    }

    override fun onTaskOpen(taskId: String) {
        viewModel.ui.selectedTaskId = taskId
    }

    override fun onTaskClose() {
        viewModel.ui.selectedTaskId = null
    }

    /** 同秒内重复派活时避让已存在的任务 id（含重启后从数据库恢复的任务）。 */
    private fun nextTaskId(timestamp: String): String {
        var id: String
        do {
            id = "task-" + timestamp + "-" + (++dispatchTaskSeq)
        } while (ui.tasks.any { it.id == id })
        return id
    }

    /** 更新当前派活任务快照并持久化；流式事件用节流写入，终态默认立即落库。 */
    private fun updateCurrentTask(
        throttled: Boolean = false,
        transform: (DispatchTask) -> DispatchTask,
    ) {
        val id = dispatchTaskId ?: return
        val current = viewModel.ui.tasks.firstOrNull { it.id == id } ?: return
        val updated = transform(current)
        viewModel.ui.tasks =
            viewModel.ui.tasks.map {
                if (it.id == id) updated else it
            }
        if (throttled) {
            viewModel.persistTaskThrottled(updated)
        } else {
            viewModel.persistTask(updated)
        }
    }

    /** 派活状态机回调：将状态同步到 [DispatchUiState] 与当前任务快照。 */
    private fun onDispatchStateChange(state: DispatchState) {
        val dispatch = viewModel.ui.dispatch
        when (state) {
            is DispatchState.Idle -> {
                dispatch.running = false
                dispatch.error = null
            }
            is DispatchState.Spawning -> {
                dispatch.preparing = false
                dispatch.running = true
                dispatch.error = null
                dispatch.events = emptyList()
                updateCurrentTask { it.copy(group = TaskGroup.RUN, events = emptyList(), error = null) }
            }
            is DispatchState.Running -> {
                dispatch.running = true
                dispatch.error = null
                dispatch.events = state.events
                updateCurrentTask(throttled = true) {
                    it.copy(group = TaskGroup.RUN, events = state.events, error = null)
                }
            }
            is DispatchState.Finished -> {
                dispatch.running = false
                dispatch.error = null
                val events = state.events + state.finishedEvent
                dispatch.events = events
                updateCurrentTask { it.copy(group = TaskGroup.REVIEW, events = events, error = null) }
            }
            is DispatchState.Error -> {
                dispatch.running = false
                dispatch.error = state.message
                dispatch.events = state.events
                updateCurrentTask { it.copy(group = TaskGroup.WAIT, events = state.events, error = state.message) }
            }
        }
    }

    override fun onCloneProject() {
        viewModel.showCloneDialog(::cloneProject)
    }

    override fun onNewProject() {
        viewModel.showNewProjectMenu(templateActions.keys)
    }

    override fun onNewProjectTemplate(key: String) {
        viewModel.selectNewProjectTemplate(key, templateActions)
    }

    override fun onNewProjectMenuDismiss() {
        viewModel.dismissNewProjectMenu()
    }

    override fun onProjectLongClick(project: Projects.Project) {
        viewModel.openProjectMenu(project) { key, target ->
            handleOpenWithAction(key, target, projectDir(target))
        }
    }

    override fun onProjectMenuAction(key: String) {
        viewModel.onProjectMenuAction(key)
    }

    override fun onProjectMenuDismiss() {
        viewModel.dismissProjectMenu()
    }

    /** 项目目录（guest 绝对路径）：工作区 + 项目名。 */
    private fun projectDir(project: Projects.Project): String = Projects.projectDir(workspace, project)

    /** 以指定 Agent 在项目目录打开终端；同名会话已存在时由终端页复用。 */
    private fun launchAgent(
        project: Projects.Project,
        agent: Toolbox.Tool,
    ) {
        val dir = projectDir(project)
        enterTerminal(
            project.name() + " · " + agent.title(activity),
            "cd " + Shell.quote(dir) + " && " + agent.launchCommand(),
            dir,
        )
    }

    fun onProjectRun(project: Projects.Project) = startProjectTask(project, release = false)

    /** 生成发布包：与 debug 一致走一次性终端；Android 先确认 release 签名，Maven/Gradle 先预检构建环境。 */
    fun onGenerateRelease(project: Projects.Project) = startProjectTask(project, release = true)

    /**
     * 运行/发布统一入口：按项目类型取脚本后开一次性终端。
     *
     * <p>Maven/Gradle（含 Android）先预检 JDK 与 wrapper/工具，缺失时弹「去安装」而不进终端；
     * 签名检查只对 Android 发布生效，Maven 的 jar 与 Vite 的 dist 不涉及 APK 签名。
     */
    private fun startProjectTask(
        project: Projects.Project,
        release: Boolean,
    ) {
        val dir = projectDir(project)
        val launch = if (release) Projects.releaseLaunch(project, dir) else Projects.runLaunch(project, dir)
        val start =
            Runnable {
                enterTerminal(
                    project.name() + " · " + launch.label,
                    launch.script,
                    dir,
                    action = launch.action,
                )
            }
        val afterEnvCheck =
            Runnable {
                if (Projects.needsSigningCheck(project, release)) {
                    viewModel.checkReleaseSigning(project) { start.run() }
                } else {
                    start.run()
                }
            }
        if (Projects.needsBuildEnvCheck(project)) {
            viewModel.ensureBuildEnv(project, afterEnvCheck)
        } else {
            afterEnvCheck.run()
        }
    }

    override fun onOpenTerminal() {
        // 独立打开终端：不注入 cd 命令（bash -lc 执行完会退出），仅把工作区作为 Git 管理目录。
        enterTerminal(null, null, Projects.resolveWorkspace(workspace))
    }

    override fun onOpenSettings() {
        // 不指定分区：回到上次停留的 tab，保留滚动位置
        navigator.openSettings()
    }

    override fun onOpenUpdate() {
        viewModel.showUpdateDialog { url -> openUrl(url) }
    }

    private fun openUrl(url: String) {
        try {
            host.startActivity(Intent(Intent.ACTION_VIEW).setData(url.toUri()))
        } catch (error: Exception) {
            SnackbarManager.error(activity.getString(R.string.settings_open_link_failed, url))
        }
    }

    /** 导出成功弹窗点「打开」：ACTION_VIEW 拉起系统文件管理器/归档应用查看归档，无处理应用时提示。 */
    private fun openExported(uri: String) {
        try {
            val data = uri.toUri()
            host.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(data, activity.contentResolver.getType(data) ?: "*/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
        } catch (error: Exception) {
            SnackbarManager.error(activity.getString(R.string.project_export_open_failed))
        }
    }

    override fun onRestartEnvironment() {
        viewModel.showRestartConfirm {
            dispatchController.stop()
            AppRestart.restart(activity, host.terminalSessionApi, host.restartTarget)
        }
    }

    override fun onExit() {
        viewModel.showExitConfirm {
            dispatchController.stop()
            AppExit.exit(activity, host.terminalSessionApi)
        }
    }

    /** 重置环境：停掉服务与会话，删除 rootfs 后重建页面，走「未安装」首次流程。 */
    fun resetEnvironment() {
        dispatchController.stop()
        val service = host.terminalSessionApi
        if (service != null) {
            service.setOnExit(null)
            service.exit()
        }
        viewModel.runTask(
            "rootfs-reset",
            {
                rootfs().delete()
                ""
            },
            onDone = {
                // 重启 MainActivity 而非 recreate：同进程内存态不清理，重置不会生效。
                // 不带设置页 tab：新宿主根目的地按「未安装」展示安装向导。
                activity.startActivity(AppRestart.restartIntent(activity, host.restartTarget))
            },
            onError = { error ->
                SnackbarManager.error(activity.getString(R.string.terminal_delete_failed, error.message))
            },
        )
    }

    /** 导入目标目录：工作区/目录名；重名时追加序号。 */
    private fun uniqueImportDir(name: String): File {
        val base = rootfs().hostPath(Projects.resolveWorkspace(workspace))
        var candidate = File(base, name)
        var index = 2
        while (candidate.exists()) {
            candidate = File(base, "$name-$index")
            index++
        }
        return candidate
    }

    /** 在 guest 工作区下 git clone 仓库为项目，完成后刷新列表。 */
    private fun cloneProject(url: String) {
        val dir = Projects.resolveWorkspace(workspace)
        gitCallbacks.ensureGit(Runnable { viewModel.cloneProject(dir, url) })
    }

    /** 输入 Vue 3 项目名，校验通过后创建骨架并 git init。 */
    private fun showNewVue3NameDialog() {
        viewModel.showNewVue3NameDialog { createVue3Project(it) }
    }

    /** 解压 assets 里的 Vue 3 模板到 guest 暂存区，再搬进工作区并 git init。 */
    fun createVue3Project(name: String) {
        gitCallbacks.ensureGit(Runnable { viewModel.createVue3Project(name, rootfs()) })
    }

    /** 输入 Android 项目名，校验通过后创建骨架并 git init。 */
    private fun showNewAndroidNameDialog() {
        viewModel.showNewAndroidNameDialog { createAndroidProject(it) }
    }

    /** 解压 assets 里的 Android 模板到 guest 暂存区，再搬进工作区并 git init。 */
    fun createAndroidProject(name: String) {
        gitCallbacks.ensureGit(Runnable { viewModel.createAndroidProject(name, rootfs()) })
    }

    /** 确认 hyperframes 命令可用后输入 HyperFrames 项目名，校验通过后创建。 */
    private fun showNewHyperframesDialog() {
        viewModel.ensureHyperframes {
            viewModel.showNewHyperframesNameDialog { createHyperframesProject(it) }
        }
    }

    /** 在工作区执行 `hyperframes init <name>` 创建项目。 */
    fun createHyperframesProject(name: String) {
        viewModel.createHyperframesProject(name)
    }

    /** 后台检测已安装的 AI Agent（只跑 AI Agent 分区的状态命令，轻量）。 */
    fun refreshAgents() = viewModel.refreshAgents()

    /** 扫描工作区下的项目并刷新 Compose 列表。 */
    fun refreshProjects() = viewModel.refreshProjects(workspace)

    /** 项目上下文菜单的动作分发：把菜单项 key 映射到具体执行动作。 */
    private fun handleOpenWithAction(
        key: String,
        project: Projects.Project,
        dir: String,
    ) {
        when {
            key == ProjectMenuKeys.RUN -> onProjectRun(project)
            key == ProjectMenuKeys.GENERATE_RELEASE -> onGenerateRelease(project)
            key == ProjectMenuKeys.RETRY_AGENTS -> refreshAgents()
            key == ProjectMenuKeys.GIT_MANAGE -> gitCallbacks.ensureGit(Runnable { viewModel.openGitManagement(dir) })
            key == ProjectMenuKeys.GIT_INIT ->
                gitCallbacks.ensureGit(Runnable { viewModel.showGitInitConfirm(project.name()) { viewModel.gitInit(dir) } })
            key == ProjectMenuKeys.SETTINGS -> onOpenSettings()
            key == ProjectMenuKeys.EXPORT ->
                viewModel.openExportMenu(project) { zip ->
                    viewModel.exportProject(project, zip) { uri -> openExported(uri) }
                }
            key == ProjectMenuKeys.RENAME -> viewModel.showRenameProjectDialog(project.name(), dir)
            key.startsWith(ProjectMenuKeys.AGENT_PREFIX) -> {
                val agent = viewModel.installedAgents[key.removePrefix(ProjectMenuKeys.AGENT_PREFIX)]
                if (agent != null) launchAgent(project, agent)
            }
            key == ProjectMenuKeys.DELETE -> viewModel.confirmDeleteProject(project.name(), dir) { name, d -> doDelete(name, d) }
        }
    }

    /** git 已装则拉取远端更新；未装则引导安装。 */
    fun gitPull(dir: String) = gitCallbacks.gitPull(dir)

    /** git 已装则推送本地提交；未装则引导安装。 */
    fun gitPush(dir: String) = gitCallbacks.gitPush(dir)

    /** Git 历史记录：拉取最近提交日志，弹窗逐行展示。 */
    fun startGitLog(
        name: String,
        dir: String,
    ) = gitCallbacks.startGitLog(name, dir)

    /** 删除确认链的最终动作：真正执行删除。 */
    fun doDelete(
        name: String,
        dir: String,
    ) = gitCallbacks.doDelete(name, dir)

    /** 真正删除项目目录并刷新列表。 */
    fun deleteProject(
        name: String,
        dir: String,
    ) = gitCallbacks.deleteProject(name, dir)

    // ================================================================ Git 可用性

    /** 检测 git 安装状态：已装关引导弹窗，确认未装且允许提示时弹窗；检测失败不弹。 */
    fun refreshGit(promptIfMissing: Boolean) = gitCallbacks.refreshGit(promptIfMissing)

    /** 经会话接口同步 SSH 运行状态到 UI。 */
    private fun refreshSshState() {
        val service = host.terminalSessionApi
        ui.sshRunning = service != null && service.isSshRunning()
    }

    /** git 已装则执行 onReady；未装或检测失败均弹窗引导去设置页安装。 */
    fun ensureGit(onReady: Runnable) = gitCallbacks.ensureGit(onReady)

    /** 检测 git 是否已安装，结果回调到 UI 线程。 */
    fun checkGitInstalled(callback: Consumer<GitState>) = gitCallbacks.checkGitInstalled(callback)

    /** 弹出「git 未安装」引导弹窗；首次同意未决时不覆盖同意弹窗。 */
    fun showGitMissingDialog() = gitCallbacks.showGitMissingDialog()

    /** 编辑工作区路径：弹窗输入，确认后持久化并刷新列表。 */
    private fun editWorkspace() {
        viewModel.showWorkspaceDialog()
    }

    /** 进入终端：command 为空则开普通会话，否则在指定目录执行该命令（拉起 agent）。 */
    fun enterTerminal(
        name: String?,
        command: String?,
        dir: String? = null,
        session: Int? = null,
        newSession: Boolean = false,
        action: LaunchAction = LaunchAction.NONE,
    ) {
        navigator.navigateToTerminal(
            TerminalRoute(
                name = name,
                command = command,
                dir = dir,
                session = session,
                newSession = newSession,
                action = action,
            ),
        )
    }

    // ================================================================ 首次安装流程

    override fun onStartInstall(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) = installHandlers.onStartInstall(sourceIndex, customUrl, customSha256)

    override fun onCancelInstall() = installHandlers.onCancelInstall()

    override fun showCancelConfirm() = installHandlers.showCancelConfirm()

    override fun onRetryInstall() = installHandlers.onRetryInstall()

    override fun onAutoStartInstall() {
        installFlow.onAutoStartInstall()
    }

    override fun onAptSourceSelected(mirrorId: String) = installHandlers.onAptSourceSelected(mirrorId)

    override fun onInstallTools() = installHandlers.onInstallTools()

    override fun onSkipTools() = installHandlers.onSkipTools()

    override fun onChangeAptSource() = installHandlers.onChangeAptSource()

    override fun onRequestNotification() = installHandlers.onRequestNotification()

    override fun onRequestBattery() = installHandlers.onRequestBattery()

    override fun onGrantUbuntu() = installHandlers.onGrantUbuntu()

    override fun onContinuePermissions() = installHandlers.onContinuePermissions()

    override fun onPickAgent(agentId: String?) = installHandlers.onPickAgent(agentId)

    override fun onToggleNode() = installHandlers.onToggleNode()

    override fun onTogglePython() = installHandlers.onTogglePython()

    override fun onInstallEnvBundle() = installHandlers.onInstallEnvBundle()

    override fun onSkipEnvBundle() = installHandlers.onSkipEnvBundle()

    override fun onDrawerChanged(open: Boolean) = sessionDrawer.onDrawerChanged(open)

    override fun onOpenDrawer() = sessionDrawer.onOpenDrawer()

    override fun onSwitchSession(index: Int) = sessionDrawer.onSwitchSession(index)

    override fun onNewSession() = sessionDrawer.onNewSession()

    override fun onStopSession(index: Int) = sessionDrawer.onStopSession(index)

    /** 刷新会话列表抽屉快照：经 [cn.qqtheme.pocketenv.api.TerminalSessionApi] 读取同进程会话（项目台不绑定服务）。 */
    fun refreshSessions() = sessionDrawer.refreshSessions()

    override fun onGitAction(key: String) = gitCallbacks.onGitAction(key)

    override fun onGitDiff(
        path: String,
        kind: GitChangeKind,
    ) = gitCallbacks.onGitDiff(path, kind)

    override fun onGitStage(path: String) = gitCallbacks.onGitStage(path)

    override fun onGitUnstage(
        path: String,
        originPath: String?,
    ) = gitCallbacks.onGitUnstage(path, originPath)

    override fun onGitDiscard(
        path: String,
        kind: GitChangeKind,
        originPath: String?,
    ) = gitCallbacks.onGitDiscard(path, kind, originPath)

    override fun onOpenGitFile(path: String) = gitCallbacks.onOpenGitFile(path)

    override fun onGitRename(path: String) = gitCallbacks.onGitRename(path)

    override fun onGitDelete(path: String) = gitCallbacks.onGitDelete(path)

    override fun onGitQueryChange(query: String) = gitCallbacks.onGitQueryChange(query)

    override fun onGitSearch(query: String) = gitCallbacks.onGitSearch(query)

    /** 点击空态工作区目录：切换到该目录的 Git 分组（仓库展示文件树，非仓库提示可初始化）。 */
    override fun onGitWorkspaceDir(dir: GitWorkspaceDir) = gitCallbacks.onGitWorkspaceDir(dir)

    override fun onDialogEvent(event: DialogEvent) {
        viewModel.onDialogEvent(event)
        installHandlers.onDialogEvent(event)
    }

    /** 下载并解压 Ubuntu rootfs（由 OnboardingViewModel 触发）。 */
    fun install(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) = viewModel.install(rootfs(), sourceIndex, customUrl, customSha256)

    private fun finish() {
        host.finish()
    }
}
