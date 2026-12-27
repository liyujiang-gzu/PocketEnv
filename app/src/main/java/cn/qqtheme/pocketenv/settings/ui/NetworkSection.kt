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
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.ContentCard
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning

/** 网络服务分区 key：参与环境页折叠与手风琴互斥，与工具目录共用同一 key。 */
internal const val NETWORK_SECTION_KEY = Toolbox.SECTION_NETWORK_KEY

/** 远程登录行 key：用于搜索命中与渲染筛选。 */
internal const val NETWORK_SSH_KEY = "ssh"

/** 文件传输行 key：用于搜索命中与渲染筛选。 */
internal const val NETWORK_FTP_KEY = "ftp"

/** 万维网行 key：HTTP 服务（nginx），详情含配置表单与日志。 */
internal const val NETWORK_HTTP_KEY = "http"

/** 内网穿透行 key：用于搜索命中与渲染筛选。 */
internal const val NETWORK_FRP_KEY = "frp"

/** 服务副标题里的进程名：与 guest 内实际守护进程一致，不做翻译。 */
private const val PROCESS_SSHD = "sshd"
private const val PROCESS_VSFTPD = "vsftpd"
private const val PROCESS_NGINX = "nginx"
private const val PROCESS_FRPC = "frpc"

/** 网络服务分区内可搜索的四条服务行。 */
internal fun networkServiceCards(context: Context): List<FilterCard> =
    listOf(
        FilterCard(
            key = NETWORK_SSH_KEY,
            title = context.getString(R.string.ssh_service_row),
            summary = context.getString(R.string.ssh_not_installed),
            matchKeys = listOf(NETWORK_SSH_KEY),
        ),
        FilterCard(
            key = NETWORK_FTP_KEY,
            title = context.getString(R.string.ftp_service_row),
            summary = context.getString(R.string.ftp_not_installed),
            matchKeys = listOf(NETWORK_FTP_KEY),
        ),
        FilterCard(
            key = NETWORK_HTTP_KEY,
            title = context.getString(R.string.http_service_row),
            summary = context.getString(R.string.http_not_installed),
            matchKeys = listOf("http", "nginx"),
        ),
        FilterCard(
            key = NETWORK_FRP_KEY,
            title = context.getString(R.string.frp_service_row),
            summary = context.getString(R.string.frp_not_installed),
            matchKeys = listOf(NETWORK_FRP_KEY),
        ),
    )

/** 按搜索命中渲染远程登录 / 文件传输 / 万维网 / 内网穿透服务行。 */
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
        HttpRows(state, callbacks)
    }
    if (showFrp) {
        FrpRows()
    }
}

/**
 * 可折叠服务行（网络服务区共用）：父卡承载标题、副标题、行尾动作与展开箭头；
 * 展开时父卡背景加深一档、子项整体缩进，以示层级区分。
 *
 * @param action 行尾动作按钮（安装/卸载/启停等），自带测试标签与点击行为
 * @param children 展开后显示的子项，缩进渲染
 */
