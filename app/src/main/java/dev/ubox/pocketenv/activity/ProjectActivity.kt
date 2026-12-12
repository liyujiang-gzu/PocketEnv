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
package dev.ubox.pocketenv.activity

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.SnackbarHostState
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.model.Projects
import dev.ubox.pocketenv.runtime.Rootfs
import dev.ubox.pocketenv.runtime.TerminalService
import dev.ubox.pocketenv.ui.ConsentSection
import dev.ubox.pocketenv.ui.compose.components.Snack
import dev.ubox.pocketenv.ui.compose.project.InstallCallbacks
import dev.ubox.pocketenv.ui.compose.project.InstallPhase
import dev.ubox.pocketenv.ui.compose.project.ProjectHubCallbacks
import dev.ubox.pocketenv.ui.compose.project.showInstallCompose
import dev.ubox.pocketenv.ui.compose.project.showProjectHubCompose
import dev.ubox.pocketenv.ui.enablePocketEdgeToEdge
import dev.ubox.pocketenv.util.AndroidCompat
import dev.ubox.pocketenv.util.AppExit
import dev.ubox.pocketenv.util.AppRestart
import dev.ubox.pocketenv.util.Shell
import dev.ubox.pocketenv.util.Snackable
import dev.ubox.pocketenv.util.SnackbarMixin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import java.io.File
import java.util.function.Consumer

/**
 * 项目启动页（launcher 入口）：品牌闪屏后按 rootfs 是否就绪分两态。
 *
 * <b>未安装</b>（首次使用或重置后）：走「源选择 → 下载 → 解压 → 权限设置 → 设置 APT 源 →
 * 安装常用工具 → 安装 OpenCode」宿主流程，完成后进本页项目视图；初始化中断后再次启动会从
 * 权限步骤续跑。
 *
 * <b>已安装</b>：展示项目启动台——顶部设置工作区路径（默认 `~/work/`，可改、持久化），
 * 下方列出该工作区下的子目录作为项目并自动识别类型；点某个项目弹出「使用 X 打开」菜单，
 * 列出已安装的 AI Agent（复用 Toolbox 状态检测），选中即在项目目录里拉起对应 agent 的终端会话。
 * 右上角菜单可直接打开终端、进 [SettingsActivity] 或复用终端页流程退出应用。
 */
