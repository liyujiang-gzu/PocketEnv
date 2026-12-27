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
import cn.qqtheme.pocketenv.shared.model.GitCredential
import cn.qqtheme.pocketenv.shared.model.GitCredentialError
import cn.qqtheme.pocketenv.shared.model.GitOpsCredentials
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.label
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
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
            SnackbarManager.success(context.getString(R.string.settings_db_config_saved, label))
        } catch (error: Exception) {
            SnackbarManager.error(context.getString(R.string.settings_db_config_failed, label, error.message))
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
            SnackbarManager.success(context.getString(R.string.settings_git_config_saved))
        } catch (error: Exception) {
            SnackbarManager.error(context.getString(R.string.settings_git_config_failed, error.message))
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

/** 展开/折叠环境页常用工具里的 Git 卡。 */
internal fun SettingsViewModel.toggleGitSection() {
    ui.gitSectionExpanded = !ui.gitSectionExpanded
}

/** 展开/折叠环境页的多版本分组（JDK、Android SDK/NDK、语言运行时等）。 */
internal fun SettingsViewModel.toggleVersionGroup(key: String) {
    ui.expandedVersionGroups =
        if (key in ui.expandedVersionGroups) {
            ui.expandedVersionGroups - key
        } else {
            ui.expandedVersionGroups + key
        }
}

/** 展开环境页常用工具里的 Git 卡（Git 深链进入时使用）。 */
internal fun SettingsViewModel.expandGitSection() {
    ui.gitSectionExpanded = true
}

/** 折叠环境页常用工具里的 Git 卡（离开设置页时重置）。 */
internal fun SettingsViewModel.collapseGitSection() {
    ui.gitSectionExpanded = false
}

/** 选中 Git 卡内的配置项：进入对应表单或凭据列表。 */
internal fun SettingsViewModel.onGitConfigAction(key: String) {
    when (key) {
        GitConfigKeys.AUTHOR -> readGitConfig { output -> showGitAuthorForm(output) }
        GitConfigKeys.BRANCH -> readGitConfig { output -> showGitBranchInput(output) }
        GitConfigKeys.CREDENTIALS -> showGitCredentials()
    }
}

/** 提交署名表单（用户名/邮箱），预填现有值，保存写回全局配置。 */
internal fun SettingsViewModel.showGitAuthorForm(output: String) {
    val name = GitOpsCredentials.configValue(output, "name")
    val email = GitOpsCredentials.configValue(output, "email")
    showDialog(
        DialogState.Form(
            context.getString(R.string.settings_git_author_title),
            context.getString(R.string.settings_git_author_message),
            listOf(
                DialogState.Field(context.getString(R.string.settings_git_config_name_label), name),
                DialogState.Field(context.getString(R.string.settings_git_config_email_label), email),
            ),
            context.getString(R.string.settings_git_config_save),
        ),
    ) { event ->
        if (event is DialogEvent.FormConfirmed) {
            clearDialog()
            saveGitConfig(event.values[0].trim(), event.values[1].trim(), "")
        }
    }
}

/** 默认分支输入弹窗，预填现有值（未配置时 main）。 */
internal fun SettingsViewModel.showGitBranchInput(output: String) {
    val branch = GitOpsCredentials.configValue(output, "branch").ifEmpty { "main" }
    showDialog(
        DialogState.Input(
            context.getString(R.string.settings_git_branch_title),
            context.getString(R.string.settings_git_branch_hint),
            branch,
            context.getString(R.string.settings_git_config_save),
            null,
            context.getString(R.string.settings_git_config_branch_label),
        ),
    ) { event ->
        if (event is DialogEvent.InputSubmitted) {
            clearDialog()
            saveGitConfig("", "", event.value.trim())
        }
    }
}

/** 读取 ~/.git-credentials 并展示凭据管理列表；读取失败提示且不弹空列表。 */
private fun SettingsViewModel.showGitCredentials() {
    viewModelScope.launch {
        val output =
            try {
                withContext(Dispatchers.IO) { repository.gitCredentialRead() }
            } catch (error: Exception) {
                SnackbarManager.error(
                    context.getString(
                        R.string.settings_git_credentials_read_failed,
                        error.message ?: error.toString(),
                    ),
                )
                return@launch
            }
        showGitCredentialsList(output)
    }
}

/** 解析并展示凭据列表（internal 供单测直接注入文本）；使用专用 CredentialsList 弹窗。 */
internal fun SettingsViewModel.showGitCredentialsList(output: String) {
    val credentials = GitOpsCredentials.parseCredentials(output)
    val items =
        credentials.map { cred ->
            DialogState.CredentialItem(
                key = cred.key,
                display = "${cred.url} · ${cred.username}",
            )
        }
    showDialog(
        DialogState.CredentialsList(
            title = context.getString(R.string.settings_git_credentials_title),
            message = context.getString(R.string.settings_git_credentials_notice),
            items = items,
            addLabel = context.getString(R.string.settings_git_credentials_add),
            editLabel = context.getString(R.string.settings_git_credential_edit),
            deleteLabel = context.getString(R.string.settings_git_credential_delete),
            emptyLabel = context.getString(R.string.settings_git_credentials_empty),
        ),
    ) { event ->
        when (event) {
            is DialogEvent.CredentialsAddClicked -> {
                // 新增凭据：打开表单，不关闭列表弹窗
                showGitCredentialForm(null)
            }
            is DialogEvent.CredentialEditClicked -> {
                // 编辑凭据：重读最新凭据，避免列表打开期间文件被外部改动后操作到旧记录
                withLatestCredential(event.key) { showGitCredentialForm(it) }
            }
            is DialogEvent.CredentialDeleteClicked -> {
                // 删除凭据：同样重读，避免确认框展示已被外部修改的旧记录
                withLatestCredential(event.key) { confirmDeleteGitCredential(it) }
            }
            is DialogEvent.Dismiss -> {
                // 用户点击取消/遮罩关闭，正常关闭
                clearDialog()
            }
            else -> {
                // 其它事件类型仅在对应弹窗打开时产生，当前 CredentialsList handler 不会收到
            }
        }
    }
}

/** 从 ~/.git-credentials 文本中取出指定 key 的凭据；纯函数，便于单测覆盖刷新链路。 */
internal fun credentialFor(
    output: String,
    key: String,
): GitCredential? = GitOpsCredentials.parseCredentials(output).firstOrNull { it.key == key }

/** 重读凭据并执行 [onFound]；读取失败提示且不继续。key 已不存在时刷新列表，避免死行点击无反馈。 */
private fun SettingsViewModel.withLatestCredential(
    key: String,
    onFound: (GitCredential) -> Unit,
) {
    viewModelScope.launch {
        val output =
            try {
                credentialReader()
            } catch (error: Exception) {
                SnackbarManager.error(
                    context.getString(
                        R.string.settings_git_credentials_read_failed,
                        error.message ?: error.toString(),
                    ),
                )
                return@launch
            }
        val found = credentialFor(output, key)
        if (found != null) onFound(found) else showGitCredentialsList(output)
    }
}

/**
 * 新增/编辑 HTTPS 凭据表单：主机 + 用户名 + 令牌（密码框不回显，编辑留空沿用原令牌）。
 * 校验失败时带错误回显并保留已输入内容。
 * 取消/关闭表单时，重新显示凭据列表（保持弹窗不消失的体验）。
 */
internal fun SettingsViewModel.showGitCredentialForm(
    existing: GitCredential?,
    host: String = existing?.host.orEmpty(),
    username: String = existing?.username.orEmpty(),
    token: String = "",
    error: String? = null,
    hostReadOnly: Boolean = false,
    onDismiss: () -> Unit = { showGitCredentials() },
) {
    val editing = existing != null
    showDialog(
        DialogState.Form(
            context.getString(
                if (editing) R.string.settings_git_credential_edit_title else R.string.settings_git_credential_add_title,
            ),
            context.getString(
                if (editing) R.string.settings_git_credential_edit_message else R.string.settings_git_credentials_notice,
            ),
            listOf(
                DialogState.Field(context.getString(R.string.settings_git_credential_host_label), host, readOnly = hostReadOnly),
                DialogState.Field(context.getString(R.string.settings_git_credential_user_label), username),
                DialogState.Field(context.getString(R.string.settings_git_credential_token_label), token, true),
            ),
            context.getString(R.string.settings_git_config_save),
            error,
        ),
    ) { event ->
        when (event) {
            is DialogEvent.FormConfirmed -> onGitCredentialSubmitted(existing, event.values, hostReadOnly, onDismiss)
            is DialogEvent.Dismiss -> onDismiss()
            else -> {
                // 其它事件类型仅在对应弹窗打开时产生，当前 Form handler 不会收到
            }
        }
    }
}

/** 固定主机凭据入口（Gitee/GitHub）：有记录则编辑、否则新增；主机不可编辑，取消即关闭。 */
internal fun SettingsViewModel.showHostCredentialForm(host: String) {
    viewModelScope.launch {
        val output =
            try {
                credentialReader()
            } catch (error: Exception) {
                SnackbarManager.error(
                    context.getString(
                        R.string.settings_git_credentials_read_failed,
                        error.message ?: error.toString(),
                    ),
                )
                return@launch
            }
        val existing = GitOpsCredentials.parseCredentials(output).firstOrNull { it.host == host }
        showGitCredentialForm(existing, host = host, hostReadOnly = true, onDismiss = { clearDialog() })
    }
}

/** 校验凭据表单：不通过则带错误回显；通过则保留旧令牌（若留空）并写回本机。 */
private fun SettingsViewModel.onGitCredentialSubmitted(
    existing: GitCredential?,
    values: List<String>,
    hostReadOnly: Boolean = false,
    onDismiss: () -> Unit = { showGitCredentials() },
) {
    val host = values[0].trim()
    val username = values[1].trim()
    val token = values[2]
    val hasStoredToken = !existing?.password.isNullOrEmpty()
    val error =
        when (GitOpsCredentials.credentialError(host, username, token, hasStoredToken)) {
            GitCredentialError.BLANK_HOST -> context.getString(R.string.settings_git_credential_host_required)
            GitCredentialError.INVALID_HOST -> context.getString(R.string.settings_git_credential_host_invalid)
            GitCredentialError.BLANK_USER -> context.getString(R.string.settings_git_credential_user_required)
            GitCredentialError.BLANK_TOKEN -> context.getString(R.string.settings_git_credential_token_required)
            null -> null
        }
    if (error != null) {
        showGitCredentialForm(existing, host, username, token, error, hostReadOnly, onDismiss)
        return
    }
    clearDialog()
    saveGitCredential(buildGitCredential(existing, host, username, token), existing, onDismiss)
}

/** 用表单输入组装凭据：协议沿用旧记录（新增默认 https），空白令牌沿用旧令牌，非空白原样保留。 */
internal fun buildGitCredential(
    existing: GitCredential?,
    host: String,
    username: String,
    token: String,
): GitCredential =
    GitCredential(
        protocol = existing?.protocol ?: "https",
        host = host,
        username = username,
        password = token.ifBlank { existing?.password.orEmpty() },
    )

/** 后台写入凭据，成功后回到凭据列表。 */
private fun SettingsViewModel.saveGitCredential(
    credential: GitCredential,
    previous: GitCredential?,
    onDone: () -> Unit = { showGitCredentials() },
) {
    viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) { repository.gitCredentialSave(credential, previous) }
            SnackbarManager.success(context.getString(R.string.settings_git_credential_saved))
        } catch (error: Exception) {
            SnackbarManager.error(
                context.getString(
                    R.string.settings_git_credential_save_failed,
                    error.message ?: error.toString(),
                ),
            )
        }
        onDone()
    }
}

