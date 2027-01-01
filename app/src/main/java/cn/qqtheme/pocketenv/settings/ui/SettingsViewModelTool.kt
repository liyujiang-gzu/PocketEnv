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
import cn.qqtheme.pocketenv.shared.model.DEFAULT_PLAYWRIGHT_DEVICE
import cn.qqtheme.pocketenv.shared.model.PLAYWRIGHT_BROWSERS
import cn.qqtheme.pocketenv.shared.model.PLAYWRIGHT_DEVICES
import cn.qqtheme.pocketenv.shared.model.Shell
import cn.qqtheme.pocketenv.shared.model.ToolSource
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.ToolboxMcp
import cn.qqtheme.pocketenv.shared.model.dataPurgeCommand
import cn.qqtheme.pocketenv.shared.model.removeCommand
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.label
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.title
import cn.qqtheme.pocketenv.shared.ui.toolboxLanguage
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

/** MCP 连接器配置入口：先让用户勾选智能体，再按勾选结果注册/移除；[onPlaywrightDownload] 供浏览器下载跳终端，[onPlaywrightInstall] 供主包安装跳终端，[onPlaywrightUninstall] 供浏览器卸载跳终端。 */
fun SettingsViewModel.configureMcp(
    tool: Toolbox.Tool?,
    onPlaywrightDownload: (browser: String, mirrorUrl: String?) -> Unit = { _, _ -> },
    onFfmpegInstall: () -> Unit = {},
    onPlaywrightInstall: () -> Unit = {},
    onPlaywrightUninstall: (browser: String) -> Unit = {},
) {
    if (tool == null) return
    if (tool.id() == "ffmpeg-skill") {
        // 视频编辑：第一步设置视频存储路径（注入 FFMPEG_SKILL_ROOTS），第二步勾选智能体注册
        viewModelScope.launch {
            val initial =
                prefs
                    .string(prefs.ffmpegSkillRoots())
                    .orEmpty()
                    .ifBlank { ToolboxMcp.FFMPEG_SKILL_DEFAULT_ROOTS }
            showFfmpegRootsForm(tool, initial, onFfmpegInstall = onFfmpegInstall) { roots ->
                viewModelScope.launch {
                    prefs.putString(prefs.ffmpegSkillRoots(), roots)
                    runMcpConfigure(
                        tool,
                        env = ffmpegSkillEnv(roots),
                        prepare = "mkdir -p " + Shell.quote(roots),
                    )
                }
            }
        }
        return
    }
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
        // 浏览器自动化：单选已安装浏览器并选择设备名称；行内安装/卸载跳终端；
        // 确认后勾选智能体注册，Playwright 主包缺失时随注册一并安装
        viewModelScope.launch {
            showPlaywrightBrowserPicker(
                tool,
                onDownload = onPlaywrightDownload,
                onInstall = onPlaywrightInstall,
                onUninstall = onPlaywrightUninstall,
            ) { browser, device ->
                viewModelScope.launch {
                    runMcpConfigure(
                        tool,
                        prepare = playwrightPrepareScript(browser),
                        browser = browser,
                        device = device,
                    )
                }
            }
        }
        return
    }
    viewModelScope.launch {
        runMcpConfigure(tool)
    }
}

