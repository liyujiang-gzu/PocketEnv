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

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning

/**
 * 环境操作菜单项：重启与退出，项目台与终端页共用。
 *
 * <p>两页暴露同一组环境操作，文案、图标与破坏性配色必须一致，故收在一处。
 * 调用方负责关闭菜单（在回调里先置 `expanded = false`）。
 */
@Composable
fun EnvironmentMenuItems(
    onRestart: () -> Unit,
    onExit: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(R.string.terminal_menu_restart), color = LocalPocketWarning.current) },
        onClick = onRestart,
        leadingIcon = {
            Icon(
                Icons.Default.RestartAlt,
                contentDescription = stringResource(R.string.terminal_menu_restart),
                tint = LocalPocketWarning.current,
            )
        },
    )
    DropdownMenuItem(
        text = { Text(stringResource(R.string.terminal_menu_exit), color = MaterialTheme.colorScheme.error) },
        onClick = onExit,
        leadingIcon = {
            Icon(
                Icons.Default.Logout,
                contentDescription = stringResource(R.string.terminal_menu_exit),
                tint = MaterialTheme.colorScheme.error,
            )
        },
    )
}
