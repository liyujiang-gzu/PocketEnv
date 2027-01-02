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
import android.os.PowerManager
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.net.toUri
import cn.qqtheme.pocketenv.BuildConfig
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.host.AppHost
import cn.qqtheme.pocketenv.host.AppRestart
import cn.qqtheme.pocketenv.host.Navigator
import cn.qqtheme.pocketenv.host.TerminalRoute
import cn.qqtheme.pocketenv.runtime.provider.SafAccess
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.shared.model.AppLanguage
import cn.qqtheme.pocketenv.shared.model.BackupPaths
import cn.qqtheme.pocketenv.shared.model.CjkFonts
import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.installCommand
import cn.qqtheme.pocketenv.shared.model.playwrightBrowserDownloadCommand
import cn.qqtheme.pocketenv.shared.model.playwrightBrowserRemoveCommand
import cn.qqtheme.pocketenv.shared.model.updateCommand
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarDuration
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType
import cn.qqtheme.pocketenv.shared.ui.title
import cn.qqtheme.pocketenv.shared.ui.toolboxLanguage
import cn.qqtheme.pocketenv.shared.util.AndroidCompat
import cn.qqtheme.pocketenv.shared.util.Prefs
import cn.qqtheme.pocketenv.shared.util.UpdateSupport
import cn.qqtheme.pocketenv.shared.util.openExternal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.Locale

/** 固定主机凭据入口（Gitee/GitHub）对应的 Git 托管主机。 */
private const val GIT_HOST_GITEE = "gitee.com"
private const val GIT_HOST_GITHUB = "github.com"

/** 关于页在设置页分区中的下标（0=系统 1=环境 2=智能 3=关于）。 */
private const val ABOUT_TAB_INDEX = 3

/**
 * 设置页业务逻辑宿主（单 Activity 下承接原 SettingsActivity）。
 *
 * <p>面向 [AppHost] 编排：系统文件选择器、服务绑定、权限跳转等生命周期能力经
 * [AppHost] 委托，跨页回传改经 [Navigator]（不再 `setResult`）。Compose 挂载
 * 与 Snackbar 收集上移到 MainNavHost / MainActivity。
 *
 * <p>[onAttach]/[onDetach] 由宿主在进入/离开设置目的地时调用，管理服务绑定与 SSH。
 */
