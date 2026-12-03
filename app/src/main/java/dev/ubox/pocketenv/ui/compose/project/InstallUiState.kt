package dev.ubox.pocketenv.ui.compose.project

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.ubox.pocketenv.ui.compose.components.DialogState

/** 首次安装流程阶段。 */
enum class InstallPhase {
  /** 选择下载源。 */
  SOURCE,

  /** 检测到旧版本数据，等待用户确认已备份。 */
  BACKUP,

  /** 下载或解压 rootfs 中。 */
  RUNNING,

  /** 安装失败，可重试。 */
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
  var dialog by mutableStateOf<DialogState?>(null)
}

/** 安装流程交互入口，由 Activity 实现。 */
interface InstallCallbacks {
  /** @param sourceIndex 内置源下标；选择自定义时为 SOURCES.size。
   *  @param customSha256 自定义源的可选 SHA-256；未填写时为空串。 */
  fun onStartInstall(sourceIndex: Int, customUrl: String, customSha256: String)
  fun onCancelInstall()
  fun onRetryInstall()
}