open class ProjectActivity :
    AppCompatActivity(),
    ProjectHubCallbacks,
    InstallCallbacks,
    Snackable {
    companion object {
        private const val TAG = "PocketEnv"

        /**
         * 构建产物统一落到下载目录，安装与「包已存在」检测都以它为基准。
         * guest 与系统安装器都按 /sdcard 访问共享存储，宿主侧同路径为符号链接，故按要求统一用 /sdcard。
         */
        @SuppressLint("SdCardPath")
        private const val DOWNLOAD_DIR = "/sdcard/Download"

        /** Vite 依赖安装段：有 lock 文件用 npm ci 冻结依赖，否则回退 npm install。抽成纯函数便于单测。 */
        @JvmStatic
        fun viteDepsScript(): String =
            "if [ -f package-lock.json ]; then\n" +
                "  echo '检测到 package-lock.json，按 lock 冻结依赖…'\n" +
                "  npm ci --loglevel info || { echo 'npm ci 失败'; exit 1; }\n" +
                "else\n" +
                "  npm install --loglevel info || { echo 'npm install 失败'; exit 1; }\n" +
                "fi"
    }

    /** 应用级瞬时反馈宿主：Compose 页面挂 SnackbarHost 收集，业务代码经 snacker 投递。 */
    @JvmField val snackbarHost = SnackbarHostState()

    @JvmField val snacker = SnackbarMixin()

    /** 项目台/安装向导状态与后台脚本执行宿主。 */
    private val viewModel: ProjectViewModel by viewModels()

    /** 首次安装/初始化向导状态（由 OnboardingViewModel 持有，与 ProjectViewModel 共享）。 */
    val installUi get() = onboardingViewModel.installUi

    /** rootfs 目录布局与安装状态；整个 Activity 复用同一份，避免重复 new。 */
    private var rootfs: Rootfs? = null

    /** 延迟到 onCreate 之后创建：字段初始化阶段 Activity 尚未绑定 Context。 */
    fun rootfs(): Rootfs {
        val r = rootfs
        return if (r == null) {
            Rootfs(this).also { rootfs = it }
        } else {
            r
        }
    }

    /** 用户可见的工作区路径（未解析，如 ~/work/）。 */
    val workspace: String? get() = viewModel.workspace

    val ui get() = viewModel.ui

    /** 是否已进入项目启动台：安装流程未挂 toolbar，不应填充右上角菜单。 */
    private var hubReady = false

    /** 首次 onResume 由 showHub 完成首扫，跳过以免重复扫描；后续返回时刷新列表。 */
    private var firstResume = true

    /** 设置页回传安装/卸载命令或重置请求。 */
    private val settingsLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val data = result.data
            if (data != null) handleSettingsResult(data)
        }

    /**
     * 首次安装流程 ViewModel：持有安装向导状态与 setup 编排；与 ProjectViewModel 共享 installUi。
     */
    private val onboardingViewModel: OnboardingViewModel by viewModels()

    override fun snackbar(): SnackbarMixin = snacker

    /**
     * 合并两个 Snackbar 源：Activity 直投（备份/权限/更新等）与 ViewModel 业务消息。
     * 用 [channelFlow]：两个生产者并发 emit，channelFlow 经 channel 串行转发。
     */
    private fun mergedSnacks(): Flow<Snack> =
        channelFlow {
            coroutineScope {
                val primary = launch { snacker.flow().collect { send(it) } }
                val secondary = launch { viewModel.snacks.collect { send(it) } }
                joinAll(primary, secondary)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enablePocketEdgeToEdge()
        super.onCreate(savedInstanceState)
        // 两 VM 共享同一 installUi 实例：下载（ProjectViewModel）与 setup（OnboardingViewModel）写同一状态
        viewModel.installUi = onboardingViewModel.installUi
        onboardingViewModel.onSetupDone = {
            rootfs().clearSetupPending()
            showHub()
        }
        onboardingViewModel.onStartRootfsInstall = { sourceIndex, customUrl, customSha256 ->
            install(rootfs(), sourceIndex, customUrl, customSha256)
        }
        onboardingViewModel.onExitApp = { finish() }
        onboardingViewModel.onCancelExit = { AppExit.exitNow(this) }
        viewModel.onInstalled = { onboardingViewModel.refreshPermissions() }
        viewModel.onOpenGitInstall = { openSettingsForGit() }
        val r = rootfs()
        if (r.isInstalled()) {
            if (r.isSetupPending()) showSetup() else showHub()
            if (ConsentSection.needsConsent()) showConsent()
            return
        }
        showInstall()
        if (ConsentSection.needsConsent()) showConsent()
    }

    /** 挂载 Compose 安装向导，默认停在选源阶段。 */
    private fun showInstall() {
        showInstallCompose(installUi, this, snackbarHost, snacker.flow())
        installUi.phase = InstallPhase.SOURCE
    }

    /** rootfs 已解压但初始化未完成（应用被杀/重启）：从权限步骤继续。 */
    private fun showSetup() {
        showInstallCompose(installUi, this, snackbarHost, snacker.flow())
        installUi.phase = InstallPhase.PERMISSIONS
        installUi.status = ""
        installUi.progress = 0f
        installUi.indeterminate = false
        onboardingViewModel.refreshPermissions()
    }

    /** 委托 VM 编排首启同意弹窗；hub 决定挂载/关闭 ui 还是 installUi。 */
    private fun showConsent() {
        val r = rootfs()
        viewModel.showConsent(r.isInstalled() && !r.isSetupPending(), Runnable { finish() })
    }

    /** 回到项目台时异步重扫工作区并重测 git；首次由 showHub 完成首扫，避免重复。 */
    override fun onResume() {
        super.onResume()
        // 从系统权限页返回后同步真实状态
        if (installUi.phase == InstallPhase.PERMISSIONS) onboardingViewModel.refreshPermissions()
        if (firstResume) {
            firstResume = false
        } else if (hubReady) {
            refreshProjects()
            refreshGit(false)
            refreshSshState()
        }
    }

    // ================================================================ 顶栏菜单回调（Compose）

    override fun onEditWorkspace() {
        editWorkspace()
    }

    override fun onCloneProject() {
        viewModel.showCloneDialog(::cloneProject)
    }

    override fun onNewProject() {
        viewModel.showNewProjectMenu { showNewVue3NameDialog() }
    }

    override fun onProjectClick(project: Projects.Project) {
        // 点击直接进入"继续上次会话"模式
        val lastId = viewModel.lastUsedAgentId
        val dir = Projects.resolveWorkspace(workspace) + "/" + project.name()
        val agents = viewModel.installedAgents
        if (lastId != null && agents.containsKey(lastId)) {
            val agent = agents[lastId]!!
            enterTerminal(
                project.name() + " · " + agent.title(),
                "cd " + Shell.quote(dir) + " && " + agent.launchCommand(),
            )
            return
        }
        if (agents.isNotEmpty()) {
            val agent = agents.values.iterator().next()
            enterTerminal(
                project.name() + " · " + agent.title(),
                "cd " + Shell.quote(dir) + " && " + agent.launchCommand(),
            )
            return
        }
        enterTerminal(project.name(), "cd " + Shell.quote(dir))
    }

    override fun onProjectLongClick(project: Projects.Project) {
        viewModel.showOpenWith(project, ::handleOpenWithAction)
    }

    fun onProjectRun(project: Projects.Project) {
        if (Projects.isViteType(project.type())) {
            runViteDev(project)
            return
        }
        buildAndInstallApk(project)
    }

    /** Vite 项目：在终端启动开发服务器；按 lock 冻结依赖（有 package-lock.json 用 npm ci）。 */
    private fun runViteDev(project: Projects.Project) {
        val dir = Projects.resolveWorkspace(workspace) + "/" + project.name()
        val script =
            "cd " + Shell.quote(dir) + "\n" +
                viteDepsScript() + "\n" +
                "npm run dev"
        enterTerminal(project.name(), script)
    }

    /** Android 项目：在 guest 里构建 APK，成功后拷到 /sdcard/Download/ 再由宿主安装。 */
    private fun buildAndInstallApk(project: Projects.Project) {
        viewModel.buildAndInstallApk(project, Runnable { installLatestApk() })
    }

    /** 生成发布包：先检测 release 签名；已有同名包时让用户选择重新生成或直接安装。 */
    fun onGenerateRelease(project: Projects.Project) {
        viewModel.generateRelease(project) { name -> installApk(File(DOWNLOAD_DIR, name)) }
    }

    /** 安装 /sdcard/Download/ 里最新的 APK；找不到则 Snackbar 提示。 */
    private fun installLatestApk() {
        try {
            val apks = File(DOWNLOAD_DIR).listFiles { _, name -> name.endsWith(".apk") }
            if (apks == null || apks.isEmpty()) {
                snacker.show(getString(R.string.project_install_apk_not_found))
                return
            }
            var latest = apks[0]
            for (f in apks) if (f.lastModified() > latest.lastModified()) latest = f
            installApk(latest)
        } catch (error: Exception) {
            snacker.show(getString(R.string.project_install_apk_failed) + "\n" + error.message, true)
        }
    }

    /** 通过 FileProvider 触发系统 APK 安装。 */
    private fun installApk(apk: File) {
        try {
            val uri = FileProvider.getUriForFile(this, packageName + ".fileprovider", apk)
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    // 安装器是另一个进程：必须显式授予读权限，否则会报
                    // "provider ... is not exported" 的 Permission Denial。
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    // 部分 OEM 安装器只从 ClipData 透传授权，补一份可提高兼容性。
                    clipData = ClipData.newRawUri("apk", uri)
                }
            startActivity(intent)
        } catch (error: Exception) {
            snacker.show(getString(R.string.project_install_apk_failed))
        }
    }

    override fun onOpenTerminal() {
        enterTerminal(null, null)
    }

    override fun onOpenSettings() {
        settingsLauncher.launch(Intent(this, SettingsActivity::class.java))
    }

    override fun onRestartEnvironment() {
        // 重启是彻底重启应用，不依赖前台服务是否在运行；服务未运行时 AppRestart 会直接调度重启。
        ui.dialog =
            AppRestart.confirmState(
                this,
                Runnable { closeDialog() },
                null,
                ProjectActivity::class.java,
            )
    }

    override fun onExit() {
        ui.dialog = AppExit.confirmState(this, Runnable { closeDialog() }, null)
    }

    private fun closeDialog() {
        ui.dialog = null
    }

    /**
     * 设置页的安装/卸载命令与重置请求都通过 result 回传；从项目页进入时由这里接手，
     * 否则设置页只会 finish，命令或重置意图被丢弃。
     */
    private fun handleSettingsResult(data: Intent) {
        if (data.getBooleanExtra(SettingsActivity.EXTRA_RESET, false)) {
            resetEnvironment()
            return
        }
        val name = data.getStringExtra(SettingsActivity.EXTRA_NAME)
        val command = data.getStringExtra(SettingsActivity.EXTRA_COMMAND)
        if (command != null) enterTerminal(name, command)
    }

    /**
     * 重置环境：停掉可能仍在运行的服务与会话，删除 rootfs 后重建页面，
     * 让 onCreate 按「未安装」走源选择 → 下载 → 安装的首次流程。
     */
    open fun resetEnvironment() {
        val service = TerminalService.instance()
        if (service != null) {
            service.setOnExit(null) // 退出服务时不要触发终端页的 finishAndRemoveTask
            service.exit()
        }
        viewModel.runTask(
            "rootfs-reset",
            {
                rootfs().delete()
                ""
            },
            onDone = { recreate() },
            onError = { error ->
                snacker.show(
                    getString(R.string.terminal_delete_failed, error.message),
                    true,
                )
            },
        )
    }

    /** rootfs 已就绪：挂载 Compose 项目台。 */
    private fun showHub() {
        hubReady = true
        lifecycleScope.launch { viewModel.loadWorkspace() }

        showProjectHubCompose(ui, this, snackbarHost, mergedSnacks())
        // 返回键等同右上角「退出」：只在项目台拦截，安装流程保持默认返回
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    ui.dialog = AppExit.confirmState(this@ProjectActivity, ::closeDialog, null)
                }
            },
        )
        refreshAgents()
        refreshProjects()
        refreshGit(true)
        refreshSshState()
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
    open fun createVue3Project(name: String) {
        ensureGit(Runnable { viewModel.createVue3Project(name, rootfs()) })
    }

    /** 后台检测已安装的 AI Agent（只跑 AI Agent 分区的状态命令，轻量）。 */
    open fun refreshAgents() = viewModel.refreshAgents()

    /** 扫描工作区下的项目并刷新 Compose 列表。 */
    open fun refreshProjects() = viewModel.refreshProjects(workspace)

    /** 长按操作菜单的动作分发：把 [viewModel.showOpenWith] 的 key 映射到具体执行动作。 */
    private fun handleOpenWithAction(
        key: String,
        project: Projects.Project,
        dir: String,
    ) {
        when {
            key == "run" -> onProjectRun(project)
            key == "generate-release" -> onGenerateRelease(project)
            key == "git-pull" -> gitPull(dir)
            key == "git-push" -> gitPush(dir)
            key == "git-commit" -> startGitCommit(project.name(), dir)
            key == "git-log" -> startGitLog(project.name(), dir)
            key == "settings" -> onOpenSettings()
            key.startsWith("agent:") -> {
                val agent = viewModel.installedAgents[key.removePrefix("agent:")]
                if (agent != null) {
                    enterTerminal(
                        project.name() + " · " + agent.title(),
                        "cd " + Shell.quote(dir) + " && " + agent.launchCommand(),
                    )
                }
            }
            key == "delete" -> viewModel.confirmDeleteProject(project.name(), dir) { name, d -> doDelete(name, d) }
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

    /** Git 提交：先查变更，有变更则弹「勾选文件 + 提交信息」共用一个弹窗。 */
    open fun startGitCommit(
        name: String,
        dir: String,
    ) {
        ensureGit(Runnable { viewModel.startGitCommit(name, dir) })
    }

    /** Git 历史记录：拉取最近提交日志，弹窗逐行展示。 */
    open fun startGitLog(
        name: String,
        dir: String,
    ) {
        ensureGit(Runnable { viewModel.startGitLog(name, dir) })
    }

    /** 删除确认链的最终动作：真正执行删除。positive 按钮 handler 与测试共用。 */
    fun doDelete(
        name: String,
        dir: String,
    ) {
        deleteProject(name, dir)
    }

    /** 真正删除项目目录并刷新列表；[name] 仅保留 open 签名兼容。 */
    open fun deleteProject(
        name: String,
        dir: String,
    ) {
        viewModel.deleteProject(dir)
    }

    // ================================================================ Git 可用性 / 执行反馈

    /** 检测 git 安装状态：已装关引导弹窗，确认未装且允许提示时弹窗；检测失败不弹。 */
    fun refreshGit(promptIfMissing: Boolean) = viewModel.refreshGit(promptIfMissing, ConsentSection.needsConsent())

    /** 从 TerminalService 同步 SSH 运行状态到 UI。 */
    private fun refreshSshState() {
        val service = TerminalService.instance()
        ui.sshRunning = service != null && service.isSshRunning()
    }

    /** git 已装则执行 onReady；未装或检测失败均弹窗引导去设置页安装。 */
    fun ensureGit(onReady: Runnable) = viewModel.ensureGit(ConsentSection.needsConsent(), onReady)

    /** 检测 git 是否已安装，结果回调到 UI 线程；包级可见以便测试注入。 */
    open fun checkGitInstalled(callback: Consumer<GitState>) = viewModel.checkGitInstalled { state -> callback.accept(state) }

    /** 弹出「git 未安装」引导弹窗；首次同意未决时不覆盖同意弹窗。 */
    fun showGitMissingDialog() = viewModel.showGitMissingDialog(ConsentSection.needsConsent())

    /** 「去安装」：先关弹窗，再带环境 Tab 打开设置页。 */
    private fun openSettingsForGit() {
        viewModel.dismissGitMissingDialog()
        val intent = Intent(this, SettingsActivity::class.java)
        intent.putExtra(SettingsActivity.EXTRA_TAB, 1)
        settingsLauncher.launch(intent)
    }

    /** 编辑工作区路径：弹窗输入，确认后持久化并刷新列表。 */
    private fun editWorkspace() {
        viewModel.showWorkspaceDialog()
    }

    /** 进入终端：command 为空则开普通会话，否则在指定目录执行该命令（拉起 agent）。 */
    private fun enterTerminal(
        name: String?,
        command: String?,
    ) {
        val intent = Intent(this, TerminalActivity::class.java)
        if (command != null) {
            intent.putExtra(TerminalActivity.EXTRA_COMMAND, command)
            intent.putExtra(TerminalActivity.EXTRA_NAME, name)
        }
        // 不 finish 本页：从终端按返回/返回箭头可回到项目页（本页保留在返回栈）
        startActivity(intent)
    }

    // ================================================================ 首次安装流程（rootfs 未就绪）

    // 具体流程在 OnboardingViewModel；本类只做 Compose 挂载、系统意图跳转与薄转发。

    override fun onStartInstall(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) {
        onboardingViewModel.onStartInstall(sourceIndex, customUrl, customSha256)
    }

    override fun onCancelInstall() {
        onboardingViewModel.onCancelInstall()
    }

    override fun showCancelConfirm() {
        onboardingViewModel.onCancelInstall()
    }

    override fun onRetryInstall() {
        onboardingViewModel.onRetryInstall()
    }

    override fun onAptSourceSelected(mirrorId: String) {
        onboardingViewModel.onAptSourceSelected(mirrorId)
    }

    override fun onInstallTools() {
        onboardingViewModel.onInstallTools()
    }

    override fun onSkipTools() {
        onboardingViewModel.onSkipTools()
    }

    override fun onChangeAptSource() {
        onboardingViewModel.onChangeAptSource()
    }

    override fun onRequestNotification() {
        // 已发出申请则等回调刷新；否则直接刷新（低版本默认已授权）
        if (AndroidCompat.requestNotificationPermission(this, 0xFF02)) return
        onboardingViewModel.refreshPermissions()
    }

    @SuppressLint("BatteryLife")
    override fun onRequestBattery() {
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    .setData("package:$packageName".toUri()),
            )
        } catch (error: Exception) {
            snacker.show(getString(R.string.project_permissions_open_failed))
        }
    }

    @SuppressLint("InlinedApi")
    override fun onRequestStorage() {
        if (!AndroidCompat.supportsManagedExternalStorage(Build.VERSION.SDK_INT)) {
            snacker.show(getString(R.string.settings_storage_not_needed))
            onboardingViewModel.installUi.storageGranted = false
            return
        }
        try {
            startActivity(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                    .setData("package:$packageName".toUri()),
            )
        } catch (error: Exception) {
            snacker.show(getString(R.string.project_permissions_open_failed))
        }
    }

    override fun onGrantUbuntu() {
        onboardingViewModel.onGrantUbuntu()
    }

    override fun onContinuePermissions() {
        onboardingViewModel.onContinuePermissions()
    }

    override fun onInstallOpencode() {
        onboardingViewModel.onInstallOpencode()
    }

    override fun onSkipOpencode() {
        onboardingViewModel.onSkipOpencode()
    }

    /** 下载并解压 Ubuntu rootfs（由 OnboardingViewModel 触发）；customUrl 非空时优先使用自定义地址。 */
    open fun install(
        rootfs: Rootfs,
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) = viewModel.install(rootfs, sourceIndex, customUrl, customSha256)
}