/** 删除凭据前的二次确认。取消/关闭确认框时，重新显示凭据列表。 */
internal fun SettingsViewModel.confirmDeleteGitCredential(credential: GitCredential) {
    showDialog(
        DialogState.Confirm(
            context.getString(R.string.settings_git_credential_delete_title),
            context.getString(R.string.settings_git_credential_delete_message, credential.url, credential.username),
            context.getString(R.string.settings_git_credential_delete_confirm),
            danger = true,
            dismissLabel = context.getString(R.string.dialog_cancel),
        ),
    ) { event ->
        when (event) {
            is DialogEvent.ConfirmPressed -> {
                clearDialog()
                deleteGitCredential(credential)
            }
            is DialogEvent.Dismiss -> showGitCredentials() // 取消时重新显示列表
            else -> {
                // 其它事件类型仅在对应弹窗打开时产生，当前 Confirm handler 不会收到
            }
        }
    }
}

/** 后台删除凭据，成功后回到凭据列表。 */
private fun SettingsViewModel.deleteGitCredential(credential: GitCredential) {
    viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) { repository.gitCredentialDelete(credential) }
            SnackbarManager.success(context.getString(R.string.settings_git_credential_deleted))
        } catch (error: Exception) {
            SnackbarManager.error(
                context.getString(
                    R.string.settings_git_credential_delete_failed,
                    error.message ?: error.toString(),
                ),
            )
        }
        showGitCredentials()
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
                SnackbarManager.warning(context.getString(R.string.settings_db_config_required))
            } else {
                saveDbUser(toolId, user, password, dbLabel(toolId))
            }
        }
    }
}

/** 数据库名称标签：MySQL / PostgreSQL。 */
private fun SettingsViewModel.dbLabel(toolId: String): String = if (toolId == "mysql") "MySQL" else "PostgreSQL"
