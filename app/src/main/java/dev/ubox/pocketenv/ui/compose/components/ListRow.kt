package dev.ubox.pocketenv.ui.compose.components

import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** 统一设置/列表行：标题 + 可选副标题 + 左右插槽，点击目标不小于 56dp。 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
  ListItem(
      headlineContent = { Text(title) },
      supportingContent = subtitle?.let { text -> { Text(text, style = MaterialTheme.typography.bodySmall) } },
      leadingContent = leading,
      trailingContent = trailing,
      modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
  )
}