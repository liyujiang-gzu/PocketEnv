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

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.AppLanguage
import cn.qqtheme.pocketenv.shared.model.CjkFonts
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.components.ProBadge
import cn.qqtheme.pocketenv.shared.ui.components.ProGuideDialog
import cn.qqtheme.pocketenv.shared.ui.components.SectionHeader
import cn.qqtheme.pocketenv.shared.ui.title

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
    var distroMenu by remember { mutableStateOf(false) }
    SettingsMenu(
        expanded = distroMenu,
        onDismiss = { distroMenu = false },
        choices =
            listOf(
                MenuChoice(DistroActions.UPDATE_INDEX, stringResource(R.string.settings_distro_update_index)),
                MenuChoice(DistroActions.CLEAN_ORPHANS, stringResource(R.string.settings_distro_clean_orphans)),
                MenuChoice(DistroActions.CROSS_VERSION_UPGRADE, stringResource(R.string.settings_distro_cross_upgrade), danger = true),
            ),
        onPick = { key ->
            distroMenu = false
            callbacks.onDistroAction(key)
        },
        anchor = {
            val separator = stringResource(R.string.settings_meta_separator)
            ItemCard(
                title = stringResource(R.string.settings_row_distro),
                subtitle =
                    listOf(state.distro, state.kernel)
                        .filter { it.isNotBlank() }
                        .joinToString(separator)
                        .ifEmpty { stringResource(R.string.settings_reading) },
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
    // GitHub 加速归入根文件系统分区，紧跟软件源之后；可折叠展示加速节点与免责声明
    GithubProxySection(callbacks)
    FontsRow(state, callbacks)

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
            // 已安装的字体点击仅收起菜单，不重复执行安装命令
            if (state.fonts[id] != true) {
                CjkFonts.find(id)?.let(callbacks::onInstallFont)
            }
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

/** GitHub 加速：可折叠，展开显示加速节点与免责声明。 */
@Composable
private fun GithubProxySection(callbacks: SettingsCallbacks) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showNodesGuide by remember { mutableStateOf(false) }
    var showDisclaimer by remember { mutableStateOf(false) }
    CollapsibleServiceRow(
        title = stringResource(R.string.settings_row_github_proxy),
        subtitle = stringResource(R.string.settings_github_proxy_desc),
        rowTag = TestTags.settingsRow("github_proxy"),
        action = { ProBadge() },
        expanded = expanded,
        onToggleExpand = { expanded = !expanded },
    ) {
        ItemCard(
            title = stringResource(R.string.settings_github_proxy_nodes),
            subtitle = stringResource(R.string.settings_github_proxy_nodes_desc),
            trailing = { ProBadge() },
            modifier = Modifier.testTag(TestTags.settingsRow("github_proxy_nodes")),
            onClick = { showNodesGuide = true },
        )
        ItemCard(
            title = stringResource(R.string.settings_github_proxy_disclaimer),
            modifier = Modifier.testTag(TestTags.settingsRow("github_proxy_disclaimer")),
            onClick = { showDisclaimer = true },
        )
    }
    if (showNodesGuide) {
        ProGuideDialog(
            feature = stringResource(R.string.settings_row_github_proxy),
            onDismiss = { showNodesGuide = false },
            onDownload = {
                showNodesGuide = false
                callbacks.onDownloadPro()
            },
        )
    }
    if (showDisclaimer) {
        AlertDialog(
            onDismissRequest = { showDisclaimer = false },
            title = { Text(stringResource(R.string.settings_github_proxy_disclaimer)) },
            text = { Text(stringResource(R.string.settings_github_proxy_disclaimer_text)) },
            confirmButton = {
                TextButton(onClick = { showDisclaimer = false }) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            },
            modifier = Modifier.testTag("github_proxy_disclaimer_dialog"),
        )
    }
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
