package dev.ubox.pocketenv.ui.compose.license

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.ubox.pocketenv.ui.compose.components.ContentCard
import dev.ubox.pocketenv.ui.compose.components.PageScaffold

/** 许可详情：标题 + 可滚动、可复制的正文（APP 自身许可与第三方组件共用）。 */
@Composable
fun LicenseDetailScreen(
    title: String,
    body: String,
    callbacks: LicenseDetailCallbacks,
) {
  PageScaffold(title = title, onBack = callbacks::onBack) { padding ->
    Column(
        modifier = Modifier
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
      ContentCard {
        SelectionContainer {
          Text(
              text = body,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
  }
}
