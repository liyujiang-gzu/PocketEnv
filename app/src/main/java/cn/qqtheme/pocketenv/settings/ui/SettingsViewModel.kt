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
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.BuildConfig
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.settings.repository.SettingsRepository
import cn.qqtheme.pocketenv.shared.model.GenImageConfig
import cn.qqtheme.pocketenv.shared.model.GitOps
import cn.qqtheme.pocketenv.shared.model.MirrorOption
import cn.qqtheme.pocketenv.shared.model.Mirrors
import cn.qqtheme.pocketenv.shared.model.SkillPacks
import cn.qqtheme.pocketenv.shared.model.ToolSource
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.UpdateMeta
import cn.qqtheme.pocketenv.shared.model.dataPurgeCommand
import cn.qqtheme.pocketenv.shared.model.installCommand
import cn.qqtheme.pocketenv.shared.model.removeCommand
import cn.qqtheme.pocketenv.shared.snackbar.Snack
import cn.qqtheme.pocketenv.shared.snackbar.SnackStream
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.describe
import cn.qqtheme.pocketenv.shared.ui.label
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.HashMap
import java.util.HashSet
import java.util.LinkedHashSet

/**
 * 设置页 ViewModel：承载设置页业务逻辑，Activity 只做 Compose 装配与生命周期。
 *
 * <p>MAD 重构（阶段二）：从 SettingsActivity 拆出的状态宿主。持有 [SettingsUiState]，
 * 通过 viewModelScope 协程 + [SettingsRepository] 执行 guest 脚本/网络等耗时操作。
 * 后续将逐步把镜像切换、工具安装、SSH、备份恢复、更新检查等逻辑迁入。
 */
class SettingsViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val repository = SettingsRepository(application)
    private val context = application
    private val prefs = Prefs(application)

    /** 设置页可观察状态。 */
    val ui = SettingsUiState()

    /** 当前生效的各源原始值，供源选择弹窗标注 ✓。 */
    var currentMirror: String = ""
    var currentNpm: String = ""
    var currentPypi: String = ""
    var currentGo: String = ""

    /**
     * Snackbar 事件流：各业务方法成功/失败时发射 [Snack]，宿主 Compose 收集展示。
     * 取代原 onMirrorMessage/onShowMessage 回调（Activity 不再注入）。
     */
    @JvmField
    val snackStream = SnackStream()

    /** 瞬时反馈流（宿主 Compose 收集展示）。 */
    val snacks get() = snackStream.snacks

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
        ui.status = context.getString(R.string.settings_mcp_configuring)
        viewModelScope.launch {
            try {
                val output = withContext(Dispatchers.IO) { repository.runConnectorScript(script) }
                ui.status = ""
                // 脚本未发现任何智能体时输出标记，避免把“无需配置”提示成“配置成功”
                val noAgents = output != null && output.contains("mcp_no_agents=1")
                snackStream.emit(
                    Snack(context.getString(if (noAgents) R.string.settings_mcp_no_agents else configuredRes), true),
                )
                if (refresh) refreshStatus()
            } catch (error: Exception) {
                ui.status = ""
                val detail = error.message ?: error.toString()
                snackStream.emit(Snack(context.getString(failedRes, detail), true))
            }
        }
    }

    /** 保存数据库用户/密码：后台执行脚本并反馈。 */
    fun saveDbUser(
        toolId: String,
        user: String,
        password: String,
        label: String,
    ) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { repository.saveDbUser(toolId, user, password) }
                snackStream.emit(Snack(context.getString(R.string.settings_db_config_saved, label), true))
            } catch (error: Exception) {
                snackStream.emit(
                    Snack(context.getString(R.string.settings_db_config_failed, label, error.message), true),
                )
            }
        }
    }

    /** 写 git 全局配置：后台执行脚本并反馈；三项全空时无需写。 */
    fun saveGitConfig(
        name: String,
        email: String,
        branch: String,
    ) {
        if (name.isBlank() && email.isBlank() && branch.isBlank()) return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { repository.gitConfigWrite(name, email, branch) }
                snackStream.emit(Snack(context.getString(R.string.settings_git_config_saved)))
            } catch (error: Exception) {
                snackStream.emit(
                    Snack(context.getString(R.string.settings_git_config_failed, error.message), true),
                )
            }
        }
    }

    /**
     * 拉取 Gen Image 模型列表（后台）。
     * 成功回传模型列表（可能为空），失败回传错误信息，由 UI 决定重弹表单或提示。
     */
    fun fetchGenImageModels(
        base: String,
        apiKey: String,
        onResult: (models: List<String>?, error: String?) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val models = withContext(Dispatchers.IO) { repository.fetchGenImageModels(base, apiKey) }
                onResult(models, null)
            } catch (error: Exception) {
                onResult(null, error.message ?: error.toString())
            }
        }
    }

    /** 拉取版本元数据（后台）；成功后回调 JSON 文本，失败提示并清空忙态。 */
    fun checkUpdate(
        metaUrl: String,
        onFetched: (String) -> Unit,
    ) {
        ui.status = context.getString(R.string.settings_checking_update)
        viewModelScope.launch {
            try {
                val json = withContext(Dispatchers.IO) { repository.fetchUpdateMetaText(metaUrl) }
                onFetched(json)
            } catch (error: Exception) {
                ui.status = ""
                snackStream.emit(Snack(context.getString(R.string.settings_check_update_failed, error.message), true))
            }
        }
    }

    /** 读取 git 全局配置；失败回退空输出，由 UI 展示空表单。 */
    fun readGitConfig(onRead: (String) -> Unit) {
        viewModelScope.launch {
            val output =
                try {
                    withContext(Dispatchers.IO) { repository.gitConfigRead() }
                } catch (error: Exception) {
                    ""
                }
            onRead(output)
        }
    }

    /** 追加 authorized_keys（已过滤有效行）；成功/失败回调。 */
    fun appendAuthorizedKeys(
        text: String,
        onDone: () -> Unit,
        onError: (detail: String) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { repository.appendAuthorizedKeys(text) }
                onDone()
            } catch (error: Exception) {
                onError(error.message ?: error.toString())
            }
        }
    }

    /** 设置 root 密码；成功回传脚本输出，失败回传错误信息。 */
    fun setRootPassword(
        password: String,
        onDone: (output: String) -> Unit,
        onError: (detail: String) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val output = withContext(Dispatchers.IO) { repository.setRootPassword(password) }
                onDone(output)
            } catch (error: Exception) {
                onError(error.message ?: error.toString())
            }
        }
    }

    /** 停止 SSH；回调是否已释放端口。 */
    fun stopSsh(
        service: SshApi,
        onDone: (freed: Boolean) -> Unit,
        onError: (detail: String) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val freed = withContext(Dispatchers.IO) { service.stopSsh() }
                onDone(freed)
            } catch (error: Exception) {
                onError(error.message ?: error.toString())
            }
        }
    }

    /** 启动 SSH；启动请求完成后回调（sshd 真正就绪由调用方延时确认）。 */
    fun startSsh(
        service: SshApi,
        onDone: () -> Unit,
        onError: (detail: String) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { service.startSsh() }
                onDone()
            } catch (error: Exception) {
                onError(error.message ?: error.toString())
            }
        }
    }

    /** 切换软件源：后台执行切换脚本，完成后刷新状态。 */
    fun switchMirror(option: MirrorOption) {
        ui.status = context.getString(R.string.settings_switching)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { repository.switchMirror(option) }
                snackStream.emit(
                    Snack(context.getString(R.string.settings_mirror_switched, option.label(context)), true),
                )
            } catch (error: Exception) {
                Log.e("Settings", "mirror switch failed", error)
                snackStream.emit(
                    Snack(context.getString(R.string.settings_mirror_switch_failed, error.message), true),
                )
            }
            refreshStatus()
        }
    }

    /** 备份恢复：复制归档到 guest 可见目录并复制同名校验文件；委托 [SettingsRepository]，调用方在 IO 调度器内调用。 */
    fun copyRestoreArchive(
        uri: Uri,
        name: String,
    ): java.io.File = repository.copyRestoreArchive(uri, name)

    /** 镜像源选择菜单：组装 Menu 写 ui.dialog；当前项带 ✓，选中切换走 [switchMirror]。 */
    fun showMirrorMenu(
        titleRes: Int,
        options: Array<MirrorOption>,
        current: String,
    ) {
        val items = ArrayList<DialogState.MenuItem>()
        for (option in options) {
            val mark = if (option.isCurrent(current)) "  ✓" else ""
            items.add(DialogState.MenuItem(option.id, option.label(context) + mark + "\n" + option.detail))
        }
        showDialog(
            DialogState.Menu(
                context.getString(titleRes),
                items,
                "",
                null,
            ),
        ) { event ->
            if (event is DialogEvent.MenuSelected) {
                clearDialog()
                options.firstOrNull { it.id == event.key }?.let { switchMirror(it) }
            }
        }
    }

    /**
     * 直装工具下载源选择：内置镜像 + 自定义地址。
     * 选中后把源地址回传给宿主拼进安装命令；自定义地址先校验形式，内容由 guest 校验。
     */
    fun showToolSourcePicker(
        tool: Toolbox.Tool,
        onPick: (String) -> Unit,
    ) {
        val sources = tool.sources()
        if (sources.isEmpty()) {
            onPick("")
            return
        }
        val items = ArrayList<DialogState.MenuItem>()
        for (source in sources) {
            items.add(DialogState.MenuItem(source.id, source.label(context) + "\n" + source.url))
        }
        items.add(
            DialogState.MenuItem(
                SOURCE_CUSTOM,
                context.getString(R.string.settings_source_custom) + "\n" +
                    context.getString(R.string.settings_source_custom_detail),
            ),
        )
        showDialog(
            DialogState.Menu(
                context.getString(R.string.settings_source_pick, tool.title()),
                items,
                "",
                null,
            ),
        ) { event ->
            if (event is DialogEvent.MenuSelected) {
                clearDialog()
                if (event.key == SOURCE_CUSTOM) {
                    showCustomSourceInput(tool, onPick)
                } else {
                    sources.firstOrNull { it.id == event.key }?.let { onPick(it.url) }
                }
            }
        }
    }

    /** 自定义下载地址表单：保留用户输入并在形式不合法时原地报错。 */
    private fun showCustomSourceInput(
        tool: Toolbox.Tool,
        onPick: (String) -> Unit,
        initial: String = "",
        error: String? = null,
    ) {
        showDialog(
            DialogState.Form(
                context.getString(R.string.settings_source_pick, tool.title()),
                context.getString(R.string.settings_source_custom_note),
                listOf(
                    DialogState.Field(
                        context.getString(R.string.settings_source_custom_label),
                        initial,
                    ),
                ),
                context.getString(R.string.dialog_ok),
                error,
                emptyList(),
            ),
        ) { event ->
            if (event is DialogEvent.FormConfirmed) {
                clearDialog()
                val url =
                    event.values
                        .firstOrNull()
                        .orEmpty()
                        .trim()
                if (!ToolSource.isHttpUrl(url)) {
                    showCustomSourceInput(
                        tool,
                        onPick,
                        url,
                        context.getString(R.string.settings_source_custom_invalid),
                    )
                } else {
                    onPick(url)
                }
            }
        }
    }

    /** Git 配置：读取现有用户名/邮箱/分支后弹窗修改（经 [readGitConfig] 异步回调组装）。 */
    fun showGitConfigDialog() {
        readGitConfig { output -> showGitConfigInput(output) }
    }

    /**
     * Git 配置三输入框表单（用户名/邮箱/默认分支），预填现有值，保存写回全局配置。
     * internal 供单测直接验证同步组装（showGitConfigDialog 只做异步 readGitConfig 转发）。
     */
    internal fun showGitConfigInput(output: String) {
        val name = GitOps.configValue(output, "name")
        val email = GitOps.configValue(output, "email")
        val branch = GitOps.configValue(output, "branch")
        showDialog(
            DialogState.Form(
                context.getString(R.string.settings_git_config_title),
                context.getString(R.string.settings_git_config_message),
                listOf(
                    DialogState.Field(context.getString(R.string.settings_git_config_name_label), name),
                    DialogState.Field(context.getString(R.string.settings_git_config_email_label), email),
                    DialogState.Field(
                        context.getString(R.string.settings_git_config_branch_label),
                        if (branch.isEmpty()) "main" else branch,
                    ),
                ),
                context.getString(R.string.settings_git_config_save),
            ),
        ) { event ->
            if (event is DialogEvent.FormConfirmed) {
                clearDialog()
                saveGitConfig(event.values[0].trim(), event.values[1].trim(), event.values[2].trim())
            }
        }
    }

    /** 数据库账号配置表单（用户名/密码），保存走 [saveDbUser]；空输入提示（复刻原行为：先关弹窗）。 */
    fun showDbUserDialog(toolId: String) {
        showDialog(
            DialogState.Form(
                context.getString(R.string.settings_db_config_title, dbLabel(toolId)),
                context.getString(R.string.settings_db_config_message),
                listOf(
                    DialogState.Field(context.getString(R.string.settings_db_config_user_label), ""),
                    DialogState.Field(context.getString(R.string.settings_db_config_password_label), "", true),
                ),
                context.getString(R.string.settings_db_config_save),
            ),
        ) { event ->
            if (event is DialogEvent.FormConfirmed) {
                clearDialog()
                val user = event.values[0].trim()
                val password = event.values[1]
                if (user.isEmpty() || password.isEmpty()) {
                    snackStream.emit(Snack(context.getString(R.string.settings_db_config_required)))
                } else {
                    saveDbUser(toolId, user, password, dbLabel(toolId))
                }
            }
        }
    }

    /** 数据库名称标签：MySQL / PostgreSQL。 */
    private fun dbLabel(toolId: String): String = if (toolId == "mysql") "MySQL" else "PostgreSQL"

    /**
     * 平台二选一弹窗（反馈/源码/更新源）：非更新源走 [onOpenUrl]，更新源走 [checkUpdate] 链。
     * [onOpenUrl] 是 Activity 特意的 startActivity 注入（VM 无 Context 启动能力）。
     */
    fun showPlatformPicker(
        titleRes: Int,
        confirmRes: Int,
        gitee: String,
        github: String,
        onOpenUrl: (String) -> Unit,
    ) {
        showDialog(
            DialogState.Choose(
                context.getString(titleRes),
                platformLabels().toList(),
                0,
                context.getString(confirmRes),
            ),
        ) { event ->
            if (event is DialogEvent.Picked) {
                clearDialog()
                val which = event.index
                if (titleRes == R.string.settings_pick_update_source) {
                    checkUpdate(if (which == 1) github else gitee) { json ->
                        handleUpdateChecked(
                            json,
                            if (which == 1) UpdateSource.GITHUB else UpdateSource.GITEE,
                            onOpenUrl,
                        )
                    }
                } else {
                    onOpenUrl(if (which == 1) github else gitee)
                }
            }
        }
    }

    /** 「GitEE（推荐）/ GitHub」二选一弹窗共用的候选标签。 */
    private fun platformLabels(): Array<String> = arrayOf(context.getString(R.string.platform_gitee), context.getString(R.string.platform_github))

    /** 更新元数据回主线程处理：无新版本提示已是最新，有则弹窗。 */
    private fun handleUpdateChecked(
        json: String,
        source: UpdateSource,
        onOpenUrl: (String) -> Unit,
    ) {
        ui.status = ""
        try {
            val meta = parseUpdateMeta(json)
            if (!meta.isNewer(BuildConfig.VERSION_CODE)) {
                snackStream.emit(Snack(context.getString(R.string.settings_already_latest, BuildConfig.VERSION_NAME)))
                return
            }
            showUpdateDialog(meta, source, onOpenUrl)
        } catch (error: Exception) {
            snackStream.emit(Snack(context.getString(R.string.settings_parse_update_failed, error.message), true))
        }
    }

    /** 弹窗展示新版本与更新说明，确认后经 [onOpenUrl] 跳转所选平台的发布页。 */
    private fun showUpdateDialog(
        meta: UpdateMeta,
        source: UpdateSource,
        onOpenUrl: (String) -> Unit,
    ) {
        val url = if (source == UpdateSource.GITHUB) meta.releaseUrlGithub() else meta.releaseUrlGitee()
        val notes = if (meta.releaseNotes().isEmpty()) context.getString(R.string.settings_no_release_notes) else meta.releaseNotes()
        showDialog(
            DialogState.Confirm(
                context.getString(R.string.settings_new_version_title, meta.versionName()),
                notes + "\n\n" + context.getString(R.string.settings_current_version, BuildConfig.VERSION_NAME) +
                    "\n" + context.getString(R.string.settings_latest_version, meta.versionName()),
                context.getString(R.string.settings_update_now),
                false,
                context.getString(R.string.settings_update_later),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                onOpenUrl(url)
            }
        }
    }

    /** MCP 连接器配置入口：先让用户勾选智能体，再按勾选结果注册/移除。 */
    fun configureMcp(tool: Toolbox.Tool?) {
        if (tool == null) return
        viewModelScope.launch {
            showMcpAgentPicker(tool) { ids ->
                val script = Toolbox.connectorConfigScript(tool.id(), HashSet(ids))
                if (script == null) return@showMcpAgentPicker
                runConnectorScript(
                    "configure-" + tool.id(),
                    script,
                    if (ids.isEmpty()) R.string.settings_mcp_removed else R.string.settings_mcp_configured,
                    R.string.settings_mcp_config_failed,
                    false,
                )
            }
        }
    }

    /**
     * 弹出智能体多选框：只列已安装的智能体，默认全选，并记住上次勾选。
     * 没有已安装智能体时直接提示，不执行脚本。
     */
    internal suspend fun showMcpAgentPicker(
        tool: Toolbox.Tool,
        onConfirm: (List<String>) -> Unit,
    ) {
        val agents = ArrayList<Toolbox.Tool>()
        for (agent in Toolbox.aiAgents()) if (isInstalled(agent.id())) agents.add(agent)
        if (agents.isEmpty()) {
            snackStream.emit(Snack(context.getString(R.string.settings_mcp_no_agents), true))
            return
        }
        val saved = prefs.stringSet(prefs.mcpAgents(tool.id()))
        val choices = ArrayList<DialogState.Choice>()
        val selected = LinkedHashSet<Int>()
        for (i in agents.indices) {
            val agent = agents[i]
            choices.add(DialogState.Choice(agent.id(), agent.title()))
            // 从未保存过时默认全选；保存过空集合表示用户主动全部取消
            if (saved == null || saved.contains(agent.id())) selected.add(i)
        }
        showDialog(
            DialogState.MultiSelect(
                context.getString(R.string.settings_mcp_agents_title, tool.title()),
                context.getString(R.string.settings_mcp_agents_message),
                choices,
                selected,
                context.getString(R.string.settings_mcp_agents_confirm),
            ),
        ) { event ->
            if (event is DialogEvent.MultiSelectConfirmed) {
                clearDialog()
                onConfirm(event.selectedIds)
            }
        }
    }

    /** 保存连接器勾选的智能体，供下次配置沿用。 */
    internal suspend fun saveMcpAgents(
        toolId: String,
        ids: List<String>,
    ) {
        prefs.putStringSet(prefs.mcpAgents(toolId), HashSet(ids))
    }

    /**
     * Gen Image 配置入口：先确认运行依赖 Node.js 已安装，再打开配置菜单。
     * 未安装时弹窗引导，用户确认后交由宿主终端执行 Node.js 安装命令。
     */
    fun configureGenImage(onRunInTerminal: (String, String) -> Unit) {
        if (isInstalled("node")) {
            showGenImageConfig()
            return
        }
        val node = Toolbox.find("node") ?: return
        showDialog(
            DialogState.Confirm(
                context.getString(R.string.settings_gen_image_node_required_title),
                context.getString(R.string.settings_gen_image_node_required_message),
                context.getString(R.string.settings_gen_image_node_install),
                false,
                context.getString(R.string.dialog_cancel),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                onRunInTerminal(context.getString(R.string.settings_install_action, node.title()), node.installCommand())
            }
        }
    }

    /** Gen Image 配置入口：菜单分「生图模型配置」与「智能体配置」两步。 */
    fun showGenImageConfig() {
        showDialog(
            DialogState.Menu(
                context.getString(R.string.settings_gen_image_config_title),
                listOf(
                    DialogState.MenuItem("model", context.getString(R.string.settings_gen_image_menu_model)),
                    DialogState.MenuItem("agents", context.getString(R.string.settings_gen_image_menu_agents)),
                ),
                "",
                null,
            ),
        ) { event ->
            if (event is DialogEvent.MenuSelected) {
                clearDialog()
                when (event.key) {
                    "model" -> showGenImageModelConfig()
                    "agents" -> showGenImageAgentConfig()
                }
            }
        }
    }

    /** 生图模型配置：读取已保存配置后弹表单（无保存则为空）。 */
    internal fun showGenImageModelConfig() {
        viewModelScope.launch {
            val config = prefs.genImageConfig()
            showGenImageConfigForm(config.baseUrl(), config.apiKey(), config.models(), null, emptyList())
        }
    }

    /** 智能体配置：模型配置未完成时先提示并跳到模型配置，避免注册一个不可用的连接器。 */
    private fun showGenImageAgentConfig() {
        viewModelScope.launch {
            val config = prefs.genImageConfig()
            if (!config.isComplete()) {
                snackStream.emit(Snack(context.getString(R.string.settings_gen_image_model_required), true))
                showGenImageConfigForm(config.baseUrl(), config.apiKey(), config.models(), null, emptyList())
                return@launch
            }
            applyGenImageConfig(config)
        }
    }

    /**
     * 弹 Gen Image 配置表单。options 为已获取的模型列表，非空时模型框可下拉选择；
     * error 用于校验或拉取失败后原地回显。
     */
    internal fun showGenImageConfigForm(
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
                    context.getString(R.string.settings_gen_image_fetch_models),
                ),
            )
        showDialog(
            DialogState.Form(
                context.getString(R.string.settings_gen_image_config_title),
                context.getString(R.string.settings_gen_image_config_message),
                listOf(
                    DialogState.Field(context.getString(R.string.settings_gen_image_base_url_label), base),
                    DialogState.Field(context.getString(R.string.settings_gen_image_api_key_label), apiKey, true),
                    DialogState.Field(
                        context.getString(R.string.settings_gen_image_models_label),
                        models,
                        false,
                        false,
                        options,
                    ),
                ),
                context.getString(R.string.settings_gen_image_save),
                error,
                actions,
            ),
        ) { event ->
            when (event) {
                is DialogEvent.FormActionPressed ->
                    fetchGenImageModelsForForm(event.values, options)

                is DialogEvent.FormConfirmed ->
                    onGenImageConfigSaved(event.values, options)

                else -> Unit
            }
        }
    }

    /** 校验并保存表单；缺项时带错误重弹，不落盘。 */
    private fun onGenImageConfigSaved(
        values: List<String>,
        options: List<String>,
    ) {
        val config = GenImageConfig(values[0], values[1], values[2])
        if (!config.isComplete()) {
            showGenImageConfigForm(
                values[0],
                values[1],
                values[2],
                context.getString(R.string.settings_gen_image_incomplete),
                options,
            )
            return
        }
        clearDialog()
        viewModelScope.launch {
            prefs.putGenImageConfig(config)
            // 模型配置只落盘；注册智能体走「智能体配置」，避免每次改模型都强制勾选。
            snackStream.emit(Snack(context.getString(R.string.settings_gen_image_model_saved), true))
        }
    }

    /** 从服务的 /v1/models 拉取模型列表并回填表单；缺凭据/失败/空结果带错误重弹。 */
    private fun fetchGenImageModelsForForm(
        values: List<String>,
        options: List<String>,
    ) {
        val base = values[0]
        val apiKey = values[1]
        val models = values[2]
        if (base.isBlank() || apiKey.isBlank()) {
            showGenImageConfigForm(
                base,
                apiKey,
                models,
                context.getString(R.string.settings_gen_image_missing_credentials),
                options,
            )
            return
        }
        showDialog(
            DialogState.Output(
                context.getString(R.string.settings_gen_image_fetching_models),
                context.getString(R.string.project_running),
                false,
                true,
            ),
        )
        fetchGenImageModels(base, apiKey) { fetched, error ->
            if (error != null) {
                showGenImageConfigForm(
                    base,
                    apiKey,
                    models,
                    context.getString(R.string.settings_gen_image_models_failed, error),
                    options,
                )
                return@fetchGenImageModels
            }
            if (fetched.isNullOrEmpty()) {
                showGenImageConfigForm(
                    base,
                    apiKey,
                    models,
                    context.getString(R.string.settings_gen_image_models_empty),
                    options,
                )
                return@fetchGenImageModels
            }
            val selected = if (models.isBlank()) fetched[0] else models
            showGenImageConfigForm(base, apiKey, selected, null, fetched)
            snackStream.emit(
                Snack(
                    context.resources.getQuantityString(
                        R.plurals.settings_gen_image_models_fetched,
                        fetched.size,
                        fetched.size,
                    ),
                    false,
                ),
            )
        }
    }

    /** 写启动器脚本并按勾选注册到智能体；完成后刷新状态。 */
    private suspend fun applyGenImageConfig(config: GenImageConfig) {
        val tool = Toolbox.find("gen-image") ?: return
        showMcpAgentPicker(tool) { ids ->
            runConnectorScript(
                "configure-gen-image",
                Toolbox.genImageConfigureScript(config, HashSet(ids)),
                if (ids.isEmpty()) R.string.settings_mcp_removed else R.string.settings_gen_image_configured,
                R.string.settings_gen_image_config_failed,
                true,
            )
        }
    }

    /** 技能卸载确认；确认后把卸载命令交给宿主终端执行。 */
    fun confirmSkillUninstall(
        title: String,
        command: String,
        onRunInTerminal: (String, String) -> Unit,
    ) {
        showDialog(
            DialogState.Confirm(
                context.getString(R.string.settings_uninstall_title, title),
                context.getString(R.string.settings_skill_uninstall_message),
                context.getString(R.string.settings_uninstall),
                true,
                context.getString(R.string.dialog_cancel),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                onRunInTerminal(context.getString(R.string.settings_uninstall) + " " + title, command)
            }
        }
    }

    /** 工具卸载确认：有用户数据时先选保留/清理，再执行卸载（gen-image 先清应用内配置）。 */
    fun confirmRemove(
        tool: Toolbox.Tool,
        onRunInTerminal: (String, String) -> Unit,
    ) {
        val purge = tool.dataPurgeCommand()
        val title = context.getString(R.string.settings_uninstall_title, tool.title())
        if (purge == null) {
            // 无用户数据的工具，直接确认卸载
            val message =
                if (tool.kind() == Toolbox.Kind.APT) {
                    context.getString(R.string.settings_uninstall_apt_message, tool.packages().joinToString(" "))
                } else {
                    context.getString(R.string.settings_uninstall_local_message)
                }
            showDialog(
                DialogState.Confirm(
                    title,
                    message,
                    context.getString(R.string.settings_uninstall),
                    true,
                    context.getString(R.string.dialog_cancel),
                ),
            ) { event ->
                if (event is DialogEvent.ConfirmPressed) {
                    clearDialog()
                    uninstall(tool, title, tool.removeCommand(), onRunInTerminal)
                }
            }
            return
        }
        // 有用户数据（编译/项目缓存等）的开发环境：先问是否一并清理
        showDialog(
            DialogState.Menu(
                title,
                listOf(
                    DialogState.MenuItem("keep", context.getString(R.string.settings_keep_data)),
                    DialogState.MenuItem("discard", context.getString(R.string.settings_discard_data)),
                ),
                context.getString(R.string.settings_uninstall_data_message),
                null,
            ),
        ) { event ->
            if (event is DialogEvent.MenuSelected) {
                clearDialog()
                if (event.key == "keep") {
                    uninstall(tool, title, tool.removeCommand(), onRunInTerminal)
                } else {
                    uninstall(
                        tool,
                        context.getString(R.string.settings_uninstall_with_data, tool.title()),
                        tool.removeCommand() + " && " + purge,
                        onRunInTerminal,
                    )
                }
            }
        }
    }

    /** 卸载 Gen Image 时先同步清除应用内配置，再交给终端执行（避免密钥残留）。 */
    private fun uninstall(
        tool: Toolbox.Tool,
        title: String,
        command: String,
        onRunInTerminal: (String, String) -> Unit,
    ) {
        if (tool.id() == "gen-image") {
            viewModelScope.launch {
                prefs.clearGenImageConfig()
                onRunInTerminal(title, command)
            }
        } else {
            onRunInTerminal(title, command)
        }
    }

    /** 备份确认；确认后把备份命令交给宿主终端执行。 */
    fun showBackupConfirm(onRunInTerminal: (String, String) -> Unit) {
        showDialog(
            DialogState.Confirm(
                context.getString(R.string.settings_backup_title),
                context.getString(R.string.settings_backup_confirm_message),
                context.getString(R.string.settings_backup_confirm_label),
                false,
                context.getString(R.string.dialog_cancel),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                onRunInTerminal(context.getString(R.string.settings_backup_action), "ubox-backup")
            }
        }
    }

    /** 恢复确认；确认后复制归档，成功后回调宿主停止 SSH 并进入恢复终端。 */
    fun confirmRestore(
        uri: Uri,
        name: String,
        onRestore: (File) -> Unit,
    ) {
        showDialog(
            DialogState.Confirm(
                context.getString(R.string.settings_restore_title),
                context.getString(R.string.settings_restore_message, name),
                context.getString(R.string.settings_restore_confirm),
                false,
                context.getString(R.string.dialog_cancel),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                copyAndRestore(uri, name, onRestore)
            }
        }
    }

    /** 把归档复制到 guest 可见目录：忙态 → 复制 → 成功回调 / 失败提示。 */
    internal fun copyAndRestore(
        uri: Uri,
        name: String,
        onRestore: (File) -> Unit,
    ) {
        val external = context.getExternalFilesDir(null)
        if (external == null) {
            snackStream.emit(Snack(context.getString(R.string.settings_restore_no_storage), true))
            return
        }
        showDialog(
            DialogState.Output(
                context.getString(R.string.settings_restore_preparing),
                context.getString(R.string.settings_restore_copying) + "\n\n" + context.getString(R.string.settings_restore_copy_hint),
                false,
                true,
            ),
        )
        viewModelScope.launch {
            try {
                val archive = withContext(Dispatchers.IO) { copyRestoreArchive(uri, name) }
                clearDialog()
                onRestore(archive)
            } catch (error: Exception) {
                clearDialog()
                snackStream.emit(Snack(context.getString(R.string.settings_restore_copy_failed, error.message), true))
            }
        }
    }

    /** 重置不可恢复：先普通确认，再风险确认，第二次确认后才回调宿主结束页面。 */
    fun confirmReset(onReset: () -> Unit) {
        showDialog(
            DialogState.Confirm(
                context.getString(R.string.settings_row_reset),
                context.getString(R.string.settings_reset_message),
                context.getString(R.string.settings_reset_positive),
                true,
                context.getString(R.string.dialog_cancel),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                confirmResetAgain(onReset)
            }
        }
    }

    private fun confirmResetAgain(onReset: () -> Unit) {
        showDialog(
            DialogState.Confirm(
                context.getString(R.string.settings_reset_risk_title),
                context.getString(R.string.settings_reset_risk_message),
                context.getString(R.string.settings_reset_confirm),
                true,
                context.getString(R.string.dialog_cancel),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                onReset()
            }
        }
    }

    /** 锁屏/Doze 会挂起网络：未忽略电池优化时提示，返回是否已弹窗。 */
    fun maybeShowBatteryWarning(
        shouldShow: Boolean,
        onRequestBattery: () -> Unit,
    ): Boolean {
        if (!shouldShow) return false
        showDialog(
            DialogState.Confirm(
                context.getString(R.string.settings_battery_warn_title),
                context.getString(R.string.settings_battery_warn_message),
                context.getString(R.string.settings_battery_warn_go),
                false,
                context.getString(R.string.settings_battery_warn_later),
            ),
        ) { event ->
            if (event is DialogEvent.ConfirmPressed) {
                clearDialog()
                onRequestBattery()
            }
        }
        return true
    }

    init {
        ui.skillPacks =
            SkillPacks.forLocale(
                application.resources.configuration.locales[0]
                    .language,
            )
    }

    /** 状态刷新：后台执行状态检测脚本，解析后更新 UI 状态。 */
    fun refreshStatus() {
        ui.status = context.getString(R.string.settings_checking_status)
        viewModelScope.launch {
            val output =
                try {
                    withContext(Dispatchers.IO) { repository.statusScriptOutput() }
                } catch (error: Exception) {
                    Log.e("Settings", "status check failed", error)
                    ui.status = context.getString(R.string.settings_status_check_failed, error.message)
                    return@launch
                }
            applyStatus(output)
        }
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
        ui.kernel = if (kernel.isEmpty()) context.getString(R.string.settings_reading) else kernel
        ui.distro = if (distro.isEmpty()) context.getString(R.string.settings_reading) else distro
        ui.skillInstalled = skills
        applyStatus(result, mirror, npmRegistry, pypiMirror, goProxy, keys)
    }

    /** 按解析结果刷新各分区。 */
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
        // SSH 三个不依赖 service 的字段直接写 State；sshRunning/sshCommands 由 SshSection.bind 在 service 绑定时刷新
        ui.sshInstalled = result["sshd"] == true
        ui.sshKeyCount = keys
        ui.sshHasPassword = result["sshpw"] == true
        ui.status = ""
    }

    private fun describeMirror(uri: String): String = Mirrors.APT.describe(context, uri)

    private fun isInstalled(id: String): Boolean = ui.installed[id] == true

    private fun parseInt(value: String): Int =
        try {
            value.split("\\s+".toRegex())[0].toInt()
        } catch (error: NumberFormatException) {
            0
        }

    companion object {
        /** 下载源菜单里自定义地址的稳定 key。 */
        private const val SOURCE_CUSTOM = "custom"

        private const val RELEASES_URL = "https://github.com/liyujiang-gzu/PocketEnv/releases/"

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
}
