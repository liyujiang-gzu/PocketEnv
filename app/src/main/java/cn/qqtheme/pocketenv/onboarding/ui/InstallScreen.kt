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
package cn.qqtheme.pocketenv.onboarding.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.runtime.container.RootfsDownloader
import cn.qqtheme.pocketenv.shared.model.Mirrors
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.EnvTaskState
import cn.qqtheme.pocketenv.shared.state.EnvTaskStatus
import cn.qqtheme.pocketenv.shared.state.InstallCallbacks
import cn.qqtheme.pocketenv.shared.state.InstallPhase
import cn.qqtheme.pocketenv.shared.state.InstallUiState
import cn.qqtheme.pocketenv.shared.state.SpeedTestResult
import cn.qqtheme.pocketenv.shared.state.SpeedTestStatus
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.components.ClearInputIcon
import cn.qqtheme.pocketenv.shared.ui.components.CliLogView
import cn.qqtheme.pocketenv.shared.ui.components.ContentCard
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.components.PocketDialog
import cn.qqtheme.pocketenv.shared.ui.components.PocketTextField
import cn.qqtheme.pocketenv.shared.ui.components.SectionHeader
import cn.qqtheme.pocketenv.shared.ui.label
import cn.qqtheme.pocketenv.shared.ui.summary
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import cn.qqtheme.pocketenv.shared.ui.title
import cn.qqtheme.pocketenv.shared.ui.toolboxLanguage
import cn.qqtheme.pocketenv.shared.util.ByteSize

/** SHA-256 的十六进制形式：64 位，大小写均可。 */
private val SHA256_HEX = Regex("^[0-9a-fA-F]{64}$")

/** 首次安装向导：选源 →（可选备份提醒）→ 下载/解压 → 成功进项目台。 */
@Composable
fun InstallScreen(
    state: InstallUiState,
    callbacks: InstallCallbacks,
) {
    Box {
        PageScaffold(
            title = stringResource(R.string.project_install_title),
            actions = {
                // 只有在 SOURCE 和 RUNNING 阶段显示取消按钮
                if (state.phase == InstallPhase.SOURCE || state.phase == InstallPhase.RUNNING) {
                    TextButton(onClick = callbacks::onCancelInstall) {
                        Text(stringResource(R.string.dialog_cancel), color = LocalPocketWarning.current)
                    }
                }
            },
        ) { padding ->
            Column(
                modifier =
                    Modifier
                        .padding(padding)
                        .consumeWindowInsets(padding)
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 步骤指示器
                StepIndicator(currentStep = getStepIndex(state.phase, state.runningFrom), totalSteps = 5)

                when (state.phase) {
                    InstallPhase.SOURCE, InstallPhase.BACKUP -> SourcePicker(state, callbacks)
                    InstallPhase.RUNNING -> RunningContent(state)
                    InstallPhase.PERMISSIONS -> PermissionsSetup(state, callbacks)
                    InstallPhase.APT_SOURCE -> AptSourcePicker(state, callbacks)
                    InstallPhase.TOOLS -> ToolsSetup(state, callbacks)
                    InstallPhase.ENV_BUNDLE -> EnvBundleSetup(state, callbacks)
                    InstallPhase.FAILED -> FailedContent(state, callbacks)
                }
            }
        }
        state.dialog?.let { dialog ->
            PocketDialog(
                state = dialog,
                onEvent = { event -> callbacks.onDialogEvent(event) },
            )
        }
    }
}

/** 获取当前步骤的索引（1-based）。RUNNING 阶段根据 runningFrom 映射到对应步骤。 */
private fun getStepIndex(
    phase: InstallPhase,
    runningFrom: InstallPhase,
): Int =
    when (phase) {
        InstallPhase.SOURCE, InstallPhase.BACKUP -> 1
        InstallPhase.RUNNING ->
            when (runningFrom) {
                InstallPhase.SOURCE, InstallPhase.BACKUP -> 2
                else -> 5 // TOOLS / ENV_BUNDLE 触发的 RUNNING 属于步骤 5
            }
        InstallPhase.PERMISSIONS -> 3
        InstallPhase.APT_SOURCE -> 4
        InstallPhase.TOOLS, InstallPhase.ENV_BUNDLE -> 5
        InstallPhase.FAILED -> 5
    }

