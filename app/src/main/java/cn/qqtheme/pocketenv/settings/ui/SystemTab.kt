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

import android.text.format.Formatter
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
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.shared.model.AppLanguage
import cn.qqtheme.pocketenv.shared.model.CjkFonts
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.ContentCard
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.components.ProBadge
import cn.qqtheme.pocketenv.shared.ui.components.ProGuideDialog
import cn.qqtheme.pocketenv.shared.ui.components.SectionHeader
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning
import cn.qqtheme.pocketenv.shared.ui.title

/** FTP 标准控制端口（占位服务用，未实装）。 */
private const val FTP_PORT = 21

@Composable
internal fun SystemTab(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    // 通用偏好（主题、界面语言、熄屏保活）放在首位；系统信息、权限等紧随其后
    SectionHeader(stringResource(R.string.settings_section_general))
    var themeMenu by remember { mutableStateOf(false) }
    SettingsMenu(
        expanded = themeMenu,
        onDismiss = { themeMenu = false },
        choices =
            listOf(
                MenuChoice(ThemeMode.DARK.name, stringResource(R.string.settings_theme_dark), selected = state.themeMode == ThemeMode.DARK),
                MenuChoice(ThemeMode.LIGHT.name, stringResource(R.string.settings_theme_light), selected = state.themeMode == ThemeMode.LIGHT),
                MenuChoice(ThemeMode.SYSTEM.name, stringResource(R.string.settings_theme_follow_system), selected = state.themeMode == ThemeMode.SYSTEM),
            ),
        onPick = { key ->
            themeMenu = false
            callbacks.onSelectTheme(ThemeMode.valueOf(key))
        },
        anchor = {
            ItemCard(
                title = stringResource(R.string.settings_theme_row),
                subtitle = stringResource(themeLabelRes(state.themeMode)),
                modifier = Modifier.testTag(TestTags.settingsRow("theme")),
                onClick = { themeMenu = true },
            )
        },
    )
    var languageMenu by remember { mutableStateOf(false) }
    SettingsMenu(
        expanded = languageMenu,
        onDismiss = { languageMenu = false },
        choices =
            listOf(
                MenuChoice(AppLanguage.ZH.name, stringResource(R.string.settings_language_zh), selected = state.language == AppLanguage.ZH),
                MenuChoice(AppLanguage.EN.name, stringResource(R.string.settings_language_en), selected = state.language == AppLanguage.EN),
                MenuChoice(AppLanguage.SYSTEM.name, stringResource(R.string.settings_language_follow_system), selected = state.language == AppLanguage.SYSTEM),
            ),
        onPick = { key ->
            languageMenu = false
            callbacks.onSelectLanguage(AppLanguage.valueOf(key))
        },
        anchor = {
            ItemCard(
                title = stringResource(R.string.settings_language_row),
                subtitle = stringResource(languageLabelRes(state.language)),
                modifier = Modifier.testTag(TestTags.settingsRow("language")),
                onClick = { languageMenu = true },
            )
        },
    )
    PermissionCard(
        titleRes = R.string.settings_keep_awake,
        descRes = R.string.settings_keep_awake_desc,
        checked = state.keepAwake,
        tag = "keep_awake",
        onClick = callbacks::onKeepAwakeToggle,
    )

    SectionHeader(stringResource(R.string.settings_section_sources))
    InfoCard(R.string.settings_row_kernel, state.kernel)
    var distroMenu by remember { mutableStateOf(false) }
    SettingsMenu(
        expanded = distroMenu,
        onDismiss = { distroMenu = false },
        choices =
            listOf(
                MenuChoice(DistroActions.UPDATE_INDEX, stringResource(R.string.settings_distro_update_index)),
                MenuChoice(DistroActions.SECURITY_UPGRADE, stringResource(R.string.settings_distro_security_upgrade)),
                MenuChoice(DistroActions.CLEAN_ORPHANS, stringResource(R.string.settings_distro_clean_orphans)),
                MenuChoice(DistroActions.CROSS_VERSION_UPGRADE, stringResource(R.string.settings_distro_cross_upgrade), danger = true),
            ),
        onPick = { key ->
            distroMenu = false
            callbacks.onDistroAction(key)
        },
        anchor = {
            ItemCard(
                title = stringResource(R.string.settings_row_distro),
                subtitle = state.distro.ifEmpty { stringResource(R.string.settings_reading) },
                trailing = {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                modifier = Modifier.testTag(TestTags.settingsRow("distro")),
                onClick = { distroMenu = true },
            )
        },
    )
    var aptMenu by remember { mutableStateOf(false) }
    SettingsMenu(
        expanded = aptMenu,
        onDismiss = { aptMenu = false },
        choices = mirrorChoices(MirrorKinds.APT, state, LocalContext.current),
        onPick = { id ->
            aptMenu = false
            callbacks.onPickMirror(MirrorKinds.APT, id)
        },
        anchor = {
            ItemCard(
                title = stringResource(R.string.settings_row_apt),
                subtitle = state.mirror,
                modifier = Modifier.testTag(TestTags.settingsRow("apt")),
                onClick = { aptMenu = true },
            )
        },
    )
    FontsRow(state, callbacks)

    SectionHeader(stringResource(R.string.ssh_section_title))
    // GitHub 代理为网络访问分区首项，置于 SSH 服务之前
    ProPlaceholderRow(
        titleRes = R.string.settings_row_github_proxy,
        subtitleRes = R.string.settings_github_proxy_desc,
        tag = "github_proxy",
        featureRes = R.string.settings_row_github_proxy,
        onDownloadPro = callbacks::onDownloadPro,
    )
    SshRows(state, callbacks)
    FtpRows()

    SectionHeader(stringResource(R.string.settings_section_permissions))
    PermissionCard(
        titleRes = R.string.project_permissions_notification,
        descRes = R.string.settings_notification_desc,
        checked = state.notification,
        tag = "notification",
        onClick = callbacks::onNotification,
    )
    PermissionCard(
        titleRes = R.string.project_permissions_battery,
        descRes = R.string.settings_battery_desc,
        checked = state.battery,
        tag = "battery",
        onClick = callbacks::onBattery,
    )
    PermissionCard(
        titleRes = R.string.project_permissions_ubuntu,
        descRes = R.string.settings_ubuntu_desc,
        checked = state.ubuntu,
        tag = "ubuntu",
        onClick = callbacks::onUbuntu,
    )

    SectionHeader(stringResource(R.string.settings_section_data))
    // 固定宿主备份目录：必选、不可编辑，备份与导入/导出共用；右侧显示外置存储可用/总空间
    val storageContext = LocalContext.current
    val storageSpace = remember { StorageBridge.externalSpace(storageContext, storageContext.getExternalFilesDir(null)) }
    ItemCard(
        title = stringResource(R.string.settings_backup_dir),
        subtitle = stringResource(R.string.settings_backup_dir_desc, StorageBridge.BACKUP_DIR_PATH),
        trailing = {
            Text(
                text =
                    if (storageSpace.available) {
                        Formatter.formatFileSize(storageContext, storageSpace.free) +
                            " / " +
                            Formatter.formatFileSize(storageContext, storageSpace.total)
                    } else {
                        stringResource(R.string.settings_backup_storage_unavailable)
                    },
                color = if (storageSpace.available) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        },
        modifier = Modifier.testTag(TestTags.settingsRow("backup_dir")),
    )
    ItemCard(
        title = stringResource(R.string.settings_row_backup),
        subtitle = stringResource(R.string.settings_backup_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("backup")),
        onClick = callbacks::onBackup,
    )
    ItemCard(
        title = stringResource(R.string.settings_row_restore),
        subtitle = stringResource(R.string.settings_restore_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("restore")),
        onClick = callbacks::onRestore,
    )
    // 破坏性操作压轴，error 色标题提示风险
    ItemCard(
        title = stringResource(R.string.settings_row_reset),
        subtitle = stringResource(R.string.settings_reset_desc),
        titleColor = MaterialTheme.colorScheme.error,
        modifier = Modifier.testTag(TestTags.settingsRow("reset")),
        onClick = callbacks::onReset,
    )
}

/** Pro 专属占位：行尾 PRO 徽标，点击弹专业版引导，不展开任何菜单。 */
@Composable
private fun ProPlaceholderRow(
    titleRes: Int,
    subtitleRes: Int,
    tag: String,
    featureRes: Int,
    onDownloadPro: () -> Unit,
) {
    var showGuide by remember { mutableStateOf(false) }
    ItemCard(
        title = stringResource(titleRes),
        subtitle = stringResource(subtitleRes),
        trailing = { ProBadge() },
        modifier = Modifier.testTag(TestTags.settingsRow(tag)),
        onClick = { showGuide = true },
    )
    if (showGuide) {
        ProGuideDialog(
            feature = stringResource(featureRes),
            onDismiss = { showGuide = false },
            onDownload = {
                showGuide = false
                onDownloadPro()
            },
        )
    }
}

@Composable
private fun FontsRow(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    val context = LocalContext.current
    var fontMenu by remember { mutableStateOf(false) }
    SettingsMenu(
        expanded = fontMenu,
        onDismiss = { fontMenu = false },
        choices = fontChoices(state, context),
        onPick = { id ->
            fontMenu = false
            CjkFonts.find(id)?.let(callbacks::onInstallFont)
        },
        anchor = {
            ItemCard(
                title = stringResource(R.string.settings_row_fonts),
                subtitle = fontSubtitle(state, context),
                onClick = { fontMenu = true },
                modifier = Modifier.testTag(TestTags.settingsRow("fonts")),
            )
        },
    )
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

@Composable
private fun InfoCard(
    titleRes: Int,
    value: String,
) {
    ItemCard(
        title = stringResource(titleRes),
        subtitle = value.ifEmpty { stringResource(R.string.settings_reading) },
    )
}

/** 主题模式的行上当前值文案。 */
internal fun themeLabelRes(mode: ThemeMode): Int =
    when (mode) {
        ThemeMode.DARK -> R.string.settings_theme_dark
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.SYSTEM -> R.string.settings_theme_follow_system
    }

internal fun languageLabelRes(language: AppLanguage): Int =
    when (language) {
        AppLanguage.ZH -> R.string.settings_language_zh
        AppLanguage.EN -> R.string.settings_language_en
        AppLanguage.SYSTEM -> R.string.settings_language_follow_system
    }

@Composable
private fun PermissionCard(
    titleRes: Int,
    descRes: Int,
    checked: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    ItemCard(
        title = stringResource(titleRes),
        subtitle = stringResource(descRes),
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = { onClick() },
                modifier = Modifier.padding(start = 8.dp).scale(0.8f),
            )
        },
        modifier = Modifier.testTag(TestTags.settingsRow(tag)),
        onClick = onClick,
    )
}
