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

import android.app.Application
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.data.OnboardingRepository
import dev.ubox.pocketenv.model.Toolbox
import dev.ubox.pocketenv.runtime.UbuntuProcess
import dev.ubox.pocketenv.ui.compose.components.DialogState
import dev.ubox.pocketenv.ui.compose.project.InstallPhase
import dev.ubox.pocketenv.ui.compose.project.InstallUiState
import dev.ubox.pocketenv.util.AndroidCompat
import dev.ubox.pocketenv.util.SafAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.function.Consumer

/**
 * 首次安装与初始化流程的 ViewModel。
 *
 * <p>从 [OnboardingFlow] 迁入：持有安装向导状态 [installUi]，承载源选择、权限、
 * APT 源、常用工具、OpenCode 等流程的状态与协程编排。rootfs 下载/解压仍在
 * [ProjectViewModel.install]（两 VM 共享同一 [installUi] 实例）。Activity 只做 Compose
 * 挂载、系统意图跳转与薄转发，状态与后台脚本全部收口在这里，旋转后经 viewModelScope 保留。
 */
class OnboardingViewModel(
    application: Application,
) : AndroidViewModel(application) {
    /** guest 数据源（apt/工具流式安装）。可替换以便测试注入 fake。 */
    @JvmField
    var repository: OnboardingRepository = OnboardingRepository(getApplication())
    private val app = getApplication<Application>()

    /** 首次安装/初始化向导状态。 */
    @JvmField
    val installUi = InstallUiState()

    /** 初始化完成或跳过后进入项目台回调，由 Activity 注入。 */
    @JvmField
    var onSetupDone: (() -> Unit)? = null

    // ---------------------------------------------------------------- 源选择与备份

    fun onStartInstall(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) {
        onSourceSelected(sourceIndex, customUrl, customSha256)
    }

    /** 选好下载源后：若存在旧版本数据，先提示备份再安装（旧目录不迁移、将被覆盖）。 */
    private fun onSourceSelected(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) {
        val legacy = File(File(app.filesDir, "ubox"), "rootfs")
        if (legacy.isDirectory) {
            installUi.phase = InstallPhase.BACKUP
            installUi.dialog =
                DialogState.Confirm(
                    app.getString(R.string.project_backup_first_title),
                    app.getString(R.string.project_backup_first_message),
                    app.getString(R.string.project_backup_done_continue),
                    false,
                    app.getString(R.string.dialog_cancel),
                    Runnable { onExitApp?.invoke() },
                    Runnable {
                        installUi.dialog = null
                        onStartRootfsInstall?.invoke(sourceIndex, customUrl, customSha256)
                    },
                )
        } else {
            onStartRootfsInstall?.invoke(sourceIndex, customUrl, customSha256)
        }
    }

    /**
     * 真正执行 rootfs 下载安装的入口，由 Activity 注入（组装 rootfs 后调用 ProjectViewModel.install）。
     * 测试可覆写以拦截联网。
     */
    @JvmField
    var onStartRootfsInstall: ((Int, String, String) -> Unit)? = null

    fun onCancelInstall() {
        // 显示取消确认对话框
        installUi.dialog =
            DialogState.Confirm(
                app.getString(R.string.project_install_cancel_title),
                app.getString(R.string.project_install_cancel_message),
                app.getString(R.string.project_install_cancel_confirm),
                true,
                app.getString(R.string.dialog_cancel),
                Runnable { closeDialog() },
                Runnable {
                    closeDialog()
                    onCancelExit?.invoke()
                },
            )
    }

    private fun closeDialog() {
        installUi.dialog = null
    }

    /** 备份提示的放弃：用户仅退出当前页（finish），由 Activity 注入。 */
    @JvmField
    var onExitApp: (() -> Unit)? = null

    /** 取消安装确认：彻底退出应用（含移除最近任务/杀进程），由 Activity 注入。 */
    @JvmField
    var onCancelExit: (() -> Unit)? = null

    fun onRetryInstall() {
        installUi.dialog = null
        when (installUi.failedFrom) {
            InstallPhase.TOOLS -> installUi.phase = InstallPhase.TOOLS
            InstallPhase.OPENCODE -> installUi.phase = InstallPhase.OPENCODE
            InstallPhase.APT_SOURCE -> installUi.phase = InstallPhase.APT_SOURCE
            else -> installUi.phase = InstallPhase.SOURCE
        }
        installUi.indeterminate = false
        installUi.progress = 0f
        installUi.status = ""
    }

    // ---------------------------------------------------------------- 权限设置步骤

    // 终端类应用的会话必须绕过系统电池优化，否则后台长连接会被杀，属有意设计。
    fun onGrantUbuntu() {
        viewModelScope.launch { SafAccess.setGranted(app, true) }
        refreshPermissions()
    }

    fun onContinuePermissions() {
        installUi.phase = InstallPhase.APT_SOURCE
        installUi.status = ""
    }

    /** 从系统权限页返回后同步授权状态。 */
    fun refreshPermissions() {
        val power = app.getSystemService(PowerManager::class.java)
        installUi.batteryGranted = power != null && power.isIgnoringBatteryOptimizations(app.packageName)
        installUi.notificationGranted = AndroidCompat.notificationPermissionGranted(app)
        installUi.storageGranted = AndroidCompat.managedExternalStorageGranted(app)
        installUi.ubuntuGranted = SafAccess.granted()
    }

    // ---------------------------------------------------------------- APT 源与常用工具

    fun onAptSourceSelected(mirrorId: String) {
        installUi.aptMirror = mirrorId
        installUi.phase = InstallPhase.TOOLS
        installUi.status = ""
    }

    fun onInstallTools() {
        startToolsInstall()
    }

    fun onSkipTools() {
        completeSetup()
    }

    fun onChangeAptSource() {
        installUi.phase = InstallPhase.APT_SOURCE
    }

    /** 切换 APT 源并安装常用工具；apt 安装耗时不定，使用不确定进度条 + 实时日志。 */
    private fun startToolsInstall() {
        val mirrorId = installUi.aptMirror
        installUi.runningFrom = InstallPhase.TOOLS
        installUi.phase = InstallPhase.RUNNING
        installUi.indeterminate = true
        installUi.progress = 0f
        installUi.logTail = ""
        installUi.status = app.getString(R.string.project_setup_switching_apt)
        val onLine = logSink()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    repository.installTools("ubox-mirror $mirrorId", UbuntuProcess.timeoutMs(30), onLine)
                }
                if (!viewModelScope.isActive) return@launch
                installUi.status = app.getString(R.string.project_setup_installing_tools)
                withContext(Dispatchers.IO) {
                    repository.installTools(Toolbox.onboardingInstallCommand(), UbuntuProcess.timeoutMs(1800), onLine)
                }
                if (!viewModelScope.isActive) return@launch
                installUi.indeterminate = false
                installUi.progress = 0f
                installUi.status = ""
                installUi.logTail = ""
                installUi.phase = InstallPhase.OPENCODE
            } catch (error: Exception) {
                if (!viewModelScope.isActive) return@launch
                installUi.failedFrom = InstallPhase.TOOLS
                installUi.phase = InstallPhase.FAILED
                installUi.indeterminate = false
                installUi.status = app.getString(R.string.project_setup_failed, error.message)
            }
        }
    }

    // ---------------------------------------------------------------- OpenCode 引导

    fun onInstallOpencode() {
        startOpencodeInstall()
    }

    fun onSkipOpencode() {
        completeSetup()
    }

    /** 常用工具装完后，引导安装推荐的 AI 编程助手 OpenCode。 */
    private fun startOpencodeInstall() {
        val opencode = Toolbox.find("opencode")
        if (opencode == null) {
            installUi.failedFrom = InstallPhase.OPENCODE
            installUi.phase = InstallPhase.FAILED
            installUi.status = app.getString(R.string.project_setup_opencode_missing)
            return
        }
        installUi.runningFrom = InstallPhase.OPENCODE
        installUi.phase = InstallPhase.RUNNING
        installUi.indeterminate = true
        installUi.progress = 0f
        installUi.logTail = ""
        installUi.status = app.getString(R.string.project_setup_installing_opencode)
        val onLine = logSink()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    repository.installOpencode(opencode.installCommand(), UbuntuProcess.timeoutMs(1800), onLine)
                }
                if (!viewModelScope.isActive) return@launch
                installUi.logTail = ""
                completeSetup()
            } catch (error: Exception) {
                if (!viewModelScope.isActive) return@launch
                installUi.failedFrom = InstallPhase.OPENCODE
                installUi.phase = InstallPhase.FAILED
                installUi.indeterminate = false
                installUi.logTail = ""
                installUi.status = app.getString(R.string.project_setup_opencode_failed, error.message)
            }
        }
    }

    /** 初始化完成或跳过后：清理进度态并进入项目台（clearSetupPending 由宿主 onSetupDone 处理）。 */
    private fun completeSetup() {
        installUi.dialog = null
        installUi.indeterminate = false
        installUi.progress = 0f
        onSetupDone?.invoke()
    }

    // ---------------------------------------------------------------- 工具

    /**
     * 把 apt/安装的流式输出节流后写入 `installUi.logTail`。
     *
     * <p>apt 可能每秒吐出数十行，逐行写入会引发大量重组。这里只在距上次刷新 ≥100ms 时提交一次
     * （仍每行追加到缓冲区），并附带 [Runnable] 供结束时 flush 最后一段。回调来自后台线程。
     */
    private fun logSink(): Consumer<String> {
        val buf = StringBuilder()
        val lastPost = longArrayOf(0L)
        return Consumer { line ->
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
                viewModelScope.launch { installUi.logTail = snapshot!! }
            }
        }
    }

    companion object {
        private const val TAG = "Onboarding"
    }
}