class SettingsController(
    private val host: AppHost,
    private val navigator: Navigator,
    private val viewModel: SettingsViewModel,
) : SettingsCallbacks,
    SshHost {
    /**
     * 宿主注入的重置动作：确认链走完后由组合根执行「导航回根 + 删除 rootfs 重建」。
     * 与 [cn.qqtheme.pocketenv.api.InstallFlowApi] 的 var 回调同一注入模式。
     */
    var onResetEnvironment: (() -> Unit)? = null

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

        /** 项目 Gitee 开源地址。 */
        private const val GITEE_URL = "https://gitee.com/li_yu_jiang/PocketEnv"

        /** 意见反馈地址，按平台跳转对应 Issues。 */
        private const val FEEDBACK_URL_GITEE = "https://gitee.com/li_yu_jiang/PocketEnv/issues"
        private const val FEEDBACK_URL_GITHUB = "https://github.com/liyujiang-gzu/PocketEnv/issues"

        /** 作者邮箱，用于版权声明。 */
        private const val AUTHOR_EMAIL = "1032694760@qq.com"
    }

    val ui get() = viewModel.ui

    /** 存储桥；单测可替换。 */
    internal var storage: StorageBridge? = null

    private fun storage(): StorageBridge = storage ?: StorageBridge(activity.applicationContext).also { storage = it }

    private var service: SshApi? = null

    /** 绑定到的终端服务：保持唤醒开关即时生效用。 */
    private var terminalApi: TerminalSessionApi? = null
    private var sshSection: SshSection? = null
    private var licenseSection: LicenseSection? = null

    /** 跳终端安装后返回时保留分区展开状态（用户刚展开分区点安装）。 */
    private var keepExpansionOnDetach = false

    private val connection =
        host.terminalServiceConnection(
            onConnected = { ssh, sessionApi ->
                service = ssh
                terminalApi = sessionApi
                sshSection?.bind(ssh)
            },
            onDisconnected = {
                service = null
                terminalApi = null
            },
        )

    /** 由宿主在进入设置目的地时调用：初始化状态、绑定服务。 */
    fun onAttach() {
        host.lifecycleScope.launch { SafAccess.load(activity) }
        host.lifecycleScope.launch { viewModel.restorePlaywrightChoice() }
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
        host.lifecycleScope.launch { viewModel.checkPendingRestoreCopies(::stopSshThenRestore) }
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
        viewModel.clearFindability(keepExpansion = keepExpansionOnDetach)
        keepExpansionOnDetach = false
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
        viewModel.setToolQuery("")
        // 进入关于页时静默检查更新，有新版本给「检查更新」按钮加红点
        if (ui.tab == ABOUT_TAB_INDEX) viewModel.silentCheckUpdate()
    }

    /**
     * 按路由定位分区：只有显式指定 tab 时才生效，null 表示沿用上次分区。
     *
     * <p>从终端/编辑器等目的地返回设置页时入口会重新生效，若无条件覆盖 tab，
     * 用户切过的分区会被重置回默认值。
     */
    fun applyRouteTab(tab: Int?) {
        if (tab != null) onSelectTab(tab)
    }

    /** 选择主题模式：状态即时换肤，持久化经 DataStore 异步落盘。 */
    override fun onSelectTheme(mode: ThemeMode) {
        ui.themeMode = mode
        host.lifecycleScope.launch { viewModel.prefs.putThemeMode(mode) }
    }

    /** 选择界面语言：持久化后弹「重启」确认框，确认走项目页同一套彻底重启，语言在重启后生效。 */
    override fun onSelectLanguage(language: AppLanguage) {
        if (ui.language == language) return
        viewModel.selectLanguage(language) {
            AppRestart.restart(activity, host.terminalSessionApi, host.restartTarget)
        }
    }

    /** 状态刷新委托：由 ViewModel 后台执行状态检测脚本并解析更新 UI。 */
    override fun refreshStatus() {
        viewModel.refreshStatus()
    }

    // ---------------------------------------------------------------- 软件源

    override fun onPickMirror(
        kind: String,
        id: String,
    ) {
        val option = mirrorOptions(kind).firstOrNull { it.id == id } ?: return
        viewModel.switchMirror(option)
    }

    /** Linux 发行版上下文菜单：更新索引 / 清理孤儿依赖直接执行。 */
    override fun onDistroAction(key: String) {
        when (key) {
            DistroActions.UPDATE_INDEX ->
                runInTerminal(activity.getString(R.string.settings_distro_update_index), DistroActions.UPDATE_INDEX_COMMAND)
            DistroActions.CLEAN_ORPHANS ->
                runInTerminal(activity.getString(R.string.settings_distro_clean_orphans), DistroActions.CLEAN_ORPHANS_COMMAND)
        }
    }

    /** 安装中日韩字体：与其他工具一致，跳终端执行 apt 安装，返回设置页后刷新状态。 */
    override fun onInstallFont(font: CjkFonts.Font) {
        val name = activity.getString(fontStringRes(font.titleKey()))
        runInTerminal(activity.getString(R.string.settings_install_action, name), font.installCommand())
    }

    // ---------------------------------------------------------------- 工具

    override fun onInstallTool(tool: Toolbox.Tool) {
        install(tool, "")
    }

    override fun onReinstallTool(tool: Toolbox.Tool) {
        if (tool.id() == "gen-image") {
            install(tool, "")
            return
        }
        val title = activity.getString(R.string.settings_reinstall) + " " + tool.title(activity)
        runInTerminal(title, tool.updateCommand())
    }

    override fun onInstallWithSource(
        tool: Toolbox.Tool,
        sourceId: String,
    ) {
        val source = tool.sources().firstOrNull { it.id == sourceId } ?: return
        install(tool, source.url)
    }

    override fun onCustomToolSource(tool: Toolbox.Tool) {
        viewModel.showCustomSourceInput(tool, onPick = { source -> install(tool, source) })
    }

    private fun install(
        tool: Toolbox.Tool,
        source: String,
    ) {
        if (tool.id() == "gen-image") {
            // 连接器本体随 rootfs 常驻，「安装」只负责把丢失的启动器按已保存配置写回来
            viewModel.installGenImageLauncher(::runInTerminal)
            return
        }
        val title = activity.getString(R.string.settings_install_action, tool.title(activity))
        runInTerminal(title, tool.installCommand(source))
    }

    override fun onUninstallTool(
        tool: Toolbox.Tool,
        keepData: Boolean,
    ) {
        viewModel.confirmRemove(tool, keepData, ::runInTerminal)
    }

    /** 深链入口：进入设置页后自动展开常用工具里的 Git 卡（Git 抽屉标题栏齿轮）。 */
    fun openGitConfig() {
        openSourceControl()
    }

    /**
     * 定位到环境页：把搜索框设为 Git 工具名，过滤出 Git 项（搜索态自动展开命中分区），
     * 再展开 Git 卡的配置项。该卡只在环境页渲染，tab、关键词与展开必须成对设置。
     */
    private fun openSourceControl() {
        ui.tab = 1
        viewModel.setToolQuery(activity.getString(R.string.tool_git_title))
        viewModel.expandGitSection()
    }

    override fun onToolQueryChange(query: String) {
        viewModel.setToolQuery(query)
    }

    override fun onSectionToggle(key: String) {
        viewModel.toggleSection(key)
    }

    override fun onGitSectionToggle() {
        viewModel.toggleGitSection()
    }

    override fun onVersionGroupToggle(key: String) {
        viewModel.toggleVersionGroup(key)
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
            viewModel.configureMcp(
                tool,
                onPlaywrightDownload = ::downloadPlaywrightBrowser,
                onFfmpegInstall = ::installFfmpeg,
                onPlaywrightInstall = ::installPlaywright,
                onPlaywrightUninstall = ::uninstallPlaywrightBrowser,
            )
            return
        }
        when (toolId) {
            "git" -> openSourceControl()
            "gitee" -> viewModel.showHostCredentialForm(GIT_HOST_GITEE)
            "github" -> viewModel.showHostCredentialForm(GIT_HOST_GITHUB)
            "mysql", "postgres" -> viewModel.showDbUserDialog(toolId)
            "node" -> viewModel.showNodeConfig()
            "python" -> viewModel.showPythonConfig()
            else -> {}
        }
    }

    override fun onSkillInstall(
        packId: String,
        title: String,
    ) {
        runInTerminal(
            activity.getString(R.string.settings_install_action, title),
            SkillPacks.installCommand(packId, activity.toolboxLanguage()),
        )
    }

    override fun onSkillUpdate(
        packId: String,
        title: String,
    ) {
        // 更新无破坏性，与安装一致直接执行；会话名沿用「卸载 + 标题」的拼装惯例
        runInTerminal(
            activity.getString(R.string.settings_reinstall) + " " + title,
            SkillPacks.updateCommand(packId, activity.toolboxLanguage()),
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
        // 安装类跳终端：返回设置页时保持分区展开，不回到全收起首屏
        keepExpansionOnDetach = true
        viewModel.clearDialog()
        navigator.navigateToTerminal(TerminalRoute(name = name, command = command))
    }

    /** 跳终端下载 Playwright 无头浏览器；返回设置页时状态刷新会更新安装标记。 */
    private fun downloadPlaywrightBrowser(
        browser: String,
        mirrorUrl: String?,
    ) {
        runInTerminal(
            activity.getString(R.string.settings_playwright_download_action, activity.getString(playwrightBrowserName(browser))),
            playwrightBrowserDownloadCommand(browser, mirrorUrl),
        )
    }

    /** 跳终端卸载 Playwright 指定浏览器；返回设置页时状态刷新会更新配置弹窗的安装标记。 */
    private fun uninstallPlaywrightBrowser(browser: String) {
        runInTerminal(
            activity.getString(R.string.settings_playwright_uninstall_action, activity.getString(playwrightBrowserName(browser))),
            playwrightBrowserRemoveCommand(browser),
        )
    }

    /** 跳终端安装 Playwright 主包；返回设置页时状态刷新会更新配置弹窗的安装标记。 */
    private fun installPlaywright() {
        val tool = Toolbox.require("playwright-mcp")
        runInTerminal(
            activity.getString(R.string.settings_install_action, tool.title(activity)),
            tool.installCommand(),
        )
    }

    /** 跳终端安装 FFmpeg；返回设置页时状态刷新会更新配置弹窗的安装标记。 */
    private fun installFfmpeg() {
        runInTerminal(
            activity.getString(R.string.settings_install_action, "FFmpeg"),
            Toolbox.FFMPEG_INSTALL_COMMAND,
        )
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

    override fun onHttpConfig() {
        viewModel.showHttpConfigDialog()
    }

    override fun onHttpLog() {
        viewModel.showHttpLog()
    }

    // ---------------------------------------------------------------- 权限与数据管理

    override fun onNotification() {
        if (AndroidCompat.requestNotificationPermission(activity, 0xFF01)) return
        openAppNotificationSettings()
    }

    override fun onBattery() {
        requestIgnoreBatteryOptimizations()
    }

    override fun onUbuntu() {
        toggleUbuntuAccess()
    }

    override fun onKeepAwakeToggle() {
        val enabled = !ui.keepAwake
        ui.keepAwake = enabled
        // 服务已绑定时立即持/放锁；未绑定（服务未起）则仅持久化，服务下次启动生效
        terminalApi?.setKeepAwake(enabled)
        host.lifecycleScope.launch {
            val prefs = Prefs(activity)
            prefs.putBoolean(prefs.keepAwake, enabled)
        }
    }

    override fun onBackup() {
        viewModel.showBackupConfirm(::runInTerminal)
    }

    override fun onRestore() {
        host.lifecycleScope.launch {
            val bridge = storage()
            val files =
                withContext(Dispatchers.IO) {
                    runCatching {
                        bridge.listExported(StorageBridge.BACKUP_RELATIVE_PATH, "", ".tar.gz") +
                            bridge.listExported(StorageBridge.BACKUP_RELATIVE_PATH, "", ".tgz")
                    }.getOrDefault(emptyList())
                }
            if (files.isEmpty()) {
                pickBackup()
                return@launch
            }
            viewModel.showRestoreList(files) { file ->
                host.lifecycleScope.launch {
                    val checksum =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                bridge
                                    .listExported(StorageBridge.BACKUP_RELATIVE_PATH, file.name, ".sha256")
                                    .firstOrNull { it.name == file.name + ".sha256" }
                                    ?.uri
                            }.getOrNull()
                        }
                    viewModel.confirmRestore(file.uri, file.name, checksum, ::stopSshThenRestore)
                }
            }
        }
    }

    override fun onReset() {
        viewModel.confirmReset {
            onResetEnvironment?.invoke()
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
                "primary:${BackupPaths.RELATIVE_DIR}",
            ),
        )
        host.backupLauncher.launch(intent)
    }

    fun copyAndRestore(
        uri: Uri,
        name: String,
    ) {
        viewModel.copyAndRestore(uri, name, null, ::stopSshThenRestore)
    }

    private fun stopSshThenRestore(archive: File) {
        val guestPath = storage().restoreGuestPath(archive)
        if (guestPath == null) {
            SnackbarManager.error(activity.getString(R.string.settings_restore_path_failed))
            return
        }
        val command = viewModel.restoreCommand(guestPath)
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
        viewModel.confirmRestore(uri, safeFileName(name), null, ::stopSshThenRestore)
    }

    /** 返回设置页时刷新授权与电池优化状态（从系统页返回后同步开关真实状态）。 */
    fun onResume() {
        ui.battery = ignoringBatteryOptimizations()
        ui.notification = isNotificationPermissionGranted()
        ui.ubuntu = SafAccess.granted()
        host.lifecycleScope.launch {
            val prefs = Prefs(activity)
            ui.keepAwake = prefs.booleanOrNull(prefs.keepAwake) ?: true
        }
        viewModel.refreshStatus()
    }

    /** 切换「授权访问 Ubuntu」：写 prefs 标志，provider 即时生效，回读同步开关。 */
    private fun toggleUbuntuAccess() {
        val granted = !SafAccess.granted()
        ui.ubuntu = granted
        // 同步置缓存让 provider 即时可见，再由协程落盘，避免 UI 已切换而第三方仍读到旧值
        SafAccess.setCached(granted)
        host.lifecycleScope.launch { SafAccess.setGranted(activity, granted) }
    }

    private fun ignoringBatteryOptimizations(): Boolean {
        val power = activity.getSystemService(Context.POWER_SERVICE) as PowerManager?
        return power != null && power.isIgnoringBatteryOptimizations(activity.packageName)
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
            UpdateSupport.META_URL_GITEE,
            UpdateSupport.META_URL_GITHUB,
        ) { url ->
            openUrl(url)
        }
    }

    /** 了解专业版：应用内内置浏览器打开官网专业版介绍/下载页。 */
    override fun onDownloadPro() {
        navigator.openProfessional()
    }

    /** 了解桌面版：应用内内置浏览器打开官网PADE规划页。 */
    override fun onDesktopVersion() {
        navigator.openDesktop()
    }

    override fun onDialogEvent(event: DialogEvent) {
        viewModel.onDialogEvent(event)
    }

    /** 版本名称 + 内部版本号，来自 Gradle 打包时注入的 BuildConfig 常量。 */
    private fun appVersion(): String = activity.getString(R.string.settings_version_with_code, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)

    private fun openUrl(url: String) {
        if (!openExternal(activity, url)) {
            SnackbarManager.error(activity.getString(R.string.settings_open_link_failed, url))
        }
    }
}
