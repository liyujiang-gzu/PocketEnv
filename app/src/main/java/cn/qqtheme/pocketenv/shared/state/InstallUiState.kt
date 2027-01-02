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
package cn.qqtheme.pocketenv.shared.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 首次安装与初始化流程阶段。 */
enum class InstallPhase {
    /** 选择 rootfs 下载源。 */
    SOURCE,

    /** 检测到旧版本数据，等待用户确认已备份。 */
    BACKUP,

    /** 下载/解压 rootfs，或执行初始化命令中。 */
    RUNNING,

    /** rootfs 解压完成后，引导授予电池优化/存储/Ubuntu 访问权限。 */
    PERMISSIONS,

    /** rootfs 就绪后选择 APT 源。 */
    APT_SOURCE,

    /** 确认安装常用工具。 */
    TOOLS,

    /** 常用工具装完后，按需安装 Node.js、Python 与一个编程智能体。 */
    ENV_BUNDLE,

    /** 安装或初始化失败，可重试。 */
    FAILED,
}

/**
 * 首次安装的可观察状态。Activity 负责下载/解压与结果，Compose 只按阶段渲染。
 * 与 ProjectViewModel 共享同一实例，使用 Compose snapshot 状态以便 UI 自动重组。
 */
class InstallUiState {
    var phase by mutableStateOf(InstallPhase.SOURCE)
    var status by mutableStateOf("")

    /** 0f..1f；总大小未知时保持 0。 */
    var progress by mutableFloatStateOf(0f)

    /** 无确定进度时显示滚动进度条（如 apt 安装）。 */
    var indeterminate by mutableStateOf(false)
    var dialog by mutableStateOf<DialogState?>(null)

    /** 本地 rootfs 归档（存在时选源页默认选它）；null 表示没有。 */
    var localArchive by mutableStateOf<LocalArchiveInfo?>(null)

    /** 失败发生前所处阶段，重试时回到这里。 */
    var failedFrom by mutableStateOf(InstallPhase.SOURCE)

    /** RUNNING 阶段的前置来源，用于步骤指示器映射正确序号。 */
    var runningFrom by mutableStateOf(InstallPhase.SOURCE)

    /** rootfs 下载进度：已下载字节数。 */
    var downloadDone by mutableLongStateOf(0L)

    /** rootfs 下载进度：总字节数；未知时为 -1。 */
    var downloadTotal by mutableLongStateOf(-1L)

    /** 平滑后的下载速度（字节/秒）。 */
    var speedBytes by mutableLongStateOf(0L)

    /** 预计剩余秒数；速度未知时为 -1。 */
    var etaSeconds by mutableLongStateOf(-1L)

    /** 首启测速与选源状态。 */
    val speedTestState = SpeedTestState()

    /** 权限步骤：是否已忽略电池优化。 */
    var batteryGranted by mutableStateOf(false)

    /** 权限步骤：是否已授予「通知栏通知」权限。 */
    var notificationGranted by mutableStateOf(false)

    /** 权限步骤：是否已通过 SAF 暴露 Ubuntu 容器目录。 */
    var ubuntuGranted by mutableStateOf(false)

    /** 初始化阶段选中的 APT 源 id（见 Mirrors.APT）；默认清华。 */
    var aptMirror by mutableStateOf("tuna")

    /** 编程环境：选中的编程智能体 id；null 表示不选。 */
    var pickedAgent by mutableStateOf<String?>(DEFAULT_AGENT)

    /** 编程环境：是否安装 Node.js；选中 npm 类智能体时由 ViewModel 强制勾选。 */
    var nodeEnabled by mutableStateOf(true)

    /** 编程环境：是否安装 Python 3。 */
    var pythonEnabled by mutableStateOf(true)

    /** RUNNING 阶段（工具/编程环境安装）的实时日志尾部（最近 N 行）。 */
    var logTail by mutableStateOf("")

    /** 编程环境安装子项进度（RUNNING 阶段逐项展示）。 */
    var envTasks by mutableStateOf<List<EnvTaskState>>(emptyList())

    companion object {
        /** 默认推荐的编程智能体 id（curl 类，不依赖 node）。 */
        const val DEFAULT_AGENT = "opencode"
    }
}

