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

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.onboarding.ui.InstallPhase
import cn.qqtheme.pocketenv.onboarding.ui.InstallUiState
import cn.qqtheme.pocketenv.project.repository.ProjectRepository
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.runtime.container.RootfsDownloader
import cn.qqtheme.pocketenv.runtime.container.RunningCommand
import cn.qqtheme.pocketenv.shared.model.GitOps
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Templates
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.snackbar.Snack
import cn.qqtheme.pocketenv.shared.snackbar.SnackStream
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerState
import cn.qqtheme.pocketenv.shared.util.GitFailure
import cn.qqtheme.pocketenv.shared.util.Prefs
import cn.qqtheme.pocketenv.system.host.AppExit
import cn.qqtheme.pocketenv.system.host.AppRestart
import cn.qqtheme.pocketenv.system.host.ConsentSection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.ArrayList
import java.util.HashMap
import java.util.LinkedHashSet
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.Consumer

/** git 检测结果三态：区分「确实未装」与「检测失败」，避免把失败误报成未安装。 */
enum class GitState {
    INSTALLED,
    MISSING,
    UNKNOWN,
}

/**
 * 项目台 ViewModel：承载项目台状态与后台脚本执行，Activity 只做装配与生命周期。
 *
 * <p>MAD 重构（阶段二）：从 ProjectActivity 拆出的状态宿主。持有安装向导 [installUi]
 * 与项目台 [ui]，通过 viewModelScope 协程 + [ProjectRepository] 执行 guest 脚本。
 * 后续将逐步把项目扫描、Agent 检测、Git 操作、安装流程等逻辑迁入。
 */
