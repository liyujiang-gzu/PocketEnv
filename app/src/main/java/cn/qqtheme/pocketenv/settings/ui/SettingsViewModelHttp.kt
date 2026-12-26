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
import cn.qqtheme.pocketenv.settings.repository.HTTP_CONFIG_OK
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 万维网服务（nginx）：配置表单与日志查看。按域拆自 SettingsViewModel。

/** 万维网服务配置表单：预填受管站点配置当前值（IO 线程读取），确认后校验并保存重载。 */
fun SettingsViewModel.showHttpConfigDialog() {
    viewModelScope.launch {
        val current = withContext(Dispatchers.IO) { repository.httpConfigRead() }
        showDialog(
            DialogState.Form(
                context.getString(R.string.http_config_title),
                context.getString(R.string.http_config_message),
                listOf(
                    DialogState.Field(context.getString(R.string.http_config_port_label), current.port),
                    DialogState.Field(context.getString(R.string.http_config_root_label), current.root),
                    DialogState.Field(context.getString(R.string.http_config_proxy_label), current.proxy),
                ),
                context.getString(R.string.http_config_save),
            ),
        ) { event ->
            if (event is DialogEvent.FormConfirmed) {
                clearDialog()
                val port = event.values[0].trim().toIntOrNull()
                val root = event.values[1].trim()
                val proxy = event.values[2].trim().toIntOrNull()
                when {
                    port == null || port !in 1..65535 ->
                        SnackbarManager.warning(context.getString(R.string.http_port_invalid))
                    root.isEmpty() ->
                        SnackbarManager.warning(context.getString(R.string.http_root_required))
                    proxy != null && proxy !in 1..65535 ->
                        SnackbarManager.warning(context.getString(R.string.http_port_invalid))
                    else -> saveHttpConfig(port, root, event.values[2].trim())
                }
            }
        }
    }
}

/** 保存万维网服务配置并重载 nginx；以脚本成功标记区分结果，经 snackbar 反馈。 */
private fun SettingsViewModel.saveHttpConfig(
    port: Int,
    root: String,
    proxy: String,
) {
    viewModelScope.launch {
        try {
            val output = withContext(Dispatchers.IO) { repository.saveHttpConfig(port, root, proxy) }
            if (output.contains(HTTP_CONFIG_OK)) {
                SnackbarManager.success(context.getString(R.string.http_config_saved))
            } else {
                SnackbarManager.error(context.getString(R.string.http_config_failed, output))
            }
        } catch (error: Exception) {
            SnackbarManager.error(
                context.getString(R.string.http_config_failed, error.message ?: error.toString()),
            )
        }
    }
}

/** 查看万维网服务日志：IO 线程读取 access/error 尾部，输出弹窗展示。 */
fun SettingsViewModel.showHttpLog() {
    viewModelScope.launch {
        val log = withContext(Dispatchers.IO) { repository.httpLogs() }
        showDialog(
            DialogState.Output(
                context.getString(R.string.http_log_title),
                log.ifEmpty { context.getString(R.string.http_no_log) },
                true,
                false,
            ),
        )
    }
}
