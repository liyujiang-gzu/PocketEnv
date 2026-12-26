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

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.ContentCard
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning

/** 网络服务分区 key：参与环境页折叠与手风琴互斥，与工具目录共用同一 key。 */
internal const val NETWORK_SECTION_KEY = Toolbox.SECTION_NETWORK_KEY

/** SSH 服务行 key：用于搜索命中与渲染筛选。 */
internal const val NETWORK_SSH_KEY = "ssh"

/** FTP 服务行 key：用于搜索命中与渲染筛选。 */
internal const val NETWORK_FTP_KEY = "ftp"

/** HTTP 服务行 key：复用工具目录的 nginx 条目，详情配置仍走 ToolCard。 */
internal const val NETWORK_HTTP_KEY = "http"

/** 内网穿透服务行 key：用于搜索命中与渲染筛选。 */
internal const val NETWORK_FRP_KEY = "frp"

/** FTP 标准控制端口（占位服务用，未实装）。 */
internal const val FTP_PORT = 21

/** 网络服务分区内可搜索的四条服务行。 */
internal fun networkServiceCards(context: Context): List<FilterCard> =
    listOf(
        FilterCard(
            key = NETWORK_SSH_KEY,
            title = context.getString(R.string.ssh_service_row, SshApi.SSH_PORT),
            summary = context.getString(R.string.ssh_not_installed),
            matchKeys = listOf(NETWORK_SSH_KEY),
        ),
        FilterCard(
            key = NETWORK_FTP_KEY,
            title = context.getString(R.string.ftp_service_row, FTP_PORT),
            summary = context.getString(R.string.ftp_not_installed),
            matchKeys = listOf(NETWORK_FTP_KEY),
        ),
        FilterCard(
            key = NETWORK_HTTP_KEY,
            title = context.getString(R.string.tool_nginx_title),
            summary = context.getString(R.string.tool_nginx_summary),
            matchKeys = listOf("http", "nginx"),
        ),
        FilterCard(
            key = NETWORK_FRP_KEY,
            title = context.getString(R.string.frp_service_row),
            summary = context.getString(R.string.frp_not_installed),
            matchKeys = listOf(NETWORK_FRP_KEY),
        ),
    )

/** 按搜索命中渲染 SSH / FTP / HTTP(nginx) / frp 服务行。 */
@Composable
internal fun NetworkServiceRows(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
    showSsh: Boolean,
    showFtp: Boolean,
    showHttp: Boolean,
    showFrp: Boolean,
) {
    if (showSsh) {
        SshRows(state, callbacks)
    }
    if (showFtp) {
        FtpRows()
    }
    if (showHttp) {
        val nginx = Toolbox.require("nginx")
        ToolCard(nginx, state.installed[nginx.id()] == true, state, callbacks)
    }
    if (showFrp) {
        FrpRows()
    }
}