class ProjectViewModel(
    application: Application,
) : AndroidViewModel(application) {
    /**
     * guest 数据源。可替换以便测试注入 fake（[ProjectRepository] 方法均为 open 便于覆写）。
     */
    @JvmField
    var repository: ProjectRepository = ProjectRepository(application)
    private val app = getApplication<Application>()

    /** 首次安装/初始化向导状态（与 OnboardingViewModel 共享同一实例，由 Activity 装配）。 */
    @JvmField
    var installUi = InstallUiState()

    /** 项目台状态。 */
    @JvmField
    val ui = ProjectUiState()

    /** 已扫描项目（与 [ui] 同步）。 */
    @JvmField
    val projects: MutableList<Projects.Project> = ArrayList()

    /** 主线程投递器，用于把工作线程进度回调切回 UI。 */
    private val mainHandler = Handler(Looper.getMainLooper())

    /** 已安装 AI Agent（id → 工具），用于「使用 X 打开」菜单。 */
    @JvmField
    val installedAgents: MutableMap<String, Toolbox.Tool> = HashMap()

    /** AI Agent 检测进度：区分「检测中 / 完成 / 失败」。 */
    @JvmField
    var agentLoadState: AgentLoadState = AgentLoadState.LOADING

    /** 最近一次 Agent 检测失败的错误消息。 */
    @JvmField
    var lastAgentError: String? = null

    /**
     * 项目台瞬时反馈流：各业务方法成功/失败时发射 [Snack]，宿主 Compose 收集展示。
     * 取代 Activity 直投的 snacker（与宿主 snacker 同一套 [SnackStream]）。
     */
    @JvmField
    val snackStream = SnackStream()

    /** 瞬时反馈流（宿主 Compose 收集展示）。 */
    val snacks get() = snackStream.snacks

    /** 最近一次投递的提示，供单测断言（生产运行只读不依赖）。 */
    var lastSnack: Snack?
        get() = snackStream.lastSnack
        set(value) {
            snackStream.lastSnack = value
        }

    /** 克隆弹窗；确认后把修剪后的 URL 交给宿主执行 git clone。 */
    fun showCloneDialog(onClone: (String) -> Unit) {
        showDialog(
            DialogState.Input(
                app.getString(R.string.project_clone),
                app.getString(R.string.project_clone_hint),
                "",
                app.getString(R.string.project_clone_confirm),
                null,
                app.getString(R.string.project_clone_label),
            ),
        ) { event ->
            if (event is DialogEvent.InputSubmitted) {
                val trimmed = event.value.trim()
                if (trimmed.isNotEmpty()) {
                    clearDialog()
                    onClone(trimmed)
                }
            }
        }
    }

    /**
     * 退出确认弹窗；确认后由宿主执行真正退出（结束服务/杀进程）。
     *
     * @param onConfirmed 确认后宿主副作用，默认空实现（便于测试只验证状态）
     */
    fun showExitConfirm(onConfirmed: () -> Unit = {}) {
        showDialog(AppExit.confirmDialog(app)) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                onConfirmed()
            }
        }
    }

    /**
     * 重启确认弹窗；确认后由宿主执行真正重启（重建任务栈）。
     *
     * @param onConfirmed 确认后宿主副作用，默认空实现（便于测试只验证状态）
     */
    fun showRestartConfirm(onConfirmed: () -> Unit = {}) {
        showDialog(AppRestart.confirmDialog(app)) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                onConfirmed()
            }
        }
    }

    /** 结束运行中会话的确认弹窗；确认后由宿主执行真正移除会话。 */
    fun showStopSessionConfirm(
        sessionLabel: String,
        onConfirmed: () -> Unit,
    ) {
        showDialog(
            DialogState.Confirm(
                app.getString(R.string.terminal_stop_running_title),
                app.getString(R.string.terminal_stop_running_message, sessionLabel),
                app.getString(R.string.terminal_stop),
                danger = false,
                dismissLabel = app.getString(R.string.dialog_cancel),
                warning = true,
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                onConfirmed()
            }
        }
    }

    /** 当前弹窗的事件处理器：副作用只在这里，不进入 UiState；弹窗关闭时清空。 */
    private var dialogHandler: ((DialogEvent) -> Unit)? = null

    /** 打开弹窗并登记事件处理；同刻只有一个弹窗，旧处理器随之丢弃。 */
    private fun showDialog(
        state: DialogState,
        handler: (DialogEvent) -> Unit = {},
    ) {
        ui.dialog = state
        dialogHandler = handler
    }

    /** 清除当前弹窗并丢弃事件处理器。 */
    fun clearDialog() {
        dialogHandler = null
        ui.dialog = null
    }

    /** 弹窗事件入口：Dismiss 先关闭，再交给当前弹窗处理器（如需感知取消）；其余事件直接路由。 */
    fun onDialogEvent(event: DialogEvent) {
        val handler = dialogHandler
        if (handler == null) {
            clearDialog()
            return
        }
        if (event is DialogEvent.Dismiss) {
            clearDialog()
            handler(event)
        } else {
            handler(event)
        }
    }

    /** 新建项目菜单：Vue 3 / Android 已实现，其余模板用警告色标注「敬请期待」。 */
    fun showNewProjectMenu(
        onNewVue3: () -> Unit,
        onNewAndroid: () -> Unit = {},
    ) {
        val templates =
            listOf(
                DialogState.MenuItem("vue", app.getString(R.string.project_template_vue)),
                DialogState.MenuItem("android", app.getString(R.string.project_template_android)),
                DialogState.MenuItem("springboot", app.getString(R.string.project_template_springboot)),
                DialogState.MenuItem("uniappx", app.getString(R.string.project_template_uniappx)),
                DialogState.MenuItem("goframe", app.getString(R.string.project_template_goframe)),
                DialogState.MenuItem("react", app.getString(R.string.project_template_react)),
                DialogState.MenuItem("php", app.getString(R.string.project_template_php)),
                DialogState.MenuItem("mygo", app.getString(R.string.project_template_mygo)),
                DialogState.MenuItem("kotlin", app.getString(R.string.project_template_kotlin)),
                DialogState.MenuItem("rust", app.getString(R.string.project_template_rust)),
                DialogState.MenuItem("python", app.getString(R.string.project_template_python)),
                DialogState.MenuItem("java", app.getString(R.string.project_template_java)),
                DialogState.MenuItem("cpp", app.getString(R.string.project_template_cpp)),
                DialogState.MenuItem("flutter", app.getString(R.string.project_template_flutter)),
            )
        val actions =
            mapOf(
                "vue" to onNewVue3,
                "android" to onNewAndroid,
            )
        showDialog(
            DialogState.Menu(
                app.getString(R.string.project_new),
                templates,
                "",
                null,
                templates.map { it.key }.filterNot { it in actions }.toSet(),
            ),
        ) { event ->
            if (event is DialogEvent.MenuSelected) {
                clearDialog()
                actions[event.key]?.invoke()
                    ?: snackStream.emit(app.getString(R.string.project_coming_soon))
            }
        }
    }

    /**
     * 首次启动同意弹窗：未同意时弹出，同意后写入并关闭对应宿主（hub 用 [ui]，首启用 [installUi]）。
     * 「暂不使用」交回宿主（[onDecline]）处理，拒绝动作本身不退出。
     */
    fun showConsent(
        hub: Boolean,
        onDecline: Runnable,
    ) {
        val items =
            listOf(
                DialogState.ConsentItem(
                    "privacy",
                    app.getString(R.string.consent_item_privacy),
                    ConsentSection.PRIVACY_URL,
                ),
                DialogState.ConsentItem(
                    "agreement",
                    app.getString(R.string.consent_item_agreement),
                    ConsentSection.AGREEMENT_URL,
                ),
            )
        val close = {
            if (hub) {
                clearDialog()
            } else {
                dialogHandler = null
                installUi.dialog = null
            }
        }
        val consent =
            DialogState.Consent(
                app.getString(R.string.consent_title),
                app.getString(R.string.consent_message),
                items,
                app.getString(R.string.consent_agree),
                app.getString(R.string.consent_decline),
            )
        dialogHandler = { event ->
            when (event) {
                is DialogEvent.ConsentConfirmed -> {
                    viewModelScope.launch { ConsentSection.setConsentGranted(app, true) }
                    close()
                }

                DialogEvent.Dismiss -> {
                    // 拒绝不关闭弹窗，交由页面退出收场
                    onDecline.run()
                }

                else -> Unit
            }
        }
        if (hub) ui.dialog = consent else installUi.dialog = consent
    }

    /** 一个弹窗内：上半变更文件多选（默认全选），下半提交信息输入；确认后只暂存勾选项并提交。 */
    fun showCommitDialog(
        name: String,
        dir: String,
        files: List<String>,
        onCommit: (name: String, dir: String, files: List<String>, message: String) -> Unit,
    ) {
        val selected = LinkedHashSet<Int>()
        for (i in files.indices) selected.add(i)
        showDialog(
            DialogState.Checklist(
                app.getString(R.string.project_action_commit),
                files,
                selected,
                app.getString(R.string.project_commit_message_hint),
                "",
                app.getString(R.string.project_commit_confirm),
            ),
        ) { event ->
            if (event is DialogEvent.ChecklistConfirmed) {
                val chosen = event.selected
                if (chosen.isEmpty()) {
                    snackStream.emit(app.getString(R.string.project_commit_need_file))
                    return@showDialog
                }
                if (event.text.trim().isEmpty()) {
                    snackStream.emit(app.getString(R.string.project_commit_need_message))
                    return@showDialog
                }
                clearDialog()
                onCommit(name, dir, chosen, event.text.trim())
            }
        }
    }

    /** 弹窗展示提交历史；空仓库给「暂无提交」提示。 */
    fun showGitLogDialog(output: String?) {
        val text = output?.trim().orEmpty()
        showDialog(
            DialogState.Output(
                app.getString(R.string.project_action_log),
                if (text.isEmpty()) app.getString(R.string.project_log_empty) else text,
                true,
                false,
            ),
        )
    }

    /** 新建 Vue 3 项目名输入：非法名称提示且保留弹窗，合法则关弹窗后创建。 */
    fun showNewVue3NameDialog(onCreate: (String) -> Unit) = showProjectNameDialog(R.string.project_new_vue3_title, onCreate)

    /** 新建 Android 项目名输入：校验规则与 Vue 3 一致。 */
    fun showNewAndroidNameDialog(onCreate: (String) -> Unit) = showProjectNameDialog(R.string.project_new_android_title, onCreate)

    /** 项目名输入弹窗共用逻辑：非法名称提示且保留弹窗，合法则关弹窗后创建。 */
    private fun showProjectNameDialog(
        titleRes: Int,
        onCreate: (String) -> Unit,
    ) {
        showDialog(
            DialogState.Input(
                app.getString(titleRes),
                app.getString(R.string.project_name_hint),
                "",
                app.getString(R.string.project_create),
                null,
                app.getString(R.string.project_name_label),
            ),
        ) { event ->
            if (event is DialogEvent.InputSubmitted) {
                val name = event.value.trim()
                if (!Templates.isValidName(name)) {
                    snackStream.emit(app.getString(R.string.project_name_invalid))
                    return@showDialog
                }
                clearDialog()
                onCreate(name)
            }
        }
    }

    /** 工作区路径输入：预填当前值，空白忽略，非空关弹窗后持久化并刷新列表。 */
    fun showWorkspaceDialog() {
        showDialog(
            DialogState.Input(
                app.getString(R.string.project_workspace_label),
                app.getString(R.string.project_workspace_hint),
                workspace ?: "",
                app.getString(R.string.terminal_ok),
                null,
                app.getString(R.string.project_workspace_label),
            ),
        ) { event ->
            if (event is DialogEvent.InputSubmitted) {
                val trimmed = event.value.trim()
                if (trimmed.isEmpty()) return@showDialog
                clearDialog()
                viewModelScope.launch { saveWorkspace(trimmed) }
            }
        }
    }

    // ================================================================ 项目动作编排

    /** 项目目录：工作区 + 项目名。 */
    private fun projectDir(project: Projects.Project): String = Projects.resolveWorkspace(workspace) + "/" + project.name()

    /** Android 项目：构建 debug APK 并回调宿主安装，完成后刷新列表。 */
    fun buildAndInstallApk(
        project: Projects.Project,
        onBuilt: Runnable,
    ) {
        val dir = projectDir(project)
        runCommandDialog(
            app.getString(R.string.project_action_build_started, project.name()),
            { onLine -> repository.buildDebugApk(dir, onLine) },
            Runnable {
                onBuilt.run()
                refreshProjects(workspace)
            },
            stoppable = true,
        )
    }

    /**
     * Vue3/Vite 项目：弹窗内安装依赖并启动开发服务器，实时滚动 info 级日志；
     * dev server 常驻，用户可随时点「终止」发 SIGINT 停掉。
     */
    fun runViteDev(project: Projects.Project) {
        runCommandDialog(
            app.getString(R.string.project_run_started, project.name()),
            { onLine -> repository.runViteDev(projectDir(project), onLine) },
            null,
            stoppable = true,
        )
    }

    /** Vue3/Vite 项目：执行 npm run build 生成发布产物（dist），实时滚动 info 级日志。 */
    fun buildViteRelease(project: Projects.Project) {
        runCommandDialog(
            app.getString(R.string.project_action_generate_release_started, project.name()),
            { onLine -> repository.buildViteRelease(projectDir(project), onLine) },
            Runnable { refreshProjects(workspace) },
            stoppable = true,
        )
    }

    /**
     * 生成发布包：先检测 release 签名；已配置则检查 Download 是否已有同名包，
     * 有则让用户选择「重新生成」或「安装」，没有则直接构建。未配置签名弹占位提示。
     */
    fun generateRelease(
        project: Projects.Project,
        onInstall: (String) -> Unit,
    ) {
        runTask(
            "generate-release-check",
            { repository.checkReleaseSigning(projectDir(project)) },
            onDone = { output ->
                onReleaseSigningChecked(project, output) { checkExistingRelease(project, onInstall) }
            },
            onError = { error ->
                emitSnack(app.getString(R.string.project_generate_release_check_failed, error.message ?: ""), true)
            },
        )
    }

    /** 已有同名发布包时弹「重新生成 / 安装」；检测失败不阻挡生成，直接走构建。 */
    private fun checkExistingRelease(
        project: Projects.Project,
        onInstall: (String) -> Unit,
    ) {
        runTask(
            "release-artifact-check",
            { repository.existingReleaseApk(projectDir(project)) },
            onDone = { name ->
                val apk = name.trim()
                if (apk.isEmpty()) buildReleaseApk(project) else showReleaseExistsDialog(project, apk, onInstall)
            },
            onError = { buildReleaseApk(project) },
        )
    }

    /** 发布包已存在：重新生成会覆盖，或直接安装 Download 中的现有包。 */
    private fun showReleaseExistsDialog(
        project: Projects.Project,
        apk: String,
        onInstall: (String) -> Unit,
    ) {
        showDialog(
            DialogState.Menu(
                app.getString(R.string.project_release_exists_title),
                listOf(
                    DialogState.MenuItem("regenerate", app.getString(R.string.project_release_regenerate)),
                    DialogState.MenuItem("install", app.getString(R.string.project_release_install)),
                ),
                app.getString(R.string.project_release_exists_message, apk),
                null,
            ),
        ) { event ->
            if (event is DialogEvent.MenuSelected) {
                clearDialog()
                if (event.key == "install") onInstall(apk) else buildReleaseApk(project)
            }
        }
    }

    /** 已配置签名：构建 release APK 到 /sdcard/Download/，完成后刷新列表。 */
    private fun buildReleaseApk(project: Projects.Project) {
        runCommandDialog(
            app.getString(R.string.project_action_generate_release_started, project.name()),
            { onLine -> repository.buildReleaseApk(projectDir(project), onLine) },
            Runnable { refreshProjects(workspace) },
            stoppable = true,
        )
    }

    /** 克隆仓库到指定工作区目录，完成后刷新列表。 */
    fun cloneProject(
        dir: String,
        url: String,
    ) {
        runCommandDialog(
            app.getString(R.string.project_clone_started),
            { onLine -> repository.clone(dir, url, onLine) },
            Runnable { refreshProjects(workspace) },
        )
    }

    /** 解压模板创建 Vue 3 项目并 git init，完成后刷新列表。 */
    fun createVue3Project(
        name: String,
        rootfs: Rootfs,
    ) {
        createProject(name) { onLine -> repository.createVue3(rootfs, workspace, name, onLine) }
    }

    /** 解压模板创建 Android 项目并 git init，完成后刷新列表。 */
    fun createAndroidProject(
        name: String,
        rootfs: Rootfs,
    ) {
        createProject(name) { onLine -> repository.createAndroid(rootfs, workspace, name, onLine) }
    }

    /** 模板创建共用流程：展示执行弹窗，完成后刷新项目列表。 */
    private fun createProject(
        name: String,
        task: (Consumer<String>) -> String,
    ) {
        runCommandDialog(
            app.getString(R.string.project_create_started, name),
            task,
            Runnable { refreshProjects(workspace) },
        )
    }

    /** 拉取远端更新，弹窗展示输出，完成刷新列表。 */
    fun gitPull(dir: String) {
        runCommandDialog(
            app.getString(R.string.project_action_pull_started),
            { onLine -> repository.gitPull(dir, onLine) },
            Runnable { refreshProjects(workspace) },
        )
    }

    /** 推送本地提交，弹窗展示输出，完成刷新列表。 */
    fun gitPush(dir: String) {
        runCommandDialog(
            app.getString(R.string.project_action_push_started),
            { onLine -> repository.gitPush(dir, onLine) },
            Runnable { refreshProjects(workspace) },
        )
    }

    /**
     * 内容搜索：在仓库根执行 git grep，结果写回抽屉状态。
     *
     * <p>搜索期间关键字被改动时丢弃结果，避免旧命中覆盖新输入。
     */
    fun searchGitContent(query: String) {
        val root = ui.gitDrawer.repoRoot ?: return
        if (query.isBlank()) return
        ui.gitDrawer =
            ui.gitDrawer.copy(
                search = ui.gitDrawer.search.copy(query = query, searched = query, searching = true, hits = emptyList()),
            )
        runTask(
            "git-grep",
            { repository.gitGrep(root, query) },
            onDone = { output ->
                if (ui.gitDrawer.search.query == query) {
                    ui.gitDrawer =
                        ui.gitDrawer.copy(
                            search = ui.gitDrawer.search.copy(searching = false, hits = GitOps.parseGrep(output)),
                        )
                }
            },
            onError = { error ->
                if (ui.gitDrawer.search.query == query) {
                    ui.gitDrawer =
                        ui.gitDrawer.copy(search = ui.gitDrawer.search.copy(searched = null, searching = false))
                    emitSnack(GitFailure.message(app, error), true)
                }
            },
        )
    }

    /** Git 提交：先查变更，有变更则弹「勾选文件 + 提交信息」共用一个弹窗。 */
    fun startGitCommit(
        name: String,
        dir: String,
    ) {
        runTask(
            "git-status-$name",
            { repository.gitStatus(dir) },
            onDone = { output ->
                val files = GitOps.changedFiles(output)
                if (files.isEmpty()) {
                    emitSnack(app.getString(R.string.project_commit_empty))
                } else {
                    showCommitDialog(name, dir, files) { _, d, selected, message ->
                        commitProject(d, selected, message)
                    }
                }
            },
            onError = { error ->
                emitSnack(app.getString(R.string.project_action_git_failed, "git status", error.message), true)
            },
        )
    }

    /** 只暂存勾选文件并提交，弹窗展示输出。 */
    private fun commitProject(
        dir: String,
        files: List<String>,
        message: String,
    ) {
        runCommandDialog(
            app.getString(R.string.project_commit_running),
            { onLine -> repository.commit(dir, files, message, onLine) },
            Runnable { refreshProjects(workspace) },
        )
    }

    /** Git 历史记录：拉取最近提交日志，弹窗逐行展示。 */
    fun startGitLog(
        name: String,
        dir: String,
    ) {
        runTask(
            "git-log-$name",
            { repository.gitLog(dir) },
            onDone = { output -> showGitLogDialog(output) },
            onError = { error ->
                emitSnack(app.getString(R.string.project_action_git_failed, "git log", error.message), true)
            },
        )
    }

    /** 「Git 初始化」确认弹窗；确认后由调用方执行 git init。 */
    fun showGitInitConfirm(
        name: String,
        onConfirmed: () -> Unit,
    ) {
        showDialog(
            DialogState.Confirm(
                app.getString(R.string.project_git_init_title),
                app.getString(R.string.project_git_init_message, name),
                app.getString(R.string.project_git_init),
                danger = false,
                dismissLabel = app.getString(R.string.dialog_cancel),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                onConfirmed()
            }
        }
    }

    /** 在项目目录初始化 Git 仓库，完成后刷新列表（类型变为 Git 仓库）。 */
    fun gitInit(dir: String) {
        runCommandDialog(
            app.getString(R.string.project_git_init_started),
            { onLine -> repository.gitInit(dir, onLine) },
            Runnable { refreshProjects(workspace) },
        )
    }

    /** 打开 Git 管理抽屉：定位仓库根并加载全仓库文件树；失败时收起抽屉并提示。 */
    fun openGitManagement(dir: String) {
        ui.gitDrawer = GitDrawerState(loading = true)
        ui.gitDrawerOpen = true
        runTask(
            "git-root-$dir",
            { repository.gitTopLevel(dir).trim() },
            onDone = { root ->
                if (root.isEmpty()) {
                    closeGitDrawer()
                    emitSnack(app.getString(R.string.terminal_git_not_repo), true)
                    return@runTask
                }
                ui.gitDrawer = GitDrawerState(repoRoot = root, loading = true)
                loadGitFiles(root)
            },
            onError = { error ->
                closeGitDrawer()
                emitSnack(GitFailure.message(app, error), true)
            },
        )
    }

    /** 加载仓库根下的受版本管理文件树。 */
    private fun loadGitFiles(root: String) {
        runTask(
            "git-files-$root",
            { repository.gitListFiles(root) },
            onDone = { output ->
                ui.gitDrawer =
                    GitDrawerState(
                        repoRoot = root,
                        files = GitOps.buildTree(GitOps.listFiles(output)),
                        loading = false,
                    )
            },
            onError = { error ->
                closeGitDrawer()
                emitSnack(GitFailure.message(app, error), true)
            },
        )
    }

    /** 收起 Git 管理抽屉并清空内容，避免下次打开闪现旧仓库。 */
    private fun closeGitDrawer() {
        ui.gitDrawerOpen = false
        ui.gitDrawer = GitDrawerState()
    }

    /** 删除项目目录并刷新列表。 */
    fun deleteProject(dir: String) {
        runCommandDialog(
            app.getString(R.string.project_action_delete_started),
            { onLine -> repository.deleteProject(dir, onLine) },
            Runnable { refreshProjects(workspace) },
        )
    }

    /** 投递瞬时提示（供单测检查 [lastSnack]）。 */
    private fun emitSnack(
        message: String,
        long: Boolean = false,
    ) {
        snackStream.emit(message, long)
    }

    /**
     * 通用命令等待弹窗：任务通过 [Consumer] 逐行回传 CLI 输出，弹窗内实时滚动展示，
     * 执行中禁止关闭；结束后替换为完整输出或带日志尾巴的失败信息，并回调 [onDone]。
     *
     * @param stoppable 执行中是否提供危险色「终止」按钮（发送 SIGINT 中断长任务）
     */
    fun runCommandDialog(
        title: String,
        task: (Consumer<String>) -> String,
        onDone: Runnable?,
        stoppable: Boolean = false,
    ) {
        val stopped = AtomicBoolean(false)
        val tail = StringBuilder()
        val lastUpdate = longArrayOf(0L)
        // 回调来自 IO 线程：只累积日志，按 100ms 节流后切主线程刷新弹窗，避免每行都触发重组
        val onLine =
            Consumer<String> { line ->
                val snapshot: String?
                var post = false
                synchronized(tail) {
                    tail.append(line).append('\n')
                    while (tail.length > 4000) tail.delete(0, 2000)
                    val now = System.currentTimeMillis()
                    post = now - lastUpdate[0] >= 100
                    if (post) lastUpdate[0] = now
                    snapshot = if (post) tail.toString() else null
                }
                if (post) {
                    viewModelScope.launch {
                        val current = ui.dialog
                        // 任务已结束（busy=false）或弹窗被替换时，丢弃迟到的刷新
                        if (current is DialogState.Output && current.busy) {
                            ui.dialog = current.copy(text = snapshot!!)
                        }
                    }
                }
            }
        showDialog(DialogState.Output(title, app.getString(R.string.project_running), true, true, stoppable)) { event ->
            if (event is DialogEvent.StopPressed) {
                // 只发一次 SIGINT；后续由进程退出触发的 onError 展示「已终止」
                if (stopped.compareAndSet(false, true)) RunningCommand.sigint()
            }
        }
        runTask(
            "run-script",
            { task(onLine) },
            onDone = { result ->
                showDialog(
                    DialogState.Output(
                        title,
                        if (result.isEmpty()) app.getString(R.string.project_done) else result,
                        true,
                        false,
                    ),
                )
                onDone?.run()
            },
            onError = { error ->
                val message =
                    if (stopped.get()) {
                        app.getString(R.string.project_stopped)
                    } else {
                        app.getString(R.string.project_run_failed, error.message)
                    }
                val log = synchronized(tail) { tail.toString().trimEnd() }
                showDialog(
                    DialogState.Output(
                        title,
                        if (log.isEmpty()) message else message + "\n\n" + log,
                        true,
                        false,
                    ),
                )
                // 用户主动终止时不再触发后续动作（如安装残留 APK / 刷新），失败路径照旧回调
                if (!stopped.get()) onDone?.run()
            },
        )
    }

    /** 删除项目：第一次确认，第二次确认后才真正删除目录。 */
    fun confirmDeleteProject(
        name: String,
        dir: String,
        onDelete: (String, String) -> Unit,
    ) {
        showDialog(
            DialogState.Confirm(
                app.getString(R.string.project_action_delete),
                app.getString(R.string.project_action_delete_confirm, name),
                app.getString(R.string.project_action_delete_button),
                true,
                app.getString(R.string.dialog_cancel),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                showSecondDeleteConfirm(name, dir, onDelete)
            }
        }
    }

    /** 第二次删除确认：复用同一套按钮/文案，确认后执行删除。 */
    fun showSecondDeleteConfirm(
        name: String,
        dir: String,
        onDelete: (String, String) -> Unit,
    ) {
        showDialog(
            DialogState.Confirm(
                app.getString(R.string.project_action_delete),
                app.getString(R.string.project_action_delete_confirm2, name),
                app.getString(R.string.project_action_delete_button),
                true,
                app.getString(R.string.dialog_cancel),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                onDelete(name, dir)
            }
        }
    }

    /** 未检测到 release 签名：弹「配置签名」占位确认框。 */
    fun showNoSigningDialog() {
        showDialog(
            DialogState.Confirm(
                app.getString(R.string.project_action_generate_release),
                app.getString(R.string.project_generate_release_no_signing),
                app.getString(R.string.project_generate_release_configure_signing),
                false,
                app.getString(R.string.dialog_cancel),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                snackStream.emit(app.getString(R.string.project_coming_soon))
            }
        }
    }

    /** 检测结果决策：已配置签名则触发构建（回调宿主），未配置则弹「配置签名」占位。 */
    fun onReleaseSigningChecked(
        project: Projects.Project,
        output: String,
        onBuildRelease: (Projects.Project) -> Unit,
    ) {
        if (Projects.isReleaseSigned(output)) onBuildRelease(project) else showNoSigningDialog()
    }

    /**
     * 长按项目弹出「操作」菜单：Android/Vite 首列「运行」，Git 仓库再列拉取/推送，
     * 然后 Agent 打开，末尾删除。状态分支（检测中/检测失败/无 agent）在此判定，
     * 动作经 [onAction] 回调交给宿主执行。
     */
    fun showOpenWith(
        project: Projects.Project,
        onAction: (key: String, project: Projects.Project, dir: String) -> Unit,
    ): DialogState {
        // 区分「检测中 / 检测失败 / 真未安装」，避免把未加载完或失败误报成「未安装」
        if (agentLoadState == AgentLoadState.LOADING) {
            return showProjectDialog(
                DialogState.Output(
                    app.getString(R.string.project_actions),
                    app.getString(R.string.project_checking_agents),
                    false,
                    false,
                ),
            )
        }
        if (agentLoadState == AgentLoadState.FAILED) {
            return showProjectDialog(
                DialogState.Confirm(
                    app.getString(R.string.project_actions),
                    app.getString(R.string.project_agents_check_failed, lastAgentError),
                    app.getString(R.string.project_retry),
                    false,
                    app.getString(R.string.dialog_cancel),
                ),
            ) { event ->
                if (event is DialogEvent.ConfirmPressed) {
                    clearDialog()
                    refreshAgents()
                }
            }
        }
        val isGit = Projects.isGitType(project.type())
        val isAndroid = Projects.isAndroidType(project.type())
        val isVite = Projects.isViteType(project.type())
        // 无 Agent 只挡「打开方式」：Git 操作与删除不依赖 Agent，未装 Agent 时仍应可用
        if (installedAgents.isEmpty() && !isGit && !isAndroid && !isVite) {
            return showProjectDialog(
                DialogState.Confirm(
                    app.getString(R.string.project_actions),
                    app.getString(R.string.project_no_agent),
                    app.getString(R.string.menu_settings),
                    false,
                    app.getString(R.string.dialog_cancel),
                ),
            ) { event ->
                if (event is DialogEvent.ConfirmPressed) {
                    clearDialog()
                    onAction("settings", project, "")
                }
            }
        }
        val dir = Projects.resolveWorkspace(workspace) + "/" + project.name()
        val items = ArrayList<DialogState.MenuItem>()
        // 「运行」「生成发布包」放首位（Android/Vite），其后 Git 源码管理/初始化，再 Agent 打开，末尾删除；一律用稳定 key 区分
        if (isAndroid || isVite) {
            items.add(DialogState.MenuItem("run", app.getString(R.string.project_action_run)))
            items.add(DialogState.MenuItem("generate-release", app.getString(R.string.project_action_generate_release)))
        }
        if (isGit) {
            items.add(DialogState.MenuItem("git-manage", app.getString(R.string.terminal_menu_git)))
        } else {
            items.add(DialogState.MenuItem("git-init", app.getString(R.string.project_action_git_init)))
        }
        for (agent in installedAgents.values) {
            items.add(
                DialogState.MenuItem(
                    "agent:${agent.id()}",
                    app.getString(R.string.project_open_with_format, agent.title()),
                ),
            )
        }
        items.add(DialogState.MenuItem("delete", app.getString(R.string.project_action_delete_menu)))

        return showProjectDialog(
            DialogState.Menu(
                app.getString(R.string.project_actions),
                items,
                project.name(),
                "delete",
            ),
        ) { event ->
            if (event is DialogEvent.MenuSelected) {
                clearDialog()
                onAction(event.key, project, dir)
            }
        }
    }

    /** 组装并写入项目台弹窗，返回弹窗供测试断言。 */
    private fun <T : DialogState> showProjectDialog(
        dialog: T,
        handler: (DialogEvent) -> Unit = {},
    ): T {
        showDialog(dialog, handler)
        return dialog
    }

    /** 用户可见的工作区路径（未解析，如 ~/work/）。 */
    @JvmField
    var workspace: String? = null

    /** 从偏好读取工作区路径并同步到 [ui]。 */
    suspend fun loadWorkspace() {
        val prefs = Prefs(getApplication())
        workspace = prefs.string(prefs.workspace) ?: Projects.DEFAULT_WORKSPACE
        ui.workspace = workspace ?: ""
    }

    /** 保存工作区并刷新项目列表；空白输入忽略。 */
    suspend fun saveWorkspace(value: String) {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return
        workspace = trimmed
        ui.workspace = trimmed
        val prefs = Prefs(getApplication())
        prefs.putString(prefs.workspace, trimmed)
        refreshProjects(trimmed)
    }

    /** 引导安装 git 的弹窗引用：装完或取消后据此关闭，避免返回项目台时残留。 */
    private var gitMissingDialog: DialogState? = null

    /** 「去安装」回调，由 Activity 注入以带环境 Tab 打开设置页。 */
    @JvmField
    var onOpenGitInstall: (() -> Unit)? = null

    /** 检测 git 安装状态：已装则关闭引导弹窗；确认未装且允许提示时弹出该弹窗。 */
    fun refreshGit(
        promptIfMissing: Boolean,
        consentPending: Boolean,
    ) {
        checkGitInstalled { state ->
            if (state == GitState.INSTALLED) {
                dismissGitMissingDialog()
            } else if (state == GitState.MISSING && promptIfMissing) {
                showGitMissingDialog(consentPending)
            }
        }
    }

    /** git 已装则执行 onReady；未装或检测失败均弹窗引导去设置页安装。 */
    fun ensureGit(
        consentPending: Boolean,
        onReady: Runnable,
    ) {
        checkGitInstalled { state ->
            if (state == GitState.INSTALLED) onReady.run() else showGitMissingDialog(consentPending)
        }
    }

    /** 检测 git 是否已安装，结果回调在主线程。 */
    fun checkGitInstalled(callback: (GitState) -> Unit) {
        runTask(
            "git-check",
            { repository.gitInstalledStatus() },
            onDone = { output -> callback(parseGitState(output)) },
            onError = { callback(GitState.UNKNOWN) },
        )
    }

    /** 弹出「git 未安装」引导弹窗；首次同意未决时不得覆盖同意弹窗。 */
    fun showGitMissingDialog(consentPending: Boolean) {
        if (consentPending) return
        val current = gitMissingDialog
        if (current != null && ui.dialog == current) return
        val app = getApplication<Application>()
        val dialog =
            DialogState.Confirm(
                app.getString(R.string.git_missing_title),
                app.getString(R.string.git_missing_message),
                app.getString(R.string.git_missing_install),
                false,
                app.getString(R.string.dialog_cancel),
            )
        gitMissingDialog = dialog
        showDialog(dialog) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                onOpenGitInstall?.invoke()
            }
        }
    }

    /** 关闭引导安装弹窗（仅在仍显示该弹窗时清空）。 */
    fun dismissGitMissingDialog() {
        val current = gitMissingDialog
        if (current != null && ui.dialog == current) clearDialog()
        gitMissingDialog = null
    }

    /** 解析状态脚本输出为三态：git=1 已装，git=0 未装，其余视为检测失败。 */
    private fun parseGitState(output: String): GitState {
        val installed = Toolbox.parseInstalled(output)["git"]
        return when {
            installed == null -> GitState.UNKNOWN
            installed -> GitState.INSTALLED
            else -> GitState.MISSING
        }
    }

    /** 检测已安装的 AI Agent 并刷新 [ui]。 */
    fun refreshAgents() {
        agentLoadState = AgentLoadState.LOADING
        ui.agentState = AgentLoadState.LOADING
        runTask(
            "project-agents",
            { repository.agentsStatus() },
            onDone = { output ->
                installedAgents.clear()
                val installed = Toolbox.parseInstalled(output)
                for (tool in Toolbox.aiAgents()) {
                    if (installed[tool.id()] == true) installedAgents[tool.id()] = tool
                }
                agentLoadState = AgentLoadState.DONE
                ui.installedAgents = ArrayList(installedAgents.values)
                ui.agentState = AgentLoadState.DONE
            },
            onError = { error ->
                // 检测失败与「未安装」不同：保留错误消息，点开项目时提示检测失败
                agentLoadState = AgentLoadState.FAILED
                lastAgentError = error.message
                ui.agentError = lastAgentError
                ui.agentState = AgentLoadState.FAILED
            },
        )
    }

    /** 扫描工作区下的项目并刷新 [ui]。 */
    fun refreshProjects(workspace: String?) {
        ui.loading = true
        ui.scanError = null
        runTask(
            "scan-projects",
            { repository.scanProjects(workspace) },
            onDone = { output ->
                projects.clear()
                projects.addAll(Projects.parse(output))
                ui.projects = ArrayList(projects)
                ui.loading = false
            },
            onError = { error ->
                ui.scanError = error.message
                ui.loading = false
            },
        )
    }

    /** 下载速度估算：上一次进度回调的字节数与时间。 */
    private var lastDone = 0L
    private var lastTimeMs = 0L
    private var lastSpeed = 0L

    /** rootfs 安装完成回调，由 Activity 注入以继续权限引导。 */
    @JvmField
    var onInstalled: (() -> Unit)? = null

    /** 下载并解压 Ubuntu rootfs；customUrl 非空时优先使用自定义地址。 */
    fun install(
        rootfs: Rootfs,
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) {
        val app = getApplication<Application>()
        installUi.phase = InstallPhase.RUNNING
        installUi.indeterminate = false
        installUi.status = app.getString(R.string.project_preparing_download)
        installUi.progress = 0f
        lastDone = 0
        lastTimeMs = 0
        lastSpeed = 0
        installUi.downloadDone = 0
        installUi.downloadTotal = -1
        installUi.speedBytes = 0
        installUi.etaSeconds = -1
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val tarball =
                        RootfsDownloader(app).download(
                            sourceIndex,
                            customUrl,
                            customSha256,
                            RootfsDownloader.Progress { done, total ->
                                postToMain {
                                    installUi.status = app.getString(R.string.project_rootfs_downloading)
                                    installUi.progress =
                                        if (total > 0) done.toFloat() / total else 0f
                                    installUi.indeterminate = total <= 0
                                    installUi.downloadDone = done
                                    installUi.downloadTotal = total
                                    updateDownloadSpeed(done)
                                }
                            },
                        )
                    rootfs.install(
                        app,
                        tarball,
                        Rootfs.Progress { stage, done, total ->
                            postToMain {
                                installUi.status = stage
                                installUi.progress =
                                    if (total > 0) done.toFloat() / total else 0f
                            }
                        },
                    )
                }
                if (!viewModelScope.isActive) return@launch
                try {
                    rootfs.markSetupPending()
                } catch (error: IOException) {
                    Log.w(TAG, "写入初始化标记失败", error)
                }
                installUi.indeterminate = false
                installUi.progress = 0f
                installUi.status = ""
                installUi.phase = InstallPhase.PERMISSIONS
                onInstalled?.invoke()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                if (!viewModelScope.isActive) return@launch
                installUi.failedFrom = InstallPhase.SOURCE
                installUi.phase = InstallPhase.FAILED
                installUi.indeterminate = false
                installUi.status = app.getString(R.string.project_install_failed, error.message)
            }
        }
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

    /** 切回主线程执行（进度回调来自下载/解压工作线程）。 */
    private fun postToMain(block: () -> Unit) {
        mainHandler.post(block)
    }

    /**
     * 在后台执行任意任务，结束回主线程回调。
     * 用于需要宿主侧预处理（如模板解压）再执行脚本的场景。
     */
    fun runTask(
        name: String,
        task: () -> String,
        onDone: (result: String) -> Unit,
        onError: (error: Exception) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { task() }
                onDone(result)
            } catch (error: Exception) {
                Log.e(TAG, "$name failed", error)
                onError(error)
            }
        }
    }

    companion object {
        private const val TAG = "Project"
    }
}
