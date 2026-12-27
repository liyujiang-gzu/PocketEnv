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

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.InstallFlowApi
import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.host.AppExit
import cn.qqtheme.pocketenv.host.AppHost
import cn.qqtheme.pocketenv.host.AppRestart
import cn.qqtheme.pocketenv.host.Navigator
import cn.qqtheme.pocketenv.host.TerminalRoute
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.runtime.container.RootfsArchive
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDir
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Shell
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.launchCommand
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.state.InstallCallbacks
import cn.qqtheme.pocketenv.shared.state.InstallPhase
import cn.qqtheme.pocketenv.shared.state.LocalArchiveInfo
import cn.qqtheme.pocketenv.shared.ui.GitDrawerAction
import cn.qqtheme.pocketenv.shared.ui.TerminalSupport
import cn.qqtheme.pocketenv.shared.ui.components.SessionItem
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.title
import cn.qqtheme.pocketenv.shared.util.AndroidCompat
import cn.qqtheme.pocketenv.shared.util.ToGuestPath
import com.termux.terminal.TerminalSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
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
) : ProjectHubCallbacks,
    InstallCallbacks {
    companion object {
        private const val TAG = "PocketEnv"

        /** 无法从 SAF Uri 取目录名时的导入目录名。 */
        private const val IMPORT_FALLBACK_NAME = "imported"
    }

    private val activity get() = host.activity
    val ui get() = viewModel.ui
    val installUi get() = installFlow.installUi

    /** 用户可见的工作区路径（未解析，如 ~/work/）。 */
    val workspace: String? get() = viewModel.workspace

    /** 是否已进入项目启动台：安装流程未挂 toolbar，不应填充右上角菜单。 */
    private var hubReady = false

    /** 项目台/安装向导返回键回调；仅在根目的地显示时 enabled，离开即禁用（交还 Navigation 返回）。 */
    private var backCallback: androidx.activity.OnBackPressedCallback? = null

    /** 最近一次返回拦截门控值：首帧直接进项目台时门控早于 callback 创建，创建时按它初始化。 */
    private var backInterceptEnabled = false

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
        viewModel.onOpenGitInstall = { openSettingsForGit() }
        viewModel.onOpenBuildInstall = { openSettingsForBuild() }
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
            refreshGit(false)
            refreshSshState()
            refreshRunningAgents()
            refreshSessions()
            // 从后台回来时静默重扫项目列表，并顺带刷新仍可见的 Git 抽屉
            onVisible()
        }
    }

    /**
     * 项目页重新可见（如从编辑器/设置返回）时调用：静默重扫项目列表，
     * 加载完成后替换列表；抽屉仍打开时顺带刷新 Git 分组。
     */
    fun onVisible() {
        if (hubReady && hubVisible) viewModel.refreshProjects(workspace, silent = true)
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
        refreshGit(true)
        refreshSshState()
        refreshRunningAgents()
        refreshSessions()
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
        val type = project.type()
        val launch = if (release) Projects.releaseLaunch(project, dir) else Projects.runLaunch(project, dir)
        val start =
            Runnable {
                enterTerminal(project.name() + " · " + launch.label, launch.script, dir, installAfterBuild = launch.installApk)
            }
        val afterEnvCheck =
            Runnable {
                if (Projects.needsSigningCheck(type, release)) {
                    viewModel.checkReleaseSigning(project) { start.run() }
                } else {
                    start.run()
                }
            }
        if (Projects.needsBuildEnvCheck(type)) {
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

    override fun onOpenPro() {
        navigator.openPro()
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
        viewModel.showRestartConfirm { AppRestart.restart(activity, host.terminalSessionApi, host.restartTarget) }
    }

    override fun onExit() {
        viewModel.showExitConfirm { AppExit.exit(activity, host.terminalSessionApi) }
    }

    /** 重置环境：停掉服务与会话，删除 rootfs 后重建页面，走「未安装」首次流程。 */
    fun resetEnvironment() {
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
        ensureGit(Runnable { viewModel.cloneProject(dir, url) })
    }

    /** 输入 Vue 3 项目名，校验通过后创建骨架并 git init。 */
    private fun showNewVue3NameDialog() {
        viewModel.showNewVue3NameDialog { createVue3Project(it) }
    }

    /** 解压 assets 里的 Vue 3 模板到 guest 暂存区，再搬进工作区并 git init。 */
    fun createVue3Project(name: String) {
        ensureGit(Runnable { viewModel.createVue3Project(name, rootfs()) })
    }

    /** 输入 Android 项目名，校验通过后创建骨架并 git init。 */
    private fun showNewAndroidNameDialog() {
        viewModel.showNewAndroidNameDialog { createAndroidProject(it) }
    }

    /** 解压 assets 里的 Android 模板到 guest 暂存区，再搬进工作区并 git init。 */
    fun createAndroidProject(name: String) {
        ensureGit(Runnable { viewModel.createAndroidProject(name, rootfs()) })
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
            key == ProjectMenuKeys.GIT_MANAGE -> ensureGit(Runnable { viewModel.openGitManagement(dir) })
            key == ProjectMenuKeys.GIT_INIT ->
                ensureGit(Runnable { viewModel.showGitInitConfirm(project.name()) { viewModel.gitInit(dir) } })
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

    // ================================================================ Git 可用性

    /** 检测 git 安装状态：已装关引导弹窗，确认未装且允许提示时弹窗；检测失败不弹。 */
    fun refreshGit(promptIfMissing: Boolean) = viewModel.refreshGit(promptIfMissing, ConsentSection.needsConsent())

    /** 经会话接口同步 SSH 运行状态到 UI。 */
    private fun refreshSshState() {
        val service = host.terminalSessionApi
        ui.sshRunning = service != null && service.isSshRunning()
    }

    /** 同步「已启动运行中」的智能体：终端会话名以「 · <智能体标题>」结尾且仍在运行。 */
    private fun refreshRunningAgents() {
        val runningNames =
            host.terminalSessionApi
                ?.sessions()
                .orEmpty()
                .filter { it.isRunning() }
                .map { it.mSessionName }
        ui.runningAgents = matchRunningAgents(runningNames, Toolbox.projectAgents().map { it.title(activity) })
    }

    /** git 已装则执行 onReady；未装或检测失败均弹窗引导去设置页安装。 */
    fun ensureGit(onReady: Runnable) = viewModel.ensureGit(ConsentSection.needsConsent(), onReady)

    /** 检测 git 是否已安装，结果回调到 UI 线程。 */
    fun checkGitInstalled(callback: Consumer<GitState>) = viewModel.checkGitInstalled { state -> callback.accept(state) }

    /** 弹出「git 未安装」引导弹窗；首次同意未决时不覆盖同意弹窗。 */
    fun showGitMissingDialog() = viewModel.showGitMissingDialog(ConsentSection.needsConsent())

    /** 「去安装」：先关弹窗，再带环境 Tab 打开设置页。 */
    private fun openSettingsForGit() {
        viewModel.dismissGitMissingDialog()
        navigator.openSettings(1)
    }

    /** 「去安装」：关闭构建环境弹窗后带环境 Tab 打开设置页（Maven/Gradle/JDK 都在常用工具）。 */
    private fun openSettingsForBuild() {
        viewModel.dismissBuildEnvDialog()
        navigator.openSettings(1)
    }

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
        installAfterBuild: Boolean = false,
    ) {
        navigator.navigateToTerminal(
            TerminalRoute(
                name = name,
                command = command,
                dir = dir,
                session = session,
                newSession = newSession,
                installAfterBuild = installAfterBuild,
            ),
        )
    }

    // ================================================================ 首次安装流程

    override fun onStartInstall(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) {
        installFlow.onStartInstall(sourceIndex, customUrl, customSha256)
    }

    override fun onCancelInstall() {
        installFlow.onCancelInstall()
    }

    override fun showCancelConfirm() {
        installFlow.onCancelInstall()
    }

    override fun onRetryInstall() {
        installFlow.onRetryInstall()
    }

    override fun onAptSourceSelected(mirrorId: String) {
        installFlow.onAptSourceSelected(mirrorId)
    }

    override fun onInstallTools() {
        installFlow.onInstallTools()
    }

    override fun onSkipTools() {
        installFlow.onSkipTools()
    }

    override fun onChangeAptSource() {
        installFlow.onChangeAptSource()
    }

    override fun onRequestNotification() {
        if (AndroidCompat.requestNotificationPermission(activity, 0xFF02)) return
        installFlow.refreshPermissions()
    }

    @SuppressLint("BatteryLife")
    override fun onRequestBattery() {
        try {
            host.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    .setData("package:${activity.packageName}".toUri()),
            )
        } catch (error: Exception) {
            SnackbarManager.error(activity.getString(R.string.project_permissions_open_failed))
        }
    }

    override fun onGrantUbuntu() {
        installFlow.onGrantUbuntu()
    }

    override fun onContinuePermissions() {
        installFlow.onContinuePermissions()
    }

    override fun onPickAgent(agentId: String?) {
        installFlow.onPickAgent(agentId)
    }

    override fun onToggleNode() {
        installFlow.onToggleNode()
    }

    override fun onTogglePython() {
        installFlow.onTogglePython()
    }

    override fun onInstallEnvBundle() {
        installFlow.onInstallEnvBundle()
    }

    override fun onSkipEnvBundle() {
        installFlow.onSkipEnvBundle()
    }

    override fun onDrawerChanged(open: Boolean) {
        ui.drawerOpen = open
        if (open) {
            // 物理打开时静默重载当前跟踪目录（原地刷新，保留文件树与提交信息）：
            // 项目菜单打开时是项目目录，未指定时回退工作区；职责与终端页按当前会话目录加载一致
            viewModel.openGitManagement(ui.gitDir ?: Projects.resolveWorkspace(workspace), silent = true)
        }
    }

    override fun onOpenDrawer() {
        refreshSessions()
        ui.drawerOpen = true
    }

    override fun onSwitchSession(index: Int) {
        val sessions = host.terminalSessionApi?.sessions() ?: return
        if (index !in sessions.indices) return
        ui.drawerOpen = false
        enterTerminal(null, null, null, index)
    }

    override fun onNewSession() {
        ui.drawerOpen = false
        // 路由携带 newSession：进入终端后无论现有会话多少都新建并附加
        enterTerminal(null, null, Projects.resolveWorkspace(workspace), newSession = true)
    }

    override fun onStopSession(index: Int) {
        val sessions = host.terminalSessionApi?.sessions() ?: return
        if (index !in sessions.indices) return
        deleteSession(sessions[index])
    }

    /** 结束会话；运行中的会话先经 ViewModel 确认弹窗，避免误终止正在执行的安装或编译。 */
    private fun deleteSession(session: TerminalSession) {
        val api = host.terminalSessionApi ?: return
        if (!session.isRunning()) {
            removeSession(api, session)
            return
        }
        val index = api.sessions().indexOf(session)
        if (index < 0) return
        val label = TerminalSupport.sessionLabel(activity, index + 1, session.mSessionName, session.title)
        viewModel.confirmStopSession(index, label) { stopSessionByIndex(index) }
    }

    /** 确认弹窗后按服务会话列表下标结束会话。 */
    private fun stopSessionByIndex(index: Int) {
        val api = host.terminalSessionApi ?: return
        val sessions = api.sessions()
        if (index in sessions.indices) removeSession(api, sessions[index])
    }

    private fun removeSession(
        api: TerminalSessionApi,
        session: TerminalSession,
    ) {
        api.removeSession(session)
        refreshSessions()
        // 结束最后一个会话：关闭抽屉并留在项目台，不自动进入终端
        if (ui.sessions.isEmpty()) ui.drawerOpen = false
    }

    /** 刷新会话列表抽屉快照：经 [cn.qqtheme.pocketenv.api.TerminalSessionApi] 读取同进程会话（项目台不绑定服务）。 */
    fun refreshSessions() {
        val sessions =
            host.terminalSessionApi
                ?.sessions()
                ?.toList()
                .orEmpty()
        ui.sessions =
            sessions.mapIndexed { index, session ->
                SessionItem(
                    label = TerminalSupport.sessionLabel(activity, index + 1, session.mSessionName, session.title),
                    running = session.isRunning(),
                    // 项目台没有挂载 TerminalView，无法判定「当前」会话
                    current = false,
                )
            }
    }

    override fun onGitAction(key: String) {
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

    override fun onGitDiff(
        path: String,
        kind: GitChangeKind,
    ) {
        val root = ui.gitDrawer.repoRoot ?: return
        viewModel.showGitDiff(root, path, kind)
    }

    override fun onGitStage(path: String) {
        val root = ui.gitDrawer.repoRoot ?: return
        viewModel.stageGit(root, path)
    }

    override fun onGitUnstage(
        path: String,
        originPath: String?,
    ) {
        val root = ui.gitDrawer.repoRoot ?: return
        viewModel.unstageGit(root, path, originPath)
    }

    override fun onGitDiscard(
        path: String,
        kind: GitChangeKind,
        originPath: String?,
    ) {
        val root = ui.gitDrawer.repoRoot ?: return
        viewModel.discardGit(root, path, kind, originPath)
    }

    override fun onOpenGitFile(path: String) {
        val root = ui.gitDrawer.repoRoot ?: return
        navigator.openEditor(ToGuestPath.join(root, path), path)
    }

    override fun onGitRename(path: String) {
        val root = ui.gitDrawer.repoRoot ?: return
        viewModel.showGitRename(root, path)
    }

    override fun onGitDelete(path: String) {
        val root = ui.gitDrawer.repoRoot ?: return
        viewModel.confirmGitDelete(root, path)
    }

    override fun onGitQueryChange(query: String) {
        // 输入变化即清空上次命中：旧关键字的结果不再展示，等待停顿后重新搜索
        ui.gitDrawer = ui.gitDrawer.copy(search = ui.gitDrawer.search.withQuery(query))
    }

    override fun onGitSearch(query: String) {
        viewModel.searchGitContent(query)
    }

    /** 点击空态工作区目录：切换到该目录的 Git 分组（仓库展示文件树，非仓库提示可初始化）。 */
    override fun onGitWorkspaceDir(dir: GitWorkspaceDir) {
        viewModel.openGitManagement(dir.path)
    }

    override fun onDialogEvent(event: DialogEvent) {
        viewModel.onDialogEvent(event)
        installFlow.onDialogEvent(event)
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