/** 步骤指示器：显示当前步骤和总步骤数 */
@Composable
private fun StepIndicator(
    currentStep: Int,
    totalSteps: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.install_step_progress, currentStep, totalSteps),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // 步骤进度条
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(totalSteps) { index ->
                val isActive = index + 1 <= currentStep
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(
                                color =
                                    if (isActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                    },
                            ),
                )
            }
        }
    }
}

@Composable
private fun SourcePicker(
    state: InstallUiState,
    callbacks: InstallCallbacks,
) {
    val context = LocalContext.current
    val sources = RootfsDownloader.SOURCES
    val customIndex = sources.size
    val local = state.localArchive
    var selected by rememberSaveable(local) { mutableIntStateOf(if (local != null) RootfsDownloader.LOCAL else 0) }
    var customUrl by rememberSaveable { mutableStateOf("") }
    var customSha256 by rememberSaveable { mutableStateOf("") }
    var customError by rememberSaveable { mutableStateOf(false) }
    var customShaError by rememberSaveable { mutableStateOf(false) }
    var manualExpanded by rememberSaveable { mutableStateOf(false) }

    // 开始测速后自动收起手动列表，避免测速面板旁堆叠整个选源列表
    LaunchedEffect(state.speedTestState.speedTesting) { if (state.speedTestState.speedTesting) manualExpanded = false }

    if (state.speedTestState.speedTesting) {
        SpeedTestPanel(state)
        TextButton(
            onClick = { manualExpanded = !manualExpanded },
            modifier = Modifier.testTag(TestTags.INSTALL_MANUAL_SOURCE),
        ) {
            Text(
                stringResource(
                    if (manualExpanded) R.string.install_manual_source_collapse else R.string.install_manual_source_toggle,
                ),
            )
        }
        if (!manualExpanded && state.phase == InstallPhase.SOURCE) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = { callbacks.showCancelConfirm() },
                    modifier = Modifier.testTag(TestTags.INSTALL_CANCEL),
                ) { Text(stringResource(R.string.dialog_cancel), color = LocalPocketWarning.current) }
            }
        }
    } else if (state.phase == InstallPhase.SOURCE && state.speedTestState.quickStart) {
        ContentCard {
            Text(
                text = stringResource(R.string.install_quick_start_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.install_quick_start_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            Button(
                onClick = callbacks::onAutoStartInstall,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .testTag(TestTags.INSTALL_START),
            ) { Text(stringResource(R.string.install_start_now)) }
        }
        TextButton(
            onClick = { manualExpanded = !manualExpanded },
            modifier = Modifier.testTag(TestTags.INSTALL_MANUAL_SOURCE),
        ) {
            Text(
                stringResource(
                    if (manualExpanded) R.string.install_manual_source_collapse else R.string.install_manual_source_toggle,
                ),
            )
        }
    }

    val quickStartOnly = state.phase == InstallPhase.SOURCE && state.speedTestState.quickStart && !state.speedTestState.speedTesting && !manualExpanded
    if (!quickStartOnly && (!state.speedTestState.speedTesting || manualExpanded)) {
        SectionHeader(stringResource(R.string.project_mirror_pick_title))

        // 本地归档（重置后默认选它，不再联网）
        if (local != null) {
            SourceCard(
                label = stringResource(R.string.install_local_archive),
                supporting = ByteSize.format(local.size),
                selected = selected == RootfsDownloader.LOCAL,
                tag = TestTags.SOURCE_LOCAL,
                onClick = {
                    selected = RootfsDownloader.LOCAL
                    customError = false
                },
            )
            SectionHeader(
                title = stringResource(R.string.install_more_mirrors),
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        // 推荐源
        RecommendedSourceCard(
            source = sources[0],
            selected = selected == 0,
            onClick = {
                selected = 0
                customError = false
            },
        )

        // 其余内置源
        OtherSourcesSection(
            sources = sources,
            selected = selected,
            onSelect = {
                selected = it
                customError = false
            },
        )

        // 自定义源
        SourceCard(
            label = stringResource(R.string.project_mirror_custom),
            selected = selected == customIndex,
            tag = TestTags.source(customIndex),
            onClick = { selected = customIndex },
        )

        if (selected == customIndex) {
            ContentCard {
                Text(
                    text = stringResource(R.string.project_mirror_custom_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PocketTextField(
                    value = customUrl,
                    onValueChange = {
                        customUrl = it
                        customError = false
                    },
                    placeholder = "https://…/ubuntu-base-24.04-base-arm64.tar.gz",
                    label = stringResource(R.string.project_mirror_custom_url_label),
                    isError = customError,
                    trailingIcon = {
                        ClearInputIcon(customUrl) {
                            customUrl = ""
                            customError = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag(TestTags.INSTALL_CUSTOM_URL),
                )
                if (customError) {
                    Text(
                        text = stringResource(R.string.project_mirror_custom_required),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp).testTag(TestTags.INSTALL_CUSTOM_ERROR),
                    )
                }
                PocketTextField(
                    value = customSha256,
                    onValueChange = {
                        customSha256 = it
                        customShaError = false
                    },
                    label = stringResource(R.string.project_mirror_custom_sha_label),
                    placeholder = stringResource(R.string.project_mirror_custom_sha_placeholder),
                    isError = customShaError,
                    trailingIcon = {
                        ClearInputIcon(customSha256) {
                            customSha256 = ""
                            customShaError = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag(TestTags.INSTALL_CUSTOM_SHA),
                )
                if (customShaError) {
                    Text(
                        text = stringResource(R.string.project_mirror_custom_sha_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp).testTag(TestTags.INSTALL_CUSTOM_SHA_ERROR),
                    )
                } else if (customSha256.isBlank()) {
                    Text(
                        text = stringResource(R.string.project_mirror_custom_sha_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp).testTag(TestTags.INSTALL_CUSTOM_SHA_WARNING),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            // 取消按钮只在 SOURCE 阶段显示，BACKUP 阶段不显示（因为已经开始了）
            if (state.phase == InstallPhase.SOURCE) {
                TextButton(
                    onClick = {
                        // 显示确认对话框
                        callbacks.showCancelConfirm()
                    },
                    modifier = Modifier.testTag(TestTags.INSTALL_CANCEL),
                ) { Text(stringResource(R.string.dialog_cancel), color = LocalPocketWarning.current) }
            }
            Button(
                onClick = {
                    if (selected == RootfsDownloader.LOCAL) {
                        callbacks.onStartInstall(RootfsDownloader.LOCAL, "", "")
                    } else if (selected == customIndex) {
                        val url = customUrl.trim()
                        val sha = customSha256.trim()
                        when {
                            url.isEmpty() -> customError = true
                            sha.isNotEmpty() && !SHA256_HEX.matches(sha) -> customShaError = true
                            else -> callbacks.onStartInstall(selected, url, sha)
                        }
                    } else {
                        callbacks.onStartInstall(selected, "", "")
                    }
                },
                modifier = Modifier.testTag(TestTags.INSTALL_NEXT),
            ) { Text(stringResource(R.string.project_download_install)) }
        }
    }
}

/** 推荐镜像源卡片。 */
@Composable
private fun RecommendedSourceCard(
    source: RootfsDownloader.Source,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    SourceCard(
        label = source.name(context),
        supporting = stringResource(R.string.install_mirror_recommended),
        selected = selected,
        tag = TestTags.source(0),
        onClick = onClick,
    )
}

/** 其余内置镜像源列表。 */
@Composable
private fun OtherSourcesSection(
    sources: Array<RootfsDownloader.Source>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val context = LocalContext.current
    SectionHeader(
        title = stringResource(R.string.install_more_mirrors),
        modifier = Modifier.padding(top = 8.dp),
    )
    sources.drop(1).forEachIndexed { index, source ->
        SourceCard(
            label = source.name(context),
            selected = selected == index + 1,
            tag = TestTags.source(index + 1),
            onClick = { onSelect(index + 1) },
        )
    }
}

/** 自动测速面板：逐源展示测速中/已测得速度/超时不可用。 */
@Composable
private fun SpeedTestPanel(state: InstallUiState) {
    val context = LocalContext.current
    val sources = RootfsDownloader.SOURCES
    ContentCard(modifier = Modifier.testTag(TestTags.INSTALL_SPEED_TEST)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = state.status.ifBlank { stringResource(R.string.install_speed_testing) },
                style = MaterialTheme.typography.bodyMedium,
            )
            state.speedTestState.speedTestResults.keys.sorted().forEach { index ->
                val source = sources.getOrNull(index) ?: return@forEach
                val result = state.speedTestState.speedTestResults[index] ?: return@forEach
                Row(
                    modifier = Modifier.fillMaxWidth().testTag(TestTags.speedTest(index)),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = source.name(context), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = speedTestText(result),
                        style = MaterialTheme.typography.labelSmall,
                        color =
                            if (result.status == SpeedTestStatus.DONE) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
            }
        }
    }
}

/** 单个镜像源的测速状态文案。 */
@Composable
private fun speedTestText(result: SpeedTestResult): String =
    when (result.status) {
        SpeedTestStatus.WAITING -> stringResource(R.string.install_speed_test_waiting)
        SpeedTestStatus.TESTING -> stringResource(R.string.install_speed_test_testing)
        SpeedTestStatus.DONE -> stringResource(R.string.install_speed_test_done, ByteSize.format(result.bytesPerSec))
        SpeedTestStatus.FAILED -> stringResource(R.string.install_speed_test_failed)
    }

/** rootfs 就绪后选择 APT 源：后续常用工具与系统更新都走这里。 */
@Composable
private fun AptSourcePicker(
    state: InstallUiState,
    callbacks: InstallCallbacks,
) {
    val context = LocalContext.current
    var selected by rememberSaveable { mutableStateOf(state.aptMirror) }

    SectionHeader(stringResource(R.string.project_setup_apt_title))
    Text(
        text = stringResource(R.string.project_setup_apt_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Mirrors.APT.forEachIndexed { index, option ->
        SourceCard(
            label = option.label(context),
            supporting = option.detail,
            selected = selected == option.id,
            tag = TestTags.aptSource(index),
            onClick = { selected = option.id },
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        Button(
            onClick = { callbacks.onAptSourceSelected(selected) },
            modifier = Modifier.testTag(TestTags.INSTALL_APT_NEXT),
        ) { Text(stringResource(R.string.project_setup_apt_continue)) }
    }
}

/** 常用工具安装确认：展示将安装的分组，可换源、跳过或开始。 */
@Composable
private fun ToolsSetup(
    state: InstallUiState,
    callbacks: InstallCallbacks,
) {
    val context = LocalContext.current
    val mirror = Mirrors.APT.firstOrNull { it.id == state.aptMirror }
    SectionHeader(stringResource(R.string.project_setup_tools_title))
    ContentCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.project_setup_tools_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(stringResource(R.string.project_setup_tools_network), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.project_setup_tools_cli), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.project_setup_tools_git), style = MaterialTheme.typography.bodyMedium)
            Text(
                text =
                    stringResource(
                        R.string.project_setup_tools_apt,
                        mirror?.let { it.label(context) + " · " + it.detail } ?: state.aptMirror,
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(
            onClick = callbacks::onChangeAptSource,
            modifier = Modifier.testTag(TestTags.INSTALL_TOOLS_CHANGE_APT),
        ) { Text(stringResource(R.string.project_setup_tools_change_apt)) }
        TextButton(
            onClick = callbacks::onSkipTools,
            modifier = Modifier.testTag(TestTags.INSTALL_TOOLS_SKIP),
        ) { Text(stringResource(R.string.project_setup_tools_skip), color = LocalPocketWarning.current) }
        Button(
            onClick = callbacks::onInstallTools,
            modifier = Modifier.testTag(TestTags.INSTALL_TOOLS_START),
        ) { Text(stringResource(R.string.project_setup_tools_start)) }
    }
}

/** 解压完成后引导授予电池优化/存储/Ubuntu 访问权限；未授权也可继续。 */
@Composable
private fun PermissionsSetup(
    state: InstallUiState,
    callbacks: InstallCallbacks,
) {
    SectionHeader(stringResource(R.string.project_permissions_title))
    Text(
        text = stringResource(R.string.project_permissions_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    PermissionRow(
        R.string.project_permissions_notification,
        state.notificationGranted,
        TestTags.INSTALL_PERM_NOTIFICATION,
        callbacks::onRequestNotification,
    )
    PermissionRow(
        R.string.project_permissions_battery,
        state.batteryGranted,
        TestTags.INSTALL_PERM_BATTERY,
        callbacks::onRequestBattery,
    )
    PermissionRow(
        R.string.project_permissions_ubuntu,
        state.ubuntuGranted,
        TestTags.INSTALL_PERM_UBUNTU,
        callbacks::onGrantUbuntu,
    )
    Text(
        text = stringResource(R.string.project_permissions_skip_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        Button(
            onClick = callbacks::onContinuePermissions,
            modifier = Modifier.testTag(TestTags.INSTALL_PERM_CONTINUE),
        ) { Text(stringResource(R.string.project_permissions_continue)) }
    }
}

@Composable
private fun PermissionRow(
    labelRes: Int,
    granted: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    ContentCard(modifier = Modifier.padding(top = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text =
                        stringResource(
                            if (granted) {
                                R.string.project_permissions_granted
                            } else {
                                R.string.project_permissions_not_granted
                            },
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color =
                        if (granted) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            }
            TextButton(
                onClick = onClick,
                enabled = !granted,
                modifier = Modifier.testTag(tag),
            ) { Text(stringResource(R.string.project_permissions_grant)) }
        }
    }
}

/** 编程环境：按需安装 Node.js、Python 与一个编程智能体；npm 类智能体强制带 node。 */
@Composable
private fun EnvBundleSetup(
    state: InstallUiState,
    callbacks: InstallCallbacks,
) {
    val context = LocalContext.current
    val node = Toolbox.find("node")
    val python = Toolbox.find("python")
    val picked = state.pickedAgent?.let { Toolbox.find(it) }
    val nodeLocked = picked?.needsNode() == true

    SectionHeader(stringResource(R.string.project_setup_env_title))
    Text(
        text = stringResource(R.string.project_setup_env_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    SectionHeader(
        title = stringResource(R.string.project_setup_env_runtime_title),
        modifier = Modifier.padding(top = 8.dp),
    )
    ContentCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            EnvRuntimeRow(
                title = node?.title(context) ?: Toolbox.require("node").title(context),
                summary = node?.summary(context) ?: "",
                checked = state.nodeEnabled,
                enabled = !nodeLocked,
                tag = TestTags.INSTALL_ENV_NODE,
                onToggle = callbacks::onToggleNode,
            )
            if (nodeLocked) {
                Text(
                    text = stringResource(R.string.project_setup_env_node_required),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp).testTag(TestTags.INSTALL_ENV_NODE_REQUIRED),
                )
            }
            EnvRuntimeRow(
                title = python?.title(context) ?: Toolbox.require("python").title(context),
                summary = python?.summary(context) ?: "",
                checked = state.pythonEnabled,
                enabled = true,
                tag = TestTags.INSTALL_ENV_PYTHON,
                onToggle = callbacks::onTogglePython,
            )
        }
    }

    SectionHeader(
        title = stringResource(R.string.project_setup_env_agent_title),
        modifier = Modifier.padding(top = 8.dp),
    )
    Toolbox.projectAgents(context.toolboxLanguage()).forEach { agent ->
        val selected = state.pickedAgent == agent.id()
        EnvAgentCard(
            agent = agent,
            selected = selected,
            tag = TestTags.envAgent(agent.id()),
            onClick = { callbacks.onPickAgent(if (selected) null else agent.id()) },
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(
            onClick = callbacks::onSkipEnvBundle,
            modifier = Modifier.testTag(TestTags.INSTALL_ENV_SKIP),
        ) { Text(stringResource(R.string.project_setup_tools_skip), color = LocalPocketWarning.current) }
        Button(
            onClick = callbacks::onInstallEnvBundle,
            modifier = Modifier.testTag(TestTags.INSTALL_ENV_START),
        ) { Text(stringResource(R.string.project_setup_env_install)) }
    }
}

/** 运行时复选框行：标题 + 简介，禁用态用于 npm 类智能体强制依赖 node。 */
@Composable
private fun EnvRuntimeRow(
    title: String,
    summary: String,
    checked: Boolean,
    enabled: Boolean,
    tag: String,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            enabled = enabled,
            modifier = Modifier.testTag(tag),
        )
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color =
                    if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
            if (summary.isNotEmpty()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 编程智能体单选卡片：标题、简介、安装方式与是否依赖 node。 */
@Composable
private fun EnvAgentCard(
    agent: Toolbox.Tool,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag(tag),
        shape = RoundedCornerShape(16.dp),
        colors =
            CardDefaults.cardColors(
                containerColor =
                    if (selected) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(text = agent.title(context), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = agent.summary(context),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text =
                        stringResource(
                            if (agent.needsNode()) {
                                R.string.project_setup_env_agent_npm
                            } else {
                                R.string.project_setup_env_agent_curl
                            },
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** 可选中的镜像源卡片：选中态用主色描边 + 高一层容器色。 */
@Composable
private fun SourceCard(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    supporting: String? = null,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag(tag),
        shape = RoundedCornerShape(16.dp),
        colors =
            CardDefaults.cardColors(
                containerColor =
                    if (selected) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Column(Modifier.padding(start = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = label, style = MaterialTheme.typography.bodyLarge)
                    supporting?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

/** 编程环境安装子项行：按状态显示符号与标题。 */
@Composable
private fun EnvTaskRow(task: EnvTaskState) {
    val symbol: String
    val color =
        when (task.status) {
            EnvTaskStatus.DONE -> {
                symbol = "✓"
                MaterialTheme.colorScheme.primary
            }
            EnvTaskStatus.RUNNING -> {
                symbol = "⟳"
                MaterialTheme.colorScheme.primary
            }
            EnvTaskStatus.FAILED -> {
                symbol = "✕"
                MaterialTheme.colorScheme.error
            }
            EnvTaskStatus.PENDING -> {
                symbol = "○"
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        }
    Row(
        modifier = Modifier.fillMaxWidth().testTag(TestTags.envTask(task.id)),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = symbol, style = MaterialTheme.typography.bodyMedium, color = color)
        Text(text = task.title, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RunningContent(state: InstallUiState) {
    ContentCard(modifier = Modifier.padding(top = 16.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(state.status, style = MaterialTheme.typography.bodyMedium)
            if (state.runningFrom == InstallPhase.ENV_BUNDLE && state.envTasks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.envTasks.forEach { task -> EnvTaskRow(task) }
                }
            }
            if (state.logTail.isNotEmpty()) {
                CliLogView(
                    text = state.logTail,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .testTag(TestTags.INSTALL_LOG),
                )
            }
            // 下载详情只属于 rootfs 下载/解压阶段；工具与编程环境安装沿用旧的
            // 字节数，不能把上一次 Ubuntu 下载的进度显示到第五步。
            val downloadingRootfs =
                state.runningFrom == InstallPhase.SOURCE || state.runningFrom == InstallPhase.BACKUP
            if (downloadingRootfs && (state.downloadDone > 0 || state.downloadTotal > 0)) {
                DownloadInfo(state)
            }
            if (state.indeterminate) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().testTag(TestTags.INSTALL_PROGRESS),
                )
            } else {
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxWidth().testTag(TestTags.INSTALL_PROGRESS),
                )
            }
        }
    }
}

/** 下载中显示已下载大小、当前速度与预计剩余时间。 */
@Composable
private fun DownloadInfo(state: InstallUiState) {
    val doneText = ByteSize.format(state.downloadDone)
    val sizeText =
        if (state.downloadTotal > 0) {
            stringResource(R.string.project_rootfs_size, doneText, ByteSize.format(state.downloadTotal))
        } else {
            stringResource(R.string.project_rootfs_size_done, doneText)
        }
    val metaText =
        when {
            state.speedBytes <= 0 -> ""
            state.etaSeconds >= 0 ->
                stringResource(R.string.project_rootfs_meta, ByteSize.format(state.speedBytes), formatEta(state.etaSeconds))
            else -> stringResource(R.string.project_rootfs_speed, ByteSize.format(state.speedBytes))
        }
    Text(
        text = if (metaText.isBlank()) sizeText else "$sizeText · $metaText",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(TestTags.INSTALL_DOWNLOAD_INFO),
    )
}

/** 预计剩余时间的本地化文案：秒 / 分秒 / 时分 三档。 */
@Composable
private fun formatEta(seconds: Long): String =
    when {
        seconds < 60 -> stringResource(R.string.project_rootfs_eta_s, seconds.toInt())
        seconds < 3600 ->
            stringResource(R.string.project_rootfs_eta_ms, (seconds / 60).toInt(), (seconds % 60).toInt())
        else ->
            stringResource(
                R.string.project_rootfs_eta_hm,
                (seconds / 3600).toInt(),
                ((seconds % 3600) / 60).toInt(),
            )
    }

@Composable
private fun FailedContent(
    state: InstallUiState,
    callbacks: InstallCallbacks,
) {
    ContentCard(modifier = Modifier.padding(top = 16.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = state.status,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Button(
                onClick = callbacks::onRetryInstall,
                modifier = Modifier.testTag(TestTags.INSTALL_RETRY),
            ) { Text(stringResource(R.string.project_retry)) }
            if (state.failedFrom == InstallPhase.TOOLS) {
                TextButton(
                    onClick = callbacks::onSkipTools,
                    modifier = Modifier.testTag(TestTags.INSTALL_TOOLS_SKIP),
                ) { Text(stringResource(R.string.project_setup_tools_skip), color = LocalPocketWarning.current) }
            } else if (state.failedFrom == InstallPhase.ENV_BUNDLE) {
                TextButton(
                    onClick = callbacks::onSkipEnvBundle,
                    modifier = Modifier.testTag(TestTags.INSTALL_ENV_SKIP),
                ) { Text(stringResource(R.string.project_setup_tools_skip), color = LocalPocketWarning.current) }
            }
        }
    }
}

/** 预览用空实现：所有回调 no-op，避免 Activity 依赖。 */
private object NoOpInstallCallbacks : InstallCallbacks {
    override fun onStartInstall(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    ) {}

    override fun onCancelInstall() {}

    override fun showCancelConfirm() {}

    override fun onRetryInstall() {}

    override fun onAptSourceSelected(mirrorId: String) {}

    override fun onInstallTools() {}

    override fun onSkipTools() {}

    override fun onChangeAptSource() {}

    override fun onPickAgent(agentId: String?) {}

    override fun onToggleNode() {}

    override fun onTogglePython() {}

    override fun onInstallEnvBundle() {}

    override fun onSkipEnvBundle() {}

    override fun onRequestNotification() {}

    override fun onRequestBattery() {}

    override fun onGrantUbuntu() {}

    override fun onContinuePermissions() {}

    override fun onDialogEvent(event: DialogEvent) {}
}

@Preview(name = "Install source picker")
@Composable
private fun InstallSourcePreview() {
    PocketEnvTheme(useDynamicColor = false) {
        InstallScreen(state = InstallUiState(), callbacks = NoOpInstallCallbacks)
    }
}

@Preview(name = "Install downloading")
@Composable
private fun InstallRunningPreview() {
    PocketEnvTheme(useDynamicColor = false) {
        val state =
            InstallUiState().apply {
                phase = InstallPhase.RUNNING
                status = "Downloading rootfs…"
                progress = 0.42f
            }
        InstallScreen(
            state = state,
            callbacks = NoOpInstallCallbacks,
        )
    }
}
