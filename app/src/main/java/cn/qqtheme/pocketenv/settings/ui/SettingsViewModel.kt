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
package cn.qqtheme.pocketenv.settings.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.settings.repository.SettingsRepository
import cn.qqtheme.pocketenv.shared.model.AppLanguage
import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.util.LocaleOverride
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 设置页 ViewModel：设置页状态宿主，Activity 只做 Compose 装配与生命周期。
 *
 * <p>持有 [SettingsUiState]，通过 viewModelScope 协程 + [SettingsRepository] 执行 guest 脚本/网络等耗时操作。
 * 本类只保留状态、弹窗基础设施与跨域共用的连接器执行；业务逻辑按域拆到同包扩展函数文件
 * `SettingsViewModel{Mirror,Tool,Ssh,Genimage,Backup,Update,Status}.kt`。
 */
class SettingsViewModel(
    application: Application,
) : AndroidViewModel(application) {
    internal var repository = SettingsRepository(application)
    internal val context = application
    internal val prefs = Prefs(application)

    /**
     * 凭据读取接缝：默认读本机 ~/.git-credentials；单测可替换为固定文本，
     * 从而同步验证「重读凭据 → 打开表单/确认框」的完整链路。
     */
    internal var credentialReader: suspend () -> String = {
        withContext(Dispatchers.IO) { repository.gitCredentialRead() }
    }

    /** 设置页可观察状态。 */
    val ui = SettingsUiState()

    /** 进程启动时镜像中的语言，用于区分「初始值」与用户在加载窗口内做出的新选择。 */
    private val initialLanguage = LocaleOverride.mirroredLanguage(application)

    /** 当前生效的各源原始值，供源选择弹窗标注 ✓。 */
    var currentMirror: String = ""
    var currentNpm: String = ""
    var currentPypi: String = ""
    var currentGo: String = ""

    /** 当前弹窗的事件处理器：副作用只在这里，不进入 UiState；弹窗关闭时清空。 */
    private var dialogHandler: ((DialogEvent) -> Unit)? = null

    /** 后台进度回调切回主线程。 */
    internal val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /** 上次下载进度刷新时间，用于节流。 */
    private var lastProgressAt = 0L

    /** 节流更新下载进度弹窗文本（后台线程调用）。 */
    internal fun postDownloadProgress(
        done: Long,
        total: Long,
    ) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastProgressAt < PROGRESS_INTERVAL_MS && done != total) return
        lastProgressAt = now
        val text =
            if (total > 0) {
                context.getString(R.string.settings_reset_downloading_progress, (done * 100 / total).toInt())
            } else {
                context.getString(R.string.settings_reset_downloading)
            }
        mainHandler.post { updateDialogText(text) }
    }

    /** 只更新执行中的输出弹窗文本，保留其事件处理器。 */
    internal fun updateDialogText(text: String) {
        val current = ui.dialog
        if (current is DialogState.Output && current.busy) ui.dialog = current.copy(text = text)
    }

    /** 异步补全确认弹窗正文（如存储空间）：仅当弹窗仍是这次打开的那一个时追加，保留其事件处理器。 */
    internal fun appendConfirmMessage(
        baseMessage: String,
        suffix: String,
    ) {
        val current = ui.dialog
        if (current is DialogState.Confirm && current.message == baseMessage) {
            ui.dialog = current.copy(message = baseMessage + suffix)
        }
    }

    companion object {
        private const val PROGRESS_INTERVAL_MS = 500L
    }

    /** 打开弹窗并登记事件处理；同刻只有一个弹窗，旧处理器随之丢弃。 */
    internal fun showDialog(
        state: DialogState,
        handler: (DialogEvent) -> Unit = {},
    ) {
        ui.dialog = state
        dialogHandler = handler
    }

    /** 关闭弹窗并丢弃事件处理器。 */
    internal fun clearDialog() {
        dialogHandler = null
        ui.dialog = null
    }

    /**
     * 弹窗事件入口：Dismiss 先关闭弹窗，再把事件交给当前登记的处理器（处理器可感知取消并重开新弹窗）；
     * 其余事件直接路由副作用。无处理器时仅关闭弹窗。
     */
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

    /** 统一的连接器配置执行：忙态、成功/失败反馈。 */
    fun runConnectorScript(
        task: String,
        script: String,
        configuredRes: Int,
        failedRes: Int,
        refresh: Boolean,
    ) {
        viewModelScope.launch {
            try {
                val output =
                    SnackbarManager.withLoading(context.getString(R.string.settings_mcp_configuring)) {
                        withContext(Dispatchers.IO) { repository.runConnectorScript(script) }
                    }
                // 脚本未发现任何智能体时输出标记，避免把“无需配置”提示成“配置成功”
                val noAgents = output != null && output.contains("mcp_no_agents=1")
                if (noAgents) {
                    SnackbarManager.info(context.getString(R.string.settings_mcp_no_agents))
                } else {
                    SnackbarManager.success(context.getString(configuredRes))
                }
                if (refresh) refreshStatus()
            } catch (error: Exception) {
                val detail = error.message ?: error.toString()
                SnackbarManager.error(context.getString(failedRes, detail))
            }
        }
    }

    init {
        ui.language = initialLanguage
        refreshSkillPacksForCurrentLocale()
        // 启动即恢复持久化的主题模式，使首帧之外的换肤不依赖设置页是否被打开过。
        viewModelScope.launch { restorePersistedTheme() }
        // 镜像缺失/陈旧时从 DataStore 对齐语言并回填镜像，避免两个来源长期漂移。
        viewModelScope.launch { restorePersistedLanguage() }
        // 恢复 Node.js 默认下载源（未设置时沿用内置推荐源 npmmirror）。
        viewModelScope.launch {
            val saved = prefs.nodeDownloadSource()
            if (saved.isNotBlank()) ui.nodeDownloadSource = saved
        }
    }

    /**
     * 切换界面语言：更新状态并持久化选择（写镜像与 DataStore），弹「重启」确认框；
     * 确认后应用语言到 Application 资源并回调 [onConfirmed]（宿主执行彻底重启）。
     * 取消则本次不生效，新语言下次冷启动由 [LocaleOverride] 读取镜像应用。
     */
    fun selectLanguage(
        language: AppLanguage,
        onConfirmed: () -> Unit = {},
    ) {
        if (ui.language == language) return
        ui.language = language
        prefs.persistLanguage(language)
        showDialog(
            DialogState.Confirm(
                context.getString(R.string.settings_language_restart_title),
                context.getString(R.string.settings_language_restart_message),
                context.getString(R.string.settings_language_restart),
                danger = false,
                dismissLabel = context.getString(R.string.dialog_cancel),
                warning = true,
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                applyLanguage(language)
                onConfirmed()
            }
        }
    }

    /** 应用界面语言到 Application 资源并刷新内置技能包语言（重启前调用，使同进程重拉后的 ViewModel 同步新语言）。 */
    private fun applyLanguage(language: AppLanguage) {
        LocaleOverride.applyToApplication(context, language)
        refreshSkillPacksForCurrentLocale()
    }

    /** 按当前生效 locale 刷新内置技能包语言。 */
    private fun refreshSkillPacksForCurrentLocale() {
        ui.skillPacks =
            SkillPacks.forLocale(
                context.resources.configuration.locales[0]
                    .language,
            )
    }

    /**
     * 恢复持久化的界面语言并回填镜像：仅在用户尚未于加载窗口内切换时应用，
     * 避免慢加载覆盖新选择；镜像与 DataStore 不一致时以 DataStore 为准对齐。
     */
    internal suspend fun restorePersistedLanguage() {
        val persisted = prefs.language()
        if (ui.language == initialLanguage && ui.language != persisted) {
            ui.language = persisted
            LocaleOverride.applyToApplication(context, persisted)
            refreshSkillPacksForCurrentLocale()
        }
        prefs.mirrorLanguageToSp(ui.language)
    }

    /**
     * 恢复持久化的主题模式：仅在仍是初始默认时应用，避免慢加载完成时覆盖用户已做的选择
     * （加载完成早于交互才生效）；完成即置位 [SettingsUiState.themeLoaded]，
     * MainActivity 的 splash 钳制据此放行首帧。
     */
    internal suspend fun restorePersistedTheme() {
        val persisted = prefs.themeMode()
        if (ui.themeMode == ThemeMode.SYSTEM) ui.themeMode = persisted
        // 回填闪屏镜像：老用户 DataStore 已有偏好而镜像缺失，从下次冷启动起闪屏按偏好解析
        prefs.mirrorThemeModeToSp(ui.themeMode)
        ui.themeLoaded = true
    }
}
