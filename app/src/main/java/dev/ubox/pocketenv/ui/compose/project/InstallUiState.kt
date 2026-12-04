package dev.ubox.pocketenv.ui.compose.project

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.ubox.pocketenv.ui.compose.components.DialogState

/** 首次安装与初始化流程阶段。 */
enum class InstallPhase {
  /** 选择 rootfs 下载源。 */
  SOURCE,

  /** 检测到旧版本数据，等待用户确认已备份。 */
  BACKUP,

  /** 下载/解压 rootfs，或执行初始化命令中。 */
  RUNNING,

  /** rootfs 就绪后选择 APT 源。 */
  APT_SOURCE,

  /** 确认安装常用工具。 */
  TOOLS,

  /** 常用工具装完后，引导安装 OpenCode。 */
  OPENCODE,

  /** 安装或初始化失败，可重试。 */
  FAILED,
}

/**
 * 首次安装的可观察状态。Activity 负责下载/解压与结果，Compose 只按阶段渲染。
 */
class InstallUiState {
  var phase by mutableStateOf(InstallPhase.SOURCE)
  var status by mutableStateOf("")
  /** 0f..1f；总大小未知时保持 0。 */
  var progress by mutableFloatStateOf(0f)
  /** 无确定进度时显示滚动进度条（如 apt 安装）。 */
  var indeterminate by mutableStateOf(false)
  var dialog by mutableStateOf<DialogState?>(null)
  /** 失败发生前所处阶段，重试时回到这里。 */
  var failedFrom by mutableStateOf(InstallPhase.SOURCE)

  /** rootfs 下载进度：已下载字节数。 */
  var downloadDone by mutableLongStateOf(0L)
  /** rootfs 下载进度：总字节数；未知时为 -1。 */
  var downloadTotal by mutableLongStateOf(-1L)
  /** 平滑后的下载速度（字节/秒）。 */
  var speedBytes by mutableLongStateOf(0L)
  /** 预计剩余秒数；速度未知时为 -1。 */
  var etaSeconds by mutableLongStateOf(-1L)
  /** 初始化阶段选中的 APT 源 id（见 Mirrors.APT）；默认清华。 */
  var aptMirror by mutableStateOf("tuna")
}

/** 安装流程交互入口，由 Activity 实现。 */
interface InstallCallbacks {
  /** @param sourceIndex 内置源下标；选择自定义时为 SOURCES.size。
   *  @param customSha256 自定义源的可选 SHA-256；未填写时为空串。 */
  fun onStartInstall(sourceIndex: Int, customUrl: String, customSha256: String)

  fun onCancelInstall()

  fun onRetryInstall()

  /** 选定 APT 源，进入常用工具安装确认。 */
  fun onAptSourceSelected(mirrorId: String)

  /** 开始安装常用工具。 */
  fun onInstallTools()

  /** 跳过常用工具安装，直接进入项目台。 */
  fun onSkipTools()

  /** 从工具确认页返回重新选择 APT 源。 */
  fun onChangeAptSource()

  /** 常用工具装完后，安装推荐的 OpenCode。 */
  fun onInstallOpencode()

  /** 跳过 OpenCode 安装，直接进入项目台。 */
  fun onSkipOpencode()
}
