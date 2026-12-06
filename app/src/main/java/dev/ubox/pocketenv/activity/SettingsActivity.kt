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
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.IBinder
import android.os.PowerManager
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import android.content.pm.PackageManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.SnackbarHostState
import androidx.core.content.edit
import androidx.core.net.toUri
import dev.ubox.pocketenv.BuildConfig
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.model.GenImageConfig
import dev.ubox.pocketenv.model.GenImageModels
import dev.ubox.pocketenv.model.GitOps
import dev.ubox.pocketenv.model.MirrorOption
import dev.ubox.pocketenv.model.Mirrors
import dev.ubox.pocketenv.model.SkillPacks
import dev.ubox.pocketenv.model.Toolbox
import dev.ubox.pocketenv.model.UpdateMeta
import dev.ubox.pocketenv.runtime.TerminalService
import dev.ubox.pocketenv.runtime.UbuntuProcess
import dev.ubox.pocketenv.ui.LicenseSection
import dev.ubox.pocketenv.ui.SshSection
import dev.ubox.pocketenv.ui.compose.components.DialogState
import dev.ubox.pocketenv.ui.compose.settings.SettingsCallbacks
import dev.ubox.pocketenv.ui.compose.settings.SettingsUiState
import dev.ubox.pocketenv.ui.compose.settings.showSettingsNav
import dev.ubox.pocketenv.ui.enablePocketEdgeToEdge
import dev.ubox.pocketenv.util.Async
import dev.ubox.pocketenv.util.Io
import dev.ubox.pocketenv.util.SafAccess
import dev.ubox.pocketenv.util.Shell
import dev.ubox.pocketenv.util.Snackable
import dev.ubox.pocketenv.util.SnackbarMixin
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.HashMap
import java.util.HashSet
import java.util.LinkedHashSet
import java.util.Locale
import java.util.function.Consumer

/**
 * 设置页：软件源切换、工具安装、SSH 管理。安装在新终端会话里执行，进度和错误都直接可见。
 *
 * 工具目录数据在 `Toolbox`，软件源模型在 `MirrorOption`；
 * 本类只负责检测与执行，页面由 Compose 渲染 `SettingsUiState`。
 */
