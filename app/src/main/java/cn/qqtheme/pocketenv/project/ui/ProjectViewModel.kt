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
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.BuildConfig
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.host.AppExit
import cn.qqtheme.pocketenv.host.AppRestart
import cn.qqtheme.pocketenv.project.model.DispatchTask
import cn.qqtheme.pocketenv.project.repository.ProjectRepository
import cn.qqtheme.pocketenv.project.store.DispatchTaskStore
import cn.qqtheme.pocketenv.project.store.RoomDispatchTaskStore
import cn.qqtheme.pocketenv.runtime.container.RunningCommand
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.shared.git.GitCoordinator
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Templates
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.state.InstallUiState
import cn.qqtheme.pocketenv.shared.ui.TerminalSupport
import cn.qqtheme.pocketenv.shared.ui.UpdateDialog
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType
import cn.qqtheme.pocketenv.shared.ui.title
import cn.qqtheme.pocketenv.shared.ui.toolboxLanguage
import cn.qqtheme.pocketenv.shared.util.LogTail
import cn.qqtheme.pocketenv.shared.util.Prefs
import cn.qqtheme.pocketenv.shared.util.UpdateSupport
import cn.qqtheme.pocketenv.shared.util.mergeLogTail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
 * 项目台 ViewModel：状态宿主与弹窗基础设施，Activity 只做装配与生命周期。
 *
 * <p>持有安装向导 [installUi]、项目台 [ui] 与连接器执行入口；业务按域拆到同包扩展函数文件
 * `ProjectViewModelGit`/`ProjectViewModelTemplates`/`ProjectViewModelInstall`，与本类共用
 * 状态与弹窗基础设施（[showDialog]/[projectDir]/[emitSnack] 等）。
 */
