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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import cn.qqtheme.pocketenv.shared.ui.components.ProBadge
import cn.qqtheme.pocketenv.shared.ui.components.ProGuideDialog
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.summary
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning
import cn.qqtheme.pocketenv.shared.ui.title

/** Git / Python / Go / MySQL / PostgreSQL / Gen Image 已安装时可配置（弹窗式）。 */
internal val CONFIGURABLE = setOf("git", "python", "golang", "mysql", "postgres", "gen-image", "open-code-review", "gitea", "dnsmasq", "mkcert")

/** 配置能力未实现的工具：已安装显示「配置」按钮，点击仅提示开发中。 */
internal val CONFIG_PLACEHOLDER = setOf("open-code-review", "gitea", "dnsmasq", "mkcert")

/** 已安装且可配置：弹窗式工具或 MCP 连接器。 */
internal fun isConfigurable(tool: Toolbox.Tool) = tool.id() in CONFIGURABLE || Toolbox.isConnector(tool.id())

/** 仅保留「配置」入口的连接器与凭据项：本体复用环境页工具或随 rootfs 常驻，无需安装/重装/卸载。 */
internal val CONFIG_ONLY = setOf("gen-image", "gitee", "github")

internal fun isConfigOnly(tool: Toolbox.Tool) = tool.id() in CONFIG_ONLY

@Composable
internal fun ToolCard(
    tool: Toolbox.Tool,
    installed: Boolean,
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
    proOnly: Boolean = false,
) {
    val context = LocalContext.current
    val comingSoonMessage = stringResource(R.string.tool_coming_soon)
    var showGuide by remember { mutableStateOf(false) }
    val actions: @Composable () -> Unit = {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tool.id() == "gen-image" && !installed) {
                // 启动器由「配置」写入，缺失时智能体一启动就 spawn ENOENT，先给「安装」按已保存配置重写
                InstallAction(tool, false, callbacks, comingSoonMessage, selectedSourceId(tool, state))
            } else if (isConfigOnly(tool)) {
                ConfigAction(tool, state, callbacks)
            } else if (installed) {
                InstallAction(tool, installed = true, callbacks, selectedSourceId = selectedSourceId(tool, state))
                UninstallAction(tool, callbacks)
                if (isConfigurable(tool)) ConfigAction(tool, state, callbacks)
            } else {
                InstallAction(tool, installed = false, callbacks, comingSoonMessage, selectedSourceId(tool, state))
            }
        }
    }
    ItemCard(
        title = tool.title(context),
        subtitle = tool.summary(context),
        // 操作与标题同行顶部对齐，而非跨标题+描述整体垂直居中
        trailing = if (proOnly) ({ ProBadge() }) else actions,
        subtitleBelow = true,
        modifier = Modifier.testTag(TestTags.tool(tool.id())),
        // 专业版工具占位：整卡可点弹专业版引导，不展示安装/配置动作
        onClick = if (proOnly) ({ showGuide = true }) else null,
    )
    if (proOnly && showGuide) {
        ProGuideDialog(
            feature = tool.title(context),
            onDismiss = { showGuide = false },
            onDownload = {
                showGuide = false
                callbacks.onDownloadPro()
            },
        )
    }
}

/** 仅 Node.js 工具把父卡配置的默认下载源传给安装源菜单。 */
private fun selectedSourceId(
    tool: Toolbox.Tool,
    state: SettingsUiState,
): String = if (tool.kind() == Toolbox.Kind.NODE) state.nodeDownloadSource else ""

