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
import cn.qqtheme.pocketenv.shared.model.GenImageConfig
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.installCommand
import cn.qqtheme.pocketenv.shared.snackbar.Snack
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.HashSet

// 设置页生图服务：GenImage 配置弹窗、模型列表拉取与保存执行。按域拆自 SettingsViewModel（扩展函数），状态与弹窗基础设施仍在该类。

/**
 * 拉取 Gen Image 模型列表（后台）。
 * 成功回传模型列表（可能为空），失败回传错误信息，由 UI 决定重弹表单或提示。
 */
fun SettingsViewModel.fetchGenImageModels(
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

/**
 * Gen Image 配置入口：先确认运行依赖 Node.js 已安装，再打开配置菜单。
 * 未安装时弹窗引导，用户确认后交由宿主终端执行 Node.js 安装命令。
 */
fun SettingsViewModel.configureGenImage(onRunInTerminal: (String, String) -> Unit) {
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
fun SettingsViewModel.showGenImageConfig() {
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
internal fun SettingsViewModel.showGenImageModelConfig() {
    viewModelScope.launch {
        val config = prefs.genImageConfig()
        showGenImageConfigForm(config.baseUrl(), config.apiKey(), config.models(), null, emptyList())
    }
}

/** 智能体配置：模型配置未完成时先提示并跳到模型配置，避免注册一个不可用的连接器。 */
private fun SettingsViewModel.showGenImageAgentConfig() {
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
internal fun SettingsViewModel.showGenImageConfigForm(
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
private fun SettingsViewModel.onGenImageConfigSaved(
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
private fun SettingsViewModel.fetchGenImageModelsForForm(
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
private suspend fun SettingsViewModel.applyGenImageConfig(config: GenImageConfig) {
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
