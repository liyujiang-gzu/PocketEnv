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
package dev.ubox.pocketenv.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.activity.ProjectActivity
import dev.ubox.pocketenv.model.Toolbox
import dev.ubox.pocketenv.runtime.UbuntuProcess
import dev.ubox.pocketenv.ui.compose.components.DialogState
import dev.ubox.pocketenv.ui.compose.project.InstallPhase
import dev.ubox.pocketenv.ui.compose.project.InstallUiState
import dev.ubox.pocketenv.ui.compose.project.showInstallCompose
import dev.ubox.pocketenv.util.AppExit
import dev.ubox.pocketenv.util.SafAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.function.Consumer

/**
 * 首次安装与初始化（rootfs 未就绪）的宿主流程。
 *
 * <p>从 [ProjectActivity] 抽出的引导向导：源选择 → 下载/解压 → 权限设置 → APT 源 →
 * 常用工具 → OpenCode → 项目台。持有所需状态与回调逻辑，Activity 只留状态字段与转发。
 *
 * <p>不实现 `InstallCallbacks`：由 [ProjectActivity] 实现该接口并转发到这里，
 * 使 Compose 与既有测试的调用面保持不变；本类仅承载实际逻辑，便于独立维护与测试。
 */
class OnboardingFlow(
    private val activity: ProjectActivity,
    private val installUi: InstallUiState,
    private val onSetupDone: Runnable,
    private val installLauncher: InstallLauncher,
) {
    /** rootfs 下载执行的入口（指向 [ProjectActivity.install]，测试可覆写以拦截联网）。 */
    fun interface InstallLauncher {
        fun install(
            sourceIndex: Int,
            customUrl: String,
            customSha256: String,
        )
    }

    /**
     * 把 apt/安装的流式输出节流后写入 `installUi.logTail`。
     *
     * <p>apt 可能每秒吐出数十行，逐行 `runOnUiThread` 会淹满主线程并引发大量重组。
     * 这里只在距上次刷新 ≥100ms 时提交一次（仍每行追加到缓冲区），并附带 [Runnable]
     * 供结束时 flush 最后一段，保证收尾日志完整。回调来自后台线程，副本在锁内取出。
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
                activity.runOnUiThread {
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    installUi.logTail = snapshot!!
                }
            }
        }
    }

    /** 挂载 Compose 安装向导，默认停在选源阶段。 */
    fun showInstall() {
        activity.showInstallCompose(installUi, activity, activity.snackbarHost, activity.snacker.flow())
        installUi.phase = InstallPhase.SOURCE
    }

    /** rootfs 已解压但初始化未完成（应用被杀/重启）：从权限步骤继续。 */
    fun showSetup() {
        activity.showInstallCompose(installUi, activity, activity.snackbarHost, activity.snacker.flow())
        installUi.phase = InstallPhase.PERMISSIONS
        installUi.status = ""
        installUi.progress = 0f
        installUi.indeterminate = false
        refreshPermissions()
    }

    /** 从系统权限页返回后同步授权状态。 */
    fun refreshPermissions() {
        val power = activity.getSystemService(PowerManager::class.java)
        installUi.batteryGranted = power != null && power.isIgnoringBatteryOptimizations(activity.packageName)
        installUi.notificationGranted = isNotificationPermissionGranted()
        installUi.storageGranted = allFilesAccessGranted()
        installUi.ubuntuGranted = SafAccess.granted()
    }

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
        val legacy = File(File(activity.filesDir, "ubox"), "rootfs")
        if (legacy.isDirectory) {
            installUi.phase = InstallPhase.BACKUP
            installUi.dialog =
                DialogState.Confirm(
                    activity.getString(R.string.project_backup_first_title),
                    activity.getString(R.string.project_backup_first_message),
                    activity.getString(R.string.project_backup_done_continue),
                    false,
                    activity.getString(R.string.dialog_cancel),
                    Runnable { activity.finish() },
                    Runnable {
                        installUi.dialog = null
                        installLauncher.install(sourceIndex, customUrl, customSha256)
                    },
                )
        } else {
            installLauncher.install(sourceIndex, customUrl, customSha256)
        }
    }

    fun onCancelInstall() {
        // 显示取消确认对话框
        installUi.dialog =
            DialogState.Confirm(
                activity.getString(R.string.project_install_cancel_title),
                activity.getString(R.string.project_install_cancel_message),
                activity.getString(R.string.project_install_cancel_confirm),
                true,
                activity.getString(R.string.dialog_cancel),
                Runnable { closeDialog() },
                Runnable {
                    closeDialog()
                    AppExit.exitNow(activity)
                },
            )
    }

    private fun closeDialog() {
        installUi.dialog = null
    }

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
    @SuppressLint("BatteryLife")
    fun onRequestBattery() {
        try {
            activity.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    .setData("package:${activity.packageName}".toUri()),
            )
        } catch (error: Exception) {
            activity.snacker.show(activity.getString(R.string.project_permissions_open_failed))
        }
    }

    fun onRequestStorage() {
        if (Build.VERSION.SDK_INT < 30) {
            activity.snacker.show(activity.getString(R.string.settings_storage_not_needed))
            installUi.storageGranted = false
            return
        }
        try {
            activity.startActivity(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                    .setData("package:${activity.packageName}".toUri()),
            )
        } catch (error: Exception) {
            activity.snacker.show(activity.getString(R.string.project_permissions_open_failed))
        }
    }

    fun onGrantUbuntu() {
        activity.lifecycleScope.launch { SafAccess.setGranted(activity, true) }
        refreshPermissions()
    }

    fun onRequestNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                activity.requestPermissions(
                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                    0xFF02,
                )
                return
            }
        }
        refreshPermissions()
    }

    fun onContinuePermissions() {
        installUi.phase = InstallPhase.APT_SOURCE
        installUi.status = ""
    }

    /** 所有文件访问状态：Robolectric 下该 API 会抛越界异常，测试环境按未授权处理。 */
    private fun allFilesAccessGranted(): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        return try {
            Environment.isExternalStorageManager()
        } catch (error: RuntimeException) {
            false
        }
    }

    private fun isNotificationPermissionGranted(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        return true // 低版本默认已授权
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
        installUi.status = activity.getString(R.string.project_setup_switching_apt)
        val onLine = logSink()
        activity.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    UbuntuProcess.runScriptStreaming(
                        activity,
                        "ubox-mirror $mirrorId",
                        UbuntuProcess.timeoutMs(30),
                        onLine,
                    )
                }
                if (activity.isFinishing || activity.isDestroyed) return@launch
                installUi.status = activity.getString(R.string.project_setup_installing_tools)
                withContext(Dispatchers.IO) {
                    UbuntuProcess.runScriptStreaming(
                        activity,
                        Toolbox.onboardingInstallCommand(),
                        UbuntuProcess.timeoutMs(1800),
                        onLine,
                    )
                }
                if (activity.isFinishing || activity.isDestroyed) return@launch
                installUi.indeterminate = false
                installUi.progress = 0f
                installUi.status = ""
                installUi.logTail = ""
                installUi.phase = InstallPhase.OPENCODE
            } catch (error: Exception) {
                if (activity.isFinishing || activity.isDestroyed) return@launch
                installUi.failedFrom = InstallPhase.TOOLS
                installUi.phase = InstallPhase.FAILED
                installUi.indeterminate = false
                installUi.status = activity.getString(R.string.project_setup_failed, error.message)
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
            installUi.status = activity.getString(R.string.project_setup_opencode_missing)
            return
        }
        installUi.runningFrom = InstallPhase.OPENCODE
        installUi.phase = InstallPhase.RUNNING
        installUi.indeterminate = true
        installUi.progress = 0f
        installUi.logTail = ""
        installUi.status = activity.getString(R.string.project_setup_installing_opencode)
        val onLine = logSink()
        activity.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    UbuntuProcess.runScriptStreaming(
                        activity,
                        opencode.installCommand(),
                        UbuntuProcess.timeoutMs(1800),
                        onLine,
                    )
                }
                if (activity.isFinishing || activity.isDestroyed) return@launch
                installUi.logTail = ""
                completeSetup()
            } catch (error: Exception) {
                if (activity.isFinishing || activity.isDestroyed) return@launch
                installUi.failedFrom = InstallPhase.OPENCODE
                installUi.phase = InstallPhase.FAILED
                installUi.indeterminate = false
                installUi.logTail = ""
                installUi.status = activity.getString(R.string.project_setup_opencode_failed, error.message)
            }
        }
    }

    /** 初始化完成或跳过后：清掉待完成标记，进入项目台。 */
    private fun completeSetup() {
        activity.rootfs().clearSetupPending()
        installUi.dialog = null
        installUi.indeterminate = false
        installUi.progress = 0f
        onSetupDone.run()
    }
}