/** 连接器注册公共执行：勾选智能体生成脚本并执行，[env] 注入运行环境变量，[prepare] 为注册前前置脚本，[browser]/[device] 供浏览器自动化连接器传参，空勾选视为仅清理。 */
internal suspend fun SettingsViewModel.runMcpConfigure(
    tool: Toolbox.Tool,
    env: List<String> = emptyList(),
    prepare: String = "",
    browser: String? = null,
    device: String? = null,
) {
    showMcpAgentPicker(tool) { ids ->
        val script = Toolbox.connectorConfigScript(tool.id(), HashSet(ids), env, prepare, browser, device)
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

/** 浏览器自动化前置脚本：所选浏览器已安装，注册前只需确保 Playwright 主包存在。 */
private fun playwrightPrepareScript(browser: String): String {
    // 白名单外的浏览器名直接忽略，防止把不可预期的值拼进终端命令
    if (browser !in PLAYWRIGHT_BROWSERS) return ""
    return "command -v playwright >/dev/null 2>&1 || ubox-install npm-install playwright"
}

/**
 * 第一步：浏览器与设备配置，顶部展示 Playwright 主包安装状态。
 * 已安装浏览器可单选（未安装单选禁用），行尾安装/卸载按钮跳终端处理；
 * 设备名称下拉默认 iPhone 15，确认后进入智能体注册。
 */
internal suspend fun SettingsViewModel.showPlaywrightBrowserPicker(
    tool: Toolbox.Tool,
    onDownload: (browser: String, mirrorUrl: String?) -> Unit,
    onInstall: () -> Unit = {},
    onUninstall: (browser: String) -> Unit = {},
    onConfirm: (browser: String, device: String) -> Unit,
) {
    val saved = prefs.playwrightBrowserChoice().substringBefore('_')
    val installed = ui.playwrightBrowsers
    val playwrightInstalled = isInstalled("playwright-mcp")
    val options = playwrightBrowserOptions(ui, context)
    val preselect =
        options.firstOrNull { it.id == saved && it.installed }?.id
            ?: options.firstOrNull { it.installed }?.id
    val savedDevice = ui.playwrightDeviceChoice.ifBlank { prefs.playwrightDeviceChoice() }
    val device = savedDevice.takeIf { it in PLAYWRIGHT_DEVICES } ?: DEFAULT_PLAYWRIGHT_DEVICE
    showDialog(
        DialogState.BrowserConfig(
            context.getString(R.string.settings_mcp_playwright_browser_title, tool.title(context)),
            context.getString(R.string.settings_mcp_playwright_browser_message),
            options,
            preselect,
            PLAYWRIGHT_DEVICES,
            device,
            context.getString(R.string.settings_mcp_playwright_browser_next),
            status =
                DialogState.FormStatus(
                    context.getString(R.string.tool_playwright_title),
                    playwrightInstalled,
                    context.getString(R.string.settings_mcp_playwright_installed),
                    context.getString(R.string.settings_mcp_playwright_download),
                ),
        ),
    ) { event ->
        when (event) {
            is DialogEvent.BrowserConfigConfirmed -> {
                val browser = event.browserId
                if (browser !in PLAYWRIGHT_BROWSERS || installed[browser] != true) {
                    // 没有可用的已安装浏览器：提示先安装，弹窗保持打开
                    SnackbarManager.info(context.getString(R.string.settings_playwright_browser_required))
                    return@showDialog
                }
                clearDialog()
                rememberPlaywrightChoice(browser, event.device)
                onConfirm(browser, event.device)
            }
            is DialogEvent.BrowserActionPressed -> {
                val browser = event.id
                if (browser !in PLAYWRIGHT_BROWSERS) return@showDialog
                clearDialog()
                if (installed[browser] == true) {
                    showPlaywrightUninstallConfirm(browser, onUninstall)
                } else {
                    viewModelScope.launch { showPlaywrightSourcePicker(browser, onDownload) }
                }
            }
            is DialogEvent.FormStatusPressed -> {
                if (playwrightInstalled) return@showDialog
                clearDialog()
                onInstall()
            }
            else -> {
                // 其它事件类型仅在对应弹窗打开时产生
            }
        }
    }
}

/** 卸载浏览器前的确认：只清理该浏览器缓存，确认后跳终端执行。 */
private fun SettingsViewModel.showPlaywrightUninstallConfirm(
    browser: String,
    onUninstall: (browser: String) -> Unit,
) {
    showDialog(
        DialogState.Confirm(
            context.getString(
                R.string.settings_playwright_uninstall_title,
                context.getString(playwrightBrowserName(browser)),
            ),
            context.getString(R.string.settings_playwright_uninstall_message),
            context.getString(R.string.settings_uninstall),
            true,
            context.getString(R.string.dialog_cancel),
        ),
    ) { event ->
        if (event is DialogEvent.ConfirmPressed) {
            clearDialog()
            onUninstall(browser)
        }
    }
}

/** 第二步：选择下载源（单选）后跳终端下载无头浏览器；下载完成返回设置页会随状态刷新更新安装标记。 */
private suspend fun SettingsViewModel.showPlaywrightSourcePicker(
    browser: String,
    onDownload: (browser: String, mirrorUrl: String?) -> Unit,
) {
    val mirrors = ToolSource.PLAYWRIGHT_MIRRORS
    val labels = mirrors.map { it.label(context) }
    showDialog(
        DialogState.Choose(
            context.getString(R.string.settings_playwright_source_title, context.getString(playwrightBrowserName(browser))),
            labels,
            0,
            context.getString(R.string.settings_playwright_source_confirm),
            context.getString(R.string.settings_playwright_source_message),
        ),
    ) { event ->
        if (event is DialogEvent.Picked) {
            clearDialog()
            val mirror = mirrors.getOrNull(event.index) ?: mirrors.first()
            onDownload(browser, mirror.url.ifBlank { null })
        }
    }
}

/** AI 搜索区域取值：中国大陆（默认，注入 SEARCH_REGION=cn-zh）/ 国际（不设变量，auto 走海外链）。 */
internal const val AI_SEARCH_REGION_CN = "cn"
internal const val AI_SEARCH_REGION_INTL = "intl"

/** 按 [region] 生成注册 env：仅中国大陆注入 SEARCH_REGION=cn-zh。 */
private fun aiSearchEnv(region: String): List<String> = if (region == AI_SEARCH_REGION_CN) listOf("SEARCH_REGION=cn-zh") else emptyList()

/** 视频编辑第一步：设置视频存储路径；空输入原地报错，确认后回调规整后的 guest 绝对路径。 */
internal fun SettingsViewModel.showFfmpegRootsForm(
    tool: Toolbox.Tool,
    initial: String,
    error: String? = null,
    onFfmpegInstall: () -> Unit = {},
    onConfirm: (String) -> Unit,
) {
    showDialog(
        DialogState.Form(
            context.getString(R.string.settings_mcp_ffmpeg_roots_title, tool.title(context)),
            context.getString(R.string.settings_mcp_ffmpeg_roots_message),
            listOf(
                DialogState.Field(
                    context.getString(R.string.settings_mcp_ffmpeg_roots_label),
                    initial,
                ),
            ),
            context.getString(R.string.settings_mcp_ffmpeg_roots_next),
            error,
            emptyList(),
            DialogState.FormStatus(
                context.getString(R.string.settings_mcp_ffmpeg_status_label),
                isInstalled("ffmpeg"),
                context.getString(R.string.settings_mcp_ffmpeg_installed),
                context.getString(R.string.settings_mcp_ffmpeg_download),
            ),
        ),
    ) { event ->
        when (event) {
            is DialogEvent.FormConfirmed -> {
                val raw =
                    event.values
                        .firstOrNull()
                        .orEmpty()
                        .trim()
                if (raw.isEmpty()) {
                    showFfmpegRootsForm(
                        tool,
                        raw,
                        context.getString(R.string.settings_mcp_ffmpeg_roots_empty),
                        onFfmpegInstall,
                        onConfirm,
                    )
                } else {
                    clearDialog()
                    onConfirm(ToolboxMcp.normalizeFfmpegRoots(raw))
                }
            }
            DialogEvent.FormStatusPressed -> onFfmpegInstall()
            else -> Unit
        }
    }
}

/** 视频编辑注册 env：FFMPEG_SKILL_ROOTS 用 shell 单引号转义，避免路径空格被拆词。 */
private fun ffmpegSkillEnv(roots: String): List<String> = listOf("FFMPEG_SKILL_ROOTS=" + Shell.quote(roots))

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
 * 弹出 MCP 宿主智能体多选框：只列已安装且支持 MCP 的智能体（编程智能体 + 智能体基底中的 Pi）。
 * 默认勾选按实际注册状态推断——用户保存过勾选则尊重上次选择，否则读取各智能体
 * 的 MCP 配置：连接器已有配置项的默认勾选，没有的默认不勾。无可勾选智能体时直接提示。
 */
internal suspend fun SettingsViewModel.showMcpAgentPicker(
    tool: Toolbox.Tool,
    onConfirm: (List<String>) -> Unit,
) {
    val agents = ArrayList<Toolbox.Tool>()
    for (agent in Toolbox.mcpAgents(context.toolboxLanguage())) if (isInstalled(agent.id())) agents.add(agent)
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
