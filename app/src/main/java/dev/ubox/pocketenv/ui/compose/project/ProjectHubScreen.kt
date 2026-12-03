package dev.ubox.pocketenv.ui.compose.project

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.model.Projects
import dev.ubox.pocketenv.model.Toolbox
import dev.ubox.pocketenv.ui.compose.components.ContentCard
import dev.ubox.pocketenv.ui.compose.components.EmptyState
import dev.ubox.pocketenv.ui.compose.components.ItemCard
import dev.ubox.pocketenv.ui.compose.components.PageScaffold
import dev.ubox.pocketenv.ui.compose.components.PocketDialog
import dev.ubox.pocketenv.ui.compose.components.SectionHeader
import dev.ubox.pocketenv.ui.compose.components.TestTags
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme

/** 项目台：工作区入口 + 项目卡片列表 + 顶栏菜单；弹窗统一由 [ProjectUiState.dialog] 驱动。 */
@Composable
fun ProjectHubScreen(state: ProjectUiState, callbacks: ProjectHubCallbacks) {
  Box {
    PageScaffold(
        title = stringResource(R.string.project_title),
        actions = { HubOverflowMenu(callbacks) },
    ) { padding ->
      LazyColumn(
          modifier = Modifier.padding(padding),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        item { SectionHeader(stringResource(R.string.project_workspace_label)) }
        item {
          ItemCard(
              title = state.workspace,
              subtitle = stringResource(R.string.project_workspace_hint),
              modifier = Modifier.testTag(TestTags.HUB_WORKSPACE),
              onClick = callbacks::onEditWorkspace,
          )
        }

        item {
          SectionHeader(
              title = stringResource(R.string.project_section_projects),
              action = {
                Row {
                  TextButton(
                      onClick = callbacks::onCloneProject,
                      modifier = Modifier.testTag(TestTags.HUB_CLONE),
                  ) { Text(stringResource(R.string.project_clone)) }
                  TextButton(
                      onClick = callbacks::onNewProject,
                      modifier = Modifier.testTag(TestTags.HUB_NEW),
                  ) { Text(stringResource(R.string.project_new)) }
                }
              },
          )
        }
        when {
          state.loading -> item {
            ContentCard {
              Text(
                  text = stringResource(R.string.project_loading),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          state.scanError != null -> item {
            ContentCard {
              Text(
                  text = stringResource(R.string.project_scan_failed, state.scanError.orEmpty()),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.error,
              )
            }
          }
          state.projects.isEmpty() -> item {
            ContentCard(contentPadding = PaddingValues()) {
              EmptyState(
                  text = stringResource(R.string.project_empty),
                  actionLabel = stringResource(R.string.project_open_terminal),
                  onAction = callbacks::onOpenTerminal,
                  modifier = Modifier.padding(16.dp).testTag(TestTags.HUB_EMPTY),
              )
            }
          }
          else -> items(state.projects, key = { it.name() }) { project ->
            ItemCard(
                title = project.name(),
                subtitle = project.type(),
                modifier = Modifier.testTag(TestTags.project(project.name())),
                onClick = { callbacks.onProjectClick(project) },
            )
          }
        }
      }
    }

    state.dialog?.let { PocketDialog(it) }
  }
}

@Composable
private fun HubOverflowMenu(callbacks: ProjectHubCallbacks) {
  var expanded by remember { mutableStateOf(false) }
  Box {
    IconButton(
        onClick = { expanded = true },
        modifier = Modifier.testTag(TestTags.HUB_MENU),
    ) {
      Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.menu_more))
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      DropdownMenuItem(
          text = { Text(stringResource(R.string.menu_settings)) },
          onClick = {
            expanded = false
            callbacks.onOpenSettings()
          },
      )
      DropdownMenuItem(
          text = { Text(stringResource(R.string.project_open_terminal)) },
          onClick = {
            expanded = false
            callbacks.onOpenTerminal()
          },
      )
      DropdownMenuItem(
          text = { Text(stringResource(R.string.terminal_menu_restart)) },
          onClick = {
            expanded = false
            callbacks.onRestartEnvironment()
          },
      )
      DropdownMenuItem(
          text = { Text(stringResource(R.string.terminal_menu_exit)) },
          onClick = {
            expanded = false
            callbacks.onExit()
          },
      )
    }
  }
}

/** 预览用空实现：所有回调 no-op，避免 Activity 依赖。 */
private object NoOpHubCallbacks : ProjectHubCallbacks {
  override fun onEditWorkspace() {}
  override fun onCloneProject() {}
  override fun onNewProject() {}
  override fun onProjectClick(project: Projects.Project) {}
  override fun onOpenTerminal() {}
  override fun onOpenSettings() {}
  override fun onRestartEnvironment() {}
  override fun onExit() {}
}

@Preview(name = "ProjectHub with projects")
@Composable
private fun ProjectHubPreview() {
  val state = ProjectUiState().apply {
    workspace = "~/work"
    loading = false
    agentState = AgentLoadState.DONE
    projects = listOf(
        Projects.Project("my-app", "Android"),
        Projects.Project("web-site", "Web"),
    )
  }
  PocketEnvTheme(useDynamicColor = false) {
    ProjectHubScreen(state = state, callbacks = NoOpHubCallbacks)
  }
}

@Preview(name = "ProjectHub empty")
@Composable
private fun ProjectHubEmptyPreview() {
  val state = ProjectUiState().apply {
    workspace = "~/work"
    loading = false
    agentState = AgentLoadState.DONE
    projects = emptyList()
  }
  PocketEnvTheme(useDynamicColor = false) {
    ProjectHubScreen(state = state, callbacks = NoOpHubCallbacks)
  }
}