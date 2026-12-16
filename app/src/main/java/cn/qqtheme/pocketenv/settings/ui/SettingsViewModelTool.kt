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
import cn.qqtheme.pocketenv.shared.model.removeCommand
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.label
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.title
import kotlinx.coroutines.launch
import java.util.HashSet
import java.util.LinkedHashSet

/** 下载源菜单里自定义地址的稳定 key。 */
private const val SOURCE_CUSTOM = "custom"

// 设置页工具与智能体：工具安装/卸载/清理、下载源选择、MCP 连接器与技能包卸载。按域拆自 SettingsViewModel（扩展函数），状态与弹窗基础设施仍在该类。

/**
 * 直装工具下载源选择：内置镜像 + 自定义地址。
 * 选中后把源地址回传给宿主拼进安装命令；自定义地址先校验形式，内容由 guest 校验。
 */
fun SettingsViewModel.showToolSourcePicker(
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
            context.getString(R.string.settings_source_pick, tool.title(context)),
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
private fun SettingsViewModel.showCustomSourceInput(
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

/** MCP 连接器配置入口：先让用户勾选智能体，再按勾选结果注册/移除。 */
fun SettingsViewModel.configureMcp(tool: Toolbox.Tool?) {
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
internal suspend fun SettingsViewModel.showMcpAgentPicker(
    tool: Toolbox.Tool,
    onConfirm: (List<String>) -> Unit,
) {
    val agents = ArrayList<Toolbox.Tool>()
    for (agent in Toolbox.aiAgents()) if (isInstalled(agent.id())) agents.add(agent)
    if (agents.isEmpty()) {
        SnackbarManager.info(context.getString(R.string.settings_mcp_no_agents))
        return
    }
    val saved = prefs.stringSet(prefs.mcpAgents(tool.id()))
    val choices = ArrayList<DialogState.Choice>()
    val selected = LinkedHashSet<Int>()
    for (i in agents.indices) {
        val agent = agents[i]
        choices.add(DialogState.Choice(agent.id(), agent.title(context)))
        // 从未保存过时默认全选；保存过空集合表示用户主动全部取消
        if (saved == null || saved.contains(agent.id())) selected.add(i)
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

/** 工具卸载确认：有用户数据时先选保留/清理，再执行卸载（gen-image 先清应用内配置）。 */
fun SettingsViewModel.confirmRemove(
    tool: Toolbox.Tool,
    onRunInTerminal: (String, String) -> Unit,
) {
    val purge = tool.dataPurgeCommand()
    val title = context.getString(R.string.settings_uninstall_title, tool.title(context))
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
            "discard",
        ),
    ) { event ->
        if (event is DialogEvent.MenuSelected) {
            clearDialog()
            if (event.key == "keep") {
                uninstall(tool, title, tool.removeCommand(), onRunInTerminal)
            } else {
                uninstall(
                    tool,
                    context.getString(R.string.settings_uninstall_with_data, tool.title(context)),
                    tool.removeCommand() + " && " + purge,
                    onRunInTerminal,
                )
            }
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
