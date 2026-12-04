package dev.ubox.pocketenv.ui.compose.license

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.ubox.pocketenv.R
import dev.ubox.pocketenv.ui.compose.components.ContentCard
import dev.ubox.pocketenv.ui.compose.components.EmptyState
import dev.ubox.pocketenv.ui.compose.components.ItemCard
import dev.ubox.pocketenv.ui.compose.components.PageScaffold
import dev.ubox.pocketenv.ui.compose.components.TestTags
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme

/** 第三方开源许可列表：每项一张卡片，点击进入详情。 */
@Composable
fun ThirdPartyScreen(
    state: ThirdPartyUiState,
    onBack: () -> Unit,
    onComponentClick: (LicenseComponent) -> Unit,
) {
  PageScaffold(
      title = stringResource(R.string.title_licenses),
      onBack = onBack,
  ) { padding ->
    if (state.components.isEmpty()) {
      ContentCard(
          modifier = Modifier
              .padding(padding)
              .padding(16.dp)
              .testTag(TestTags.LICENSE_EMPTY),
          contentPadding = PaddingValues(),
      ) {
        EmptyState(
            text = state.loadError ?: stringResource(R.string.third_party_empty),
            modifier = Modifier.padding(vertical = 8.dp),
        )
      }
    } else {
      LazyColumn(
          modifier = Modifier.padding(padding).fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        itemsIndexed(state.components, key = { _, it -> it.name }) { index, component ->
          ItemCard(
              title = component.name,
              subtitle = component.version?.let { "${component.license} · $it" } ?: component.license,
              modifier = Modifier.testTag(TestTags.license(index)),
              onClick = { onComponentClick(component) },
          )
        }
      }
    }
  }
}

@Preview(name = "ThirdParty with components")
@Composable
private fun ThirdPartyPreview() {
  val state = ThirdPartyUiState().apply {
    components = listOf(
        LicenseComponent("Termux:Boot", null, "MIT", "https://termux.dev", null),
        LicenseComponent("libandroid-runtime", "0.16.38", "GPL-2.0", "https://android.googlesource.com/platform/bionic", null),
    )
  }
  PocketEnvTheme(useDynamicColor = false) {
    ThirdPartyScreen(state = state, onBack = {}, onComponentClick = {})
  }
}

@Preview(name = "ThirdParty empty")
@Composable
private fun ThirdPartyEmptyPreview() {
  PocketEnvTheme(useDynamicColor = false) {
    ThirdPartyScreen(state = ThirdPartyUiState(), onBack = {}, onComponentClick = {})
  }
}