@Composable
private fun SshRows(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    var sshExpanded by rememberSaveable { mutableStateOf(false) }
    val stateText =
        when {
            state.sshBusy && state.sshRunning -> stringResource(R.string.ssh_stopping)
            state.sshBusy -> stringResource(R.string.ssh_starting)
            !state.sshInstalled -> stringResource(R.string.ssh_not_installed)
            state.sshRunning -> stringResource(R.string.ssh_running)
            else -> stringResource(R.string.ssh_stopped)
        }
    val action =
        when {
            !state.sshInstalled -> stringResource(R.string.ssh_install)
            state.sshRunning -> stringResource(R.string.ssh_stop)
            else -> stringResource(R.string.ssh_start)
        }
    ItemCard(
        title = stringResource(R.string.ssh_service_row, SshApi.SSH_PORT),
        subtitle = stateText,
        trailing = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = callbacks::onSshToggle,
                    enabled = !state.sshBusy,
                    modifier = Modifier.testTag(TestTags.SSH_TOGGLE),
                ) { Text(action, color = if (state.sshRunning) LocalPocketWarning.current else MaterialTheme.colorScheme.primary) }
                Icon(
                    imageVector = if (sshExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        modifier = Modifier.testTag(TestTags.settingsRow("ssh")),
        onClick = { sshExpanded = !sshExpanded },
    )
    if (sshExpanded) {
        ContentCard {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag(TestTags.settingsRow("ssh_command"))
                        .clickable(onClick = callbacks::onSshCopy),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ssh_command_row),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    SelectionContainer {
                        Text(
                            text =
                                if (state.sshCommands.isEmpty()) {
                                    stringResource(R.string.ssh_no_wifi)
                                } else {
                                    state.sshCommands.joinToString("\n")
                                },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(onClick = callbacks::onSshCopy) {
                    Text(stringResource(R.string.ssh_copy))
                }
            }
        }
        ItemCard(
            title = stringResource(R.string.ssh_add_key_row),
            subtitle =
                if (state.sshKeyCount > 0) {
                    stringResource(R.string.ssh_keys_count, state.sshKeyCount)
                } else {
                    stringResource(R.string.ssh_keys_hint)
                },
            modifier = Modifier.testTag(TestTags.settingsRow("ssh_keys")),
            onClick = callbacks::onSshAddKey,
        )
        ItemCard(
            title = stringResource(R.string.ssh_password_row),
            subtitle =
                if (state.sshHasPassword) {
                    stringResource(R.string.ssh_password_set)
                } else {
                    stringResource(R.string.ssh_password_unset)
                },
            modifier = Modifier.testTag(TestTags.settingsRow("ssh_password")),
            onClick = callbacks::onSshSetPassword,
        )
        ItemCard(
            title = stringResource(R.string.ssh_log_row),
            subtitle = stringResource(R.string.ssh_log_desc),
            modifier = Modifier.testTag(TestTags.settingsRow("ssh_log")),
            onClick = callbacks::onSshLog,
        )
        Text(
            text = stringResource(R.string.ssh_vpn_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/** FTP 服务占位：对齐 SSH 服务设计，安装与展开后的条目点击均提示「开发中，敬请期待」。 */
@Composable
private fun FtpRows() {
    val comingSoon = stringResource(R.string.tool_coming_soon)
    var ftpExpanded by rememberSaveable { mutableStateOf(false) }
    ItemCard(
        title = stringResource(R.string.ftp_service_row, FTP_PORT),
        subtitle = stringResource(R.string.ftp_not_installed),
        trailing = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { SnackbarManager.info(comingSoon) },
                    modifier = Modifier.testTag(TestTags.FTP_TOGGLE),
                ) { Text(stringResource(R.string.ssh_install), color = MaterialTheme.colorScheme.primary) }
                Icon(
                    imageVector = if (ftpExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        modifier = Modifier.testTag(TestTags.settingsRow("ftp")),
        onClick = { ftpExpanded = !ftpExpanded },
    )
    if (ftpExpanded) {
        ItemCard(
            title = stringResource(R.string.ftp_command_row),
            subtitle = stringResource(R.string.ftp_command_desc),
            modifier = Modifier.testTag(TestTags.settingsRow("ftp_command")),
            onClick = { SnackbarManager.info(comingSoon) },
        )
        ItemCard(
            title = stringResource(R.string.ftp_account_row),
            subtitle = stringResource(R.string.ftp_account_desc),
            modifier = Modifier.testTag(TestTags.settingsRow("ftp_account")),
            onClick = { SnackbarManager.info(comingSoon) },
        )
        ItemCard(
            title = stringResource(R.string.ftp_log_row),
            subtitle = stringResource(R.string.ftp_log_desc),
            modifier = Modifier.testTag(TestTags.settingsRow("ftp_log")),
            onClick = { SnackbarManager.info(comingSoon) },
        )
    }
}

/** 内网穿透服务占位壳（基于 frp）：对齐 FTP 服务，安装与展开条目点击均提示「开发中，敬请期待」。 */
@Composable
private fun FrpRows() {
    val comingSoon = stringResource(R.string.tool_coming_soon)
    var frpExpanded by rememberSaveable { mutableStateOf(false) }
    ItemCard(
        title = stringResource(R.string.frp_service_row),
        subtitle = stringResource(R.string.frp_not_installed),
        trailing = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { SnackbarManager.info(comingSoon) },
                    modifier = Modifier.testTag(TestTags.FRP_TOGGLE),
                ) { Text(stringResource(R.string.ssh_install), color = MaterialTheme.colorScheme.primary) }
                Icon(
                    imageVector = if (frpExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        modifier = Modifier.testTag(TestTags.settingsRow("frp")),
        onClick = { frpExpanded = !frpExpanded },
    )
    if (frpExpanded) {
        ItemCard(
            title = stringResource(R.string.frp_config_row),
            subtitle = stringResource(R.string.frp_config_desc),
            modifier = Modifier.testTag(TestTags.settingsRow("frp_config")),
            onClick = { SnackbarManager.info(comingSoon) },
        )
        ItemCard(
            title = stringResource(R.string.frp_status_row),
            subtitle = stringResource(R.string.frp_status_desc),
            modifier = Modifier.testTag(TestTags.settingsRow("frp_status")),
            onClick = { SnackbarManager.info(comingSoon) },
        )
        ItemCard(
            title = stringResource(R.string.frp_log_row),
            subtitle = stringResource(R.string.frp_log_desc),
            modifier = Modifier.testTag(TestTags.settingsRow("frp_log")),
            onClick = { SnackbarManager.info(comingSoon) },
        )
    }
}
