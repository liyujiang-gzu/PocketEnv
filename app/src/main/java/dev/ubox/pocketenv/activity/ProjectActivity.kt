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

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.SnackbarHostState
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.model.GitOps
import dev.ubox.pocketenv.model.Projects
import dev.ubox.pocketenv.model.Templates
import dev.ubox.pocketenv.model.Toolbox
import dev.ubox.pocketenv.runtime.Rootfs
import dev.ubox.pocketenv.runtime.RootfsDownloader
import dev.ubox.pocketenv.runtime.TemplateImport
import dev.ubox.pocketenv.runtime.TerminalService
import dev.ubox.pocketenv.runtime.UbuntuProcess
import dev.ubox.pocketenv.ui.ConsentSection
import dev.ubox.pocketenv.ui.OnboardingFlow
import dev.ubox.pocketenv.ui.compose.components.DialogState
import dev.ubox.pocketenv.ui.compose.project.AgentLoadState
import dev.ubox.pocketenv.ui.compose.project.InstallCallbacks
import dev.ubox.pocketenv.ui.compose.project.InstallPhase
import dev.ubox.pocketenv.ui.compose.project.InstallUiState
import dev.ubox.pocketenv.ui.compose.project.ProjectHubCallbacks
import dev.ubox.pocketenv.ui.compose.project.ProjectUiState
import dev.ubox.pocketenv.ui.compose.project.showProjectHubCompose
import dev.ubox.pocketenv.ui.enablePocketEdgeToEdge
import dev.ubox.pocketenv.util.AppExit
import dev.ubox.pocketenv.util.Async
import dev.ubox.pocketenv.util.Shell
import dev.ubox.pocketenv.util.Snackable
import dev.ubox.pocketenv.util.SnackbarMixin
import java.io.File
import java.io.IOException
import java.util.ArrayList
import java.util.HashMap
import java.util.LinkedHashSet
import java.util.function.BiConsumer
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
 * 列出已安装的 AI Agent（复用 [Toolbox] 状态检测），选中即在项目目录里拉起对应 agent 的终端会话。
 * 右上角菜单可直接打开终端、进 [SettingsActivity] 或复用终端页流程退出应用。
 */
