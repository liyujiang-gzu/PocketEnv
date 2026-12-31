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
package cn.qqtheme.pocketenv.shared.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning

/**
 * 专业版引导弹窗：说明该功能「免费但不开源」，并提供了解专业版入口（应用内内置网页打开）。
 *
 * <p>[feature] 为功能名（如「GitHub 加速」「人工审查台」），由调用方在组合期取好文案。
 */
@Composable
fun ProGuideDialog(
    feature: String,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pro_guide_title)) },
        text = { Text(stringResource(R.string.pro_guide_message, feature)) },
        confirmButton = {
            TextButton(
                onClick = onDownload,
                modifier = Modifier.testTag("pro_guide_download"),
            ) { Text(stringResource(R.string.settings_download_pro)) }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = LocalPocketWarning.current),
            ) { Text(stringResource(R.string.dialog_cancel)) }
        },
        modifier = Modifier.testTag("pro_guide_dialog"),
    )
}
