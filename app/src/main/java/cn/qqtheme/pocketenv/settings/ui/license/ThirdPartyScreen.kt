/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */
package cn.qqtheme.pocketenv.settings.ui.license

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
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.components.ContentCard
import cn.qqtheme.pocketenv.shared.ui.components.EmptyState
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.components.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme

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
                modifier =
                    Modifier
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
                // key 必须唯一：androidx.compose.* 与 org.jetbrains.compose.* 有同名 artifact
                // （如 animation-android 的 1.12.1 与 1.12.2），只用 name 会触发
                // "Key was already used" 崩溃
                itemsIndexed(
                    state.components,
                    key = { _, it -> "${it.name}|${it.version}|${it.homepage}" },
                ) { index, component ->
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
    val state =
        ThirdPartyUiState(
            components =
                listOf(
                    LicenseComponent("Termux:Boot", null, "MIT", "https://termux.dev", null),
                    LicenseComponent("libandroid-runtime", "0.16.38", "GPL-2.0", "https://android.googlesource.com/platform/bionic", null),
                ),
        )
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