@Composable
internal fun CollapsibleServiceRow(
    title: String,
    subtitle: String,
    rowTag: String,
    action: @Composable () -> Unit,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    children: @Composable () -> Unit,
) {
    val containerColor =
        if (expanded) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    Card(
        onClick = onToggleExpand,
        modifier = Modifier.fillMaxWidth().testTag(rowTag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                action()
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
    if (expanded) {
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            children()
        }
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
            !state.sshInstalled -> stringResource(R.string.network_not_installed)
            state.sshRunning -> stringResource(R.string.ssh_running)
            else -> stringResource(R.string.ssh_stopped)
        }
    val action =
        when {
            !state.sshInstalled -> stringResource(R.string.ssh_install)
            state.sshRunning -> stringResource(R.string.ssh_stop)
            else -> stringResource(R.string.ssh_start)
        }
    CollapsibleServiceRow(
        title = stringResource(R.string.ssh_service_row),
        subtitle = stringResource(R.string.network_service_subtitle, PROCESS_SSHD, stateText),
        rowTag = TestTags.settingsRow("ssh"),
        action = {
            TextButton(
                onClick = callbacks::onSshToggle,
                enabled = !state.sshBusy,
                modifier = Modifier.testTag(TestTags.SSH_TOGGLE),
            ) { Text(action, color = if (state.sshRunning) LocalPocketWarning.current else MaterialTheme.colorScheme.primary) }
        },
        expanded = sshExpanded,
        onToggleExpand = { sshExpanded = !sshExpanded },
    ) {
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

/** 万维网服务（nginx）：未装显示安装，已装显示卸载；展开后提供配置表单与日志。 */
@Composable
private fun HttpRows(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    val nginx = Toolbox.require("nginx")
    val installed = state.installed[nginx.id()] == true
    var httpExpanded by rememberSaveable { mutableStateOf(false) }
    val stateText = if (installed) stringResource(R.string.http_installed) else stringResource(R.string.network_not_installed)
    val comingSoon = stringResource(R.string.tool_coming_soon)
    CollapsibleServiceRow(
        title = stringResource(R.string.http_service_row),
        subtitle = stringResource(R.string.network_service_subtitle, PROCESS_NGINX, stateText),
        rowTag = TestTags.settingsRow("http"),
        action = {
            if (installed) {
                UninstallAction(nginx, callbacks)
            } else {
                InstallAction(nginx, installed = false, callbacks, comingSoon)
            }
        },
        expanded = httpExpanded,
        onToggleExpand = { httpExpanded = !httpExpanded },
    ) {
        ItemCard(
            title = stringResource(R.string.http_config_row),
            subtitle = stringResource(R.string.http_config_desc),
            modifier = Modifier.testTag(TestTags.settingsRow("http_config")),
            onClick = callbacks::onHttpConfig,
        )
        ItemCard(
            title = stringResource(R.string.http_log_row),
            subtitle = stringResource(R.string.http_log_desc),
            modifier = Modifier.testTag(TestTags.settingsRow("http_log")),
            onClick = callbacks::onHttpLog,
        )
    }
}

/** 文件传输服务占位：对齐远程登录设计，安装与展开后的条目点击均提示「开发中，敬请期待」。 */
@Composable
private fun FtpRows() =
    PlaceholderServiceRows(
        rowKey = "ftp",
        title = stringResource(R.string.ftp_service_row),
        subtitle = stringResource(R.string.network_service_subtitle, PROCESS_VSFTPD, stringResource(R.string.network_not_installed)),
        toggleTag = TestTags.FTP_TOGGLE,
        rows =
            listOf(
                PlaceholderRow(R.string.ftp_command_row, R.string.ftp_command_desc, "ftp_command"),
                PlaceholderRow(R.string.ftp_account_row, R.string.ftp_account_desc, "ftp_account"),
                PlaceholderRow(R.string.ftp_log_row, R.string.ftp_log_desc, "ftp_log"),
            ),
    )

/** 内网穿透服务占位壳（基于 frp）：对齐文件传输服务，安装与展开条目点击均提示「开发中，敬请期待」。 */
@Composable
private fun FrpRows() =
    PlaceholderServiceRows(
        rowKey = "frp",
        title = stringResource(R.string.frp_service_row),
        subtitle = stringResource(R.string.network_service_subtitle, PROCESS_FRPC, stringResource(R.string.network_not_installed)),
        toggleTag = TestTags.FRP_TOGGLE,
        rows =
            listOf(
                PlaceholderRow(R.string.frp_config_row, R.string.frp_config_desc, "frp_config"),
                PlaceholderRow(R.string.frp_status_row, R.string.frp_status_desc, "frp_status"),
                PlaceholderRow(R.string.frp_log_row, R.string.frp_log_desc, "frp_log"),
            ),
    )

/** 占位服务分区通用壳：一行卡 + 展开后若干条目，安装/条目点击均提示「开发中」。 */
@Composable
private fun PlaceholderServiceRows(
    rowKey: String,
    title: String,
    subtitle: String,
    toggleTag: String,
    rows: List<PlaceholderRow>,
) {
    val comingSoon = stringResource(R.string.tool_coming_soon)
    var expanded by rememberSaveable { mutableStateOf(false) }
    CollapsibleServiceRow(
        title = title,
        subtitle = subtitle,
        rowTag = TestTags.settingsRow(rowKey),
        action = {
            TextButton(
                onClick = { SnackbarManager.info(comingSoon) },
                modifier = Modifier.testTag(toggleTag),
            ) { Text(stringResource(R.string.ssh_install), color = MaterialTheme.colorScheme.primary) }
        },
        expanded = expanded,
        onToggleExpand = { expanded = !expanded },
    ) {
        rows.forEach { row ->
            ItemCard(
                title = stringResource(row.title),
                subtitle = stringResource(row.subtitle),
                modifier = Modifier.testTag(TestTags.settingsRow(row.key)),
                onClick = { SnackbarManager.info(comingSoon) },
            )
        }
    }
}

/** 占位服务分区展开后的子条目：标题/说明资源与测试 key。 */
private data class PlaceholderRow(
    @StringRes val title: Int,
    @StringRes val subtitle: Int,
    val key: String,
)
