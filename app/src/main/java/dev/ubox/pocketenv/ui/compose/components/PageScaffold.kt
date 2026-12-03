package dev.ubox.pocketenv.ui.compose.components

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import kotlin.OptIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import dev.ubox.pocketenv.R

/** 二级/一级页面统一骨架：TopAppBar（可选返回）+ 状态栏/导航栏 insets。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
  Scaffold(
      modifier = modifier,
      topBar = {
        TopAppBar(
            title = {
              // 标题只占一行：超长时先省略，再以跑马灯滚动展示全文。
              Text(
                  text = title,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.basicMarquee(),
              )
            },
            navigationIcon = {
              if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.testTag(TestTags.BACK)) {
                  Icon(Icons.AutoMirrored.Filled.ArrowBack,
                      contentDescription = stringResource(R.string.action_back))
                }
              }
            },
            actions = actions,
        )
      },
      bottomBar = bottomBar,
      content = content,
  )
}