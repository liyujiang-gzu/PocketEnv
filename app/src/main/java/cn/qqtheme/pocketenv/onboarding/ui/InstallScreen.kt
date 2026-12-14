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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.ui.components.CliLogView
import cn.qqtheme.pocketenv.shared.ui.components.ContentCard
import cn.qqtheme.pocketenv.shared.ui.components.PageScaffold
import cn.qqtheme.pocketenv.shared.ui.components.PocketDialog
import cn.qqtheme.pocketenv.shared.ui.components.SectionHeader
import cn.qqtheme.pocketenv.shared.ui.components.TestTags
import cn.qqtheme.pocketenv.shared.ui.label
import cn.qqtheme.pocketenv.shared.ui.theme.LocalPocketWarning
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import java.util.Locale

/** SHA-256 的十六进制形式：64 位，大小写均可。 */
private val SHA256_HEX = Regex("^[0-9a-fA-F]{64}$")

/** 首次安装向导：选源 →（可选备份提醒）→ 下载/解压 → 成功进项目台。 */
@Composable
fun InstallScreen(
    state: InstallUiState,
    callbacks: InstallCallbacks,
    snackbarHostState: SnackbarHostState? = null,
    snackbarRemainingSeconds: androidx.compose.runtime.MutableState<Int>? = null,
) {
    Box {
        PageScaffold(
            title = stringResource(R.string.project_install_title),
            snackbarHostState = snackbarHostState,
            snackbarRemainingSeconds = snackbarRemainingSeconds,
            actions = {
                // 只有在 SOURCE 和 RUNNING 阶段显示取消按钮
                if (state.phase == InstallPhase.SOURCE || state.phase == InstallPhase.RUNNING) {
                    TextButton(onClick = callbacks::onCancelInstall) {
                        Text(stringResource(R.string.dialog_cancel), color = MaterialTheme.colorScheme.error)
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
                    InstallPhase.OPENCODE -> OpenCodeSetup(state, callbacks)
                    InstallPhase.FAILED -> FailedContent(state, callbacks)
                }
            }
        }
        state.dialog?.let { dialog ->
            PocketDialog(
                state = dialog,
                snackbarHostState = snackbarHostState,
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
                else -> 5 // TOOLS / OPENCODE 触发的 RUNNING 属于步骤 5
            }
        InstallPhase.PERMISSIONS -> 3
        InstallPhase.APT_SOURCE -> 4
        InstallPhase.TOOLS, InstallPhase.OPENCODE -> 5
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
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var customUrl by rememberSaveable { mutableStateOf("") }
    var customSha256 by rememberSaveable { mutableStateOf("") }
    var customError by rememberSaveable { mutableStateOf(false) }
    var customShaError by rememberSaveable { mutableStateOf(false) }

    SectionHeader(stringResource(R.string.project_mirror_pick_title))

    // 推荐源
    SourceCard(
        label = sources[0].name(context),
        supporting = stringResource(R.string.install_mirror_recommended),
        selected = selected == 0,
        tag = TestTags.source(0),
        onClick = {
            selected = 0
            customError = false
        },
    )

    // 更多源
    SectionHeader(
        title = stringResource(R.string.install_more_mirrors),
        modifier = Modifier.padding(top = 8.dp),
    )

    // 其余源
    sources.drop(1).forEachIndexed { index, source ->
        SourceCard(
            label = source.name(context),
            selected = selected == index + 1,
            tag = TestTags.source(index + 1),
            onClick = {
                selected = index + 1
                customError = false
            },
        )
    }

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
            OutlinedTextField(
                value = customUrl,
                onValueChange = {
                    customUrl = it
                    customError = false
                },
                placeholder = { Text("https://…/ubuntu-base-24.04-base-arm64.tar.gz") },
                label = { Text(stringResource(R.string.project_mirror_custom_url_label)) },
                singleLine = true,
                isError = customError,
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
            OutlinedTextField(
                value = customSha256,
                onValueChange = {
                    customSha256 = it
                    customShaError = false
                },
                label = { Text(stringResource(R.string.project_mirror_custom_sha_label)) },
                placeholder = { Text(stringResource(R.string.project_mirror_custom_sha_placeholder)) },
                singleLine = true,
                isError = customShaError,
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
            ) { Text(stringResource(R.string.dialog_cancel), color = MaterialTheme.colorScheme.error) }
        }
        Button(
            onClick = {
                if (selected == customIndex) {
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
        R.string.project_permissions_storage,
        state.storageGranted,
        TestTags.INSTALL_PERM_STORAGE,
        callbacks::onRequestStorage,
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

/** 常用工具装完后引导安装 OpenCode：推荐但可跳过。 */
@Composable
private fun OpenCodeSetup(
    state: InstallUiState,
    callbacks: InstallCallbacks,
) {
    SectionHeader(stringResource(R.string.project_setup_opencode_title))
    ContentCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.project_setup_opencode_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.project_setup_opencode_desc),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(
            onClick = callbacks::onSkipOpencode,
            modifier = Modifier.testTag(TestTags.INSTALL_OPENCODE_SKIP),
        ) { Text(stringResource(R.string.project_setup_tools_skip), color = LocalPocketWarning.current) }
        Button(
            onClick = callbacks::onInstallOpencode,
            modifier = Modifier.testTag(TestTags.INSTALL_OPENCODE_START),
        ) { Text(stringResource(R.string.project_setup_opencode_install)) }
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

@Composable
private fun RunningContent(state: InstallUiState) {
    ContentCard(modifier = Modifier.padding(top = 16.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(state.status, style = MaterialTheme.typography.bodyMedium)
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
            // 下载详情只属于 rootfs 下载/解压阶段；工具与 OpenCode 安装沿用旧的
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
    val doneText = formatBytes(state.downloadDone)
    val sizeText =
        if (state.downloadTotal > 0) {
            stringResource(R.string.project_rootfs_size, doneText, formatBytes(state.downloadTotal))
        } else {
            stringResource(R.string.project_rootfs_size_done, doneText)
        }
    val metaText =
        when {
            state.speedBytes <= 0 -> ""
            state.etaSeconds >= 0 ->
                stringResource(R.string.project_rootfs_meta, formatBytes(state.speedBytes), formatEta(state.etaSeconds))
            else -> stringResource(R.string.project_rootfs_speed, formatBytes(state.speedBytes))
        }
    Text(
        text = if (metaText.isBlank()) sizeText else "$sizeText · $metaText",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(TestTags.INSTALL_DOWNLOAD_INFO),
    )
}

/** 人类可读的字节大小：KB/MB/GB 保留一位小数，小尺寸直接显示 B。 */
private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val value = bytes.toDouble()
    val kb = 1024.0
    val mb = kb * 1024
    val gb = mb * 1024
    return when {
        value >= gb -> String.format(Locale.US, "%.1f GB", value / gb)
        value >= mb -> String.format(Locale.US, "%.1f MB", value / mb)
        value >= kb -> String.format(Locale.US, "%.0f KB", value / kb)
        else -> "$bytes B"
    }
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
            } else if (state.failedFrom == InstallPhase.OPENCODE) {
                TextButton(
                    onClick = callbacks::onSkipOpencode,
                    modifier = Modifier.testTag(TestTags.INSTALL_OPENCODE_SKIP),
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

    override fun onInstallOpencode() {}

    override fun onSkipOpencode() {}

    override fun onRequestNotification() {}

    override fun onRequestBattery() {}

    override fun onRequestStorage() {}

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
