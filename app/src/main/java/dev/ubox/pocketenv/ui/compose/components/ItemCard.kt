package dev.ubox.pocketenv.ui.compose.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme

/** 独立条目卡片：标题 + 可选副标题 + 左右插槽，点击目标不小于 56dp。 */
@Composable
fun ItemCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
  val cardModifier = modifier.fillMaxWidth()
  val shape = RoundedCornerShape(16.dp)
  val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
  val content: @Composable () -> Unit = {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      if (leading != null) {
        leading()
        Spacer(Modifier.width(12.dp))
      }
      Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        subtitle?.let {
          Text(
              text = it,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      trailing?.invoke()
    }
  }
  if (onClick != null && onLongClick != null) {
    Card(
        modifier = cardModifier
            .semantics { role = Role.Button }
            .pointerInput(Unit) {
            detectTapGestures(
                onTap = { onClick() },
                onLongPress = { onLongClick() },
            )
        },
        shape = shape,
        colors = colors,
    ) { content() }
  } else if (onClick != null) {
    Card(onClick = onClick, modifier = cardModifier, shape = shape, colors = colors) { content() }
  } else {
    Card(modifier = cardModifier, shape = shape, colors = colors) { content() }
  }
}

@Preview(name = "ItemCard with subtitle")
@Composable
private fun ItemCardPreview() {
  PocketEnvTheme(useDynamicColor = false) {
    ItemCard(
        title = "my-project",
        subtitle = "Android · 2 files",
        onClick = {},
    )
  }
}