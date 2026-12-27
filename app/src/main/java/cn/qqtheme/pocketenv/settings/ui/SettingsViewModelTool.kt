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

import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.ToolSource
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.dataPurgeCommand
import cn.qqtheme.pocketenv.shared.model.playwrightBrowserInstallCommand
import cn.qqtheme.pocketenv.shared.model.removeCommand
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.label
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.title
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.HashSet
import java.util.LinkedHashSet

/** 自定义下载地址表单：保留用户输入并在形式不合法时原地报错。 */
internal fun SettingsViewModel.showCustomSourceInput(
    tool: Toolbox.Tool,
    onPick: (String) -> Unit,
    initial: String = "",
    error: String? = null,
) {
    showDialog(
        DialogState.Form(
            context.getString(R.string.settings_source_pick, tool.title(context)),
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

/**
 * 检测各已安装编程智能体的 MCP 配置中是否已注册 [connectorId]，
 * 返回已注册的智能体 id 集合；检测失败/超时返回空集合（默认全不勾，不阻塞弹窗）。
 *
 * <p>调用方应经 [SnackbarManager.withLoading] 包一层，避免这段 guest 脚本检测静默无反馈。
 */
private suspend fun SettingsViewModel.detectRegisteredAgents(connectorId: String): Set<String> =
    withContext(Dispatchers.IO) {
        try {
            val script = Toolbox.mcpDetectScript(connectorId) ?: return@withContext emptySet()
            repository
                .mcpDetectOutput(script)
                .lineSequence()
                .filter { it.endsWith("=1") }
                .map { it.substringBefore('=') }
                .toSet()
        } catch (e: Exception) {
            emptySet()
        }
    }

/** MCP 连接器配置入口：先让用户勾选智能体，再按勾选结果注册/移除；[onPlaywrightDownload] 供浏览器下载跳终端。 */
fun SettingsViewModel.configureMcp(
    tool: Toolbox.Tool?,
    onPlaywrightDownload: (browser: String, mirrorUrl: String?) -> Unit = { _, _ -> },
) {
    if (tool == null) return
    if (tool.id() == "ai-search-mcp") {
        // AI 搜索：先选区域（决定是否注入 SEARCH_REGION），再勾选智能体注册
        viewModelScope.launch {
            showAiSearchRegionPicker(tool) { region ->
                viewModelScope.launch { runMcpConfigure(tool, aiSearchEnv(region)) }
            }
        }
        return
    }
    if (tool.id() == "playwright-mcp") {
        // 浏览器自动化：已下载的浏览器可勾选，未下载的点击下载图标跳终端按源下载；
        // 确认后勾选智能体注册，Playwright 主包缺失时随注册一并安装
        viewModelScope.launch {
            showPlaywrightBrowserPicker(
                tool,
                onDownload = onPlaywrightDownload,
            ) { key ->
                viewModelScope.launch { runMcpConfigure(tool, prepare = playwrightPrepareScript(key)) }
            }
        }
        return
    }
    viewModelScope.launch {
        runMcpConfigure(tool)
    }
}

/** 连接器注册公共执行：勾选智能体生成脚本并执行，[env] 注入运行环境变量，[prepare] 为注册前前置脚本，空勾选视为仅清理。 */
internal suspend fun SettingsViewModel.runMcpConfigure(
    tool: Toolbox.Tool,
    env: List<String> = emptyList(),
    prepare: String = "",
) {
    showMcpAgentPicker(tool) { ids ->
        val script = Toolbox.connectorConfigScript(tool.id(), HashSet(ids), env, prepare)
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

/** 浏览器自动化前置脚本：缺命令先装 Playwright 主包，再装所选浏览器（含下载源）。 */
private fun playwrightPrepareScript(key: String): String {
    val browser = key.substringBefore('_')
    // 白名单外的浏览器名直接忽略，防止把不可预期的值拼进终端命令
    if (browser !in PLAYWRIGHT_BROWSERS) return ""
    val mirror = ToolSource.PLAYWRIGHT_MIRRORS.firstOrNull { it.id == key.substringAfter('_') }
    return "command -v playwright >/dev/null 2>&1 || ubox-install npm-install playwright\n" +
        playwrightBrowserInstallCommand(browser, mirror?.url?.ifBlank { null })
}

/** 弹出浏览器自动化的浏览器/下载源选择（上次选择预选），确认后进入智能体勾选；未安装浏览器点击行尾下载图标走下载流程。 */
internal suspend fun SettingsViewModel.showPlaywrightBrowserPicker(
    tool: Toolbox.Tool,
    onDownload: (browser: String, mirrorUrl: String?) -> Unit,
    onConfirm: (String) -> Unit,
) {
    val saved = prefs.playwrightBrowserChoice()
    val installed = ui.playwrightBrowsers
    val choices =
        playwrightBrowserChoices(ui, context).map {
            DialogState.Choice(
                it.key,
                it.label,
                // 已下载的浏览器可勾选；未下载的显示下载图标，点击进入下载流程
                downloadable = installed[it.key.substringBefore('_')] != true,
            )
        }
    val preselect =
        choices.indexOfFirst { it.id == saved && !it.downloadable }.takeIf { it >= 0 }
            ?: choices.indexOfFirst { !it.downloadable }.takeIf { it >= 0 }
    showDialog(
        DialogState.MultiSelect(
            context.getString(R.string.settings_mcp_playwright_browser_title, tool.title(context)),
            context.getString(R.string.settings_mcp_playwright_browser_message),
            choices,
            setOfNotNull(preselect),
            context.getString(R.string.settings_mcp_playwright_browser_next),
        ),
    ) { event ->
        when (event) {
            is DialogEvent.MultiSelectConfirmed -> {
                val key = event.selectedIds.singleOrNull()
                if (key == null) {
                    // 没有已安装浏览器可勾选：提示先点下载图标，弹窗保持打开
                    SnackbarManager.info(context.getString(R.string.settings_playwright_browser_required))
                    return@showDialog
                }
                clearDialog()
                rememberPlaywrightChoice(key)
                onConfirm(key)
            }
            is DialogEvent.MultiSelectDownloadRequested -> {
                val browser = event.id.substringBefore('_')
                if (browser !in PLAYWRIGHT_BROWSERS) return@showDialog
                clearDialog()
                viewModelScope.launch { showPlaywrightSourcePicker(browser, onDownload) }
            }
            else -> {
                // 其它事件类型仅在对应弹窗打开时产生
            }
        }
    }
}

/** 选择下载源后跳终端下载无头浏览器；下载完成返回设置页会随状态刷新更新安装标记。 */
private suspend fun SettingsViewModel.showPlaywrightSourcePicker(
    browser: String,
    onDownload: (browser: String, mirrorUrl: String?) -> Unit,
) {
    val mirrors = ToolSource.PLAYWRIGHT_MIRRORS
    val choices = mirrors.map { DialogState.Choice(it.id, it.label(context)) }
    showDialog(
        DialogState.MultiSelect(
            context.getString(R.string.settings_playwright_source_title, context.getString(playwrightBrowserName(browser))),
            context.getString(R.string.settings_playwright_source_message),
            choices,
            setOf(0),
            context.getString(R.string.settings_playwright_source_confirm),
        ),
    ) { event ->
        if (event is DialogEvent.MultiSelectConfirmed) {
            clearDialog()
            val id = event.selectedIds.singleOrNull() ?: choices[0].id
            val mirror = mirrors.firstOrNull { it.id == id }
            onDownload(browser, mirror?.url?.ifBlank { null })
        }
    }
}

/** AI 搜索区域取值：中国大陆（默认，注入 SEARCH_REGION=cn-zh）/ 国际（不设变量，auto 走海外链）。 */
internal const val AI_SEARCH_REGION_CN = "cn"
internal const val AI_SEARCH_REGION_INTL = "intl"

/** 按 [region] 生成注册 env：仅中国大陆注入 SEARCH_REGION=cn-zh。 */
private fun aiSearchEnv(region: String): List<String> = if (region == AI_SEARCH_REGION_CN) listOf("SEARCH_REGION=cn-zh") else emptyList()

/** 弹出 AI 搜索的区域选择（二选一，MultiSelect 无互斥能力，异常勾选兜底中国大陆）。 */
internal suspend fun SettingsViewModel.showAiSearchRegionPicker(
    tool: Toolbox.Tool,
    onConfirm: (String) -> Unit,
) {
    val saved = prefs.string(prefs.mcpAiSearchRegion())
    val choices =
        listOf(
            DialogState.Choice(AI_SEARCH_REGION_CN, context.getString(R.string.settings_mcp_ai_search_region_cn)),
            DialogState.Choice(AI_SEARCH_REGION_INTL, context.getString(R.string.settings_mcp_ai_search_region_intl)),
        )
    showDialog(
        DialogState.MultiSelect(
            context.getString(R.string.settings_mcp_ai_search_region_title, tool.title(context)),
            context.getString(R.string.settings_mcp_ai_search_region_message),
            choices,
            // 从未保存过时默认中国大陆；否则勾住已存项
            setOf(if (saved == AI_SEARCH_REGION_INTL) 1 else 0),
            context.getString(R.string.settings_mcp_ai_search_region_next),
        ),
    ) { event ->
        if (event is DialogEvent.MultiSelectConfirmed) {
            clearDialog()
            // 二选一：只勾「国际」才算国际，多勾/漏勾一律兜底中国大陆
            val region = if (event.selectedIds.singleOrNull() == AI_SEARCH_REGION_INTL) AI_SEARCH_REGION_INTL else AI_SEARCH_REGION_CN
            // 选择即保存：即便后续取消智能体勾选，区域偏好也不丢
            viewModelScope.launch { prefs.putString(prefs.mcpAiSearchRegion(), region) }
            onConfirm(region)
        }
    }
}

/**
 * 弹出编程智能体多选框：只列已安装的编程智能体（不含 Open Code Review 等非编程项）。
 * 默认勾选按实际注册状态推断——用户保存过勾选则尊重上次选择，否则读取各智能体
 * 的 MCP 配置：连接器已有配置项的默认勾选，没有的默认不勾。无可勾选智能体时直接提示。
 */
internal suspend fun SettingsViewModel.showMcpAgentPicker(
    tool: Toolbox.Tool,
    onConfirm: (List<String>) -> Unit,
) {
    val agents = ArrayList<Toolbox.Tool>()
    for (agent in Toolbox.projectAgents()) if (isInstalled(agent.id())) agents.add(agent)
    if (agents.isEmpty()) {
        SnackbarManager.info(context.getString(R.string.settings_mcp_no_agents))
        return
    }
    val saved = prefs.stringSet(prefs.mcpAgents(tool.id()))
    // 仅在需要按实际注册状态推断（未保存过勾选）时才检测；读取各智能体的 MCP 配置有
    // guest 脚本开销，不静默：用等待浮层明确反馈，避免用户以为点击无效。
    val registered =
        if (saved == null) {
            SnackbarManager.withLoading(context.getString(R.string.settings_mcp_detecting)) {
                detectRegisteredAgents(tool.id())
            }
        } else {
            emptySet()
        }
    val choices = ArrayList<DialogState.Choice>()
    val selected = LinkedHashSet<Int>()
    for (i in agents.indices) {
        val agent = agents[i]
        choices.add(DialogState.Choice(agent.id(), agent.title(context)))
        // 保存过勾选则尊重用户选择；从未保存过时按实际注册状态（已注册勾选、未注册不勾）
        val defaultChecked =
            if (saved != null) saved.contains(agent.id()) else registered.contains(agent.id())
        if (defaultChecked) selected.add(i)
    }
    showDialog(
        DialogState.MultiSelect(
            context.getString(R.string.settings_mcp_agents_title, tool.title(context)),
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
internal suspend fun SettingsViewModel.saveMcpAgents(
    toolId: String,
    ids: List<String>,
) {
    prefs.putStringSet(prefs.mcpAgents(toolId), HashSet(ids))
}

/** 技能卸载确认；确认后把卸载命令交给宿主终端执行。 */
fun SettingsViewModel.confirmSkillUninstall(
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

/** 工具卸载确认：keepData 决定是否一并清理用户数据（gen-image 先清应用内配置）。 */
fun SettingsViewModel.confirmRemove(
    tool: Toolbox.Tool,
    keepData: Boolean,
    onRunInTerminal: (String, String) -> Unit,
) {
    val purge = tool.dataPurgeCommand()
    val baseTitle = context.getString(R.string.settings_uninstall_title, tool.title(context))
    val discardData = purge != null && !keepData
    val title =
        if (discardData) {
            context.getString(R.string.settings_uninstall_with_data, tool.title(context))
        } else {
            baseTitle
        }
    val message =
        when {
            discardData -> context.getString(R.string.settings_uninstall_data_message)
            tool.kind() == Toolbox.Kind.APT ->
                context.getString(R.string.settings_uninstall_apt_message, tool.packages().joinToString(" "))
            else -> context.getString(R.string.settings_uninstall_local_message)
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
            val command = if (discardData) tool.removeCommand() + " && " + purge else tool.removeCommand()
            uninstall(tool, title, command, onRunInTerminal)
        }
    }
}

/** 卸载 Gen Image 时先同步清除应用内配置，再交给终端执行（避免密钥残留）。 */
private fun SettingsViewModel.uninstall(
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
