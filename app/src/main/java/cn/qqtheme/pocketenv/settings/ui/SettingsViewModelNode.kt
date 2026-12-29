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
import cn.qqtheme.pocketenv.shared.model.MirrorOption
import cn.qqtheme.pocketenv.shared.model.ToolSource
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.label
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.title
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Node.js 分组配置：下载源、默认版本与 npm/pnpm/yarn 源统一在父卡「配置」弹窗中设置。

internal data class NodeVersionChoice(
    val id: String,
    val version: String,
)

internal val NODE_VERSION_CHOICES =
    listOf(
        NodeVersionChoice("node", "22.24.0"),
        NodeVersionChoice("node24", "24.24.0"),
        NodeVersionChoice("node26", "26.15.1"),
    )

/** 打开 Node.js 父卡配置弹窗：三项下拉配置一次确认生效。 */
internal fun SettingsViewModel.showNodeConfig(
    draft: List<String>? = null,
    error: String? = null,
) {
    val sources = ToolSource.forTool(Toolbox.Kind.NODE, "node")
    val sourceOptions = sources.map { it.label(context) }
    val versionOptions = NODE_VERSION_CHOICES.map { Toolbox.require(it.id).title(context) }
    val npmOptions = NPM_REGISTRIES.map { it.label(context) }

    val currentSource = ui.nodeDownloadSource
    val sourceInitial =
        sources.firstOrNull { it.id == currentSource }?.label(context)
            ?: currentSource.ifBlank { sourceOptions.firstOrNull().orEmpty() }
    val versionInitial =
        NODE_VERSION_CHOICES
            .firstOrNull { it.version == ui.nodeDefaultVersion }
            ?.let { Toolbox.require(it.id).title(context) }
            ?: versionOptions.first()
    val npmInitial =
        NPM_REGISTRIES.firstOrNull { it.isCurrent(ui.npm) }?.label(context)
            ?: npmOptions.first()

    val values = draft ?: listOf(sourceInitial, versionInitial, npmInitial)
    showDialog(
        DialogState.Form(
            title = context.getString(R.string.settings_node_config_title),
            message = context.getString(R.string.settings_node_config_message),
            fields =
                listOf(
                    DialogState.Field(
                        context.getString(R.string.settings_node_config_download_source),
                        values.getOrElse(0) { "" },
                        options = sourceOptions,
                    ),
                    DialogState.Field(
                        context.getString(R.string.settings_node_config_default_version),
                        values.getOrElse(1) { "" },
                        options = versionOptions,
                    ),
                    DialogState.Field(
                        context.getString(R.string.settings_node_config_package_registry),
                        values.getOrElse(2) { "" },
                        options = npmOptions,
                    ),
                ),
            confirmLabel = context.getString(R.string.dialog_ok),
            error = error,
        ),
    ) { event ->
        if (event !is DialogEvent.FormConfirmed) return@showDialog
        val selected = event.values
        val sourceText = selected.getOrNull(0).orEmpty().trim()
        val source =
            sources.firstOrNull { it.label(context) == sourceText }?.id
                ?: sourceText.takeIf { ToolSource.isHttpUrl(it) }
        val versionText = selected.getOrNull(1).orEmpty().trim()
        val version =
            NODE_VERSION_CHOICES
                .firstOrNull { Toolbox.require(it.id).title(context) == versionText }
                ?.version
                ?: versionText.takeIf { value -> NODE_VERSION_CHOICES.any { it.version == value } }
        val npmText = selected.getOrNull(2).orEmpty().trim()
        val npm = NPM_REGISTRIES.firstOrNull { it.label(context) == npmText }
        if (source == null || version == null || npm == null) {
            showNodeConfig(
                draft = selected,
                error = context.getString(R.string.settings_node_config_invalid),
            )
            return@showDialog
        }
        clearDialog()
        applyNodeConfig(source, version, npm)
    }
}

/** 保存并应用 Node.js 配置：下载源写入偏好，默认版本与 npm 源交由 guest 脚本生效。 */
private fun SettingsViewModel.applyNodeConfig(
    downloadSource: String,
    defaultVersion: String,
    npmOption: MirrorOption,
) {
    ui.nodeDownloadSource = downloadSource
    ui.nodeDefaultVersion = defaultVersion
    viewModelScope.launch {
        prefs.putNodeDownloadSource(downloadSource)
        try {
            SnackbarManager.withLoading(context.getString(R.string.settings_switching)) {
                withContext(Dispatchers.IO) {
                    repository.setNodeDefaultVersion(defaultVersion)
                    repository.switchMirror(npmOption)
                }
            }
            ui.nodeDefaultVersion = defaultVersion
            SnackbarManager.success(context.getString(R.string.settings_node_config_saved))
        } catch (error: Exception) {
            SnackbarManager.error(context.getString(R.string.settings_node_config_failed, error.message))
        }
        refreshStatus()
    }
}
