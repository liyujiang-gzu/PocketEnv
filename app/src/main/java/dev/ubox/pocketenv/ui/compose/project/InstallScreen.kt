package dev.ubox.pocketenv.ui.compose.project

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.runtime.RootfsDownloader
import dev.ubox.pocketenv.ui.compose.components.PageScaffold
import dev.ubox.pocketenv.ui.compose.components.PocketDialog
import dev.ubox.pocketenv.ui.compose.components.TestTags

/** 首次安装向导：选源 →（可选备份提醒）→ 下载/解压 → 成功进项目台。 */
@Composable
fun InstallScreen(state: InstallUiState, callbacks: InstallCallbacks) {
  Box {
    PageScaffold(title = stringResource(R.string.project_install_title)) { padding ->
      Column(
          modifier = Modifier
              .padding(padding)
              .verticalScroll(rememberScrollState())
              .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        when (state.phase) {
          InstallPhase.SOURCE, InstallPhase.BACKUP -> SourcePicker(callbacks)
          InstallPhase.RUNNING -> RunningContent(state)
          InstallPhase.FAILED -> FailedContent(state, callbacks)
        }
      }
    }
    state.dialog?.let { PocketDialog(it) }
  }
}

@Composable
private fun SourcePicker(callbacks: InstallCallbacks) {
  val context = LocalContext.current
  val sources = RootfsDownloader.SOURCES
  val customIndex = sources.size
  var selected by rememberSaveable { mutableIntStateOf(0) }
  var customUrl by rememberSaveable { mutableStateOf("") }
  var customError by rememberSaveable { mutableStateOf(false) }

  Text(
      text = stringResource(R.string.project_mirror_pick_title),
      style = MaterialTheme.typography.bodyMedium,
  )
  sources.forEachIndexed { index, source ->
    SourceRow(
        label = source.name(context),
        selected = selected == index,
        tag = TestTags.source(index),
        onClick = {
          selected = index
          customError = false
        },
    )
  }
  SourceRow(
      label = stringResource(R.string.project_mirror_custom),
      selected = selected == customIndex,
      tag = TestTags.source(customIndex),
      onClick = { selected = customIndex },
  )
  if (selected == customIndex) {
    Text(
        text = stringResource(R.string.project_mirror_custom_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = customUrl,
        onValueChange = {
          customUrl = it
          customError = false
        },
        placeholder = { Text("https://…/ubuntu-base-24.04-base-arm64.tar.gz") },
        singleLine = true,
        isError = customError,
        modifier = Modifier.fillMaxWidth().testTag(TestTags.INSTALL_CUSTOM_URL),
    )
    if (customError) {
      Text(
          text = stringResource(R.string.project_mirror_custom_required),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag(TestTags.INSTALL_CUSTOM_ERROR),
      )
    }
  }

  Row(
      modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
      horizontalArrangement = Arrangement.End,
  ) {
    TextButton(
        onClick = callbacks::onCancelInstall,
        modifier = Modifier.testTag(TestTags.INSTALL_CANCEL),
    ) { Text(stringResource(R.string.dialog_cancel)) }
    Button(
        onClick = {
          if (selected == customIndex && customUrl.trim().isEmpty()) {
            customError = true
          } else {
            callbacks.onStartInstall(
                selected,
                if (selected == customIndex) customUrl.trim() else "",
            )
          }
        },
        modifier = Modifier.testTag(TestTags.INSTALL_NEXT),
    ) { Text(stringResource(R.string.project_download_install)) }
  }
}

@Composable
private fun SourceRow(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
  Row(
      modifier = Modifier.fillMaxWidth().testTag(tag).clickable(onClick = onClick),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    RadioButton(selected = selected, onClick = onClick)
    Text(label, modifier = Modifier.padding(start = 8.dp))
  }
}

@Composable
private fun RunningContent(state: InstallUiState) {
  Column(
      modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(state.status, style = MaterialTheme.typography.bodyMedium)
    LinearProgressIndicator(
        progress = { state.progress },
        modifier = Modifier.fillMaxWidth().testTag(TestTags.INSTALL_PROGRESS),
    )
  }
}

@Composable
private fun FailedContent(state: InstallUiState, callbacks: InstallCallbacks) {
  Column(
      modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
        text = state.status,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
    Button(
        onClick = callbacks::onRetryInstall,
        modifier = Modifier.testTag(TestTags.INSTALL_RETRY),
    ) { Text(stringResource(R.string.project_retry)) }
  }
}
