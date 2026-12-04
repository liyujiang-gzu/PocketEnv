package dev.ubox.pocketenv.ui.compose.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme

/** 卡片流的分区标题，右侧可放分区级操作。 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
  Row(
      modifier = modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(1f),
    )
    action?.invoke()
  }
}

/** 卡片化内容容器，用于说明文字、表单、进度等整块内容。 */
@Composable
fun ContentCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
      modifier = modifier.fillMaxWidth(),
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Column(modifier = Modifier.padding(contentPadding), content = content)
  }
}

@Preview(name = "SectionHeader with action")
@Composable
private fun SectionHeaderPreview() {
  PocketEnvTheme(useDynamicColor = false) {
    ContentCard {
      SectionHeader(title = "Projects") {
        TextButton(onClick = {}) { Text("See all") }
      }
    }
  }
}

@Preview(name = "ContentCard with text")
@Composable
private fun ContentCardPreview() {
  PocketEnvTheme(useDynamicColor = false) {
    ContentCard {
      Text("This is a content card with description text.", style = MaterialTheme.typography.bodyMedium)
    }
  }
}