open class ProjectActivity :
    AppCompatActivity(),
    ProjectHubCallbacks,
    InstallCallbacks,
    Snackable {
    companion object {
        private const val TAG = "PocketEnv"

        /** 工作区路径持久化（默认 ~/work/）。 */
        private const val PREF = "project"
        private const val KEY_WORKSPACE = "workspace"

        /** Vite 依赖安装段：有 lock 文件用 npm ci 冻结依赖，否则回退 npm install。抽成纯函数便于单测。 */
        @JvmStatic
        fun viteDepsScript(): String =
            "if [ -f package-lock.json ]; then\n" +
                "  echo '检测到 package-lock.json，按 lock 冻结依赖…'\n" +
                "  npm ci --loglevel info || { echo 'npm ci 失败'; exit 1; }\n" +
                "else\n" +
                "  npm install --loglevel info || { echo 'npm install 失败'; exit 1; }\n" +
                "fi"

        /** 解析状态脚本输出为三态：git=1 已装，git=0 未装，其余视为检测失败。 */
        private fun parseGitState(output: String): GitState {
            val installed = Toolbox.parseInstalled(output)["git"]
            return when {
                installed == null -> GitState.UNKNOWN
                installed -> GitState.INSTALLED
                else -> GitState.MISSING
            }
        }
    }

    /** git 检测结果三态：区分「确实未装」与「检测失败」，避免把失败误报成未安装。 */
    enum class GitState {
        INSTALLED,
        MISSING,
        UNKNOWN,
    }

    /** 应用级瞬时反馈宿主：Compose 页面挂 SnackbarHost 收集，业务代码经 snacker 投递。 */
    @JvmField val snackbarHost = SnackbarHostState()

    @JvmField val snacker = SnackbarMixin()

    /** 首次安装/初始化向导：承载源选择、下载进度、权限、APT、工具、OpenCode 等流程逻辑。 */
    @JvmField val installUi = InstallUiState()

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

    /** 下载速度估算状态：上一次进度回调的字节数与时间。 */
    private var lastDone: Long = 0
    private var lastTimeMs: Long = 0
    private var lastSpeed: Long = 0

    /** 用户可见的工作区路径（未解析，如 ~/work/）。 */
    @JvmField var workspace: String? = null

    @JvmField val ui = ProjectUiState()

    @JvmField val projects: MutableList<Projects.Project> = ArrayList()

    /** 已安装的 AI Agent（id → 工具），用于「使用 X 打开」菜单。 */
    @JvmField val installedAgents: MutableMap<String, Toolbox.Tool> = HashMap()

    /** 最近一次用户通过菜单打开的 Agent id，用于"继续上次会话"。 */
    private var lastUsedAgentId: String? = null

    /** AI Agent 检测进度：区分「检测中 / 完成 / 失败」，避免把未加载完误报成「未安装」。 */
    @JvmField var agentLoadState: AgentLoadState = AgentLoadState.LOADING

    /** 最近一次 agent 检测失败的错误消息，用于失败提示展示。 */
    private var lastAgentError: String? = null

    /** 是否已进入项目启动台：安装流程未挂 toolbar，不应填充右上角菜单。 */
    private var hubReady = false

    /** 首次 onResume 由 showHub 完成首扫，跳过以免重复扫描；后续返回时刷新列表。 */
    private var firstResume = true

    /** 引导安装弹窗的当前引用：装完或取消后据此关闭，避免返回项目台时残留。 */
    private var gitMissingDialog: DialogState? = null

    /** 设置页回传安装/卸载命令或重置请求。 */
    private val settingsLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val data = result.data
            if (data != null) handleSettingsResult(data)
        }

    private val onboarding = OnboardingFlow(this, installUi, Runnable { showHub() }, ::install)

    override fun snackbar(): SnackbarMixin = snacker

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enablePocketEdgeToEdge()
        super.onCreate(savedInstanceState)
        val r = rootfs()
        if (r.isInstalled()) {
            if (r.isSetupPending()) onboarding.showSetup() else showHub()
            if (ConsentSection.needsConsent(this)) showConsent()
            return
        }
        onboarding.showInstall()
        if (ConsentSection.needsConsent(this)) showConsent()
    }

    /** 首次启动同意弹窗：未同意时弹出，同意后不再弹；「暂不使用」为用户主动退出。 */
    private fun showConsent() {
        val items =
            listOf(
                DialogState.ConsentItem(
                    "privacy",
                    getString(R.string.consent_item_privacy),
                    ConsentSection.privacyBody(this),
                ),
                DialogState.ConsentItem(
                    "agreement",
                    getString(R.string.consent_item_agreement),
                    ConsentSection.agreementBody(this),
                ),
            )
        // 首启在 install 流程用 installUi；rootfs 已装（升级场景）用项目台的 ui
        val hub = rootfs().isInstalled() && !rootfs().isSetupPending()
        val consent =
            DialogState.Consent(
                getString(R.string.consent_title),
                getString(R.string.consent_message),
                items,
                getString(R.string.consent_agree),
                getString(R.string.consent_decline),
                // 暂不使用：结束首启页即退出应用；不强制退出（拒绝动作本身不退出）
                Runnable { finish() },
                Consumer { ids ->
                    ConsentSection.setConsentGranted(this, true)
                    if (hub) {
                        ui.dialog = null
                    } else {
                        installUi.dialog = null
                    }
                },
            )
        if (hub) {
            ui.dialog = consent
        } else {
            installUi.dialog = consent
        }
    }

    /** 回到项目台时异步重扫工作区并重测 git；首次由 showHub 完成首扫，避免重复。 */
    override fun onResume() {
        super.onResume()
        // 从系统权限页返回后同步真实状态
        if (installUi.phase == InstallPhase.PERMISSIONS) onboarding.refreshPermissions()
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
        showCloneDialog()
    }

    override fun onNewProject() {
        showNewProjectMenu()
    }

    override fun onProjectClick(project: Projects.Project) {
        // 点击直接进入"继续上次会话"模式
        val lastId = lastUsedAgentId
        val dir = Projects.resolveWorkspace(workspace) + "/" + project.name()
        if (lastId != null && installedAgents.containsKey(lastId)) {
            val agent = installedAgents[lastId]!!
            enterTerminal(
                project.name() + " · " + agent.title(),
                "cd " + Shell.quote(dir) + " && " + agent.launchCommand(),
            )
            return
        }
        if (installedAgents.isNotEmpty()) {
            val agent = installedAgents.values.iterator().next()
            enterTerminal(
                project.name() + " · " + agent.title(),
                "cd " + Shell.quote(dir) + " && " + agent.launchCommand(),
            )
            return
        }
        enterTerminal(project.name(), "cd " + Shell.quote(dir))
    }

    override fun onProjectLongClick(project: Projects.Project) {
        showOpenWith(project)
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
        val dir = Projects.resolveWorkspace(workspace) + "/" + project.name()
        val script =
            "cd " + Shell.quote(dir) + "\n" +
                "source /etc/profile.d/ubox-android-sdk.sh 2>/dev/null\n" +
                "./gradlew assembleDebug -q &&\n" +
                "APK=\"\$(find . -path '*/build/outputs/apk/debug/*.apk' | head -1)\"\n" +
                "[ -n \"\$APK\" ] || { echo '构建失败：未找到 APK'; exit 1; }\n" +
                "cp \"\$APK\" /sdcard/Download/ && echo '已拷贝到 /sdcard/Download/' &&\n" +
                "basename \"\$APK\""
        runWithOutputDialog(
            getString(R.string.project_action_build_started, project.name()),
            Async.Task {
                UbuntuProcess.runScript(this, script, UbuntuProcess.timeoutMs(600))
            },
            Runnable {
                installLatestApk()
                refreshProjects()
            },
        )
    }

    /** 安装 /sdcard/Download/ 里最新的 APK；找不到则 Snackbar 提示。 */
    private fun installLatestApk() {
        try {
            val downloadDir = File("/storage/emulated/0/Download")
            val apks = downloadDir.listFiles { _, name -> name.endsWith(".apk") }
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
            val intent = Intent(Intent.ACTION_VIEW)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val uri = FileProvider.getUriForFile(this, packageName + ".fileprovider", apk)
            intent.setDataAndType(uri, "application/vnd.android.package-archive")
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
        val service = TerminalService.instance()
        if (service == null) {
            snacker.show(getString(R.string.project_restart_unavailable))
            return
        }
        ui.dialog =
            DialogState.Confirm(
                getString(R.string.terminal_restart_title),
                getString(R.string.terminal_restart_message),
                getString(R.string.terminal_restart),
                true,
                getString(R.string.dialog_cancel),
                Runnable { closeDialog() },
                Runnable {
                    closeDialog()
                    restartService(service)
                },
            )
    }

    /** 重启运行环境：结束全部会话与 SSH，服务保持运行；下次进终端自动新建会话。 */
    private fun restartService(service: TerminalService) {
        service.restart()
        snacker.show(getString(R.string.project_restart_done))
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
        Async.run(
            this,
            "rootfs-reset",
            Async.Task {
                rootfs().delete()
                null
            },
            { ignored -> recreate() },
            { error ->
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
        workspace = prefs().getString(KEY_WORKSPACE, Projects.DEFAULT_WORKSPACE)
        ui.workspace = workspace ?: ""

        showProjectHubCompose(ui, this, snackbarHost, snacker.flow())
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

    private fun showCloneDialog() {
        ui.dialog =
            DialogState.Input(
                getString(R.string.project_clone),
                getString(R.string.project_clone_hint),
                "",
                getString(R.string.project_clone_confirm),
                null,
                Runnable { closeDialog() },
                Consumer { url ->
                    val trimmed = url.trim()
                    if (trimmed.isNotEmpty()) {
                        closeDialog()
                        cloneProject(trimmed)
                    }
                },
                getString(R.string.project_clone_label),
            )
    }

    /** 在 guest 工作区下 git clone 仓库为项目，完成后刷新列表。 */
    private fun cloneProject(url: String) {
        val dir = Projects.resolveWorkspace(workspace)
        ensureGit(
            Runnable {
                runWithOutputDialog(
                    getString(R.string.project_clone_started),
                    Async.Task {
                        UbuntuProcess.runScript(
                            this,
                            "cd " + Shell.quote(dir) + " && git clone " + Shell.quote(url),
                            UbuntuProcess.timeoutMs(120),
                        )
                    },
                    Runnable { refreshProjects() },
                )
            },
        )
    }

    private fun showNewProjectMenu() {
        // key 为模板标识，仅 vue 已实现，其余「敬请期待」
        val templates =
            listOf(
                DialogState.MenuItem("vue", getString(R.string.project_template_vue)),
                DialogState.MenuItem("springboot", getString(R.string.project_template_springboot)),
                DialogState.MenuItem("uniappx", getString(R.string.project_template_uniappx)),
                DialogState.MenuItem("goframe", getString(R.string.project_template_goframe)),
                DialogState.MenuItem("react", getString(R.string.project_template_react)),
                DialogState.MenuItem("php", getString(R.string.project_template_php)),
                DialogState.MenuItem("android", getString(R.string.project_template_android)),
                DialogState.MenuItem("goio", getString(R.string.project_template_goio)),
            )

        ui.dialog =
            DialogState.Menu(
                getString(R.string.project_new),
                templates,
                Runnable { closeDialog() },
                Consumer { key: String ->
                    closeDialog()
                    if (key == "vue") {
                        showNewVue3NameDialog()
                    } else {
                        snacker.show(getString(R.string.project_coming_soon))
                    }
                },
            )
    }

    /** 输入 Vue 3 项目名，校验通过后创建骨架并 git init。 */
    private fun showNewVue3NameDialog() {
        ui.dialog =
            DialogState.Input(
                getString(R.string.project_new_vue3_title),
                getString(R.string.project_name_hint),
                "",
                getString(R.string.project_create),
                null,
                Runnable { closeDialog() },
                Consumer { value ->
                    val name = value.trim()
                    if (!Templates.isValidName(name)) {
                        snacker.show(getString(R.string.project_name_invalid))
                        return@Consumer
                    }
                    closeDialog()
                    createVue3Project(name)
                },
                getString(R.string.project_name_label),
            )
    }

    /** 解压 assets 里的 Vue 3 模板到 guest 暂存区，再搬进工作区并 git init。 */
    open fun createVue3Project(name: String) {
        ensureGit(
            Runnable {
                val workspaceDir = Projects.resolveWorkspace(workspace)
                val token = "t" + System.nanoTime()
                runWithOutputDialog(
                    getString(R.string.project_create_started, name),
                    Async.Task {
                        val staging = TemplateImport.extract(this, rootfs(), Templates.VUE3_ASSET, token, name)
                        UbuntuProcess.runScript(
                            this,
                            Templates.createScript(workspaceDir, name, staging),
                            UbuntuProcess.timeoutMs(60),
                        )
                    },
                    Runnable { refreshProjects() },
                )
            },
        )
    }

    /** 后台检测已安装的 AI Agent（只跑 AI Agent 分区的状态命令，轻量）。 */
    open fun refreshAgents() {
        agentLoadState = AgentLoadState.LOADING
        ui.agentState = AgentLoadState.LOADING
        val script = StringBuilder()
        for (tool in Toolbox.aiAgents()) script.append(tool.statusCheck()).append('\n')
        Async.run(
            this,
            "project-agents",
            Async.Task { UbuntuProcess.runScript(this, script.toString(), UbuntuProcess.timeoutMs(30)) },
            { output ->
                installedAgents.clear()
                val installed = Toolbox.parseInstalled(output)
                for (tool in Toolbox.aiAgents()) {
                    if (installed[tool.id()] == true) installedAgents[tool.id()] = tool
                }
                agentLoadState = AgentLoadState.DONE
                ui.installedAgents = ArrayList(installedAgents.values)
                ui.agentState = AgentLoadState.DONE
            },
            { error ->
                // 检测失败与「未安装」不同：记日志与错误消息，点开项目时提示检测失败而非「未安装」
                agentLoadState = AgentLoadState.FAILED
                lastAgentError = error.message
                ui.agentError = lastAgentError
                ui.agentState = AgentLoadState.FAILED
                Log.w(TAG, "agent detection failed", error)
            },
        )
    }

    /** 扫描工作区下的项目并刷新 Compose 列表。 */
    open fun refreshProjects() {
        ui.loading = true
        ui.scanError = null
        val resolved = Projects.resolveWorkspace(workspace)
        Async.run(
            this,
            "scan-projects",
            Async.Task {
                UbuntuProcess.runScript(this, Projects.listingScript(resolved), UbuntuProcess.timeoutMs(20))
            },
            { output ->
                projects.clear()
                projects.addAll(Projects.parse(output))
                ui.projects = ArrayList(projects)
                ui.loading = false
            },
            { error ->
                ui.scanError = error.message
                ui.loading = false
            },
        )
    }

    /** 长按项目：弹出「操作」菜单——Android/Vite 首列「运行」，Git 仓库再列拉取/推送，然后 Agent 打开，末尾删除。 */
    fun showOpenWith(project: Projects.Project): DialogState {
        // 区分「检测中 / 检测失败 / 真未安装」，避免把未加载完或失败误报成「未安装」
        if (agentLoadState == AgentLoadState.LOADING) {
            return showDialog(
                DialogState.Output(
                    getString(R.string.project_actions),
                    getString(R.string.project_checking_agents),
                    false,
                    false,
                    Runnable { closeDialog() },
                ),
            )
        }
        if (agentLoadState == AgentLoadState.FAILED) {
            return showDialog(
                DialogState.Confirm(
                    getString(R.string.project_actions),
                    getString(R.string.project_agents_check_failed, lastAgentError),
                    getString(R.string.project_retry),
                    false,
                    getString(R.string.dialog_cancel),
                    Runnable { closeDialog() },
                    Runnable {
                        closeDialog()
                        refreshAgents()
                    },
                ),
            )
        }
        val isGit = Projects.isGitType(project.type())
        val isAndroid = Projects.isAndroidType(project.type())
        val isVite = Projects.isViteType(project.type())
        // 无 Agent 只挡「打开方式」：Git 操作与删除不依赖 Agent，未装 Agent 时仍应可用
        if (installedAgents.isEmpty() && !isGit && !isAndroid && !isVite) {
            return showDialog(
                DialogState.Confirm(
                    getString(R.string.project_actions),
                    getString(R.string.project_no_agent),
                    getString(R.string.menu_settings),
                    false,
                    getString(R.string.dialog_cancel),
                    Runnable { closeDialog() },
                    Runnable {
                        closeDialog()
                        onOpenSettings()
                    },
                ),
            )
        }
        val dir = Projects.resolveWorkspace(workspace) + "/" + project.name()
        val items = ArrayList<DialogState.MenuItem>()
        // 「运行」放首位（仅 Android/Vite），其后 Git 操作，再 Agent 打开，末尾删除；一律用稳定 key 区分
        if (isAndroid || isVite) {
            items.add(DialogState.MenuItem("run", getString(R.string.project_action_run)))
        }
        if (isGit) {
            items.add(DialogState.MenuItem("git-pull", getString(R.string.project_action_pull)))
            items.add(DialogState.MenuItem("git-push", getString(R.string.project_action_push)))
            items.add(DialogState.MenuItem("git-commit", getString(R.string.project_action_commit)))
            items.add(DialogState.MenuItem("git-log", getString(R.string.project_action_log)))
        }
        for (agent in installedAgents.values) {
            items.add(
                DialogState.MenuItem(
                    "agent:${agent.id()}",
                    getString(R.string.project_open_with_format, agent.title()),
                ),
            )
        }
        items.add(DialogState.MenuItem("delete", getString(R.string.project_action_delete_menu)))

        return showDialog(
            DialogState.Menu(
                getString(R.string.project_actions),
                items,
                Runnable { closeDialog() },
                Consumer { key: String ->
                    closeDialog()
                    when {
                        key == "run" -> onProjectRun(project)
                        key == "git-pull" ->
                            runProjectGit(dir, "git pull", R.string.project_action_pull_started)
                        key == "git-push" ->
                            runProjectGit(dir, "git push", R.string.project_action_push_started)
                        key == "git-commit" -> startGitCommit(project.name(), dir)
                        key == "git-log" -> startGitLog(project.name(), dir)
                        key.startsWith("agent:") -> {
                            val agent = installedAgents[key.removePrefix("agent:")]
                            if (agent != null) {
                                lastUsedAgentId = agent.id()
                                enterTerminal(
                                    project.name() + " · " + agent.title(),
                                    "cd " + Shell.quote(dir) + " && " + agent.launchCommand(),
                                )
                            }
                        }
                        key == "delete" -> confirmDeleteProject(project.name(), dir)
                    }
                },
                project.name(),
                "delete",
            ),
        )
    }

    private inline fun <reified T : DialogState> showDialog(dialog: T): T {
        ui.dialog = dialog
        return dialog
    }

    /** 在项目目录后台执行一条 git 命令（拉取/推送），弹窗展示输出，完成刷新。 */
    fun runProjectGit(
        dir: String,
        gitCmd: String,
        startedRes: Int,
    ) {
        ensureGit(
            Runnable {
                runWithOutputDialog(
                    getString(startedRes),
                    Async.Task {
                        UbuntuProcess.runScript(this, "cd " + Shell.quote(dir) + " && " + gitCmd, UbuntuProcess.timeoutMs(120))
                    },
                    Runnable { refreshProjects() },
                )
            },
        )
    }

    /** Git 提交：先查变更，有变更则弹「勾选文件 + 提交信息」共用一个弹窗。 */
    open fun startGitCommit(
        name: String,
        dir: String,
    ) {
        ensureGit(
            Runnable {
                Async.run(
                    this,
                    "git-status-" + name,
                    Async.Task {
                        UbuntuProcess.runScript(this, GitOps.statusScript(dir), UbuntuProcess.timeoutMs(30))
                    },
                    { output ->
                        val files = GitOps.changedFiles(output)
                        if (files.isEmpty()) {
                            snacker.show(getString(R.string.project_commit_empty))
                        } else {
                            showCommitDialog(name, dir, files)
                        }
                    },
                    { error ->
                        snacker.show(
                            getString(
                                R.string.project_action_git_failed,
                                "git status",
                                error.message,
                            ),
                            true,
                        )
                    },
                )
            },
        )
    }

    /** 一个弹窗内：上半变更文件多选（默认全选），下半提交信息输入；确定后只暂存勾选项并提交。 */
    fun showCommitDialog(
        name: String,
        dir: String,
        files: List<String>,
    ): DialogState.Checklist {
        val selected = LinkedHashSet<Int>()
        for (i in files.indices) selected.add(i)
        return showDialog(
            DialogState.Checklist(
                getString(R.string.project_action_commit),
                files,
                selected,
                getString(R.string.project_commit_message_hint),
                "",
                getString(R.string.project_commit_confirm),
                null,
                Runnable { closeDialog() },
                BiConsumer { chosen: List<String>, text: String ->
                    if (chosen.isEmpty()) {
                        snacker.show(getString(R.string.project_commit_need_file))
                        return@BiConsumer
                    }
                    if (text.trim().isEmpty()) {
                        snacker.show(getString(R.string.project_commit_need_message))
                        return@BiConsumer
                    }
                    closeDialog()
                    runCommit(name, dir, chosen, text.trim())
                },
            ),
        )
    }

    /** 执行提交（只暂存勾选文件），弹窗展示输出。 */
    private fun runCommit(
        name: String,
        dir: String,
        files: List<String>,
        message: String,
    ) {
        runWithOutputDialog(
            getString(R.string.project_commit_running),
            Async.Task {
                UbuntuProcess.runScript(this, GitOps.commitScript(dir, files, message), UbuntuProcess.timeoutMs(120))
            },
            Runnable { refreshProjects() },
        )
    }

    /** Git 历史记录：拉取最近提交日志，弹窗逐行展示。 */
    open fun startGitLog(
        name: String,
        dir: String,
    ) {
        ensureGit(
            Runnable {
                Async.run(
                    this,
                    "git-log-" + name,
                    Async.Task {
                        UbuntuProcess.runScript(this, GitOps.logScript(dir), UbuntuProcess.timeoutMs(30))
                    },
                    { output -> showGitLogDialog(output) },
                    { error ->
                        snacker.show(
                            getString(R.string.project_action_git_failed, "git log", error.message),
                            true,
                        )
                    },
                )
            },
        )
    }

    /** 弹窗展示提交历史（等宽字体逐行：hash 日期 作者: 说明）；空仓库给「暂无提交」提示。 */
    fun showGitLogDialog(output: String?) {
        val text = output?.trim().orEmpty()
        showDialog(
            DialogState.Output(
                getString(R.string.project_action_log),
                if (text.isEmpty()) getString(R.string.project_log_empty) else text,
                true,
                false,
                Runnable { closeDialog() },
            ),
        )
    }

    /** 删除项目：第一次确认，第二次确认后才真正删除目录。返回第一次确认弹窗（供测试断言）。 */
    fun confirmDeleteProject(
        name: String,
        dir: String,
    ): DialogState.Confirm =
        showDialog(
            DialogState.Confirm(
                getString(R.string.project_action_delete),
                getString(R.string.project_action_delete_confirm, name),
                getString(R.string.project_action_delete_button),
                true,
                getString(R.string.dialog_cancel),
                Runnable { closeDialog() },
                Runnable {
                    closeDialog()
                    showSecondDeleteConfirm(name, dir)
                },
            ),
        )

    /** 删除确认链的最终动作：真正执行删除。positive 按钮 handler 与测试共用。 */
    fun doDelete(
        name: String,
        dir: String,
    ) {
        deleteProject(name, dir)
    }

    /** 第二次删除确认：复用同一套按钮/文案。 */
    fun showSecondDeleteConfirm(
        name: String,
        dir: String,
    ): DialogState.Confirm =
        showDialog(
            DialogState.Confirm(
                getString(R.string.project_action_delete),
                getString(R.string.project_action_delete_confirm2, name),
                getString(R.string.project_action_delete_button),
                true,
                getString(R.string.dialog_cancel),
                Runnable { closeDialog() },
                Runnable {
                    closeDialog()
                    doDelete(name, dir)
                },
            ),
        )

    /** 真正删除项目目录并刷新列表。 */
    open fun deleteProject(
        name: String,
        dir: String,
    ) {
        runWithOutputDialog(
            getString(R.string.project_action_delete_started),
            Async.Task {
                UbuntuProcess.runScript(this, "rm -rf " + Shell.quote(dir), UbuntuProcess.timeoutMs(120))
            },
            Runnable { refreshProjects() },
        )
    }

    // ================================================================ Git 可用性 / 执行反馈

    /** 检测 git 安装状态：已安装则关闭引导安装弹窗；确认未安装且允许提示时弹出该弹窗。检测失败不弹，交由后续 git 操作时再测。 */
    fun refreshGit(promptIfMissing: Boolean) {
        checkGitInstalled(
            Consumer { state ->
                if (state == GitState.INSTALLED) {
                    dismissGitMissingDialog()
                } else if (state == GitState.MISSING && promptIfMissing) {
                    showGitMissingDialog()
                }
            },
        )
    }

    /** 从 TerminalService 同步 SSH 运行状态到 UI。 */
    private fun refreshSshState() {
        val service = TerminalService.instance()
        ui.sshRunning = service != null && service.isSshRunning()
    }

    /** git 已装则执行 onReady；未装或检测失败均弹窗引导去设置页安装。 */
    fun ensureGit(onReady: Runnable) {
        checkGitInstalled(
            Consumer { state ->
                if (state == GitState.INSTALLED) {
                    onReady.run()
                } else {
                    showGitMissingDialog()
                }
            },
        )
    }

    /** 检测 git 是否已安装，结果回调到 UI 线程；包级可见以便测试注入。 */
    open fun checkGitInstalled(callback: Consumer<GitState>) {
        val git = Toolbox.find("git")!!
        Async.run(
            this,
            "git-check",
            Async.Task {
                UbuntuProcess.runScript(this, git.statusCheck(), UbuntuProcess.timeoutMs(15))
            },
            { output -> callback.accept(parseGitState(output)) },
            { error -> callback.accept(GitState.UNKNOWN) },
        )
    }

    fun showGitMissingDialog() {
        // 首次启动同意未决时，不得被 git 缺失提示覆盖（同意见不得被绕过）
        if (ConsentSection.needsConsent(this)) return
        val current = gitMissingDialog
        if (current != null && ui.dialog == current) return
        val dialog =
            DialogState.Confirm(
                getString(R.string.git_missing_title),
                getString(R.string.git_missing_message),
                getString(R.string.git_missing_install),
                false,
                getString(R.string.dialog_cancel),
                Runnable { dismissGitMissingDialog() },
                Runnable { openSettingsForGit() },
            )
        gitMissingDialog = dialog
        ui.dialog = gitMissingDialog
    }

    /** 「去安装」：先关弹窗，再带环境 Tab 打开设置页。 */
    private fun openSettingsForGit() {
        dismissGitMissingDialog()
        val intent = Intent(this, SettingsActivity::class.java)
        intent.putExtra(SettingsActivity.EXTRA_TAB, 1)
        settingsLauncher.launch(intent)
    }

    private fun dismissGitMissingDialog() {
        val current = gitMissingDialog
        if (current != null && ui.dialog == current) ui.dialog = null
        gitMissingDialog = null
    }

    /**
     * 执行一个可能耗时的后台任务，弹窗等待并展示输出。
     *
     * 执行中显示「执行中…」且关闭按钮禁用，任务返回后一次性填入输出并允许关闭；
     * 完成后回调 onDone（如刷新列表）。
     */
    fun runWithOutputDialog(
        title: String,
        task: Async.Task<String>,
        onDone: Runnable?,
    ) {
        ui.dialog =
            DialogState.Output(
                title,
                getString(R.string.project_running),
                false,
                true,
                Runnable { closeDialog() },
            )
        Async.run(
            this,
            "run-script",
            task,
            { result ->
                val text =
                    if (result == null || result.isEmpty()) {
                        getString(R.string.project_done)
                    } else {
                        result
                    }
                ui.dialog =
                    DialogState.Output(
                        title,
                        text,
                        false,
                        false,
                        Runnable { closeDialog() },
                    )
                onDone?.run()
            },
            { error ->
                ui.dialog =
                    DialogState.Output(
                        title,
                        getString(R.string.project_run_failed, error.message),
                        false,
                        false,
                        Runnable { closeDialog() },
                    )
                // 失败也可能留下半成品（如部分克隆/删除），照样刷新列表
                onDone?.run()
            },
        )
    }

    /** 编辑工作区路径：弹窗输入，确认后持久化并刷新列表。 */
    private fun editWorkspace() {
        ui.dialog =
            DialogState.Input(
                getString(R.string.project_workspace_label),
                getString(R.string.project_workspace_hint),
                workspace ?: "",
                getString(R.string.terminal_ok),
                null,
                Runnable { closeDialog() },
                Consumer { value ->
                    val trimmed = value.trim()
                    if (trimmed.isEmpty()) return@Consumer
                    closeDialog()
                    workspace = trimmed
                    ui.workspace = trimmed
                    prefs().edit { putString(KEY_WORKSPACE, trimmed) }
                    refreshProjects()
                },
                getString(R.string.project_workspace_label),
            )
    }

    private fun prefs(): SharedPreferences = getSharedPreferences(PREF, MODE_PRIVATE)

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

    // 具体流程在 OnboardingFlow；本类只做转发，保持 Compose 与测试的调用面不变。

    override fun onStartInstall(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) {
        onboarding.onStartInstall(sourceIndex, customUrl, customSha256)
    }

    override fun onCancelInstall() {
        onboarding.onCancelInstall()
    }

    override fun showCancelConfirm() {
        onboarding.onCancelInstall()
    }

    override fun onRetryInstall() {
        onboarding.onRetryInstall()
    }

    override fun onAptSourceSelected(mirrorId: String) {
        onboarding.onAptSourceSelected(mirrorId)
    }

    override fun onInstallTools() {
        onboarding.onInstallTools()
    }

    override fun onSkipTools() {
        onboarding.onSkipTools()
    }

    override fun onChangeAptSource() {
        onboarding.onChangeAptSource()
    }

    override fun onRequestNotification() {
        onboarding.onRequestNotification()
    }

    override fun onRequestBattery() {
        onboarding.onRequestBattery()
    }

    override fun onRequestStorage() {
        onboarding.onRequestStorage()
    }

    override fun onGrantUbuntu() {
        onboarding.onGrantUbuntu()
    }

    override fun onContinuePermissions() {
        onboarding.onContinuePermissions()
    }

    override fun onInstallOpencode() {
        onboarding.onInstallOpencode()
    }

    override fun onSkipOpencode() {
        onboarding.onSkipOpencode()
    }

    /** 根据两次进度回调的字节差与时间差估算下载速度（指数平滑），并换算预计剩余秒数。 */
    private fun updateDownloadSpeed(done: Long) {
        val now = SystemClock.elapsedRealtime()
        val delta = now - lastTimeMs
        var speed = lastSpeed
        if (delta > 0 && done >= lastDone) {
            val instant = (done - lastDone) * 1000L / delta
            speed =
                if (lastSpeed == 0L) {
                    instant
                } else {
                    (lastSpeed * 0.7 + instant * 0.3).toLong()
                }
        }
        lastDone = done
        lastTimeMs = now
        lastSpeed = speed
        installUi.speedBytes = speed
        val total = installUi.downloadTotal
        if (total > 0 && speed > 0) {
            installUi.etaSeconds = (total - done) * 1000L / speed / 1000L
        } else {
            installUi.etaSeconds = -1
        }
    }

    /** 下载并解压 Ubuntu rootfs。customUrl 非空时优先使用自定义地址，成功后进入初始化步骤。 */
    open fun install(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) {
        installUi.phase = InstallPhase.RUNNING
        installUi.indeterminate = false
        installUi.status = getString(R.string.project_preparing_download)
        installUi.progress = 0f
        lastDone = 0
        lastTimeMs = 0
        lastSpeed = 0
        installUi.downloadDone = 0
        installUi.downloadTotal = -1
        installUi.speedBytes = 0
        installUi.etaSeconds = -1
        Async.run(
            this,
            "rootfs-install",
            Async.Task {
                val tarball =
                    RootfsDownloader(this).download(
                        sourceIndex,
                        customUrl,
                        customSha256,
                        RootfsDownloader.Progress { done, total ->
                            runOnUiThread {
                                if (isFinishing || isDestroyed) return@runOnUiThread
                                installUi.status = getString(R.string.project_rootfs_downloading)
                                installUi.progress =
                                    if (total > 0) done.toFloat() / total else 0f
                                installUi.indeterminate = total <= 0
                                installUi.downloadDone = done
                                installUi.downloadTotal = total
                                updateDownloadSpeed(done)
                            }
                        },
                    )
                rootfs().install(
                    this,
                    tarball,
                    Rootfs.Progress { stage, done, total ->
                        runOnUiThread {
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            installUi.status = stage
                            installUi.progress =
                                if (total > 0) done.toFloat() / total else 0f
                        }
                    },
                )
                null
            },
            { ignored ->
                if (isFinishing || isDestroyed) return@run
                try {
                    rootfs().markSetupPending()
                } catch (error: IOException) {
                    Log.w(TAG, "写入初始化标记失败", error)
                }
                installUi.indeterminate = false
                installUi.progress = 0f
                installUi.status = ""
                installUi.phase = InstallPhase.PERMISSIONS
                onboarding.refreshPermissions()
            },
            { error ->
                if (isFinishing || isDestroyed) return@run
                installUi.failedFrom = InstallPhase.SOURCE
                installUi.phase = InstallPhase.FAILED
                installUi.indeterminate = false
                installUi.status = getString(R.string.project_install_failed, error.message)
            },
        )
    }
}