class ProjectViewModel(
    application: Application,
) : AndroidViewModel(application) {
    /**
     * guest 数据源。可替换以便测试注入 fake（[ProjectRepository] 方法均为 open 便于覆写）。
     */
    @JvmField
    var repository: ProjectRepository = ProjectRepository(application)
    internal val app = getApplication<Application>()

    /** 应用可写目录与公共 Download 的桥；测试可替换以注入 fake。 */
    @JvmField
    var storage: StorageBridge = StorageBridge(application)

    /** 派活任务持久化存储；测试可替换以注入 fake。 */
    @JvmField
    var taskStore: DispatchTaskStore = RoomDispatchTaskStore.create(application)

    /** 任务写入串行化：避免并发 upsert 乱序覆盖较新的任务快照。 */
    private val persistMutex = Mutex()

    /** 每个任务的最新快照：节流落库时只写最新一份，避免中间快照排队。 */
    private val latestTasks = HashMap<String, DispatchTask>()

    /** 已成功写入存储的任务快照：内容未变的重复落库直接跳过。 */
    private val persistedTasks = HashMap<String, DispatchTask>()

    /** 等待节流写入的任务 id。 */
    private val dirtyTaskIds = LinkedHashSet<String>()

    /** 流式快照节流写库协程。 */
    private var throttledPersistJob: Job? = null

    /** 持久化任务是否已加载，避免重复合并。 */
    private var tasksLoaded = false

    /** 从数据库加载派活任务并与当前内存任务合并（内存快照优先，新任务在前）。 */
    fun loadPersistedTasks() {
        if (tasksLoaded) return
        tasksLoaded = true
        viewModelScope.launch {
            val loaded =
                withContext(Dispatchers.IO) {
                    runCatching { taskStore.load() }
                        .onFailure { Log.w("ProjectViewModel", "load dispatch tasks failed", it) }
                        .getOrDefault(emptyList())
                }
            if (loaded.isEmpty()) return@launch
            ui.tasks = (ui.tasks + loaded).distinctBy { it.id }.sortedByDescending { it.createdAt }
        }
    }

    /** 立即持久化派活任务终态或创建/停止快照；写入失败只记录日志，不阻断任务运行。 */
    fun persistTask(task: DispatchTask) {
        latestTasks[task.id] = task
        dirtyTaskIds.remove(task.id)
        viewModelScope.launch { persistLatest(task.id) }
    }

    /** 合并流式中间事件快照，按固定间隔只落盘最新一份；终态仍走 [persistTask] 立即写入。 */
    fun persistTaskThrottled(task: DispatchTask) {
        latestTasks[task.id] = task
        dirtyTaskIds += task.id
        if (throttledPersistJob?.isActive == true) return
        throttledPersistJob =
            viewModelScope.launch {
                while (true) {
                    delay(TASK_PERSIST_THROTTLE_MS)
                    val ids = dirtyTaskIds.toList()
                    if (ids.isEmpty()) break
                    dirtyTaskIds.clear()
                    ids.forEach { persistLatest(it) }
                    if (dirtyTaskIds.isEmpty()) break
                }
            }
    }

    private suspend fun persistLatest(id: String) {
        persistMutex.withLock {
            val snapshot = latestTasks[id] ?: return
            if (persistedTasks[id] == snapshot) return
            withContext(Dispatchers.IO) {
                runCatching { taskStore.upsert(snapshot) }
                    .onSuccess { persistedTasks[id] = snapshot }
                    .onFailure { Log.w("ProjectViewModel", "persist dispatch task failed: $id", it) }
            }
        }
    }

    /** 未持久化备份检查是否进行中：防止进入工作台时重复扫描。 */
    internal var backupCheckRunning = false

    /** 备份持久保存/删除操作是否进行中：防止重复点击。 */
    internal var backupActionRunning = false

    /** 与终端页共用的 Git 协调器：统一仓库读取、校验与弹窗数据构造。 */
    internal val git: GitCoordinator by lazy { GitCoordinator { repository } }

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
    internal val mainHandler = Handler(Looper.getMainLooper())

    /** 已安装智能体（id → 工具）：项目启动器用于「使用 X 打开」，ACP 智能体用于派活页。 */
    @JvmField
    val installedAgents: MutableMap<String, Toolbox.Tool> = HashMap()

    /** AI Agent 检测进度：区分「检测中 / 完成 / 失败」。 */
    @JvmField
    var agentLoadState: AgentLoadState = AgentLoadState.LOADING

    /** 最近一次 Agent 检测失败的错误消息。 */
    @JvmField
    var lastAgentError: String? = null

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

    /**
     * 结束运行中会话的确认弹窗（复用终端页文案与警告语义）；确认后回调 [onConfirmed]，
     * 携带服务会话列表下标，由宿主真正移除会话。
     */
    fun confirmStopSession(
        index: Int,
        sessionLabel: String,
        onConfirmed: (Int) -> Unit,
    ) {
        showDialog(TerminalSupport.stopSessionConfirmDialog(app, sessionLabel)) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                onConfirmed(index)
            }
        }
    }

    /** 当前弹窗的事件处理器：副作用只在这里，不进入 UiState；弹窗关闭时清空。 */
    private var dialogHandler: ((DialogEvent) -> Unit)? = null

    /** 打开弹窗并登记事件处理；同刻只有一个弹窗，旧处理器随之丢弃。 */
    internal fun showDialog(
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

    // ---------------- 版本更新 ----------------

    /** 启动检查守卫：每次进程启动只查一次。 */
    private val updateChecked = AtomicBoolean(false)

    /**
     * 启动后台检查新版本（每次启动仅一次，由 [updateChecked] 守卫）：
     * 由项目控制器根入口（onCreate，覆盖项目台与终端恢复两条首帧路径，不绑定具体页面）触发，
     * 经 [ProjectRepository.fetchUpdateMetaText] 拉 Gitee 版本元数据，
     * 远端 [UpdateMeta.isNewer] 时置 [ProjectUiState.newVersion] 以展示「发现新版本」徽标。
     * 未同意隐私政策时不发起请求（不占用 [updateChecked]，同意后由同意回调再次触发）。
     * 拉取/解析失败静默吞掉（启动检查不阻塞、不报错）。
     */
    fun checkUpdateOnStartup() {
        if (!ConsentSection.consentGranted()) return
        if (!updateChecked.compareAndSet(false, true)) return
        viewModelScope.launch {
            val json =
                withContext(Dispatchers.IO) {
                    try {
                        repository.fetchUpdateMetaText(UpdateSupport.META_URL_GITEE)
                    } catch (e: Exception) {
                        null
                    }
                } ?: return@launch
            withContext(Dispatchers.Main) {
                try {
                    val meta = UpdateSupport.parse(json)
                    if (meta.isNewer(BuildConfig.VERSION_CODE)) ui.newVersion = meta
                } catch (e: Exception) {
                    // 解析失败静默，避免打断启动体验
                }
            }
        }
    }

    /**
     * 打开更新详情弹窗（与设置页「关于」共用 [UpdateDialog.create]）；
     * 打开即视为本次启动已读（[ProjectUiState.newVersion] 置空，徽标随之隐藏）。
     * 「立即更新」经 [onOpenUrl] 跳 Gitee 发布页。
     */
    fun showUpdateDialog(onOpenUrl: (String) -> Unit) {
        val meta = ui.newVersion ?: return
        ui.newVersion = null
        showDialog(UpdateDialog.create(app, meta, BuildConfig.VERSION_NAME)) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                onOpenUrl(meta.releaseUrlGitee())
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
                    viewModelScope.launch {
                        ConsentSection.setConsentGranted(app, true)
                        // 同意后补做启动更新检查（此前因未同意被门控跳过）
                        checkUpdateOnStartup()
                    }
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
    internal fun projectDir(project: Projects.Project): String = Projects.projectDir(workspace, project)

    /** 删除项目目录并刷新列表。 */
    fun deleteProject(dir: String) {
        runCommandDialog(
            app.getString(R.string.project_action_delete_started),
            { onLine -> repository.deleteProject(dir, onLine) },
            { refreshProjects(workspace) },
        )
    }

    /** 重命名项目：输入新名称并校验，合法且确有变化时移动目录并刷新列表。 */
    fun showRenameProjectDialog(
        name: String,
        dir: String,
    ) {
        showDialog(
            DialogState.Input(
                app.getString(R.string.project_action_rename),
                app.getString(R.string.project_name_hint),
                name,
                app.getString(R.string.project_action_rename_menu),
                null,
                app.getString(R.string.project_name_label),
            ),
        ) { event ->
            if (event !is DialogEvent.InputSubmitted) return@showDialog
            val target = event.value.trim()
            if (!Templates.isValidName(target)) {
                emitSnack(app.getString(R.string.project_name_invalid), SnackbarType.WARNING)
                return@showDialog
            }
            clearDialog()
            if (target != name) renameProject(dir, target)
        }
    }

    /** 移动项目目录到新名称并刷新列表；目标已存在时由 guest 脚本报错退出，结果以 snackbar 提示。 */
    fun renameProject(
        dir: String,
        newName: String,
    ) {
        val target = dir.substringBeforeLast('/') + "/" + newName
        runTask(
            "rename-project",
            { repository.renameProject(dir, target) },
            onDone = {
                refreshProjects(workspace)
                emitSnack(app.getString(R.string.project_action_rename_done, newName), SnackbarType.SUCCESS)
            },
            onError = { error ->
                emitSnack(
                    app.getString(R.string.project_run_failed, error.message ?: error.toString()),
                    SnackbarType.ERROR,
                )
            },
        )
    }

    /** 投递瞬时提示；[type] 决定配色与默认停留时长。 */
    internal fun emitSnack(
        message: String,
        type: SnackbarType = SnackbarType.INFO,
    ) {
        SnackbarManager.show(message, type)
    }

    /**
     * 通用命令等待弹窗：任务通过 [Consumer] 逐行回传 CLI 输出，弹窗内实时滚动展示，
     * 执行中禁止关闭；结束后替换为完整输出或带日志尾巴的失败信息，并以是否成功回调 [onDone]。
     *
     * @param stoppable 执行中是否提供危险色「终止」按钮（发送 SIGINT 中断长任务）
     */
    fun runCommandDialog(
        title: String,
        task: (Consumer<String>) -> String,
        onDone: ((succeeded: Boolean) -> Unit)?,
        stoppable: Boolean = false,
    ) {
        val stopped = AtomicBoolean(false)
        val tail = LogTail()
        // 回调来自 IO 线程：只累积日志，按 100ms 节流后切主线程刷新弹窗，避免每行都触发重组
        val onLine =
            Consumer<String> { line ->
                val snapshot = tail.append(line)
                if (snapshot != null) {
                    viewModelScope.launch {
                        val current = ui.dialog
                        // 任务已结束（busy=false）或弹窗被替换时，丢弃迟到的刷新
                        if (current is DialogState.Output && current.busy) {
                            ui.dialog = current.copy(text = snapshot)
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
                onDone?.invoke(true)
            },
            onError = { error ->
                val message =
                    if (stopped.get()) {
                        app.getString(R.string.project_stopped)
                    } else {
                        app.getString(R.string.project_run_failed, error.message ?: error.toString())
                    }
                showDialog(
                    DialogState.Output(
                        title,
                        mergeLogTail(message, tail.text()),
                        true,
                        false,
                    ),
                )
                // 用户主动终止时不再触发后续动作（如安装残留 APK / 刷新），失败路径照旧回调
                if (!stopped.get()) onDone?.invoke(false)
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

    /** 项目上下文菜单的事件处理器：副作用在宿主侧，菜单状态本身保持纯数据。 */
    private var projectMenuHandler: ((key: String, project: Projects.Project) -> Unit)? = null

    /**
     * 打开项目上下文菜单（长按卡片或 MoreVert）：Android/Vite/Maven 首列「运行」「生成发布包」，
     * Git 仓库列「源码控制」、非 Git 项目列「Git 初始化」，然后 Agent 打开、导出、重命名，末尾删除。
     * 智能体检测中/失败/未安装并入菜单顶部提示与重试/设置项，不再弹居中对话框；
     * 动作经 [onAction] 回调交给宿主执行。
     */
    fun openProjectMenu(
        project: Projects.Project,
        onAction: (key: String, project: Projects.Project) -> Unit,
    ) {
        val items = ArrayList<DialogState.MenuItem>()
        val message: String
        var openWithItems: List<DialogState.MenuItem> = emptyList()
        // 区分「检测中 / 检测失败 / 真未安装」，避免把未加载完或失败误报成「未安装」
        when (agentLoadState) {
            AgentLoadState.LOADING -> {
                message = app.getString(R.string.project_checking_agents)
            }
            AgentLoadState.FAILED -> {
                message = app.getString(R.string.project_agents_check_failed, lastAgentError.orEmpty())
                items.add(DialogState.MenuItem(ProjectMenuKeys.RETRY_AGENTS, app.getString(R.string.project_retry)))
            }
            AgentLoadState.DONE -> {
                val isGit = Projects.isGitType(project)
                val isAndroid = Projects.isAndroidType(project)
                val isVite = Projects.isViteType(project)
                val isMaven = Projects.isMavenType(project)
                // 无编程智能体只挡「打开方式」：Git 操作与删除不依赖 Agent，未装时仍应可用
                val hasProjectAgent = Toolbox.projectAgents(app.toolboxLanguage()).any { installedAgents.containsKey(it.id()) }
                if (!hasProjectAgent && !isGit && !isAndroid && !isVite && !isMaven) {
                    message = app.getString(R.string.project_no_agent)
                    items.add(DialogState.MenuItem(ProjectMenuKeys.SETTINGS, app.getString(R.string.menu_settings)))
                } else {
                    message = project.name()
                    if (isAndroid || isVite || isMaven) {
                        items.add(DialogState.MenuItem(ProjectMenuKeys.RUN, app.getString(R.string.project_action_run)))
                        items.add(
                            DialogState.MenuItem(
                                ProjectMenuKeys.GENERATE_RELEASE,
                                app.getString(R.string.project_action_generate_release),
                            ),
                        )
                    }
                    if (isGit) {
                        items.add(DialogState.MenuItem(ProjectMenuKeys.GIT_MANAGE, app.getString(R.string.project_menu_git_manage)))
                    } else {
                        items.add(DialogState.MenuItem(ProjectMenuKeys.GIT_INIT, app.getString(R.string.project_action_git_init)))
                    }
                    openWithItems =
                        Toolbox
                            .projectAgents(app.toolboxLanguage())
                            .filter { installedAgents.containsKey(it.id()) }
                            .map { agent ->
                                DialogState.MenuItem(
                                    ProjectMenuKeys.agent(agent.id()),
                                    app.getString(R.string.project_open_with_format, agent.title(app)),
                                )
                            }
                    if (openWithItems.isNotEmpty()) {
                        items.add(DialogState.MenuItem(ProjectMenuKeys.OPEN_WITH, app.getString(R.string.project_open_with)))
                    }
                    items.add(DialogState.MenuItem(ProjectMenuKeys.EXPORT, app.getString(R.string.project_action_export)))
                    items.add(DialogState.MenuItem(ProjectMenuKeys.RENAME, app.getString(R.string.project_action_rename_menu)))
                    items.add(DialogState.MenuItem(ProjectMenuKeys.DELETE, app.getString(R.string.project_action_delete_menu)))
                }
            }
        }
        projectMenuHandler = onAction
        ui.projectMenu =
            ProjectContextMenu(
                project = project,
                items = items,
                dangerKey = ProjectMenuKeys.DELETE,
                message = message,
                submenuKey = ProjectMenuKeys.OPEN_WITH.takeIf { openWithItems.isNotEmpty() },
                submenuItems = openWithItems,
            )
    }

    /** 导出格式菜单：复用项目卡片菜单锚点，先选 tar.gz / zip，再由宿主执行打包。 */
    internal fun openExportMenu(
        project: Projects.Project,
        onFormat: (zip: Boolean) -> Unit,
    ) {
        projectMenuHandler = { key, _ ->
            when (key) {
                ProjectMenuKeys.EXPORT_ZIP -> onFormat(true)
                ProjectMenuKeys.EXPORT_TAR -> onFormat(false)
            }
        }
        ui.projectMenu =
            ProjectContextMenu(
                project = project,
                items =
                    listOf(
                        DialogState.MenuItem(ProjectMenuKeys.EXPORT_TAR, app.getString(R.string.project_export_tar)),
                        DialogState.MenuItem(ProjectMenuKeys.EXPORT_ZIP, app.getString(R.string.project_export_zip)),
                    ),
                message = app.getString(R.string.project_export_format),
            )
    }

    /** 缺少 release 签名：复用项目卡片菜单锚点，展示「放弃 / 先生成签名」。 */
    internal fun openSigningMenu(
        project: Projects.Project,
        detail: String,
        onGenerate: () -> Unit,
    ) {
        val message =
            if (detail.isBlank()) {
                app.getString(R.string.project_signing_missing_message)
            } else {
                app.getString(R.string.project_signing_missing_message) + "\n" + detail
            }
        projectMenuHandler = { key, _ ->
            if (key == ProjectMenuKeys.SIGNING_GENERATE) onGenerate()
        }
        ui.projectMenu =
            ProjectContextMenu(
                project = project,
                items =
                    listOf(
                        DialogState.MenuItem(
                            ProjectMenuKeys.SIGNING_CANCEL,
                            app.getString(R.string.project_signing_cancel),
                        ),
                        DialogState.MenuItem(
                            ProjectMenuKeys.SIGNING_GENERATE,
                            app.getString(R.string.project_signing_generate),
                        ),
                    ),
                message = message,
                warningKeys = setOf(ProjectMenuKeys.SIGNING_GENERATE),
            )
    }

    /** 选中菜单项：先关闭菜单，再交宿主执行对应动作。 */
    fun onProjectMenuAction(key: String) {
        val menu = ui.projectMenu ?: return
        val handler = projectMenuHandler
        dismissProjectMenu()
        handler?.invoke(key, menu.project)
    }

    /** 关闭项目上下文菜单并丢弃事件处理器。 */
    fun dismissProjectMenu() {
        projectMenuHandler = null
        ui.projectMenu = null
    }

    /** 组装并写入项目台弹窗，返回弹窗供测试断言。 */
    internal fun <T : DialogState> showProjectDialog(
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
        // 换工作区后旧项目目录不再有效，抽屉回到工作区级加载
        ui.gitDir = null
        val prefs = Prefs(getApplication())
        prefs.putString(prefs.workspace, trimmed)
        refreshProjects(trimmed)
    }

    /** 引导安装 git 的弹窗引用：装完或取消后据此关闭，避免返回项目台时残留。 */
    internal var gitMissingDialog: DialogState? = null

    /** 「去安装」回调，由 Activity 注入以带环境 Tab 打开设置页。 */
    @JvmField
    var onOpenGitInstall: (() -> Unit)? = null

    /** 「构建环境未就绪」弹窗引用：预检通过后据此关闭，避免残留。 */
    internal var buildEnvDialog: DialogState? = null

    /** 构建环境缺失时的「去安装」回调，由 Activity 注入以带环境 Tab 打开设置页。 */
    @JvmField
    var onOpenBuildInstall: (() -> Unit)? = null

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
                for (tool in Toolbox.aiAgents(app.toolboxLanguage())) {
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

    /** 扫描工作区下的项目并刷新 [ui]；[silent] 为 true 时保留旧列表与加载态，扫描完成后直接替换。 */
    fun refreshProjects(
        workspace: String?,
        silent: Boolean = false,
    ) {
        if (!silent) ui.loading = true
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
    internal var lastDone = 0L
    internal var lastTimeMs = 0L
    internal var lastSpeed = 0L

    /** rootfs 安装完成回调，由 Activity 注入以继续权限引导。 */
    @JvmField
    var onInstalled: (() -> Unit)? = null

    /**
     * 在后台执行任意任务，结束回主线程回调。
     * 用于需要宿主侧预处理（如模板解压）再执行脚本的场景。
     *
     * @param loadingMessage 非空时任务执行期间显示等待 snackbar，结束（成功/失败）即收起
     */
    fun <T> runTask(
        name: String,
        task: () -> T,
        onDone: (result: T) -> Unit,
        onError: (error: Exception) -> Unit,
        loadingMessage: CharSequence? = null,
    ) {
        viewModelScope.launch {
            try {
                val result =
                    if (loadingMessage != null) {
                        SnackbarManager.withLoading(loadingMessage) {
                            withContext(Dispatchers.IO) { task() }
                        }
                    } else {
                        withContext(Dispatchers.IO) { task() }
                    }
                onDone(result)
            } catch (error: Exception) {
                Log.e(TAG, "$name failed", error)
                onError(error)
            }
        }
    }

    companion object {
        internal const val TAG = "Project"

        /** 流式事件快照合并写入间隔（毫秒）。 */
        private const val TASK_PERSIST_THROTTLE_MS = 300L
    }
}
