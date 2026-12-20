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
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.title
import kotlinx.coroutines.launch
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
