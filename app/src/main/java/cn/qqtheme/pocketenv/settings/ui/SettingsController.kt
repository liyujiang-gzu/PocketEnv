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

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.net.toUri
import cn.qqtheme.pocketenv.BuildConfig
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.runtime.provider.SafAccess
import cn.qqtheme.pocketenv.shared.model.MirrorOption
import cn.qqtheme.pocketenv.shared.model.Mirrors
import cn.qqtheme.pocketenv.shared.model.Shell
import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.installCommand
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarDuration
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType
import cn.qqtheme.pocketenv.shared.ui.title
import cn.qqtheme.pocketenv.shared.util.AndroidCompat
import cn.qqtheme.pocketenv.system.host.AppHost
import cn.qqtheme.pocketenv.system.nav.AppNavigator
import cn.qqtheme.pocketenv.terminal.ui.TerminalRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.Locale

/**
 * 设置页业务逻辑宿主（单 Activity 下承接原 SettingsActivity）。
 *
 * <p>面向 [AppHost] 编排：系统文件选择器、服务绑定、权限跳转等生命周期能力经
 * [AppHost] 委托，跨页回传改经 [AppNavigator]（不再 `setResult`）。Compose 挂载
 * 与 Snackbar 收集上移到 MainNavHost / MainActivity。
 *
 * <p>[onAttach]/[onDetach] 由宿主在进入/离开设置目的地时调用，管理服务绑定与 SSH。
 */
