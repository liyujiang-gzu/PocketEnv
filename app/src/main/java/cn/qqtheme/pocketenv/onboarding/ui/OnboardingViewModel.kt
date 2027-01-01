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
package cn.qqtheme.pocketenv.onboarding.ui

import android.app.Application
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.InstallFlowApi
import cn.qqtheme.pocketenv.host.AppExit
import cn.qqtheme.pocketenv.onboarding.repository.OnboardingRepository
import cn.qqtheme.pocketenv.runtime.container.DefaultSpeedProbe
import cn.qqtheme.pocketenv.runtime.container.RootfsArchive
import cn.qqtheme.pocketenv.runtime.container.RootfsDownloader
import cn.qqtheme.pocketenv.runtime.container.SpeedProbe
import cn.qqtheme.pocketenv.runtime.provider.SafAccess
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.installCommand
import cn.qqtheme.pocketenv.shared.model.installIfMissingCommand
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.state.EnvTaskState
import cn.qqtheme.pocketenv.shared.state.EnvTaskStatus
import cn.qqtheme.pocketenv.shared.state.InstallPhase
import cn.qqtheme.pocketenv.shared.state.InstallUiState
import cn.qqtheme.pocketenv.shared.state.LocalArchiveInfo
import cn.qqtheme.pocketenv.shared.state.SpeedTestResult
import cn.qqtheme.pocketenv.shared.state.SpeedTestStatus
import cn.qqtheme.pocketenv.shared.ui.title
import cn.qqtheme.pocketenv.shared.util.AndroidCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 首次安装与初始化流程的 ViewModel。
 *
 * <p>从 [OnboardingFlow] 迁入：持有安装向导状态 [installUi]（与 ProjectViewModel 共享同一可变实例），
 * 承载源选择、权限、APT 源、常用工具、编程环境等流程的状态与协程编排。
 * rootfs 下载/解压仍在 [ProjectViewModel.install]。Activity 只做 Compose 挂载、系统意图跳转与薄转发，
 * 状态与后台脚本全部收口在这里，旋转后经 viewModelScope 保留。
 */
