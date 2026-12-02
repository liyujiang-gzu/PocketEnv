package dev.ubox.pocketenv.ui.compose.license

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.ui.compose.components.EmptyState
import dev.ubox.pocketenv.ui.compose.components.ListRow
import dev.ubox.pocketenv.ui.compose.components.PageScaffold
import dev.ubox.pocketenv.ui.compose.components.TestTags

/** 第三方开源许可列表：组件名 + 许可/版本，点击进入详情。 */
@Composable
fun ThirdPartyScreen(state: ThirdPartyUiState, callbacks: LicenseListCallbacks) {
  PageScaffold(
      title = stringResource(R.string.title_licenses),
      onBack = callbacks::onBack,
  ) { padding ->
    if (state.components.isEmpty()) {
      EmptyState(
          text = state.loadError ?: stringResource(R.string.third_party_empty),
          modifier = Modifier.padding(padding).testTag(TestTags.LICENSE_EMPTY),
      )
    } else {
      LazyColumn(
          modifier = Modifier.padding(padding).fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
      ) {
        itemsIndexed(state.components) { index, component ->
          ListRow(
              title = component.name,
              subtitle = component.version?.let { "${component.license} · $it" } ?: component.license,
              modifier = Modifier.testTag(TestTags.license(index)),
              onClick = { callbacks.onComponentClick(component) },
          )
        }
      }
    }
  }
}