class SettingsController(
    private val host: AppHost,
    private val navigator: AppNavigator,
) : SettingsCallbacks,
    SshHost {
    companion object {
        /** 只接受 gzip 备份，避免把任意文件复制进恢复目录。 */
        @JvmStatic
        fun isBackupFile(name: String): Boolean {
            val lower = name.lowercase(Locale.ROOT)
            return lower.endsWith(".tar.gz") || lower.endsWith(".tgz")
        }

        /** 去掉路径分隔符，避免 SAF 返回的文件名把文件写到目标目录之外。 */
        @JvmStatic
        fun safeFileName(name: String?): String {
            if (name == null) return "restore.tar.gz"
            val cleaned = name.replace('/', '_').replace('\\', '_').trim()
            return if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") "restore.tar.gz" else cleaned
        }

        /** 项目 GitHub 开源地址。 */
        private const val GITHUB_URL = "https://github.com/liyujiang-gzu/PocketEnv"

        /** 项目码云开源地址。 */
        private const val GITEE_URL = "https://gitee.com/li_yu_jiang/PocketEnv"

        /** 意见反馈地址，按平台跳转对应 Issues。 */
        private const val FEEDBACK_URL_GITEE = "https://gitee.com/li_yu_jiang/PocketEnv/issues"
        private const val FEEDBACK_URL_GITHUB = "https://github.com/liyujiang-gzu/PocketEnv/issues"

        /** 作者邮箱，用于版权声明。 */
        private const val AUTHOR_EMAIL = "1032694760@qq.com"

        /** 版本元数据地址，按更新源选择。 */
        private const val META_URL_GITEE = "https://gitee.com/li_yu_jiang/PocketEnv/raw/main/update.json"
        private const val META_URL_GITHUB = "https://raw.githubusercontent.com/liyujiang-gzu/PocketEnv/main/update.json"

        /** npm 源（registry）：切换走 ubox-npm-registry。 */
        private val NPM_REGISTRIES =
            arrayOf(
                MirrorOption(
                    "official",
                    "mirror_official",
                    "https://registry.npmjs.org",
                    "https://registry.npmjs.org",
                    "npm-registry",
                ),
                MirrorOption(
                    "aliyun",
                    "mirror_npm_alibaba",
                    "https://registry.npmmirror.com",
                    "https://registry.npmmirror.com",
                    "npm-registry",
                ),
                MirrorOption(
                    "tencent",
                    "mirror_tencent",
                    "https://mirrors.cloud.tencent.com/npm",
                    "https://mirrors.cloud.tencent.com/npm",
                    "npm-registry",
                ),
                MirrorOption(
                    "huawei",
                    "mirror_npm_huawei",
                    "https://repo.huaweicloud.com/repository/npm",
                    "https://repo.huaweicloud.com/repository/npm",
                    "npm-registry",
                ),
            )

        /** PyPI 源：切换走 ubox-pypi-mirror（同时配 pip 和 uv）。 */
        private val PYPI_MIRRORS =
            arrayOf(
                MirrorOption(
                    "official",
                    "mirror_official",
                    "https://pypi.org/simple",
                    "https://pypi.org/simple",
                    "pypi-mirror",
                ),
                MirrorOption(
                    "tuna",
                    "mirror_tuna",
                    "https://pypi.tuna.tsinghua.edu.cn/simple",
                    "https://pypi.tuna.tsinghua.edu.cn/simple",
                    "pypi-mirror",
                ),
                MirrorOption(
                    "aliyun",
                    "mirror_aliyun",
                    "https://mirrors.aliyun.com/pypi/simple",
                    "https://mirrors.aliyun.com/pypi/simple",
                    "pypi-mirror",
                ),
                MirrorOption(
                    "tencent",
                    "mirror_tencent",
                    "https://mirrors.cloud.tencent.com/pypi/simple",
                    "https://mirrors.cloud.tencent.com/pypi/simple",
                    "pypi-mirror",
                ),
            )

        /** GO 源（Go 模块代理 GOPROXY）：切换走 ubox-goproxy。 */
        private val GO_PROXIES =
            arrayOf(
                MirrorOption(
                    "official",
                    "mirror_official",
                    "https://proxy.golang.org",
                    "https://proxy.golang.org",
                    "goproxy",
                ),
                MirrorOption(
                    "goproxy",
                    "mirror_go_goproxy",
                    "https://goproxy.cn",
                    "https://goproxy.cn",
                    "goproxy",
                ),
            )
    }

    private val viewModel get() = host.settingsViewModel
    val ui get() = viewModel.ui

    private var service: SshApi? = null
    private var sshSection: SshSection? = null
    private var licenseSection: LicenseSection? = null

    private val connection =
        host.terminalServiceConnection(
            onConnected = { ssh, _ ->
                service = ssh
                sshSection?.bind(ssh)
            },
            onDisconnected = { service = null },
        )

    /** 由宿主在进入设置目的地时调用：初始化状态、绑定服务。 */
    fun onAttach() {
        host.lifecycleScope.launch { SafAccess.load(activity) }
        ui.status = activity.getString(R.string.settings_checking_status)
        ui.kernel = activity.getString(R.string.settings_reading)
        ui.distro = activity.getString(R.string.settings_reading)
        ui.mirror = activity.getString(R.string.settings_reading)
        ui.appVersion = appVersion()
        ui.copyright =
            activity.getString(
                R.string.settings_copyright_text,
                Calendar.getInstance()[Calendar.YEAR],
                AUTHOR_EMAIL,
            )
        val ssh = SshSection(this, ui, viewModel)
        sshSection = ssh
        // 用 Application Context：LicenseSection 只读 assets/资源，且会被 ViewModel 长期持有，不能泄漏 Activity
        val license = LicenseSection(activity.applicationContext)
        licenseSection = license
        license.components() // 提前解析许可清单，避免在 Compose 组合期读取 assets
        host.bindTerminalService(connection)
    }

    /** 由宿主在离开设置目的地时调用：解绑服务并清理分区展开状态。 */
    fun onDetach() {
        host.unbindTerminalService(connection)
        viewModel.collapseGitSection()
    }

    // ---------------------------------------------------------------- 回调

    override val activity: Activity
        get() = host.activity

    override fun onBack() {
        navigator.back()
    }

    override fun showSnack(
        message: CharSequence,
        type: SnackbarType,
    ) {
        SnackbarManager.show(message, type)
    }

    override fun onSelectTab(index: Int) {
        ui.tab = maxOf(0, minOf(3, index))
    }

    /** 状态刷新委托：由 ViewModel 后台执行状态检测脚本并解析更新 UI。 */
    override fun refreshStatus() {
        viewModel.refreshStatus()
    }

    // ---------------------------------------------------------------- 软件源

    override fun onChooseMirror() {
        viewModel.showMirrorMenu(R.string.settings_mirror_pick_apt, Mirrors.APT, viewModel.currentMirror)
    }

    private fun chooseNpmRegistry() {
        viewModel.showMirrorMenu(R.string.settings_mirror_pick_npm, NPM_REGISTRIES, viewModel.currentNpm)
    }

    private fun choosePypiMirror() {
        viewModel.showMirrorMenu(R.string.settings_mirror_pick_pypi, PYPI_MIRRORS, viewModel.currentPypi)
    }

    private fun chooseGoProxy() {
        viewModel.showMirrorMenu(R.string.settings_mirror_pick_go, GO_PROXIES, viewModel.currentGo)
    }

    // ---------------------------------------------------------------- 工具

    override fun onInstallTool(tool: Toolbox.Tool) {
        installWithSource(tool)
    }

    override fun onReinstallTool(tool: Toolbox.Tool) {
        installWithSource(tool)
    }

    /** 直装工具先选下载源（内置镜像 / 自定义地址），无可选源的工具直接执行。 */
    private fun installWithSource(tool: Toolbox.Tool) {
        val title = activity.getString(R.string.settings_install_action, tool.title(activity))
        viewModel.showToolSourcePicker(tool) { source ->
            runInTerminal(title, tool.installCommand(source))
        }
    }

    override fun onUninstallTool(tool: Toolbox.Tool) {
        viewModel.confirmRemove(tool, ::runInTerminal)
    }

    /** 深链入口：进入设置页后自动展开「源码控制」分区（Git 抽屉标题栏齿轮）。 */
    fun openGitConfig() {
        openSourceControl()
    }

    /** 定位到环境页并展开「源码控制」分区；分区只在环境页渲染，tab 与展开必须成对设置。 */
    private fun openSourceControl() {
        ui.tab = 1
        viewModel.expandGitSection()
    }

    override fun onGitSectionToggle() {
        viewModel.toggleGitSection()
    }

    override fun onGitConfigAction(key: String) {
        viewModel.onGitConfigAction(key)
    }

    override fun onConfigureTool(toolId: String) {
        if (toolId == "gen-image") {
            viewModel.configureGenImage(::runInTerminal)
            return
        }
        val tool = Toolbox.find(toolId)
        if (Toolbox.isConnector(toolId)) {
            viewModel.configureMcp(tool)
            return
        }
        when (toolId) {
            "git" -> openSourceControl()
            "node" -> chooseNpmRegistry()
            "python" -> choosePypiMirror()
            "golang" -> chooseGoProxy()
            "mysql", "postgres" -> viewModel.showDbUserDialog(toolId)
            else -> {}
        }
    }

    override fun onSkillInstall(
        packId: String,
        title: String,
    ) {
        runInTerminal(
            activity.getString(R.string.settings_install_action, title),
            SkillPacks.installCommand(packId),
        )
    }

    override fun onSkillUninstall(
        packId: String,
        title: String,
    ) {
        viewModel.confirmSkillUninstall(
            title,
            SkillPacks.uninstallCommand(packId),
            ::runInTerminal,
        )
    }

    /** 交给终端在新会话中执行，便于看到实时输出；单 Activity 下经导航拉起终端目的地。 */
    override fun runInTerminal(
        name: String,
        command: String,
    ) {
        viewModel.clearDialog()
        navigator.navigateToTerminal(TerminalRoute(name = name, command = command))
    }

    // ---------------------------------------------------------------- SSH

    override fun onSshToggle() {
        sshSection?.toggle()
    }

    override fun onSshCopy() {
        sshSection?.copyCommand()
    }

    override fun onSshAddKey() {
        sshSection?.addPublicKey()
    }

    override fun onSshSetPassword() {
        sshSection?.setRootPassword()
    }

    override fun onSshLog() {
        sshSection?.showLog()
    }

    // ---------------------------------------------------------------- 权限与数据管理

    override fun onNotification() {
        if (AndroidCompat.requestNotificationPermission(activity, 0xFF01)) return
        openAppNotificationSettings()
    }

    override fun onBattery() {
        requestIgnoreBatteryOptimizations()
    }

    override fun onStorage() {
        requestAllFilesAccess()
    }

    override fun onUbuntu() {
        toggleUbuntuAccess()
    }

    override fun onBackup() {
        viewModel.showBackupConfirm(::runInTerminal)
    }

    override fun onRestore() {
        pickBackup()
    }

    override fun onReset() {
        viewModel.confirmReset {
            navigator.navigateToProjectReset()
        }
    }

    /** 系统文件选择器挑备份文件；选中后复制到 guest 可见的应用外部目录再恢复。 */
    private fun pickBackup() {
        val intent =
            Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
        intent.putExtra(
            DocumentsContract.EXTRA_INITIAL_URI,
            DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:Download/backups",
            ),
        )
        host.backupLauncher.launch(intent)
    }

    fun copyAndRestore(
        uri: Uri,
        name: String,
    ) {
        viewModel.copyAndRestore(uri, name, ::stopSshThenRestore)
    }

    private fun stopSshThenRestore(archive: File) {
        val command = "ubox-restore " + Shell.quote(archive.absolutePath)
        val action = activity.getString(R.string.settings_restore_action)
        val svc = service
        if (svc == null || !svc.isSshRunning()) {
            runInTerminal(action, command)
            return
        }
        host.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                // 停止 SSH 失败也继续恢复，不阻断流程
                runCatching { svc.stopSsh() }
            }
            runInTerminal(action, command)
        }
    }

    private fun displayName(uri: Uri): String? {
        val cursor = activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        if (cursor != null) {
            try {
                if (cursor.moveToFirst()) return cursor.getString(0)
            } catch (error: RuntimeException) {
                // 个别文件提供方不支持查询，交给扩展名兜底
            } finally {
                cursor.close()
            }
        }
        return null
    }

    /** 备份文件选择结果处理：校验扩展名后确认恢复。由宿主 launcher 回调接入。 */
    fun handleBackupPicked(uri: Uri) {
        val name = displayName(uri)
        if (name != null && !isBackupFile(name)) {
            SnackbarManager.info(activity.getString(R.string.settings_backup_pick_hint), SnackbarDuration.LONG)
            return
        }
        viewModel.confirmRestore(uri, safeFileName(name), ::stopSshThenRestore)
    }

    /** 返回设置页时刷新授权与电池优化状态（从系统页返回后同步开关真实状态）。 */
    fun onResume() {
        ui.storage = AndroidCompat.managedExternalStorageGranted(activity)
        ui.battery = ignoringBatteryOptimizations()
        ui.notification = isNotificationPermissionGranted()
        ui.ubuntu = SafAccess.granted()
        viewModel.refreshStatus()
    }

    /** 切换「授权访问 Ubuntu」：写 prefs 标志，provider 即时生效，回读同步开关。 */
    private fun toggleUbuntuAccess() {
        val granted = !SafAccess.granted()
        ui.ubuntu = granted
        host.lifecycleScope.launch { SafAccess.setGranted(activity, granted) }
    }

    private fun ignoringBatteryOptimizations(): Boolean {
        val power = activity.getSystemService(Context.POWER_SERVICE) as PowerManager?
        return power != null && power.isIgnoringBatteryOptimizations(activity.packageName)
    }

    /** 授权/撤销「所有文件访问」：系统无编程撤销接口，统一跳系统页由用户开/关，返回后 onResume 同步。 */
    @SuppressLint("InlinedApi")
    private fun requestAllFilesAccess() {
        if (!AndroidCompat.supportsManagedExternalStorage(Build.VERSION.SDK_INT)) {
            SnackbarManager.info(activity.getString(R.string.settings_storage_not_needed))
            ui.storage = false
            return
        }
        try {
            host.startActivity(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                    .setData("package:${activity.packageName}".toUri()),
            )
        } catch (error: Exception) {
            SnackbarManager.error(activity.getString(R.string.project_permissions_open_failed))
        }
    }

    /** 忽略/恢复电池优化：统一跳本应用专属授权弹窗。终端类应用会话必须绕过电池优化，属有意设计。 */
    @SuppressLint("BatteryLife")
    private fun requestIgnoreBatteryOptimizations() {
        try {
            host.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    .setData("package:${activity.packageName}".toUri()),
            )
        } catch (error: Exception) {
            SnackbarManager.error(activity.getString(R.string.project_permissions_open_failed))
        }
    }

    /** 已授予通知权限时跳系统通知设置页。 */
    private fun openAppNotificationSettings() {
        try {
            host.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName),
            )
        } catch (error: Exception) {
            SnackbarManager.error(activity.getString(R.string.project_permissions_open_failed))
        }
    }

    /** 检查通知权限是否已授予（API 33 以下默认已授权）。 */
    private fun isNotificationPermissionGranted(): Boolean = AndroidCompat.notificationPermissionGranted(activity)

    /** 动态权限弹窗返回后刷新开关真实状态。 */
    fun onRequestPermissionsResult() {
        onResume()
    }

    /** 锁屏后 Doze 会挂起网络，提示把应用加入电池优化白名单。 */
    override fun maybeWarnBatteryOptimization(): Boolean =
        viewModel.maybeShowBatteryWarning(activity.isFinishing() || ignoringBatteryOptimizations()) {
            requestIgnoreBatteryOptimizations()
        }

    // ---------------------------------------------------------------- 关于

    override fun onSourceRepo() {
        viewModel.showPlatformPicker(R.string.settings_pick_source_repo, R.string.settings_open, GITEE_URL, GITHUB_URL) { url ->
            openUrl(url)
        }
    }

    override fun onFeedback() {
        viewModel.showPlatformPicker(
            R.string.settings_pick_feedback_platform,
            R.string.settings_open,
            FEEDBACK_URL_GITEE,
            FEEDBACK_URL_GITHUB,
        ) { url ->
            openUrl(url)
        }
    }

    override fun onCheckUpdate() {
        viewModel.showPlatformPicker(
            R.string.settings_pick_update_source,
            R.string.settings_check_update,
            META_URL_GITEE,
            META_URL_GITHUB,
        ) { url ->
            openUrl(url)
        }
    }

    override fun onDialogEvent(event: DialogEvent) {
        viewModel.onDialogEvent(event)
    }

    /** 版本名称 + 内部版本号，来自 Gradle 打包时注入的 BuildConfig 常量。 */
    private fun appVersion(): String = activity.getString(R.string.settings_version_with_code, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)

    private fun openUrl(url: String) {
        try {
            host.startActivity(Intent(Intent.ACTION_VIEW).setData(url.toUri()))
        } catch (error: Exception) {
            SnackbarManager.error(activity.getString(R.string.settings_open_link_failed, url))
        }
    }
}