class OnboardingViewModel(
    application: Application,
) : AndroidViewModel(application),
    InstallFlowApi {
    /** guest 数据源（apt/工具流式安装）。可替换以便测试注入 fake。 */
    @JvmField
    var repository: OnboardingRepository = OnboardingRepository(getApplication())
    private val app = getApplication<Application>()

    /** 首次安装/初始化向导状态：与 ProjectViewModel 共享同一可变实例。 */
    override val installUi = InstallUiState()

    /** 初始化完成或跳过后进入项目台回调，由 Activity 注入。 */
    override var onSetupDone: (() -> Unit)? = null

    /** 当前弹窗对应的动作上下文；关闭弹窗时清空。 */
    private var intent: DialogIntent? = null

    /** 用户自己勾选的 node 偏好；被 npm 类智能体强制勾选时不覆盖该值。 */
    private var nodeWanted = true

    /** 测速探针：输入镜像 URL，返回估算吞吐（字节/秒）或 null；可替换以便测试注入 fake。 */
    @JvmField
    var speedProbe: SpeedProbe = DefaultSpeedProbe()

    /** 自动测速/自动安装协程；用户手动选源或取消时终止。 */
    private var autoStartJob: Job? = null

    /** 本次停留在选源页是否已自动启动过（防重组/旋转重复触发）；重试与取消后重置。 */
    private var autoStartHandled = false

    // --------------------------------------------------------------- 状态写入

    /** 状态变更入口：直接修改共享的可变 installUi 实例。 */
    fun mutate(transform: (InstallUiState) -> Unit) {
        transform(installUi)
    }

    // ---------------------------------------------------------------- 源选择与备份

    override fun onStartInstall(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) {
        cancelAutoStart()
        autoStartHandled = true
        mutate {
            it.speedTestState.speedTesting = false
            it.speedTestState.sourceOrder = emptyList()
            it.speedTestState.sourceName = sourceNameFor(sourceIndex)
            it.speedTestState.quickStart = false
        }
        onSourceSelected(sourceIndex, customUrl, customSha256)
    }

    /** 用户点击快捷开始的“开始”：本地归档优先直接本地安装；否则并行测速国内源，最快者首选。 */
    override fun onAutoStartInstall() {
        if (autoStartHandled) return
        if (installUi.phase != InstallPhase.SOURCE) return
        if (installUi.dialog != null) return
        if (ConsentSection.needsConsent()) return
        autoStartHandled = true
        autoStartJob = viewModelScope.launch { autoStart() }
    }

    private suspend fun autoStart() {
        val local = detectLocalArchive()
        if (!viewModelScope.isActive) return
        if (local != null && local.isFile) {
            mutate {
                it.localArchive = LocalArchiveInfo(local.name, local.length())
                it.speedTestState.speedTesting = false
                it.speedTestState.speedTestResults = emptyMap()
                it.speedTestState.sourceOrder = emptyList()
                it.speedTestState.sourceName = ""
                it.speedTestState.quickStart = false
            }
            launchDownload(RootfsDownloader.LOCAL)
            return
        }
        val sources = RootfsDownloader.SOURCES
        val domesticIndices = sources.indices.filter { sources[it].nameRes != R.string.source_official }
        initializeSpeedTest(domesticIndices)
        val speeds = runSpeedTests(sources, domesticIndices)
        if (!viewModelScope.isActive) {
            mutate { it.speedTestState.speedTesting = false }
            return
        }
        val preferred = rankAndSelectMirror(speeds, sources, domesticIndices)
        launchDownload(preferred)
    }

    private suspend fun detectLocalArchive(): File? = withContext(Dispatchers.IO) { RootfsArchive(app).locate() }

    private fun initializeSpeedTest(domesticIndices: List<Int>) {
        mutate {
            it.speedTestState.speedTesting = true
            it.speedTestState.speedTestResults =
                domesticIndices.associateWith { SpeedTestResult(SpeedTestStatus.WAITING) }
            it.speedTestState.sourceOrder = emptyList()
            it.speedTestState.sourceName = ""
            it.status = app.getString(R.string.install_speed_testing)
        }
    }

    private suspend fun runSpeedTests(
        sources: Array<RootfsDownloader.Source>,
        domesticIndices: List<Int>,
    ): List<Long?> =
        coroutineScope {
            domesticIndices
                .map { index ->
                    async(Dispatchers.IO) {
                        withContext(Dispatchers.Main) {
                            updateSpeedResult(index, SpeedTestResult(SpeedTestStatus.TESTING))
                        }
                        val speed =
                            try {
                                speedProbe(sources[index].url)
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (error: Exception) {
                                // 单个源探针异常只标记该源不可用，不弄挂整轮测速
                                null
                            }
                        withContext(Dispatchers.Main) {
                            updateSpeedResult(
                                index,
                                if (speed != null && speed > 0) {
                                    SpeedTestResult(SpeedTestStatus.DONE, speed)
                                } else {
                                    SpeedTestResult(SpeedTestStatus.FAILED)
                                },
                            )
                        }
                        speed
                    }
                }.awaitAll()
        }

    private fun rankAndSelectMirror(
        speeds: List<Long?>,
        sources: Array<RootfsDownloader.Source>,
        domesticIndices: List<Int>,
    ): Int {
        val order = RootfsDownloader.rankMirrors(speeds, domesticIndices.size).map { domesticIndices[it] }
        val official = sources.indexOfFirst { it.nameRes == R.string.source_official }
        val preferred = order.firstOrNull() ?: official.coerceAtLeast(0)
        val fullOrder = order.filter { it != official } + listOfNotNull(official.takeIf { it >= 0 })
        val name = sourceNameFor(preferred)
        mutate {
            it.speedTestState.speedTesting = false
            it.speedTestState.sourceOrder = fullOrder
            it.speedTestState.sourceName = name
            it.status = app.getString(R.string.install_speed_test_choosing, name)
        }
        return preferred
    }

    private fun launchDownload(sourceIndex: Int) {
        onSourceSelected(sourceIndex, "", "")
    }

    private fun updateSpeedResult(
        index: Int,
        result: SpeedTestResult,
    ) {
        mutate { it.speedTestState.speedTestResults = it.speedTestState.speedTestResults + (index to result) }
    }

    private fun cancelAutoStart() {
        autoStartJob?.cancel()
        autoStartJob = null
    }

    /** 内置源返回本地化镜像名（用于下载状态文案）；自定义与本地归档返回空串。 */
    private fun sourceNameFor(sourceIndex: Int): String = RootfsDownloader.SOURCES.getOrNull(sourceIndex)?.name(app) ?: ""

    /** 选好下载源后：若存在旧版本数据，先提示备份再安装（旧目录不迁移、将被覆盖）。 */
    private fun onSourceSelected(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) {
        val legacy = File(File(app.filesDir, "ubox"), "rootfs")
        if (legacy.isDirectory) {
            mutate {
                it.phase = InstallPhase.BACKUP
                it.speedTestState.speedTesting = false
            }
            intent = DialogIntent.BackupConfirm(sourceIndex, customUrl, customSha256)
            mutate {
                it.dialog =
                    DialogState.Confirm(
                        app.getString(R.string.project_backup_first_title),
                        app.getString(R.string.project_backup_first_message),
                        app.getString(R.string.project_backup_done_continue),
                        false,
                        app.getString(R.string.dialog_cancel),
                    )
            }
        } else {
            onStartRootfsInstall?.invoke(sourceIndex, customUrl, customSha256)
        }
    }

    /**
     * 真正执行 rootfs 下载安装的入口，由 Activity 注入（组装 rootfs 后调用 ProjectViewModel.install）。
     * 测试可覆写以拦截联网。
     */
    override var onStartRootfsInstall: ((Int, String, String) -> Unit)? = null

    override fun onCancelInstall() {
        cancelAutoStart()
        autoStartHandled = false
        intent = DialogIntent.CancelConfirm
        mutate {
            it.speedTestState.speedTesting = false
            it.dialog = AppExit.confirmDialog(app)
        }
    }

    /** 备份提示的放弃：用户仅退出当前页（finish），由 Activity 注入。 */
    override var onExitApp: (() -> Unit)? = null

    /** 退出确认：结束服务并彻底退出应用（含移除最近任务/杀进程），由 Activity 注入。 */
    override var onCancelExit: (() -> Unit)? = null

    override fun onRetryInstall() {
        cancelAutoStart()
        val from = installUi.failedFrom
        val backToSource = from != InstallPhase.TOOLS && from != InstallPhase.ENV_BUNDLE && from != InstallPhase.APT_SOURCE
        mutate { it.dialog = null }
        mutate {
            it.phase =
                when (from) {
                    InstallPhase.TOOLS -> InstallPhase.TOOLS
                    InstallPhase.ENV_BUNDLE -> InstallPhase.ENV_BUNDLE
                    InstallPhase.APT_SOURCE -> InstallPhase.APT_SOURCE
                    else -> InstallPhase.SOURCE
                }
            it.indeterminate = false
            it.progress = 0f
            it.status = ""
            it.speedTestState.speedTesting = false
            it.speedTestState.speedTestResults = emptyMap()
            it.speedTestState.sourceOrder = emptyList()
            it.speedTestState.sourceName = ""
            it.speedTestState.quickStart = backToSource
        }
        // 回退到选源阶段时允许快捷开始的“开始”再次触发测速与下载
        if (backToSource) {
            autoStartHandled = false
        }
    }

    // ---------------------------------------------------------------- 权限设置步骤

    override fun onGrantUbuntu() {
        viewModelScope.launch { SafAccess.setGranted(app, true) }
        refreshPermissions()
    }

    override fun onContinuePermissions() {
        mutate {
            it.phase = InstallPhase.APT_SOURCE
            it.status = ""
        }
    }

    /** 从系统权限页返回后同步授权状态。 */
    override fun refreshPermissions() {
        val power = app.getSystemService(PowerManager::class.java)
        mutate {
            it.batteryGranted = power != null && power.isIgnoringBatteryOptimizations(app.packageName)
            it.notificationGranted = AndroidCompat.notificationPermissionGranted(app)
            it.ubuntuGranted = SafAccess.granted()
        }
    }

    // ---------------------------------------------------------------- APT 源与常用工具

    override fun onAptSourceSelected(mirrorId: String) {
        mutate {
            it.aptMirror = mirrorId
            it.phase = InstallPhase.TOOLS
            it.status = ""
        }
    }

    override fun onInstallTools() {
        startToolsInstall()
    }

    override fun onSkipTools() {
        completeSetup()
    }

    override fun onChangeAptSource() {
        mutate { it.phase = InstallPhase.APT_SOURCE }
    }

    /** 切换 APT 源并安装常用工具；apt 安装耗时不定，使用不确定进度条 + 实时日志。 */
    private fun startToolsInstall() {
        val mirrorId = installUi.aptMirror
        mutate {
            it.runningFrom = InstallPhase.TOOLS
            it.phase = InstallPhase.RUNNING
            it.indeterminate = true
            it.progress = 0f
            it.logTail = ""
            it.status = app.getString(R.string.project_setup_switching_apt)
        }
        val onLine = logSink()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    repository.installTools("ubox-mirror $mirrorId", TimeUnit.SECONDS.toMillis(30), onLine)
                }
                if (!viewModelScope.isActive) return@launch
                mutate { it.status = app.getString(R.string.project_setup_installing_tools) }
                withContext(Dispatchers.IO) {
                    repository.installTools(Toolbox.onboardingInstallCommand(), TimeUnit.SECONDS.toMillis(1800), onLine)
                }
                if (!viewModelScope.isActive) return@launch
                mutate {
                    it.indeterminate = false
                    it.progress = 0f
                    it.status = ""
                    it.logTail = ""
                    it.phase = InstallPhase.ENV_BUNDLE
                }
            } catch (error: Exception) {
                if (!viewModelScope.isActive) return@launch
                mutate {
                    it.failedFrom = InstallPhase.TOOLS
                    it.phase = InstallPhase.FAILED
                    it.indeterminate = false
                    it.status = app.getString(R.string.project_setup_failed, error.message)
                }
            }
        }
    }

    // ---------------------------------------------------------------- 编程环境引导

    override fun onPickAgent(agentId: String?) {
        val needsNode = agentId?.let { Toolbox.find(it)?.needsNode() } == true
        mutate {
            it.pickedAgent = agentId
            it.nodeEnabled = nodeWanted || needsNode
        }
    }

    override fun onToggleNode() {
        val picked = installUi.pickedAgent?.let { Toolbox.find(it) }
        // npm 类智能体依赖 node，选中期间不允许取消勾选
        if (picked?.needsNode() == true) return
        nodeWanted = !installUi.nodeEnabled
        mutate { it.nodeEnabled = nodeWanted }
    }

    override fun onTogglePython() {
        mutate { it.pythonEnabled = !it.pythonEnabled }
    }

    override fun onInstallEnvBundle() {
        startEnvBundleInstall()
    }

    override fun onSkipEnvBundle() {
        completeSetup()
    }

    /** 常用工具装完后，按需安装 Node.js、Python 与所选编程智能体。 */
    private fun startEnvBundleInstall() {
        val agent = installUi.pickedAgent?.let { Toolbox.find(it) }
        // 兜底：npm 类智能体必须带 node（UI 已强制勾选，这里防御直接调用的情况）
        val components =
            envComponents().filter {
                when (it.id) {
                    ENV_TASK_NODE -> installUi.nodeEnabled || agent?.needsNode() == true
                    ENV_TASK_PYTHON -> installUi.pythonEnabled
                    else -> agent != null
                }
            }
        if (components.isEmpty()) {
            completeSetup()
            return
        }
        mutate {
            it.runningFrom = InstallPhase.ENV_BUNDLE
            it.phase = InstallPhase.RUNNING
            it.indeterminate = true
            it.progress = 0f
            it.logTail = ""
            it.status = ""
            it.envTasks = components.map { c -> EnvTaskState(c.id, c.title(agent), EnvTaskStatus.PENDING) }
        }
        val onLine = logSink()
        viewModelScope.launch {
            var failure: Exception? = null
            for (component in components) {
                markEnvTask(component.id, EnvTaskStatus.RUNNING)
                mutate { it.status = app.getString(component.statusRes) }
                try {
                    val script = component.script(agent)
                    withContext(Dispatchers.IO) {
                        repository.installEnv(script, TimeUnit.SECONDS.toMillis(1800), onLine)
                    }
                    if (!viewModelScope.isActive) return@launch
                    markEnvTask(component.id, EnvTaskStatus.DONE)
                } catch (error: Exception) {
                    if (viewModelScope.isActive) {
                        failure = error
                        markEnvTask(component.id, EnvTaskStatus.FAILED)
                    }
                    break
                }
            }
            val error = failure
            if (error != null) {
                mutate {
                    it.failedFrom = InstallPhase.ENV_BUNDLE
                    it.phase = InstallPhase.FAILED
                    it.indeterminate = false
                    it.logTail = ""
                    it.status = app.getString(R.string.project_setup_env_failed, error.message)
                }
            } else {
                mutate { it.logTail = "" }
                completeSetup()
            }
        }
    }

    /** 更新单个编程环境子项状态。 */
    private fun markEnvTask(
        id: String,
        status: EnvTaskStatus,
    ) {
        mutate { state ->
            state.envTasks = state.envTasks.map { if (it.id == id) it.copy(status = status) else it }
        }
    }

    /**
     * 编程环境组件目录：任务构建、标题、进度文案与安装脚本的单一来源，
     * 新增组件只需在此加一项（并在 [startEnvBundleInstall] 补一条启用条件）。
     */
    private fun envComponents(): List<EnvComponent> =
        listOf(
            EnvComponent(ENV_TASK_NODE, R.string.project_setup_env_installing_node, { Toolbox.require("node").title(app) }, { Toolbox.require("node").installIfMissingCommand() }),
            EnvComponent(
                ENV_TASK_PYTHON,
                R.string.project_setup_env_installing_python,
                { Toolbox.require("python").title(app) },
                { Toolbox.require("python").installIfMissingCommand() },
            ),
            EnvComponent(
                ENV_TASK_AGENT,
                R.string.project_setup_env_installing_agent,
                { picked -> picked?.title(app) ?: "" },
                { picked -> picked?.installCommand() ?: throw IllegalStateException("缺少编程智能体") },
            ),
        )

    /** 初始化完成或跳过后：清理进度态并进入项目台。 */
    private fun completeSetup() {
        nodeWanted = true
        mutate {
            it.dialog = null
            it.indeterminate = false
            it.progress = 0f
            it.logTail = ""
            it.pickedAgent = InstallUiState.DEFAULT_AGENT
            it.nodeEnabled = true
            it.pythonEnabled = true
        }
        onSetupDone?.invoke()
    }

    /** 弹窗事件入口：按「当前弹窗变体 + 事件」路由副作用并关闭弹窗。 */
    override fun onDialogEvent(event: DialogEvent) {
        // 本 VM 只在 intent 已登记时才有自己的弹窗；共享 installUi.dialog 可能属于其他宿主（如同意弹窗）
        if (intent == null) return
        when (event) {
            DialogEvent.Dismiss -> {
                val pending = intent
                clearDialog()
                // 备份提示的「放弃」只退出当前页（finish），不继续安装
                if (pending is DialogIntent.BackupConfirm) onExitApp?.invoke()
            }

            is DialogEvent.ConfirmPressed ->
                when (val pending = intent) {
                    is DialogIntent.BackupConfirm -> {
                        clearDialog()
                        val idx = pending.sourceIndex
                        val url = pending.customUrl
                        val sha = pending.customSha256
                        onStartRootfsInstall?.invoke(idx, url, sha)
                    }

                    DialogIntent.CancelConfirm -> {
                        clearDialog()
                        onCancelExit?.invoke()
                    }

                    else -> clearDialog()
                }

            else -> clearDialog()
        }
    }

    /** 关闭当前弹窗并清空动作上下文。 */
    private fun clearDialog() {
        intent = null
        mutate { it.dialog = null }
    }

    // ---------------------------------------------------------------- 工具

    /**
     * 把 apt/安装的流式输出节流后写入 `installUi.logTail`。
     *
     * <p>apt 可能每秒吐出数十行，逐行写入会引发大量重组。这里只在距上次刷新 ≥100ms 时提交一次
     * （仍每行追加到缓冲区），并附带 [Runnable] 供结束时 flush 最后一段。回调来自后台线程。
     */
    private fun logSink(): java.util.function.Consumer<String> {
        val buf = StringBuilder()
        val lastPost = longArrayOf(0L)
        return java.util.function.Consumer { line ->
            val snapshot: String?
            var post: Boolean
            synchronized(buf) {
                buf.append(line).append('\n')
                while (buf.length > 2000) buf.delete(0, 1000)
                val now = System.currentTimeMillis()
                post = now - lastPost[0] >= 100
                if (post) lastPost[0] = now
                snapshot = if (post) buf.toString() else null
            }
            if (post) {
                viewModelScope.launch { mutate { it.logTail = snapshot!! } }
            }
        }
    }

    companion object {
        private const val TAG = "Onboarding"

        /** 编程环境安装子项 id：Node.js。 */
        internal const val ENV_TASK_NODE = "node"

        /** 编程环境安装子项 id：Python。 */
        internal const val ENV_TASK_PYTHON = "python"

        /** 编程环境安装子项 id：所选编程智能体。 */
        internal const val ENV_TASK_AGENT = "agent"
    }
}

/** 编程环境组件：id、安装中文案资源、展示标题与安装脚本（智能体取选中项，其余按同 id 工具定义）。 */
private class EnvComponent(
    val id: String,
    val statusRes: Int,
    val title: (Toolbox.Tool?) -> String,
    val script: (Toolbox.Tool?) -> String,
)

/** 当前弹窗对应的动作上下文；与 [InstallUiState.dialog] 变体一一对应。 */
private sealed interface DialogIntent {
    /** 备份确认：源下标 + 自定义 URL/SHA。 */
    data class BackupConfirm(
        val sourceIndex: Int,
        val customUrl: String,
        val customSha256: String,
    ) : DialogIntent

    /** 退出确认（安装向导取消/返回共用）。 */
    data object CancelConfirm : DialogIntent
}
