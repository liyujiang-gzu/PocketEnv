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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.ItemCard
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.summary
import cn.qqtheme.pocketenv.shared.ui.title

/** Git / Node / Python / Go / MySQL / PostgreSQL / Gen Image 已安装时可配置（弹窗式）。 */
internal val CONFIGURABLE = setOf("git", "node", "python", "golang", "mysql", "postgres", "gen-image")

/** 已安装且可配置：弹窗式工具或 MCP 连接器。 */
internal fun isConfigurable(tool: Toolbox.Tool) = tool.id() in CONFIGURABLE || Toolbox.isConnector(tool.id())

/** 仅保留「配置」入口的连接器：本体随 rootfs 常驻，无需安装/重装/卸载。 */
internal fun isConfigOnly(tool: Toolbox.Tool) = tool.id() == "gen-image"

@Composable
internal fun ToolCard(
    tool: Toolbox.Tool,
    installed: Boolean,
    callbacks: SettingsCallbacks,
) {
    val context = LocalContext.current
    val comingSoonMessage = stringResource(R.string.tool_coming_soon)
    val actions: @Composable () -> Unit = {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isConfigOnly(tool)) {
                ToolAction(R.string.settings_tool_config, TestTags.toolConfig(tool.id())) {
                    callbacks.onConfigureTool(tool.id())
                }
            } else if (installed) {
                ToolAction(R.string.settings_reinstall, TestTags.toolReinstall(tool.id())) {
                    callbacks.onReinstallTool(tool)
                }
                ToolAction(
                    R.string.settings_uninstall,
                    TestTags.toolUninstall(tool.id()),
                    MaterialTheme.colorScheme.error,
                ) {
                    callbacks.onUninstallTool(tool)
                }
                if (isConfigurable(tool)) {
                    ToolAction(
                        R.string.settings_tool_config,
                        TestTags.toolConfig(tool.id()),
                    ) {
                        callbacks.onConfigureTool(tool.id())
                    }
                }
            } else {
                ToolAction(R.string.settings_install, TestTags.toolInstall(tool.id())) {
                    if (tool.kind() == Toolbox.Kind.COMING_SOON) {
                        SnackbarManager.info(comingSoonMessage)
                    } else {
                        callbacks.onInstallTool(tool)
                    }
                }
            }
        }
    }
    ItemCard(
        title = tool.title(context),
        subtitle = tool.summary(context),
        // 操作与标题同行顶部对齐，而非跨标题+描述整体垂直居中
        trailing = actions,
        topAlignTrailing = true,
        modifier = Modifier.testTag(TestTags.tool(tool.id())),
    )
}

/** 工具卡内的文字操作：统一内边距与测试标签，卸载等危险操作由调用方指定颜色。 */
@Composable
internal fun ToolAction(
    labelRes: Int,
    tag: String,
    color: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        modifier = Modifier.testTag(tag),
    ) {
        Text(stringResource(labelRes), color = color)
    }
}
