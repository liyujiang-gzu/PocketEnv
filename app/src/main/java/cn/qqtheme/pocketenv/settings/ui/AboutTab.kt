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
package cn.qqtheme.pocketenv.settings.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.ContentCard
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.components.SectionHeader
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketDarkTheme
import cn.qqtheme.pocketenv.shared.ui.theme.pocketLogoColors
import cn.qqtheme.pocketenv.shared.ui.title

@Composable
internal fun AboutTab(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
    onLicense: () -> Unit,
    onThirdParty: () -> Unit,
    onPrivacy: () -> Unit,
    onAgreement: () -> Unit,
    onOfficialSite: () -> Unit,
) {
    AboutIdentityCard(
        state,
        onCheckUpdate = callbacks::onCheckUpdate,
        onDownloadPro = callbacks::onDownloadPro,
        onDesktopVersion = callbacks::onDesktopVersion,
    )

    SectionHeader(stringResource(R.string.settings_section_channels))
    ItemCard(
        title = stringResource(R.string.settings_row_official),
        subtitle = stringResource(R.string.settings_official_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("official")),
        onClick = onOfficialSite,
    )
    ItemCard(
        title = stringResource(R.string.settings_row_source),
        subtitle = stringResource(R.string.settings_about_source_repos),
        modifier = Modifier.testTag(TestTags.settingsRow("source")),
        onClick = callbacks::onSourceRepo,
    )
    ItemCard(
        title = stringResource(R.string.settings_row_feedback),
        subtitle = stringResource(R.string.settings_feedback_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("feedback")),
        onClick = callbacks::onFeedback,
    )

    SectionHeader(stringResource(R.string.settings_section_terms))
    ItemCard(
        title = stringResource(R.string.settings_row_privacy),
        subtitle = stringResource(R.string.settings_privacy_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("privacy")),
        onClick = onPrivacy,
    )
    ItemCard(
        title = stringResource(R.string.settings_row_agreement),
        subtitle = stringResource(R.string.settings_agreement_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("agreement")),
        onClick = onAgreement,
    )

    SectionHeader(stringResource(R.string.settings_section_licenses))
    ItemCard(
        title = stringResource(R.string.settings_row_license),
        subtitle = stringResource(R.string.settings_license_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("license")),
        onClick = onLicense,
    )
    ItemCard(
        title = stringResource(R.string.settings_row_third_party),
        subtitle = stringResource(R.string.settings_third_party_desc),
        modifier = Modifier.testTag(TestTags.settingsRow("third_party")),
        onClick = onThirdParty,
    )

    // 版权小字收为页脚，不占独立分区头
    ContentCard(modifier = Modifier.padding(top = 8.dp)) {
        Text(
            text = state.copyright,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 关于页顶部身份卡：居中展示图标 + 名称 + 版本与版本徽标，检查更新/看专业版/看桌面版作为卡内动作。 */
@Composable
internal fun AboutIdentityCard(
    state: SettingsUiState,
    onCheckUpdate: () -> Unit,
    onDownloadPro: () -> Unit = {},
    onDesktopVersion: () -> Unit = {},
) {
    val isPro = booleanResource(R.bool.settings_is_pro)
    ContentCard(
        modifier = Modifier.testTag(TestTags.settingsRow("identity")),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 24.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 图标由「方块底 + 前景矢量」两层组成，与启动器图标同一套图形；
            // 底色与图形随界面深浅反色：深色界面浅底深图形，浅色界面深底浅图形
            val logo = pocketLogoColors(LocalPocketDarkTheme.current)
            Box(
                modifier =
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(logo.tile)
                        .testTag(TestTags.settingsRow("about_logo")),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_logo_mark),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    colorFilter = ColorFilter.tint(logo.glyph),
                )
                Image(
                    painter = painterResource(R.drawable.ic_logo_wordmark),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    colorFilter = ColorFilter.tint(logo.wordmark),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = state.appVersion,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                EditionBadge(isPro)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = onCheckUpdate,
                    modifier = Modifier.testTag(TestTags.settingsRow("version")),
                ) { Text(stringResource(R.string.settings_check_update)) }
                if (!isPro) {
                    TextButton(
                        onClick = onDownloadPro,
                        modifier = Modifier.testTag(TestTags.settingsRow("download_pro")),
                    ) { Text(stringResource(R.string.settings_download_pro)) }
                    TextButton(
                        onClick = onDesktopVersion,
                        modifier = Modifier.testTag(TestTags.settingsRow("desktop_version")),
                    ) { Text(stringResource(R.string.settings_view_desktop)) }
                }
            }
        }
    }
}

/** 版本徽标：开源版/专业版由 `settings_edition_label` 与 `settings_is_pro` 决定，Pro 构建覆盖资源即可。 */
@Composable
private fun EditionBadge(isPro: Boolean) {
    val container = if (isPro) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (isPro) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Text(
        text = stringResource(R.string.settings_edition_label),
        style = MaterialTheme.typography.labelSmall,
        color = content,
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(container)
                .padding(horizontal = 6.dp, vertical = 1.dp)
                .testTag(TestTags.settingsRow("edition_badge")),
    )
}