/** 配置入口：镜像类工具弹出源菜单，Gen Image 弹出模型/智能体菜单，其余走原配置流程。 */
@Composable
private fun ConfigAction(
    tool: Toolbox.Tool,
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
) {
    val context = LocalContext.current
    val comingSoon = stringResource(R.string.tool_coming_soon)
    val kind = MirrorKinds.of(tool.id())
    var expanded by remember { mutableStateOf(false) }
    when {
        kind != null ->
            SettingsMenu(
                expanded = expanded,
                onDismiss = { expanded = false },
                choices = mirrorChoices(kind, state, context),
                onPick = { id ->
                    expanded = false
                    callbacks.onPickMirror(kind, id)
                },
                anchor = {
                    ToolAction(R.string.settings_tool_config, TestTags.toolConfig(tool.id())) { expanded = true }
                },
            )
        tool.id() in CONFIG_PLACEHOLDER ->
            // 配置先占位：仅提示开发中，不回调任何配置流程
            ToolAction(
                R.string.settings_tool_config,
                TestTags.toolConfig(tool.id()),
                color = LocalPocketWarning.current,
            ) {
                SnackbarManager.info(comingSoon)
            }
        else ->
            ToolAction(R.string.settings_tool_config, TestTags.toolConfig(tool.id())) {
                callbacks.onConfigureTool(tool.id())
            }
    }
}

/** 安装/重装入口：有下载源的工具先弹源菜单，无源工具直接安装。 */
@Composable
internal fun InstallAction(
    tool: Toolbox.Tool,
    installed: Boolean,
    callbacks: SettingsCallbacks,
    comingSoonMessage: String = "",
    selectedSourceId: String = "",
) {
    val context = LocalContext.current
    val labelRes = if (installed) R.string.settings_reinstall else R.string.settings_install
    val tag = if (installed) TestTags.toolReinstall(tool.id()) else TestTags.toolInstall(tool.id())
    val sources = tool.sources()
    var expanded by remember { mutableStateOf(false) }
    if (sources.isEmpty()) {
        val comingSoon = tool.kind() == Toolbox.Kind.COMING_SOON
        ToolAction(
            labelRes,
            tag,
            color = if (comingSoon) LocalPocketWarning.current else MaterialTheme.colorScheme.primary,
        ) {
            if (comingSoon) {
                SnackbarManager.info(comingSoonMessage)
            } else if (installed) {
                callbacks.onReinstallTool(tool)
            } else {
                callbacks.onInstallTool(tool)
            }
        }
        return
    }
    SettingsMenu(
        expanded = expanded,
        onDismiss = { expanded = false },
        choices = sourceChoices(tool, context, selectedSourceId),
        onPick = { id ->
            expanded = false
            if (id == CUSTOM_SOURCE_KEY) {
                callbacks.onCustomToolSource(tool)
            } else {
                callbacks.onInstallWithSource(tool, id)
            }
        },
        anchor = {
            ToolAction(labelRes, tag) { expanded = true }
        },
    )
}

/** 卸载入口：有用户数据的工具先弹「保留/一并清理」菜单，否则直接确认卸载。 */
@Composable
internal fun UninstallAction(
    tool: Toolbox.Tool,
    callbacks: SettingsCallbacks,
) {
    val hasData = tool.userData()?.isNotEmpty() == true
    var expanded by remember { mutableStateOf(false) }
    if (!hasData) {
        ToolAction(
            R.string.settings_uninstall,
            TestTags.toolUninstall(tool.id()),
            MaterialTheme.colorScheme.error,
        ) {
            callbacks.onUninstallTool(tool, keepData = true)
        }
        return
    }
    SettingsMenu(
        expanded = expanded,
        onDismiss = { expanded = false },
        choices =
            listOf(
                MenuChoice("keep", stringResource(R.string.settings_keep_data)),
                MenuChoice("discard", stringResource(R.string.settings_discard_data)),
            ),
        onPick = { key ->
            expanded = false
            callbacks.onUninstallTool(tool, keepData = key == "keep")
        },
        anchor = {
            ToolAction(
                R.string.settings_uninstall,
                TestTags.toolUninstall(tool.id()),
                MaterialTheme.colorScheme.error,
            ) { expanded = true }
        },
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