/** 选源测速与快捷开始状态。 */
class SpeedTestState {
    /** 首启自动测速选源中：仍在 SOURCE 阶段，但展示各源测速进度。 */
    var speedTesting by mutableStateOf(false)

    /** 选源页是否展示「文案 + 开始」快捷入口（进入安装流程时开启）。 */
    var quickStart by mutableStateOf(false)

    /** 各内置源测速结果（key 为内置下载源下标）。 */
    var speedTestResults by mutableStateOf<Map<Int, SpeedTestResult>>(emptyMap())

    /** 测速后确定的下载尝试顺序（国内源按速度降序，官方源兜底）；空表示未测速。 */
    var sourceOrder by mutableStateOf<List<Int>>(emptyList())

    /** 当前下载源展示名（用于下载状态文案）；空表示未指定。 */
    var sourceName by mutableStateOf("")
}

/** 单个镜像源的测速状态。 */
enum class SpeedTestStatus {
    /** 等待测速。 */
    WAITING,

    /** 测速中。 */
    TESTING,

    /** 测速完成，[SpeedTestResult.bytesPerSec] 为估算吞吐。 */
    DONE,

    /** 超时或不可用。 */
    FAILED,
}

/** 单个镜像源的测速结果。 */
data class SpeedTestResult(
    val status: SpeedTestStatus,
    val bytesPerSec: Long = 0L,
)

/** 本地 rootfs 归档的展示信息。 */
data class LocalArchiveInfo(
    val name: String,
    val size: Long,
)

/** 编程环境安装子项状态。 */
enum class EnvTaskStatus {
    /** 等待安装。 */
    PENDING,

    /** 安装中。 */
    RUNNING,

    /** 安装完成。 */
    DONE,

    /** 安装失败，可整体重试。 */
    FAILED,
}

/** 编程环境单个安装子项：id（node/python/agent）、已本地化标题与状态。 */
data class EnvTaskState(
    val id: String,
    val title: String,
    val status: EnvTaskStatus,
)

/** 安装流程交互入口，由宿主 Controller 实现。 */
interface InstallCallbacks {
    /** @param sourceIndex 内置源下标；选择自定义时为 SOURCES.size。
     *  @param customSha256 自定义源的可选 SHA-256；未填写时为空串。 */
    fun onStartInstall(
        sourceIndex: Int,
        customUrl: String,
        customSha256: String,
    )

    fun onCancelInstall()

    /** 显示取消确认对话框 */
    fun showCancelConfirm()

    fun onRetryInstall()

    /** 首启进入选源页时请求自动测速并开始下载（默认空实现，预览与测试 fake 无需覆写）。 */
    fun onAutoStartInstall() {}

    /** 选定 APT 源，进入常用工具安装确认。 */
    fun onAptSourceSelected(mirrorId: String)

    /** 开始安装常用工具。 */
    fun onInstallTools()

    /** 跳过常用工具安装，直接进入项目台。 */
    fun onSkipTools()

    /** 从工具确认页返回重新选择 APT 源。 */
    fun onChangeAptSource()

    /** 编程环境：选择编程智能体（null 表示不选）。 */
    fun onPickAgent(agentId: String?)

    /** 编程环境：切换 Node.js 勾选（npm 类智能体选中时忽略）。 */
    fun onToggleNode()

    /** 编程环境：切换 Python 勾选。 */
    fun onTogglePython()

    /** 编程环境：安装所选运行时与编程智能体。 */
    fun onInstallEnvBundle()

    /** 跳过编程环境安装，直接进入项目台。 */
    fun onSkipEnvBundle()

    /** 权限步骤：跳系统页忽略电池优化。 */
    fun onRequestBattery()

    /** 权限步骤：跳系统页授予「通知栏通知」权限。 */
    fun onRequestNotification()

    /** 权限步骤：授予 SAF 暴露 Ubuntu 容器目录。 */
    fun onGrantUbuntu()

    /** 权限步骤：继续到 APT 源（未授权也可继续，稍后到设置页补）。 */
    fun onContinuePermissions()

    /** 弹窗用户动作（单向数据流事件侧）：转发给 ViewModel 路由副作用。 */
    fun onDialogEvent(event: DialogEvent)
}
