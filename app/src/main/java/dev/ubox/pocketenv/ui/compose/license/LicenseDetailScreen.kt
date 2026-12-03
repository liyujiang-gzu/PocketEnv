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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.ubox.pocketenv.ui.compose.components.ContentCard
import dev.ubox.pocketenv.ui.compose.components.PageScaffold
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme

/** 许可详情：标题 + 可滚动、可复制的正文（APP 自身许可与第三方组件共用）。 */
@Composable
fun LicenseDetailScreen(
    title: String,
    body: String,
    onBack: () -> Unit,
) {
  PageScaffold(title = title, onBack = onBack) { padding ->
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

@Preview(name = "LicenseDetail")
@Composable
private fun LicenseDetailPreview() {
  PocketEnvTheme(useDynamicColor = false) {
    LicenseDetailScreen(
        title = "libandroid-runtime",
        body = """GNU GENERAL PUBLIC LICENSE
Version 2, June 1991

Copyright (C) 1989, 1991 Free Software Foundation, Inc.

This library is free software; you can redistribute it and/or
modify it under the terms of the GNU Library General Public
License as published by the Free Software Foundation; either
version 2 of the License, or (at your option) any later version.
""",
        onBack = {},
    )
  }
}
