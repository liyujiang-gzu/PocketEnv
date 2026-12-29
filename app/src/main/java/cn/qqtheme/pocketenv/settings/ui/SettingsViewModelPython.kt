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
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.label
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.title
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Python 分组配置：默认版本与 pip/uv 源统一在父卡「配置」弹窗中设置。

internal data class PythonVersionChoice(
    val id: String,
    val version: String,
)

internal val PYTHON_VERSION_CHOICES =
    listOf(
        PythonVersionChoice("python", "3.12.16"),
        PythonVersionChoice("python313", "3.13.18"),
        PythonVersionChoice("python314", "3.14.11"),
        PythonVersionChoice("python315", "3.15.3"),
    )

/** 打开 Python 父卡配置弹窗：默认版本与 pip/uv 源两项下拉配置一次确认生效。 */
internal fun SettingsViewModel.showPythonConfig(
    draft: List<String>? = null,
    error: String? = null,
) {
    val versionOptions = PYTHON_VERSION_CHOICES.map { Toolbox.require(it.id).title(context) }
    val pypiOptions = PYPI_MIRRORS.map { it.label(context) }

    val versionInitial =
        PYTHON_VERSION_CHOICES
            .firstOrNull {
                it.version == ui.pythonCurrentVersion.removePrefix("Python ").trim().ifBlank { ui.pythonDefaultVersion }
            }
            ?.let { Toolbox.require(it.id).title(context) }
            ?: versionOptions.first()
    val pypiInitial =
        PYPI_MIRRORS.firstOrNull { it.isCurrent(ui.pypi) }?.label(context)
            ?: pypiOptions.first()

    val values = draft ?: listOf(versionInitial, pypiInitial)
    showDialog(
        DialogState.Form(
            title = context.getString(R.string.settings_python_config_title),
            message = context.getString(R.string.settings_python_config_message),
            fields =
                listOf(
                    DialogState.Field(
                        context.getString(R.string.settings_python_config_default_version),
                        values.getOrElse(0) { "" },
                        options = versionOptions,
                    ),
                    DialogState.Field(
                        context.getString(R.string.settings_python_config_package_source),
                        values.getOrElse(1) { "" },
                        options = pypiOptions,
                    ),
                ),
            confirmLabel = context.getString(R.string.dialog_ok),
            error = error,
        ),
    ) { event ->
        if (event !is DialogEvent.FormConfirmed) return@showDialog
        val selected = event.values
        val versionText = selected.getOrNull(0).orEmpty().trim()
        val version =
            PYTHON_VERSION_CHOICES
                .firstOrNull { Toolbox.require(it.id).title(context) == versionText }
                ?.version
                ?: versionText.takeIf { value -> PYTHON_VERSION_CHOICES.any { it.version == value } }
        val pypiText = selected.getOrNull(1).orEmpty().trim()
        val pypi = PYPI_MIRRORS.firstOrNull { it.label(context) == pypiText }
        if (version == null || pypi == null) {
            showPythonConfig(
                draft = selected,
                error = context.getString(R.string.settings_python_config_invalid),
            )
            return@showDialog
        }
        clearDialog()
        applyPythonConfig(version, pypi)
    }
}

/** 应用 Python 配置：默认版本与 pip/uv 源交由 guest 脚本生效。 */
private fun SettingsViewModel.applyPythonConfig(
    defaultVersion: String,
    pypiOption: MirrorOption,
) {
    ui.pythonDefaultVersion = defaultVersion
    viewModelScope.launch {
        try {
            SnackbarManager.withLoading(context.getString(R.string.settings_switching)) {
                withContext(Dispatchers.IO) {
                    repository.setPythonDefaultVersion(defaultVersion)
                    repository.switchMirror(pypiOption)
                }
            }
            ui.pythonDefaultVersion = defaultVersion
            SnackbarManager.success(context.getString(R.string.settings_python_config_saved))
        } catch (error: Exception) {
            SnackbarManager.error(context.getString(R.string.settings_python_config_failed, error.message))
        }
        refreshStatus()
    }
}
