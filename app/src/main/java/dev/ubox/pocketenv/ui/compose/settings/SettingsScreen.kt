package dev.ubox.pocketenv.ui.compose.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.model.Toolbox
import dev.ubox.pocketenv.runtime.TerminalService
import dev.ubox.pocketenv.ui.compose.components.CardDivider
import dev.ubox.pocketenv.ui.compose.components.ListRow
import dev.ubox.pocketenv.ui.compose.components.PageScaffold
import dev.ubox.pocketenv.ui.compose.components.PocketDialog
import dev.ubox.pocketenv.ui.compose.components.SectionCard
import dev.ubox.pocketenv.ui.compose.components.TestTags

/** 设置页：系统 / 环境 / 关于三个 Tab，SSH 分区并入系统页。 */
@Composable
fun SettingsScreen(state: SettingsUiState, callbacks: SettingsCallbacks) {
  Box {
    PageScaffold(title = stringResource(R.string.title_settings), onBack = callbacks::onBack) { padding ->
      Column(Modifier.padding(padding).fillMaxSize()) {
        TabRow(selectedTabIndex = state.tab) {
          TABS.forEachIndexed { index, titleRes ->
            Tab(
                selected = state.tab == index,
                onClick = { callbacks.onSelectTab(index) },
                text = { Text(stringResource(titleRes)) },
            )
          }
        }
        if (state.status.isNotEmpty()) {
          Text(
              text = state.status,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          when (state.tab) {
            0 -> SystemTab(state, callbacks)
            1 -> EnvTab(state, callbacks)
            else -> AboutTab(state, callbacks)
          }
        }
      }
    }
    state.dialog?.let { PocketDialog(it) }
  }
}

private val TABS = listOf(
    R.string.settings_tab_system,
    R.string.settings_tab_env,
    R.string.settings_tab_about,
)

/** Git / Node / Python / Go / MySQL / PostgreSQL 已安装时可配置。 */
private val CONFIGURABLE = setOf("git", "node", "python", "golang", "mysql", "postgres")

@Composable
private fun SystemTab(state: SettingsUiState, callbacks: SettingsCallbacks) {
  SectionCard(title = stringResource(R.string.settings_section_sources)) {
    InfoRow(R.string.settings_row_kernel, state.kernel)
    CardDivider()
    InfoRow(R.string.settings_row_distro, state.distro)
    CardDivider()
    ListRow(
        title = stringResource(R.string.settings_row_apt),
        subtitle = state.mirror,
        modifier = Modifier.testTag(TestTags.settingsRow("apt")),
        onClick = callbacks::onChooseMirror,
    )
  }

  SectionCard(title = stringResource(R.string.ssh_section_title)) {
    SshRows(state, callbacks)
  }

  SectionCard(title = stringResource(R.string.settings_section_permissions)) {
    PermissionRow(
        titleRes = R.string.settings_row_battery,
        descRes = R.string.settings_battery_desc,
        checked = state.battery,
        tag = "battery",
        onClick = callbacks::onBattery,
    )
    CardDivider()
    PermissionRow(
        titleRes = R.string.settings_row_storage,
        descRes = R.string.settings_storage_desc,
        checked = state.storage,
        tag = "storage",
        onClick = callbacks::onStorage,
    )
    CardDivider()
    PermissionRow(
        titleRes = R.string.settings_row_ubuntu,
        descRes = R.string.settings_ubuntu_desc,
        checked = state.ubuntu,
        tag = "ubuntu",
        onClick = callbacks::onUbuntu,
    )
    CardDivider()
    ListRow(
        title = stringResource(R.string.settings_row_backup),
        subtitle = stringResource(R.string.settings_backup_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("backup")),
        onClick = callbacks::onBackup,
    )
    CardDivider()
    ListRow(
        title = stringResource(R.string.settings_row_restore),
        subtitle = stringResource(R.string.settings_restore_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("restore")),
        onClick = callbacks::onRestore,
    )
    CardDivider()
    ListRow(
        title = stringResource(R.string.settings_row_reset),
        subtitle = stringResource(R.string.settings_reset_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("reset")),
        onClick = callbacks::onReset,
    )
  }
}

@Composable
private fun SshRows(state: SettingsUiState, callbacks: SettingsCallbacks) {
  val stateText = when {
    state.sshBusy && state.sshRunning -> stringResource(R.string.ssh_stopping)
    state.sshBusy -> stringResource(R.string.ssh_starting)
    !state.sshInstalled -> stringResource(R.string.ssh_not_installed)
    state.sshRunning -> stringResource(R.string.ssh_running)
    else -> stringResource(R.string.ssh_stopped)
  }
  val action = when {
    !state.sshInstalled -> stringResource(R.string.ssh_install)
    state.sshRunning -> stringResource(R.string.ssh_stop)
    else -> stringResource(R.string.ssh_start)
  }
  ListRow(
      title = stringResource(R.string.ssh_service_row, TerminalService.SSH_PORT),
      subtitle = stateText,
      trailing = {
        TextButton(
            onClick = callbacks::onSshToggle,
            enabled = !state.sshBusy,
            modifier = Modifier.testTag(TestTags.SSH_TOGGLE),
        ) { Text(action) }
      },
      modifier = Modifier.testTag(TestTags.settingsRow("ssh")),
      onClick = callbacks::onSshToggle,
  )
  CardDivider()
  ListItem(
      headlineContent = { Text(stringResource(R.string.ssh_command_row)) },
      supportingContent = {
        SelectionContainer {
          Text(
              text = if (state.sshCommands.isEmpty()) stringResource(R.string.ssh_no_wifi)
              else state.sshCommands.joinToString("\n"),
              style = MaterialTheme.typography.bodySmall,
              fontFamily = FontFamily.Monospace,
          )
        }
      },
      trailingContent = {
        TextButton(onClick = callbacks::onSshCopy) {
          Text(stringResource(R.string.ssh_copy))
        }
      },
      modifier = Modifier.testTag(TestTags.settingsRow("ssh_command"))
          .clickable(onClick = callbacks::onSshCopy),
  )
  CardDivider()
  ListRow(
      title = stringResource(R.string.ssh_add_key_row),
      subtitle = if (state.sshKeyCount > 0)
        stringResource(R.string.ssh_keys_count, state.sshKeyCount)
      else stringResource(R.string.ssh_keys_hint),
      modifier = Modifier.testTag(TestTags.settingsRow("ssh_keys")),
      onClick = callbacks::onSshAddKey,
  )
  CardDivider()
  ListRow(
      title = stringResource(R.string.ssh_password_row),
      subtitle = if (state.sshHasPassword)
        stringResource(R.string.ssh_password_set)
      else stringResource(R.string.ssh_password_unset),
      modifier = Modifier.testTag(TestTags.settingsRow("ssh_password")),
      onClick = callbacks::onSshSetPassword,
  )
  CardDivider()
  ListRow(
      title = stringResource(R.string.ssh_log_row),
      subtitle = stringResource(R.string.ssh_log_desc),
      modifier = Modifier.testTag(TestTags.settingsRow("ssh_log")),
      onClick = callbacks::onSshLog,
  )
  Text(
      text = stringResource(R.string.ssh_vpn_note),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
  )
}

@Composable
private fun EnvTab(state: SettingsUiState, callbacks: SettingsCallbacks) {
  Toolbox.SECTIONS.forEach { section ->
    SectionCard(title = section.title()) {
      section.tools().forEachIndexed { index, tool ->
        if (index > 0) CardDivider()
        ToolRow(
            tool = tool,
            installed = state.installed[tool.id()] == true,
            callbacks = callbacks,
        )
      }
    }
  }
}

@Composable
private fun ToolRow(tool: Toolbox.Tool, installed: Boolean, callbacks: SettingsCallbacks) {
  Column {
    ListRow(
        title = tool.title(),
        subtitle = tool.summary(),
        trailing = {
          TextButton(
              onClick = { callbacks.onToolClick(tool) },
              modifier = Modifier.testTag(TestTags.tool(tool.id())),
          ) {
            Text(
                text = stringResource(
                    if (installed) R.string.settings_installed else R.string.settings_install),
                color = if (installed) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.primary,
            )
          }
        },
        onClick = { callbacks.onToolClick(tool) },
    )
    if (installed && tool.id() in CONFIGURABLE) {
      TextButton(
          onClick = { callbacks.onConfigureTool(tool.id()) },
          modifier = Modifier
              .padding(start = 16.dp)
              .testTag(TestTags.toolConfig(tool.id())),
      ) {
        Text(
            text = stringResource(
                if (tool.id() == "git") R.string.settings_git_config
                else R.string.settings_tool_config),
            color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@Composable
private fun AboutTab(state: SettingsUiState, callbacks: SettingsCallbacks) {
  SectionCard(title = stringResource(R.string.settings_section_intro)) {
    Text(
        text = stringResource(R.string.settings_about_intro),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
    CardDivider()
    ListRow(
        title = stringResource(R.string.settings_row_source),
        subtitle = stringResource(R.string.settings_about_source_repos),
        modifier = Modifier.testTag(TestTags.settingsRow("source")),
        onClick = callbacks::onSourceRepo,
    )
    CardDivider()
    ListRow(
        title = stringResource(R.string.settings_row_feedback),
        subtitle = stringResource(R.string.settings_feedback_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("feedback")),
        onClick = callbacks::onFeedback,
    )
    CardDivider()
    ListRow(
        title = stringResource(R.string.settings_row_version),
        subtitle = state.appVersion,
        modifier = Modifier.testTag(TestTags.settingsRow("version")),
        onClick = callbacks::onCheckUpdate,
    )
  }

  SectionCard(title = stringResource(R.string.settings_section_copyright)) {
    Text(
        text = state.copyright,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
    CardDivider()
    ListRow(
        title = stringResource(R.string.settings_row_license),
        subtitle = stringResource(R.string.settings_license_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("license")),
        onClick = callbacks::onLicense,
    )
    CardDivider()
    ListRow(
        title = stringResource(R.string.settings_row_third_party),
        subtitle = stringResource(R.string.settings_third_party_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("third_party")),
        onClick = callbacks::onThirdParty,
    )
    CardDivider()
    ListRow(
        title = stringResource(R.string.settings_row_contact),
        subtitle = state.contactEmail,
        modifier = Modifier.testTag(TestTags.settingsRow("contact")),
        onClick = callbacks::onContact,
    )
  }
}

@Composable
private fun InfoRow(titleRes: Int, value: String) {
  ListRow(
      title = stringResource(titleRes),
      subtitle = value.ifEmpty { stringResource(R.string.settings_reading) },
  )
}

@Composable
private fun PermissionRow(
    titleRes: Int,
    descRes: Int,
    checked: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
  ListRow(
      title = stringResource(titleRes),
      subtitle = stringResource(descRes),
      trailing = { Switch(checked = checked, onCheckedChange = { onClick() }) },
      modifier = Modifier.testTag(TestTags.settingsRow(tag)),
      onClick = onClick,
  )
}
