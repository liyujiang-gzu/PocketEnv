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
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.shared.model.GitOps
import cn.qqtheme.pocketenv.shared.snackbar.Snack
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.label
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 设置页 SSH 与 Git：root 密码、公钥、SSH 开关、Git 身份与托管平台选择、数据库账号。按域拆自 SettingsViewModel（扩展函数），状态与弹窗基础设施仍在该类。

/** 保存数据库用户/密码：后台执行脚本并反馈。 */
fun SettingsViewModel.saveDbUser(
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
fun SettingsViewModel.saveGitConfig(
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

/** 读取 git 全局配置；失败回退空输出，由 UI 展示空表单。 */
fun SettingsViewModel.readGitConfig(onRead: (String) -> Unit) {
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
fun SettingsViewModel.appendAuthorizedKeys(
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
fun SettingsViewModel.setRootPassword(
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
fun SettingsViewModel.stopSsh(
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
fun SettingsViewModel.startSsh(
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

/** Git 配置：读取现有用户名/邮箱/分支后弹窗修改（经 [readGitConfig] 异步回调组装）。 */
fun SettingsViewModel.showGitConfigDialog() {
    readGitConfig { output -> showGitConfigInput(output) }
}

/**
 * Git 配置三输入框表单（用户名/邮箱/默认分支），预填现有值，保存写回全局配置。
 * internal 供单测直接验证同步组装（showGitConfigDialog 只做异步 readGitConfig 转发）。
 */
internal fun SettingsViewModel.showGitConfigInput(output: String) {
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
fun SettingsViewModel.showDbUserDialog(toolId: String) {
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
private fun SettingsViewModel.dbLabel(toolId: String): String = if (toolId == "mysql") "MySQL" else "PostgreSQL"