open class SettingsActivity :
    AppCompatActivity(),
    SettingsCallbacks,
    Snackable {
    companion object {
        const val EXTRA_NAME = "name"
        const val EXTRA_COMMAND = "command"
        const val EXTRA_RESET = "reset"

        /** 打开设置页时定位到的分区 tab 索引（0 系统 / 1 环境 / 2 智能 / 3 关于）。 */
        const val EXTRA_TAB = "tab"

        /** 当前 tab 的保存键，用于配置变更或进程重建后恢复。 */
        private const val STATE_TAB = "state_tab"

        /** Gen Image 连接器的配置存放于集中 prefs 文件。 */
        private const val PREFS = "ubox"
        private const val KEY_GEN_IMAGE_BASE = "gen_image_base_url"
        private const val KEY_GEN_IMAGE_API_KEY = "gen_image_api_key"
        private const val KEY_GEN_IMAGE_MODELS = "gen_image_models"

        /** MCP 连接器上次勾选的智能体集合，按连接器 id 分别保存。 */
        private const val KEY_MCP_AGENTS_PREFIX = "mcp_agents_"

        /** 项目 GitHub 开源地址，项目源码跳转用。 */
        private const val GITHUB_URL = "https://github.com/liyujiang-gzu/PocketEnv"

        /** 项目 GitEE 开源地址，项目源码跳转用。 */
        private const val GITEE_URL = "https://gitee.com/li_yu_jiang/PocketEnv"

        /** 意见反馈地址，按平台跳转对应 Issues。 */
        private const val FEEDBACK_URL_GITEE = "https://gitee.com/li_yu_jiang/PocketEnv/issues"
        private const val FEEDBACK_URL_GITHUB = "https://github.com/liyujiang-gzu/PocketEnv/issues"

        /** 作者联系邮箱，联系作者跳转用。 */
        private const val AUTHOR_EMAIL = "1032694760@qq.com"

        /** 版本更新地址，跳转 GitHub Releases。 */
        private const val RELEASES_URL = "https://github.com/liyujiang-gzu/PocketEnv/releases/"

        /** 版本元数据地址（仓库根目录 update.json），按更新源选择。 */
        private const val META_URL_GITEE = "https://gitee.com/li_yu_jiang/PocketEnv/raw/main/update.json"
        private const val META_URL_GITHUB = "https://raw.githubusercontent.com/liyujiang-gzu/PocketEnv/main/update.json"

        /** npm 源（registry）：切换走 ubox-npm-registry。 */
        private val NPM_REGISTRIES =
            arrayOf(
                MirrorOption(
                    "official",
                    R.string.mirror_official,
                    "https://registry.npmjs.org",
                    "https://registry.npmjs.org",
                    "npm-registry",
                ),
                MirrorOption(
                    "aliyun",
                    R.string.mirror_npm_aliyun,
                    "https://registry.npmmirror.com",
                    "https://registry.npmmirror.com",
                    "npm-registry",
                ),
                MirrorOption(
                    "tencent",
                    R.string.mirror_tencent,
                    "https://mirrors.cloud.tencent.com/npm",
                    "https://mirrors.cloud.tencent.com/npm",
                    "npm-registry",
                ),
                MirrorOption(
                    "huawei",
                    R.string.mirror_npm_huawei,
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
                    R.string.mirror_official,
                    "https://pypi.org/simple",
                    "https://pypi.org/simple",
                    "pypi-mirror",
                ),
                MirrorOption(
                    "tuna",
                    R.string.mirror_tuna,
                    "https://pypi.tuna.tsinghua.edu.cn/simple",
                    "https://pypi.tuna.tsinghua.edu.cn/simple",
                    "pypi-mirror",
                ),
                MirrorOption(
                    "aliyun",
                    R.string.mirror_aliyun,
                    "https://mirrors.aliyun.com/pypi/simple",
                    "https://mirrors.aliyun.com/pypi/simple",
                    "pypi-mirror",
                ),
                MirrorOption(
                    "tencent",
                    R.string.mirror_tencent,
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
                    R.string.mirror_official,
                    "https://proxy.golang.org",
                    "https://proxy.golang.org",
                    "goproxy",
                ),
                MirrorOption(
                    "goproxy",
                    R.string.mirror_go_goproxy,
                    "https://goproxy.cn",
                    "https://goproxy.cn",
                    "goproxy",
                ),
            )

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

        private fun parseInt(value: String): Int =
            try {
                value.split("\\s+")[0].toInt()
            } catch (error: NumberFormatException) {
                0
            }

        /** 数据库工具 id → 展示用名称，供弹窗标题与 Snackbar 共用，避免映射写两遍。 */
        private fun dbLabel(toolId: String): String = if (toolId == "mysql") "MySQL" else "PostgreSQL"

        /** 拉取远端文本（版本元数据 JSON）。 */
        private fun fetchText(url: String): String {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.setRequestProperty("User-Agent", "PocketEnv-UpdateCheck")
            try {
                val code = connection.responseCode
                if (code != 200) throw IOException("HTTP $code")
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                connection.inputStream.use { input ->
                    var read = 0
                    while (read != -1) {
                        read = input.read(buffer)
                        if (read != -1) out.write(buffer, 0, read)
                    }
                }
                return out.toString("UTF-8")
            } finally {
                connection.disconnect()
            }
        }

        /** 解析版本元数据 JSON（org.json），字段缺失时给出兜底值。 */
        private fun parseUpdateMeta(json: String): UpdateMeta {
            val jsonObj = JSONObject(json)
            return UpdateMeta(
                jsonObj.optInt("versionCode", 0),
                jsonObj.optString("versionName", ""),
                jsonObj.optString("releaseNotes", ""),
                jsonObj.optString("releaseUrlGitee", RELEASES_URL),
                jsonObj.optString("releaseUrlGithub", RELEASES_URL),
            )
        }

        /** 更新源枚举，决定有新版本时跳转哪个平台的发布页。 */
        private enum class UpdateSource { GITEE, GITHUB }
    }

    /** 应用级瞬时反馈宿主：Compose 页面挂 SnackbarHost 收集，业务代码经 snacker 投递。 */
    @JvmField val snackbarHost = SnackbarHostState()

    @JvmField val snacker = SnackbarMixin()

    override fun snackbar(): SnackbarMixin = snacker

    @JvmField val ui = SettingsUiState()

    /** 系统文件选择器返回的备份文件。 */
    private val backupLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val data = result.data ?: return@registerForActivityResult
            val uri = data.data ?: return@registerForActivityResult
            handleBackupPicked(uri)
        }

    /** 当前生效的各源原始值，供源选择弹窗标注 ✓。 */
    private var currentMirror: String = ""
    private var currentNpm: String = ""
    private var currentPypi: String = ""
    private var currentGo: String = ""
    private var service: TerminalService? = null
    private var sshSection: SshSection? = null

    /** 许可清单与正文数据源，供导航图里的许可列表/详情页使用。 */
    private var licenseSection: LicenseSection? = null
    private val connection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName,
                binder: IBinder,
            ) {
                val svc = (binder as TerminalService.LocalBinder).service()
                service = svc
                sshSection!!.bind(svc)
            }

            override fun onServiceDisconnected(name: ComponentName) {
                service = null
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enablePocketEdgeToEdge()
        super.onCreate(savedInstanceState)

        ui.status = getString(R.string.settings_checking_status)
        ui.kernel = getString(R.string.settings_reading)
        ui.distro = getString(R.string.settings_reading)
        ui.mirror = getString(R.string.settings_reading)
        ui.appVersion = appVersion()
        ui.contactEmail = AUTHOR_EMAIL
        ui.copyright = getString(R.string.settings_copyright_text, Calendar.getInstance()[Calendar.YEAR], AUTHOR_EMAIL)
        val tab =
            if (savedInstanceState != null && savedInstanceState.containsKey(STATE_TAB)) {
                savedInstanceState.getInt(STATE_TAB)
            } else {
                intent.getIntExtra(EXTRA_TAB, 0)
            }
        ui.tab = maxOf(0, minOf(3, tab))
        ui.skillPacks = SkillPacks.forLocale(resources.configuration.locales[0].language)

        val ssh = SshSection(this, ui)
        sshSection = ssh
        // 用 Application Context：LicenseSection 只读 assets/资源，且会被 ViewModel 长期持有，不能泄漏 Activity
        val license = LicenseSection(applicationContext)
        licenseSection = license
        license.components() // 提前解析许可清单，避免在 Compose 组合期读取 assets
        showSettingsNav(ui, this, license, snackbarHost, snacker.flow())
        bindService(Intent(this, TerminalService::class.java), connection, Context.BIND_AUTO_CREATE)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_TAB, ui.tab)
    }

    override fun onDestroy() {
        unbindService(connection)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionUi()
        refreshStatus()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    override fun onBack() {
        finish()
    }

    override fun onSelectTab(index: Int) {
        ui.tab = maxOf(0, minOf(3, index))
    }

    private fun handleBackupPicked(uri: Uri) {
        val name = displayName(uri)
        if (name != null && !isBackupFile(name)) {
            snacker.show(getString(R.string.settings_backup_pick_hint), true)
            return
        }
        confirmRestore(uri, safeFileName(name))
    }

    // ---------------------------------------------------------------- 状态

    fun refreshStatus() {
        val statusScript = Toolbox.statusScript() + SkillPacks.statusScript()
        Async.run(
            this,
            "settings-status",
            { UbuntuProcess.runScript(this, statusScript, UbuntuProcess.timeoutMs(30)) },
            { output -> applyStatus(output) },
            { error: Exception -> ui.status = getString(R.string.settings_status_check_failed, error.message) },
        )
    }

    /** 解析状态脚本输出并刷新 UI。 */
    private fun applyStatus(output: String) {
        val result = HashMap<String, Boolean>()
        val skills = HashMap<String, Boolean>()
        var mirror = ""
        var npmRegistry = ""
        var pypiMirror = ""
        var goProxy = ""
        var kernel = ""
        var distro = ""
        var keys = 0
        for (line in output.split("\n")) {
            // npm 源行是空格分隔（URL 含 =），单独处理
            if (line.startsWith("npmreg ")) {
                npmRegistry = line.substring("npmreg ".length).trim()
                continue
            }
            // PyPI 源行同样空格分隔
            if (line.startsWith("pypi ")) {
                pypiMirror = line.substring("pypi ".length).trim()
                continue
            }
            // GO 源行同样空格分隔
            if (line.startsWith("goproxy ")) {
                goProxy = line.substring("goproxy ".length).trim()
                continue
            }
            // 内核/发行版信息行同样空格分隔（值含空格，如 "Linux 6.8.0"、"Ubuntu 24.04.5 LTS"）
            if (line.startsWith("kernel ")) {
                kernel = line.substring("kernel ".length).trim()
                continue
            }
            if (line.startsWith("distro ")) {
                distro = line.substring("distro ".length).trim()
                continue
            }
            val split = line.indexOf('=')
            if (split <= 0) continue
            val key = line.substring(0, split)
            val value = line.substring(split + 1).trim()
            when {
                key == "mirror" -> mirror = value
                key == "sshkeys" -> keys = parseInt(value)
                key.startsWith("skill_") -> skills[key.substring("skill_".length)] = value == "1"
                else -> result[key] = value == "1"
            }
        }
        ui.kernel = if (kernel.isEmpty()) getString(R.string.settings_reading) else kernel
        ui.distro = if (distro.isEmpty()) getString(R.string.settings_reading) else distro
        ui.skillInstalled = skills
        applyStatus(result, mirror, npmRegistry, pypiMirror, goProxy, keys)
    }

    /** 按解析结果刷新各分区。包内可见，便于单独验证解析逻辑。 */
    fun applyStatus(
        result: Map<String, Boolean>,
        mirror: String,
        npmRegistry: String,
        pypiMirror: String,
        goProxy: String,
        keys: Int,
    ) {
        val installed = HashMap<String, Boolean>()
        result.forEach { (id, yes) ->
            if (yes == true) installed[id] = true
        }
        ui.installed = installed
        currentMirror = mirror
        currentNpm = npmRegistry
        currentPypi = pypiMirror
        currentGo = goProxy
        ui.mirror = describeMirror(mirror)
        sshSection!!.updateStatus(result["sshd"] == true, keys, result["sshpw"] == true)
        ui.status = ""
    }

    private fun describeMirror(uri: String): String = MirrorOption.describe(this, Mirrors.APT, uri)

    private fun isInstalled(id: String): Boolean = ui.installed[id] == true

    // ---------------------------------------------------------------- 软件源

    override fun onChooseMirror() {
        showMirrorMenu(R.string.settings_mirror_pick_apt, Mirrors.APT, currentMirror)
    }

    private fun showMirrorMenu(
        titleRes: Int,
        options: Array<MirrorOption>,
        current: String,
    ) {
        val items = ArrayList<DialogState.MenuItem>()
        for (option in options) {
            val mark = if (option.isCurrent(current)) "  ✓" else ""
            items.add(DialogState.MenuItem(option.id, option.label(this) + mark + "\n" + option.detail))
        }
        ui.dialog =
            DialogState.Menu(
                getString(titleRes),
                items,
                ::dismissDialog,
                Consumer { key ->
                    dismissDialog()
                    options.firstOrNull { it.id == key }?.let { applyMirror(it) }
                },
            )
    }

    private fun applyMirror(option: MirrorOption) {
        ui.status = getString(R.string.settings_switching)
        Async.run(
            this,
            "settings-mirror-" + option.id,
            { UbuntuProcess.runScript(this, "ubox-" + option.script + " " + option.id, UbuntuProcess.timeoutMs(15)) },
            { _ ->
                snacker.show(getString(R.string.settings_mirror_switched, option.label(this)), true)
                refreshStatus()
            },
            { error: Exception ->
                snacker.show(getString(R.string.settings_mirror_switch_failed, error.message), true)
                refreshStatus()
            },
        )
    }

    private fun chooseNpmRegistry() {
        showMirrorMenu(R.string.settings_mirror_pick_npm, NPM_REGISTRIES, currentNpm)
    }

    private fun choosePypiMirror() {
        showMirrorMenu(R.string.settings_mirror_pick_pypi, PYPI_MIRRORS, currentPypi)
    }

    private fun chooseGoProxy() {
        showMirrorMenu(R.string.settings_mirror_pick_go, GO_PROXIES, currentGo)
    }

    // ---------------------------------------------------------------- 工具

    override fun onInstallTool(tool: Toolbox.Tool) {
        if (tool.id() == "gen-image" && !isInstalled(tool.id())) {
            installGenImage(tool)
            return
        }
        runInTerminal(getString(R.string.settings_install_action, tool.title()), tool.installCommand())
    }

    override fun onReinstallTool(tool: Toolbox.Tool) {
        runInTerminal(getString(R.string.settings_install_action, tool.title()), tool.installCommand())
    }

    override fun onUninstallTool(tool: Toolbox.Tool) {
        confirmRemove(tool)
    }

    override fun onConfigureTool(toolId: String) {
        if (toolId == "gen-image") {
            showGenImageConfig()
            return
        }
        val tool = Toolbox.find(toolId)
        // MCP 连接器先选智能体，再按勾选注册；其余工具走各自的配置弹窗
        if (Toolbox.isConnector(toolId)) {
            configureMcp(tool)
            return
        }
        when (toolId) {
            "git" -> showGitConfigDialog()
            "node" -> chooseNpmRegistry()
            "python" -> choosePypiMirror()
            "golang" -> chooseGoProxy()
            "mysql", "postgres" -> showDbUserDialog(toolId)
            else -> {}
        }
    }

    /** 让用户勾选要注册的智能体，确认后按勾选结果注册/移除。 */
    private fun configureMcp(tool: Toolbox.Tool?) {
        if (tool == null) return
        showMcpAgentPicker(tool) { ids ->
            val script = Toolbox.connectorConfigScript(tool.id(), HashSet(ids))
            if (script == null) return@showMcpAgentPicker
            runConnectorConfigure(
                "configure-" + tool.id(),
                script,
                if (ids.isEmpty()) R.string.settings_mcp_removed else R.string.settings_mcp_configured,
                R.string.settings_mcp_config_failed,
                false,
            )
        }
    }

    /**
     * 弹出智能体多选框：只列已安装的智能体，默认全选，并记住上次勾选。
     * 没有已安装智能体时直接提示，不执行脚本。
     */
    private fun showMcpAgentPicker(
        tool: Toolbox.Tool,
        onConfirm: Consumer<List<String>>,
    ) {
        val agents = ArrayList<Toolbox.Tool>()
        for (agent in Toolbox.aiAgents()) if (isInstalled(agent.id())) agents.add(agent)
        if (agents.isEmpty()) {
            snacker.show(getString(R.string.settings_mcp_no_agents), true)
            return
        }
        val key = KEY_MCP_AGENTS_PREFIX + tool.id()
        val saved = prefs().getStringSet(key, null)
        val choices = ArrayList<DialogState.Choice>()
        val selected = LinkedHashSet<Int>()
        for (i in agents.indices) {
            val agent = agents[i]
            choices.add(DialogState.Choice(agent.id(), agent.title()))
            // 从未保存过时默认全选；保存过空集合表示用户主动全部取消
            if (saved == null || saved.contains(agent.id())) selected.add(i)
        }
        ui.dialog =
            DialogState.MultiSelect(
                getString(R.string.settings_mcp_agents_title, tool.title()),
                getString(R.string.settings_mcp_agents_message),
                choices,
                selected,
                getString(R.string.settings_mcp_agents_confirm),
                ::dismissDialog,
                Consumer { ids ->
                    dismissDialog()
                    saveMcpAgents(tool.id(), ids)
                    onConfirm.accept(ids)
                },
            )
    }

    /** 保存连接器勾选的智能体，供下次配置沿用。 */
    fun saveMcpAgents(
        toolId: String,
        ids: List<String>,
    ) {
        prefs().edit { putStringSet(KEY_MCP_AGENTS_PREFIX + toolId, HashSet(ids)) }
    }

    /** Gen Image 需要先安装；安装成功后弹配置表单，保存时再写启动器并注册。 */
    private fun installGenImage(tool: Toolbox.Tool) {
        ui.dialog =
            DialogState.Output(
                getString(R.string.settings_gen_image_installing),
                getString(R.string.project_running),
                false,
                true,
                ::dismissDialog,
            )
        Async.run(
            this,
            "install-gen-image",
            { UbuntuProcess.runScript(this, tool.installCommand(), UbuntuProcess.timeoutMs(600)) },
            { _ ->
                refreshStatus()
                showGenImageConfig()
            },
            { error: Exception ->
                ui.dialog =
                    DialogState.Output(
                        getString(R.string.settings_gen_image_install_failed),
                        error.message ?: error.toString(),
                        false,
                        false,
                        ::dismissDialog,
                    )
            },
        )
    }

    /** 弹 Gen Image 配置表单，预填已保存的值。 */
    private fun showGenImageConfig() {
        showGenImageConfig(
            prefs().getString(KEY_GEN_IMAGE_BASE, "") ?: "",
            prefs().getString(KEY_GEN_IMAGE_API_KEY, "") ?: "",
            prefs().getString(KEY_GEN_IMAGE_MODELS, "") ?: "",
            null,
            emptyList(),
        )
    }

    /**
     * 弹配置表单。options 为已获取的模型列表，非空时模型框可下拉选择；
     * error 用于校验或拉取失败后原地回显。
     */
    private fun showGenImageConfig(
        base: String,
        apiKey: String,
        models: String,
        error: String?,
        options: List<String>,
    ) {
        val actions =
            listOf(
                DialogState.FormAction(
                    1,
                    getString(R.string.settings_gen_image_fetch_models),
                ) { values -> fetchGenImageModels(values, options) },
            )
        ui.dialog =
            DialogState.Form(
                getString(R.string.settings_gen_image_config_title),
                getString(R.string.settings_gen_image_config_message),
                listOf(
                    DialogState.Field(getString(R.string.settings_gen_image_base_url_label), base),
                    DialogState.Field(getString(R.string.settings_gen_image_api_key_label), apiKey, true),
                    DialogState.Field(
                        getString(R.string.settings_gen_image_models_label),
                        models,
                        false,
                        false,
                        options,
                    ),
                ),
                getString(R.string.settings_gen_image_save),
                error,
                ::dismissDialog,
                Consumer { values -> onGenImageConfigSaved(values, options) },
                actions,
            )
    }

    /** 校验并保存表单；缺项时带错误重弹，不落盘。 */
    private fun onGenImageConfigSaved(
        values: List<String>,
        options: List<String>,
    ) {
        val config = GenImageConfig(values[0], values[1], values[2])
        if (!config.isComplete()) {
            showGenImageConfig(values[0], values[1], values[2], getString(R.string.settings_gen_image_incomplete), options)
            return
        }
        prefs().edit {
            putString(KEY_GEN_IMAGE_BASE, config.baseUrl())
            putString(KEY_GEN_IMAGE_API_KEY, config.apiKey())
            putString(KEY_GEN_IMAGE_MODELS, config.models())
        }
        dismissDialog()
        applyGenImageConfig(config)
    }

    /**
     * 从服务的 /v1/models 拉取模型列表。请求在 guest 内用 Node 发出，与服务运行环境一致；
     * 成功后回填表单，模型框为空时自动填入第一个模型。
     */
    private fun fetchGenImageModels(
        values: List<String>,
        options: List<String>,
    ) {
        val base = values[0]
        val apiKey = values[1]
        val models = values[2]
        if (base.isBlank() || apiKey.isBlank()) {
            showGenImageConfig(
                base,
                apiKey,
                models,
                getString(R.string.settings_gen_image_missing_credentials),
                options,
            )
            return
        }
        ui.dialog =
            DialogState.Output(
                getString(R.string.settings_gen_image_fetching_models),
                getString(R.string.project_running),
                false,
                true,
                ::dismissDialog,
            )
        Async.run(
            this,
            "gen-image-models",
            {
                UbuntuProcess.runScript(this, GenImageModels.listScript(base, apiKey), UbuntuProcess.timeoutMs(30))
            },
            { output ->
                val fetched = GenImageModels.parse(output)
                if (fetched.isEmpty()) {
                    showGenImageConfig(
                        base,
                        apiKey,
                        models,
                        getString(R.string.settings_gen_image_models_empty),
                        options,
                    )
                    return@run
                }
                val selected = if (models.isBlank()) fetched[0] else models
                showGenImageConfig(base, apiKey, selected, null, fetched)
                snacker.show(
                    resources.getQuantityString(
                        R.plurals.settings_gen_image_models_fetched,
                        fetched.size,
                        fetched.size,
                    ),
                    false,
                )
            },
            { error ->
                val detail = error.message ?: error.toString()
                showGenImageConfig(
                    base,
                    apiKey,
                    models,
                    getString(R.string.settings_gen_image_models_failed, detail),
                    options,
                )
            },
        )
    }

    /** 写启动器脚本并按勾选注册到智能体；完成后刷新状态。 */
    private fun applyGenImageConfig(config: GenImageConfig) {
        val tool = Toolbox.find("gen-image") ?: return
        showMcpAgentPicker(tool) { ids ->
            runConnectorConfigure(
                "configure-gen-image",
                Toolbox.genImageConfigureScript(config, HashSet(ids)),
                if (ids.isEmpty()) R.string.settings_mcp_removed else R.string.settings_gen_image_configured,
                R.string.settings_gen_image_config_failed,
                true,
            )
        }
    }

    /** 统一的连接器配置执行：忙态、无智能体提示、成功/失败反馈。 */
    private fun runConnectorConfigure(
        task: String,
        script: String,
        configuredRes: Int,
        failedRes: Int,
        refresh: Boolean,
    ) {
        ui.status = getString(R.string.settings_mcp_configuring)
        Async.run(
            this,
            task,
            { UbuntuProcess.runScript(this, script, UbuntuProcess.timeoutMs(120)) },
            { output ->
                ui.status = ""
                // 脚本未发现任何智能体时输出标记，避免把“无需配置”提示成“配置成功”
                val noAgents = output != null && output.contains("mcp_no_agents=1")
                snacker.show(getString(if (noAgents) R.string.settings_mcp_no_agents else configuredRes), true)
                if (refresh) refreshStatus()
            },
            { error: Exception ->
                ui.status = ""
                val detail = error.message ?: error.toString()
                snacker.show(getString(failedRes, detail), true)
            },
        )
    }

    private fun prefs(): SharedPreferences = getSharedPreferences(PREFS, MODE_PRIVATE)

    override fun onSkillInstall(
        packId: String,
        title: String,
    ) {
        runInTerminal(getString(R.string.settings_install_action, title), SkillPacks.installCommand(packId))
    }

    override fun onSkillUninstall(
        packId: String,
        title: String,
    ) {
        ui.dialog =
            DialogState.Confirm(
                getString(R.string.settings_uninstall_title, title),
                getString(R.string.settings_skill_uninstall_message),
                getString(R.string.settings_uninstall),
                true,
                getString(R.string.dialog_cancel),
                ::dismissDialog,
            ) {
                dismissDialog()
                runInTerminal(
                    getString(R.string.settings_uninstall) + " " + title,
                    SkillPacks.uninstallCommand(packId),
                )
            }
    }

    /** 点击 Git 行的「配置」：读取现有全局用户名/邮箱后弹窗修改。 */
    private fun showGitConfigDialog() {
        Async.run(
            this,
            "git-config-read",
            { UbuntuProcess.runScript(this, GitOps.configReadScript(), UbuntuProcess.timeoutMs(15)) },
            { output -> showGitConfigInput(output) },
            { _ -> showGitConfigInput("") },
        )
    }

    /**
     * 三输入框（用户名 / 邮箱 / 默认分支），预填现有值，保存写回全局配置。
     *
     * 默认分支对应 `init.defaultBranch`，为空时用 `main` 作为起步值。
     */
    private fun showGitConfigInput(output: String) {
        val name = GitOps.configValue(output, "name")
        val email = GitOps.configValue(output, "email")
        val branch = GitOps.configValue(output, "branch")
        ui.dialog =
            DialogState.Form(
                getString(R.string.settings_git_config_title),
                getString(R.string.settings_git_config_message),
                listOf(
                    DialogState.Field(getString(R.string.settings_git_config_name_label), name),
                    DialogState.Field(getString(R.string.settings_git_config_email_label), email),
                    DialogState.Field(
                        getString(R.string.settings_git_config_branch_label),
                        if (branch.isEmpty()) "main" else branch,
                    ),
                ),
                getString(R.string.settings_git_config_save),
                null,
                ::dismissDialog,
                Consumer { values ->
                    dismissDialog()
                    saveGitConfig(values[0].trim(), values[1].trim(), values[2].trim())
                },
            )
    }

    /**
     * 点击 MySQL / PostgreSQL 行的「配置」：弹窗设置默认用户名与密码（凭据落到 Ubuntu 侧数据库）。
     *
     * @param toolId `mysql` 或 `postgres`
     */
    private fun showDbUserDialog(toolId: String) {
        ui.dialog =
            DialogState.Form(
                getString(R.string.settings_db_config_title, dbLabel(toolId)),
                getString(R.string.settings_db_config_message),
                listOf(
                    DialogState.Field(getString(R.string.settings_db_config_user_label), ""),
                    DialogState.Field(getString(R.string.settings_db_config_password_label), "", true),
                ),
                getString(R.string.settings_db_config_save),
                null,
                ::dismissDialog,
                Consumer { values ->
                    dismissDialog()
                    val user = values[0].trim()
                    val password = values[1]
                    if (user.isEmpty() || password.isEmpty()) {
                        snacker.show(getString(R.string.settings_db_config_required))
                    } else {
                        saveDbUser(toolId, user, password)
                    }
                },
            )
    }

    /** 后台执行建用户/改密脚本，结果 Snackbar 提示（脚本经 proot 以 root 运行，无需已知口令）。 */
    private fun saveDbUser(
        toolId: String,
        user: String,
        password: String,
    ) {
        val script = Toolbox.dbUserScript(toolId, user, password)
        val label = dbLabel(toolId)
        Async.run(
            this,
            "db-user-" + toolId,
            { UbuntuProcess.runScript(this, script, UbuntuProcess.timeoutMs(30)) },
            { _ -> snacker.show(getString(R.string.settings_db_config_saved, label), true) },
            { error: Exception -> snacker.show(getString(R.string.settings_db_config_failed, label, error.message), true) },
        )
    }

    private fun saveGitConfig(
        name: String,
        email: String,
        branch: String,
    ) {
        val script = GitOps.configWriteScript(name, email, branch)
        if (script.isEmpty()) return
        Async.run(
            this,
            "git-config-write",
            { UbuntuProcess.runScript(this, script, UbuntuProcess.timeoutMs(15)) },
            { _ -> snacker.show(getString(R.string.settings_git_config_saved)) },
            { error: Exception -> snacker.show(getString(R.string.settings_git_config_failed, error.message), true) },
        )
    }

    private fun confirmRemove(tool: Toolbox.Tool) {
        val purge = tool.dataPurgeCommand()
        val title = getString(R.string.settings_uninstall_title, tool.title())
        if (purge == null) {
            // 无用户数据的工具，直接确认卸载
            val message =
                if (tool.kind() == Toolbox.Kind.APT) {
                    getString(R.string.settings_uninstall_apt_message, tool.packages().joinToString(" "))
                } else {
                    getString(R.string.settings_uninstall_local_message)
                }
            ui.dialog =
                DialogState.Confirm(
                    title,
                    message,
                    getString(R.string.settings_uninstall),
                    true,
                    getString(R.string.dialog_cancel),
                    ::dismissDialog,
                ) {
                    dismissDialog()
                    uninstall(tool, title, tool.removeCommand())
                }
            return
        }
        // 有用户数据（编译/项目缓存等）的开发环境：先问是否一并清理
        ui.dialog =
            DialogState.Menu(
                title,
                listOf(
                    DialogState.MenuItem("keep", getString(R.string.settings_keep_data)),
                    DialogState.MenuItem("discard", getString(R.string.settings_discard_data)),
                ),
                ::dismissDialog,
                Consumer { key ->
                    dismissDialog()
                    if (key == "keep") {
                        uninstall(tool, title, tool.removeCommand())
                    } else {
                        uninstall(
                            tool,
                            getString(R.string.settings_uninstall_with_data, tool.title()),
                            tool.removeCommand() + " && " + purge,
                        )
                    }
                },
                getString(R.string.settings_uninstall_data_message),
            )
    }

    /** 卸载 Gen Image 时同步清除应用内配置，避免密钥与失效配置残留。 */
    private fun uninstall(
        tool: Toolbox.Tool,
        title: String,
        command: String,
    ) {
        if (tool.id() == "gen-image") {
            prefs().edit {
                remove(KEY_GEN_IMAGE_BASE)
                remove(KEY_GEN_IMAGE_API_KEY)
                remove(KEY_GEN_IMAGE_MODELS)
            }
        }
        runInTerminal(title, command)
    }

    /** 交给 TerminalActivity 在新会话中执行，便于看到实时输出。 */
    fun runInTerminal(
        name: String,
        command: String,
    ) {
        dismissDialog()
        setResult(RESULT_OK, Intent().putExtra(EXTRA_NAME, name).putExtra(EXTRA_COMMAND, command))
        finish()
    }

    // ---------------------------------------------------------------- SSH

    override fun onSshToggle() {
        sshSection!!.toggle()
    }

    override fun onSshCopy() {
        sshSection!!.copyCommand()
    }

    override fun onSshAddKey() {
        sshSection!!.addPublicKey()
    }

    override fun onSshSetPassword() {
        sshSection!!.setRootPassword()
    }

    override fun onSshLog() {
        sshSection!!.showLog()
    }

    // ---------------------------------------------------------------- 权限与数据

    override fun onNotification() {
        requestNotificationPermission()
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
        ui.dialog =
            DialogState.Confirm(
                getString(R.string.settings_backup_title),
                getString(R.string.settings_backup_confirm_message),
                getString(R.string.settings_backup_confirm_label),
                false,
                getString(R.string.dialog_cancel),
                ::dismissDialog,
            ) {
                dismissDialog()
                runInTerminal(getString(R.string.settings_backup_action), "ubox-backup")
            }
    }

    override fun onRestore() {
        pickBackup()
    }

    override fun onReset() {
        confirmReset()
    }

    /** 系统文件选择器挑备份文件；选中后复制到 guest 可见的应用外部目录再恢复。 */
    private fun pickBackup() {
        val intent =
            Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
        // 默认打开备份输出目录；目录不存在时由文件选择器自行处理
        intent.putExtra(
            DocumentsContract.EXTRA_INITIAL_URI,
            DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download/backups"),
        )
        backupLauncher.launch(intent)
    }

    private fun confirmRestore(
        uri: Uri,
        name: String,
    ) {
        ui.dialog =
            DialogState.Confirm(
                getString(R.string.settings_restore_title),
                getString(R.string.settings_restore_message, name),
                getString(R.string.settings_restore_confirm),
                false,
                getString(R.string.dialog_cancel),
                ::dismissDialog,
            ) {
                dismissDialog()
                copyAndRestore(uri, name)
            }
    }

    private fun copyAndRestore(
        uri: Uri,
        name: String,
    ) {
        val external = getExternalFilesDir(null)
        if (external == null) {
            snacker.show(getString(R.string.settings_restore_no_storage), true)
            return
        }
        val dir = File(external, "restore")
        if (!dir.isDirectory && !dir.mkdirs()) {
            snacker.show(getString(R.string.settings_restore_mktmp_failed, dir), true)
            return
        }
        val archive = File(dir, name)
        val partial = File(dir, name + ".part")
        ui.dialog =
            DialogState.Output(
                getString(R.string.settings_restore_preparing),
                getString(R.string.settings_restore_copying) + "\n\n" + getString(R.string.settings_restore_copy_hint),
                false,
                true,
                Runnable {},
            )
        Async.run(
            this,
            "restore-copy",
            {
                val sidecar = File(archive.path + ".sha256")
                sidecar.delete() // 避免上一次选择留下的旧校验文件误伤本次归档
                val input = contentResolver.openInputStream(uri)
                val out = FileOutputStream(partial)
                try {
                    if (input == null) throw IOException(getString(R.string.settings_restore_read_failed))
                    Io.transferTo(input, out)
                } finally {
                    input?.close()
                    out.close()
                }
                archive.delete()
                if (!partial.renameTo(archive)) throw IOException(getString(R.string.settings_restore_write_failed, archive))
                copyChecksum(uri, archive)
                null
            },
            { _ ->
                dismissDialog()
                stopSshThenRestore(archive)
            },
            { error: Exception ->
                dismissDialog()
                partial.delete()
                snacker.show(getString(R.string.settings_restore_copy_failed, error.message), true)
            },
        )
    }

    /** 从标准备份目录选择时顺带复制同名 .sha256；拿不到就跳过，由脚本退化为 gzip 校验。 */
    private fun copyChecksum(
        uri: Uri,
        archive: File,
    ) {
        try {
            if (uri.authority != "com.android.externalstorage.documents") return
            val docId = DocumentsContract.getDocumentId(uri)
            val split = docId.indexOf(':')
            if (split <= 0) return
            val volume = docId.substring(0, split)
            val root = if (volume == "primary") Environment.getExternalStorageDirectory() else File("/storage", volume)
            val source = File(root, docId.substring(split + 1) + ".sha256")
            if (!source.isFile) return
            val input = FileInputStream(source)
            val out = FileOutputStream(File(archive.path + ".sha256"))
            try {
                Io.transferTo(input, out)
            } finally {
                input.close()
                out.close()
            }
        } catch (ignored: Exception) {
            // 无存储权限或文件提供方不支持定位旁文件
        }
    }

    private fun stopSshThenRestore(archive: File) {
        val command = "ubox-restore " + Shell.quote(archive.absolutePath)
        val action = getString(R.string.settings_restore_action)
        val svc = service
        if (svc == null || !svc.isSshRunning()) {
            runInTerminal(action, command)
            return
        }
        Async.run(
            this,
            "restore-stop-ssh",
            {
                svc.stopSsh()
                null
            },
            { _ -> runInTerminal(action, command) },
            { _ -> runInTerminal(action, command) },
        )
    }

    private fun displayName(uri: Uri): String? {
        val cursor = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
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

    /** 返回设置页时刷新授权与电池优化状态（从系统页返回后同步开关真实状态）。 */
    private fun updatePermissionUi() {
        // 内联 SDK_INT 判断而非走 AndroidCompat，便于 lint 流分析识别 API 30 守卫
        ui.storage = Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()
        ui.battery = ignoringBatteryOptimizations()
        // 通知权限：API 33+ 需动态检查，低版本默认已授权
        ui.notification = isNotificationPermissionGranted()
        // 纯软件控制：开关真实状态就是 prefs 标志值，直接回读同步
        ui.ubuntu = SafAccess.granted(this)
    }

    /** 切换「授权访问 Ubuntu」：写 prefs 标志，provider 即时生效，回读同步开关。 */
    private fun toggleUbuntuAccess() {
        val granted = !SafAccess.granted(this)
        SafAccess.setGranted(this, granted)
        ui.ubuntu = granted
    }

    private fun ignoringBatteryOptimizations(): Boolean {
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager?
        return power != null && power.isIgnoringBatteryOptimizations(packageName)
    }

    /** 授权/撤销「所有文件访问」：系统无编程撤销接口，统一跳系统页由用户开/关，返回后 onResume 同步。 */
    private fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT < 30) {
            snacker.show(getString(R.string.settings_storage_not_needed))
            // 系统无此权限概念，开关复位为关
            ui.storage = false
            return
        }
        // 该系统页带本应用的开关，用户可在此开启或撤销；真实状态由 onResume 回读
        startActivity(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                .setData("package:$packageName".toUri()),
        )
    }

    /**
     * 忽略/恢复电池优化：统一跳本应用专属授权弹窗，用户可在此开启或撤销。
     * 终端类应用的会话必须绕过系统电池优化，否则后台长连接会被杀，属有意设计。
     */
    @SuppressLint("BatteryLife")
    private fun requestIgnoreBatteryOptimizations() {
        startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                .setData("package:$packageName".toUri()),
        )
    }

    /**
     * 请求「通知栏通知」权限：API 33+ 需动态申请，低版本直接授权。
     */
    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // API 33+ (Android 13): 需动态申请 POST_NOTIFICATIONS 权限
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(
                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                    0xFF01, // 随机请求码
                )
                return
            }
        }
        // 低版本默认已授权，直接同步状态
        ui.notification = isNotificationPermissionGranted()
    }

    /**
     * 检查通知权限是否已授予。
     */
    private fun isNotificationPermissionGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true // 低版本默认已授权
        }
    }

    private fun confirmReset() {
        ui.dialog =
            DialogState.Confirm(
                getString(R.string.settings_row_reset),
                getString(R.string.settings_reset_message),
                getString(R.string.settings_reset_positive),
                true,
                getString(R.string.dialog_cancel),
                ::dismissDialog,
            ) {
                dismissDialog()
                confirmResetAgain()
            }
    }

    /** 重置不可恢复，再确认一次。 */
    private fun confirmResetAgain() {
        ui.dialog =
            DialogState.Confirm(
                getString(R.string.settings_reset_risk_title),
                getString(R.string.settings_reset_risk_message),
                getString(R.string.settings_reset_confirm),
                true,
                getString(R.string.dialog_cancel),
                ::dismissDialog,
            ) {
                dismissDialog()
                setResult(RESULT_OK, Intent().putExtra(EXTRA_RESET, true))
                finish()
            }
    }

    /** 锁屏后 Doze 会挂起网络，提示把应用加入电池优化白名单，否则仅靠唤醒锁仍可能断连。 */
    fun maybeWarnBatteryOptimization(): Boolean {
        if (isFinishing() || ignoringBatteryOptimizations()) return false
        ui.dialog =
            DialogState.Confirm(
                getString(R.string.settings_battery_warn_title),
                getString(R.string.settings_battery_warn_message),
                getString(R.string.settings_battery_warn_go),
                false,
                getString(R.string.settings_battery_warn_later),
                ::dismissDialog,
            ) {
                dismissDialog()
                requestIgnoreBatteryOptimizations()
            }
        return true
    }

    // ---------------------------------------------------------------- 关于

    override fun onSourceRepo() {
        showPlatformPicker(R.string.settings_pick_source_repo, R.string.settings_open, GITEE_URL, GITHUB_URL)
    }

    override fun onFeedback() {
        showPlatformPicker(
            R.string.settings_pick_feedback_platform,
            R.string.settings_open,
            FEEDBACK_URL_GITEE,
            FEEDBACK_URL_GITHUB,
        )
    }

    override fun onCheckUpdate() {
        showPlatformPicker(
            R.string.settings_pick_update_source,
            R.string.settings_check_update,
            META_URL_GITEE,
            META_URL_GITHUB,
        )
    }

    override fun onContact() {
        openUrl("mailto:" + AUTHOR_EMAIL)
    }

    /** 版本名称 + 内部版本号，来自 Gradle 打包时注入的 BuildConfig 常量。 */
    private fun appVersion(): String = getString(R.string.settings_version_with_code, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)

    /** 平台二选一弹窗：更新检查选中后拉元数据，其余直接打开对应地址。 */
    private fun showPlatformPicker(
        titleRes: Int,
        confirmRes: Int,
        gitee: String,
        github: String,
    ) {
        val labels = platformLabels()
        ui.dialog =
            DialogState.Choose(
                getString(titleRes),
                labels.toList(),
                0,
                getString(confirmRes),
                ::dismissDialog,
            ) { which ->
                dismissDialog()
                if (titleRes == R.string.settings_pick_update_source) {
                    checkUpdate(
                        if (which == 1) META_URL_GITHUB else META_URL_GITEE,
                        if (which == 1) UpdateSource.GITHUB else UpdateSource.GITEE,
                    )
                } else {
                    openUrl(if (which == 1) github else gitee)
                }
            }
    }

    /** 「GitEE（推荐）/ GitHub」二选一弹窗共用的候选标签。 */
    private fun platformLabels(): Array<String> = arrayOf(getString(R.string.platform_gitee), getString(R.string.platform_github))

    /** 后台拉取版本元数据并解析，有新版本时弹窗提示。 */
    private fun checkUpdate(
        metaUrl: String,
        source: UpdateSource,
    ) {
        ui.status = getString(R.string.settings_checking_update)
        Async.run(
            this,
            "check-update",
            { fetchText(metaUrl) },
            { json -> onUpdateChecked(json, source) },
            { error: Exception ->
                ui.status = ""
                snacker.show(getString(R.string.settings_check_update_failed, error.message), true)
            },
        )
    }

    /** 更新元数据回主线程处理：无新版本提示已是最新，有则弹窗。 */
    private fun onUpdateChecked(
        json: String,
        source: UpdateSource,
    ) {
        ui.status = ""
        try {
            val meta = parseUpdateMeta(json)
            if (!meta.isNewer(BuildConfig.VERSION_CODE)) {
                snacker.show(getString(R.string.settings_already_latest, BuildConfig.VERSION_NAME))
                return
            }
            showUpdateDialog(meta, source)
        } catch (error: Exception) {
            snacker.show(getString(R.string.settings_parse_update_failed, error.message), true)
        }
    }

    /** 弹窗展示新版本与更新说明，确认后跳转所选平台的发布页。 */
    private fun showUpdateDialog(
        meta: UpdateMeta,
        source: UpdateSource,
    ) {
        val url = if (source == UpdateSource.GITHUB) meta.releaseUrlGithub() else meta.releaseUrlGitee()
        val notes = if (meta.releaseNotes().isEmpty()) getString(R.string.settings_no_release_notes) else meta.releaseNotes()
        ui.dialog =
            DialogState.Confirm(
                getString(R.string.settings_new_version_title, meta.versionName()),
                notes + "\n\n" + getString(R.string.settings_current_version, BuildConfig.VERSION_NAME) +
                    "\n" + getString(R.string.settings_latest_version, meta.versionName()),
                getString(R.string.settings_update_now),
                false,
                getString(R.string.settings_update_later),
                ::dismissDialog,
            ) {
                dismissDialog()
                openUrl(url)
            }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW).setData(url.toUri()))
        } catch (error: Exception) {
            snacker.show(getString(R.string.settings_open_link_failed, url), true)
        }
    }

    private fun dismissDialog() {
        ui.dialog = null
    }
}
